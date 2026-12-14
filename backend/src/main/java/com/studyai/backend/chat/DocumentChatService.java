package com.studyai.backend.chat;

import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.document.DocumentStatus;
import com.studyai.backend.rag.DocumentChunkRepository;
import com.studyai.backend.rag.DocumentChunkRepository.ScoredChunk;
import com.studyai.backend.rag.EmbeddingClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 문서 채팅(RAG): 질문 임베딩 → 같은 문서 안에서 비슷한 조각 검색 → 그 조각만 근거로 답변 스트리밍 → 출처 페이지 계산.
 */
@Slf4j
@Service
public class DocumentChatService {

    private static final int CANDIDATE_FACTOR = 3;

    // "(3쪽)", "(3, 5쪽)", "(3~4쪽)"처럼 쪽 앞에 숫자가 쉼표·물결·하이픈으로 이어진 인용
    private static final Pattern PAGE_CITATION = Pattern.compile("(\\d+(?:\\s*[,~\\-–]\\s*\\d+)*)\\s*쪽");
    private static final Pattern PAGE_RANGE = Pattern.compile("(\\d+)\\s*[~\\-–]\\s*(\\d+)");
    private static final int MAX_RANGE = 20;

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final EmbeddingClient embeddingClient;
    private final RagChatAi ai;
    private final int topK;
    private final int minChunkChars;

