package com.studyai.backend.rag.eval;

import com.studyai.backend.document.PdfTextExtractor;
import com.studyai.backend.rag.ChunkRanker;
import com.studyai.backend.rag.DocumentChunkRepository.ScoredChunk;
import com.studyai.backend.rag.EmbeddingClient;
import com.studyai.backend.rag.OpenAiCompatibleEmbeddingModel;
import com.studyai.backend.rag.PageTextCleaner;
import com.studyai.backend.rag.TextChunker;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 검색 정확도 평가. 평가셋(src/test/resources/eval/retrieval-questions.json)의 질문마다
 * 운영과 같은 방식(텍스트 정리 → 청킹 → 임베딩 → 같은 문서 안 코사인 유사도 → [키워드 순위와 합치기] → 짧은 조각 뒤로)으로
 * 상위 5개 조각을 뽑고,
 * 정답 페이지가 몇 번째에 나오는지 잰다.
 *
 * <p>실제 임베딩 API를 부르므로 평소 테스트(./gradlew test)에서는 빠지고 {@code ./gradlew evalRetrieval}로만 실행한다.
 * 벡터 검색은 DB 대신 메모리에서 계산한다. 운영도 벡터 인덱스 없이 전부 비교하는 정확한 검색이라 결과가 같다.
 */
@Tag("eval")
class RetrievalEvaluation {

    static final Path QUESTIONS = Path.of("src/test/resources/eval/retrieval-questions.json");
    static final Path CACHE = Path.of("build/eval-cache/embeddings.json");
    static final Path REPORT = Path.of("build/reports/retrieval-eval.md");

    static final int TOP_K = 5;               // app.rag.top-k
    static final int MIN_CHUNK_CHARS = 50;    // app.rag.min-chunk-chars

    record EvalSet(String description, List<Doc> documents, List<Question> questions) {
    }

    record Doc(String id, String pdf, String title) {
    }

    record Question(String doc, String type, List<Integer> pages, String question) {
    }

    /** 청킹 설정. max는 운영처럼 target의 1.25배 */
    record ChunkConfig(int target, int overlap) {
        int max() {
            return target * 5 / 4;
        }

        String label() {
            return target + "자 / 겹침 " + overlap;
        }

        static ChunkConfig parse(String s) {
            String[] p = s.trim().split("/");
            return new ChunkConfig(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
        }
    }

    record IndexedChunk(int page, String text, float[] vector) {
    }

    @Test
    void evaluate() throws Exception {
        EvalSet set = JsonMapper.builder().build().readValue(QUESTIONS.toFile(), EvalSet.class);
        List<ChunkConfig> configs = Arrays.stream(System.getProperty("eval.configs", "800/150").split(","))
                .map(ChunkConfig::parse).toList();
        // vector = 벡터 검색만, hybrid = 벡터 + 키워드(BM25)
        List<String> modes = Arrays.stream(System.getProperty("eval.search", "vector").split(","))
                .map(String::trim).toList();
        EmbeddingCache embeddings = new EmbeddingCache(embeddingClient(), CACHE, env("AI_EMBEDDING_MODEL", "gemini-embedding-001") + "/768");

        // 1) PDF → 페이지 텍스트 → 운영과 같은 정리
        Map<String, List<TextChunker.Page>> pagesByDoc = new LinkedHashMap<>();
        PdfTextExtractor extractor = new PdfTextExtractor();
        for (Doc doc : set.documents()) {
            List<TextChunker.Page> pages = extractor.extract(Files.readAllBytes(Path.of(doc.pdf()))).pages().stream()
                    .map(p -> new TextChunker.Page(p.pageNumber(), p.text()))
                    .toList();
            pagesByDoc.put(doc.id(), PageTextCleaner.clean(pages));
        }

        // 2) 질문 임베딩 (설정과 상관없이 한 번만)
        List<float[]> questionVectors = embeddings.embed(set.questions().stream().map(Question::question).toList());

        StringBuilder report = new StringBuilder("# 검색 정확도 평가\n\n")
                .append("질문 ").append(set.questions().size()).append("개, 상위 ").append(TOP_K).append("개 조각 기준\n\n");
        List<String> summaryRows = new ArrayList<>();

        for (ChunkConfig config : configs) {
            // 3) 설정별 청킹 + 조각 임베딩
            TextChunker chunker = new TextChunker(config.target(), config.max(), config.overlap());
            Map<String, List<IndexedChunk>> index = new LinkedHashMap<>();
            for (var e : pagesByDoc.entrySet()) {
                List<TextChunker.Chunk> chunks = chunker.split(e.getValue());
                List<float[]> vectors = embeddings.embed(chunks.stream().map(TextChunker.Chunk::text).toList());
                List<IndexedChunk> indexed = new ArrayList<>();
                for (int i = 0; i < chunks.size(); i++) {
                    indexed.add(new IndexedChunk(chunks.get(i).pageNumber(), chunks.get(i).text(), vectors.get(i)));
                }
                index.put(e.getKey(), indexed);
            }

            String chunkInfo = index.entrySet().stream()
                    .map(e -> e.getKey() + " " + e.getValue().size() + "개(평균 "
                            + (int) e.getValue().stream().mapToInt(c -> c.text().length()).average().orElse(0) + "자)")
                    .collect(Collectors.joining(", "));

            for (String mode : modes) {
                // 4) 질문마다 검색 → 정답 페이지의 순위
                boolean hybrid = mode.equals("hybrid");
                Metrics metrics = new Metrics();
                List<String> misses = new ArrayList<>();
                for (int i = 0; i < set.questions().size(); i++) {
                    Question q = set.questions().get(i);
                    List<ScoredChunk> found = search(index.get(q.doc()), q.question(), questionVectors.get(i), hybrid);
                    int rank = firstCorrectRank(found, q.pages());
                    metrics.add(List.of("전체", "문서: " + q.doc(), "질문 유형: " + q.type()), rank);
                    if (rank != 1) {
                        misses.add("| %s | %s | %s | %s |".formatted(q.doc(), q.question(), q.pages(),
                                found.stream().map(c -> String.valueOf(c.pageNumber())).collect(Collectors.joining(", "))));
                    }
                }

                String label = config.label() + ", " + (hybrid ? "하이브리드" : "벡터");
                report.append("## ").append(label).append("\n\n조각: ").append(chunkInfo).append("\n\n")
                        .append(metrics.table()).append("\n");
                if (!misses.isEmpty()) {
                    report.append("1위가 정답이 아닌 질문\n\n| 문서 | 질문 | 정답 | 검색된 쪽(순서대로) |\n|---|---|---|---|\n")
                            .append(String.join("\n", misses)).append("\n\n");
                }
                summaryRows.add(metrics.summaryRow(label));
            }
        }

        report.append("## 요약 (전체)\n\n").append(Metrics.SUMMARY_HEADER).append(String.join("\n", summaryRows))
                .append("\n\n이번 실행에서 임베딩 API로 보낸 글: ").append(embeddings.apiTexts()).append("개 (나머지는 캐시)\n");

        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, report);
        System.out.println(report);
        System.out.println("보고서: " + REPORT.toAbsolutePath());
    }

    /** DocumentChatService.retrieve와 같은 순서: 코사인 유사도로 정렬 → ChunkRanker(하이브리드면 키워드 순위와 합치기, 짧은 조각 뒤로) */
    static List<ScoredChunk> search(List<IndexedChunk> chunks, String question, float[] query, boolean hybrid) {
        List<ScoredChunk> byVector = chunks.stream()
                .map(c -> new ScoredChunk(c.page(), c.text(), cosine(query, c.vector())))
                .sorted(Comparator.comparingDouble(ScoredChunk::similarity).reversed())
                .toList();
        return ChunkRanker.rank(question, byVector, hybrid, TOP_K, MIN_CHUNK_CHARS);
    }

    /** 정답 페이지가 처음 나온 순위(1부터). 없으면 0 */
    static int firstCorrectRank(List<ScoredChunk> found, List<Integer> pages) {
        for (int i = 0; i < found.size(); i++) {
            if (pages.contains(found.get(i).pageNumber())) return i + 1;
        }
        return 0;
    }

    static double cosine(float[] a, float[] b) {
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    /** 운영과 같은 설정으로 실제 임베딩 API 클라이언트를 만든다 (키는 환경변수 또는 루트 .env) */
    static EmbeddingClient embeddingClient() {
        String apiKey = env("GEMINI_API_KEY", null);
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("GEMINI_API_KEY가 없어요 (환경변수 또는 루트 .env)");
        }
        var model = new OpenAiCompatibleEmbeddingModel(
                env("AI_BASE_URL", "https://generativelanguage.googleapis.com/v1beta/openai"),
                apiKey, env("AI_EMBEDDING_MODEL", "gemini-embedding-001"), EmbeddingClient.DIMENSIONS);
        return new EmbeddingClient(model, 20, 5, Duration.ofSeconds(5));
    }

    static String env(String name, String fallback) {
        return Optional.ofNullable(System.getenv(name)).filter(v -> !v.isBlank())
                .or(() -> dotEnv(name))
                .orElse(fallback);
    }

    private static Optional<String> dotEnv(String name) {
        Path file = Path.of("../.env");
        if (!Files.exists(file)) return Optional.empty();
        try {
            return Files.readAllLines(file).stream()
                    .map(String::strip)
                    .filter(l -> l.startsWith(name + "="))
                    .map(l -> l.substring(name.length() + 1).strip())
                    .filter(v -> !v.isEmpty())
                    .findFirst();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Hit@k(상위 k개 안에 정답 페이지가 있는 비율)와 MRR(정답 순위의 역수 평균)을 묶음별로 센다 */
    static class Metrics {
        static final String SUMMARY_HEADER = "| 설정 | Hit@1 | Hit@3 | Hit@5 | MRR |\n|---|---|---|---|---|\n";

        private final Map<String, List<Integer>> ranks = new LinkedHashMap<>();

        void add(List<String> groups, int rank) {
            groups.forEach(g -> ranks.computeIfAbsent(g, k -> new ArrayList<>()).add(rank));
        }

        String table() {
            StringBuilder sb = new StringBuilder("| 묶음 | 질문 수 | Hit@1 | Hit@3 | Hit@5 | MRR |\n|---|---|---|---|---|---|\n");
            ranks.forEach((group, r) -> sb.append("| %s | %d | %s | %s | %s | %.3f |\n".formatted(
                    group, r.size(), hit(r, 1), hit(r, 3), hit(r, 5), mrr(r))));
            return sb.toString();
        }

        String summaryRow(String label) {
            List<Integer> r = ranks.get("전체");
            return "| %s | %s | %s | %s | %.3f |".formatted(label, hit(r, 1), hit(r, 3), hit(r, 5), mrr(r));
        }

        private static String hit(List<Integer> r, int k) {
            long hits = r.stream().filter(x -> x >= 1 && x <= k).count();
            return "%.0f%% (%d)".formatted(100.0 * hits / r.size(), hits);
        }

        private static double mrr(List<Integer> r) {
            return r.stream().mapToDouble(x -> x == 0 ? 0 : 1.0 / x).average().orElse(0);
        }
    }
}