    public DocumentChatService(DocumentRepository documentRepository,
                               DocumentChunkRepository chunkRepository,
                               EmbeddingClient embeddingClient,
                               RagChatAi ai,
                               @Value("${app.rag.top-k}") int topK,
                               @Value("${app.rag.min-chunk-chars}") int minChunkChars) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.embeddingClient = embeddingClient;
        this.ai = ai;
        this.topK = topK;
        this.minChunkChars = minChunkChars;
    }

    public sealed interface ChatEvent {
        record Token(String text) implements ChatEvent {
        }

        record Done(List<Integer> sources) implements ChatEvent {
        }

        record Error(String message) implements ChatEvent {
        }
    }

    public Flux<ChatEvent> chat(long documentId, String question) {
        // 검색 단계의 예외도 error 이벤트로 보내기 위해 defer 안에서 실행
        return Flux.defer(() -> {
                    List<ScoredChunk> chunks = retrieve(documentId, question);
                    StringBuilder answer = new StringBuilder(); // 출처 계산용

                    Flux<ChatEvent> tokens = ai.answer(question, chunks)
                            .doOnNext(answer::append)
                            .map(ChatEvent.Token::new);
                    Mono<ChatEvent> done = Mono.fromSupplier(
                            () -> new ChatEvent.Done(selectSources(answer.toString(), chunks)));
                    return tokens.concatWith(done);
                })
                .onErrorResume(e -> {
                    log.warn("채팅 답변 실패 documentId={}: {}", documentId, e.toString());
                    String message = e instanceof ChatUnavailableException || e instanceof NotFoundException
                            ? e.getMessage()
                            : "답변 생성 중 오류가 발생했어요. 잠시 후 다시 시도해 주세요.";
                    return Flux.just(new ChatEvent.Error(message));
                });
    }

    private List<ScoredChunk> retrieve(long documentId, String question) {
        Document doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new NotFoundException("문서를 찾을 수 없어요"));
        if (doc.getStatus() != DocumentStatus.DONE) {
            throw new ChatUnavailableException("아직 처리 중이거나 처리에 실패한 문서예요");
        }

        // 임베딩 API를 호출하기 전에 확인한다 (RAG 도입 전 문서는 backfill 필요)
        if (chunkRepository.countByDocumentId(documentId) == 0) {
            throw new ChatUnavailableException("이 문서는 아직 질문 준비(임베딩)가 안 됐어요");
        }

        long started = System.currentTimeMillis();
        float[] queryVector = embeddingClient.embedQuery(question);
        // 짧은 조각을 뒤로 보낼 여유를 두고 후보를 넉넉히 뽑는다
        List<ScoredChunk> candidates = chunkRepository.findMostSimilar(documentId, queryVector, topK * CANDIDATE_FACTOR);
        List<ScoredChunk> chunks = preferSubstantialChunks(candidates, topK, minChunkChars);
        log.info("검색 documentId={} {}ms, 조각 {}",
                documentId, System.currentTimeMillis() - started,
                chunks.stream().map(c -> c.pageNumber() + "쪽(" + String.format("%.2f", c.similarity()) + ")").toList());
        return chunks;
    }

    /**
     * 슬라이드 제목처럼 짧은 조각이 상위를 차지해 내용 있는 조각이 밀리지 않게 한다.
     * 짧은 조각은 가장 비슷한 내용 조각보다 더 비슷할 때만 앞에 두고, 자리가 남으면 마지막에 채운다.
     */
    public static List<ScoredChunk> preferSubstantialChunks(List<ScoredChunk> candidates, int topK, int minChars) {
        double bestSubstantial = candidates.stream()
                .filter(c -> isSubstantial(c, minChars))
                .mapToDouble(ScoredChunk::similarity)
                .max().orElse(Double.MAX_VALUE);

        List<ScoredChunk> picked = new ArrayList<>();
        candidates.stream()
                .filter(c -> !isSubstantial(c, minChars) && c.similarity() > bestSubstantial)
                .limit(topK)
                .forEach(picked::add);
        for (ScoredChunk c : candidates) {
            if (picked.size() >= topK) break;
            if (isSubstantial(c, minChars)) picked.add(c);
        }
        for (ScoredChunk c : candidates) {
            if (picked.size() >= topK) break;
            if (!picked.contains(c)) picked.add(c);
        }
        picked.sort(Comparator.comparingDouble(ScoredChunk::similarity).reversed());
        return picked;
    }

    private static boolean isSubstantial(ScoredChunk c, int minChars) {
        return c.content().strip().length() >= minChars;
    }

    /**
     * 답변의 "(N쪽)" 인용 중 실제로 검색된 페이지. 인용이 없으면 "찾지 못했어요"일 때 빈 목록, 아니면 검색된 페이지 전부.
     */
    static List<Integer> selectSources(String answer, List<ScoredChunk> chunks) {
        Set<Integer> retrieved = new LinkedHashSet<>();
        chunks.forEach(c -> retrieved.add(c.pageNumber()));

        Set<Integer> cited = new LinkedHashSet<>();
        Matcher m = PAGE_CITATION.matcher(answer);
        while (m.find()) {
            for (int page : citedPages(m.group(1))) {
                if (retrieved.contains(page)) cited.add(page);
            }
        }
        if (!cited.isEmpty()) {
            return new ArrayList<>(cited);
        }
        if (answer.contains(RagChatAi.NOT_FOUND)) {
            return List.of();
        }
        return new ArrayList<>(retrieved);
    }

    /** "3, 5" → [3, 5], "3~5" → [3, 4, 5]. 숫자가 너무 크거나 범위가 넓으면 그 부분은 버린다 */
    private static List<Integer> citedPages(String text) {
        List<Integer> pages = new ArrayList<>();
        for (String part : text.split(",")) {
            try {
                Matcher range = PAGE_RANGE.matcher(part.strip());
                if (range.matches()) {
                    int from = Integer.parseInt(range.group(1));
                    int to = Integer.parseInt(range.group(2));
                    if (from <= to && to - from <= MAX_RANGE) {
                        for (int p = from; p <= to; p++) pages.add(p);
                    }
                } else {
                    pages.add(Integer.parseInt(part.strip()));
                }
            } catch (NumberFormatException ignored) {
                // 아주 긴 숫자 등: 인용으로 보지 않는다
            }
        }
        return pages;
    }

    /** 메시지를 그대로 사용자에게 보여 주는 예외 */
    static class ChatUnavailableException extends RuntimeException {
        ChatUnavailableException(String message) {
            super(message);
        }
    }
}
