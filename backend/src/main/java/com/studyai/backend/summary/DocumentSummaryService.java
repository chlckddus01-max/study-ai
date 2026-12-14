package com.studyai.backend.summary;

import com.studyai.backend.ai.AiCost;
import com.studyai.backend.ai.AiUsage;
import com.studyai.backend.common.AiUnavailableException;
import com.studyai.backend.common.InvalidRequestException;
import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentPageRepository;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.document.DocumentStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 문서 요약: 저장된 요약이 있으면 그대로, 없으면 AI로 만들어 저장한다.
 *
 * 긴 문서는 한 번에 보내지 않는다 (map-reduce 방식):
 *   ① 페이지들을 chunkChars 글자씩 묶는다
 *   ② 묶음마다 부분 요약 (map)
 *   ③ 부분 요약들을 합쳐 최종 요약 (reduce). 부분 요약을 합친 것도 너무 길면 ②~③을 한 번 더
 * 짧은 문서(묶음 1개)는 바로 최종 요약을 만든다.
 */
@Slf4j
@Service
public class DocumentSummaryService {

    private static final int MAX_SUMMARY_LINES = 5;
    private static final int MAX_CONCEPTS = 8;
    private static final int MAX_REDUCE_ROUNDS = 3; // 부분 요약을 다시 줄이는 단계는 최대 3번까지

    private final DocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final DocumentSummaryRepository summaryRepository;
    private final SummaryAi ai;
    private final int chunkChars;

    public DocumentSummaryService(DocumentRepository documentRepository,
                                  DocumentPageRepository pageRepository,
                                  DocumentSummaryRepository summaryRepository,
                                  SummaryAi ai,
                                  @Value("${app.summary.chunk-chars}") int chunkChars) {
        this.documentRepository = documentRepository;
        this.pageRepository = pageRepository;
        this.summaryRepository = summaryRepository;
        this.ai = ai;
        this.chunkChars = chunkChars;
    }

    public SummaryResponse summarize(Long documentId) {
        Document doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new NotFoundException("문서를 찾을 수 없어요: " + documentId));

        // 이미 만든 요약이 있으면 AI를 부르지 않는다 (재사용 횟수만 센다 → 관리자 API에서 아낀 호출 수 계산)
        var saved = summaryRepository.findByDocumentId(documentId);
        if (saved.isPresent()) {
            summaryRepository.incrementReuseCount(saved.get().getId());
            return SummaryResponse.from(saved.get(), true);
        }

        if (doc.getStatus() != DocumentStatus.DONE) {
            throw new InvalidRequestException("텍스트 추출이 끝난 문서만 요약할 수 있어요");
        }

        List<PageChunker.Page> pages = pageRepository.findByDocumentIdOrderByPageNumber(documentId).stream()
                .map(p -> new PageChunker.Page(p.getPageNumber(), p.getContent()))
                .toList();
        List<PageChunker.Chunk> chunks = PageChunker.split(pages, chunkChars);
        if (chunks.isEmpty()) {
            throw new InvalidRequestException("요약할 글자가 없어요");
        }

        SummaryAi.SummaryResult result;
        AiCost cost;
        try (AiUsage usage = AiUsage.start()) { // 이 블록 안의 AI 호출 수·토큰을 모은다
            result = chunks.size() == 1
                    ? ai.summarizeFinal(chunks.getFirst().text(), false)
                    : mapReduce(documentId, chunks);
            cost = AiCost.from(usage);
            log.info("요약 생성 documentId={} AI 호출 {}번, 토큰 {}+{}, {}ms", documentId,
                    cost.getAiCalls(), cost.getInputTokens(), cost.getOutputTokens(), cost.getGenerationMs());
        } catch (RuntimeException e) {
            log.warn("요약 생성 실패 documentId={}: {}", documentId, e.toString());
            throw new AiUnavailableException("요약을 만들지 못했어요. 잠시 후 다시 시도해 주세요.");
        }

        DocumentSummary summary = new DocumentSummary(doc, cleanLines(result), cleanConcepts(result), chunks.size(), cost);
        try {
            return SummaryResponse.from(summaryRepository.save(summary), false);
        } catch (DataIntegrityViolationException e) {
            // 동시에 두 번 요청돼 다른 요청이 먼저 저장한 경우 (document_id UNIQUE) → 그걸 돌려준다
            // (이 요청의 AI 호출은 이미 쓴 것이라 재사용으로 세지 않는다)
            return summaryRepository.findByDocumentId(documentId)
                    .map(s -> SummaryResponse.from(s, true))
                    .orElseThrow(() -> e);
        }
    }

    private SummaryAi.SummaryResult mapReduce(Long documentId, List<PageChunker.Chunk> chunks) {
        // ② map: 묶음마다 부분 요약. 무료 등급 분당 요청 제한을 고려해 순서대로 하나씩 호출한다
        List<String> partials = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            PageChunker.Chunk c = chunks.get(i);
            log.info("요약 map {}/{} documentId={} ({}~{}쪽, {}자)",
                    i + 1, chunks.size(), documentId, c.fromPage(), c.toPage(), c.text().length());
            partials.add("[" + c.fromPage() + "~" + c.toPage() + "쪽 요약]\n"
                    + ai.summarizeSection(c.text(), c.fromPage(), c.toPage()));
        }

        // ③ reduce: 부분 요약을 합친 것이 아직 길면, 그것들을 다시 묶어 한 번 더 줄인다
        for (int round = 1; round <= MAX_REDUCE_ROUNDS && totalLength(partials) > chunkChars; round++) {
            log.info("요약 reduce 단계 {}: 부분 요약 {}개, {}자", round, partials.size(), totalLength(partials));
            partials = shrink(partials);
        }
        return ai.summarizeFinal(String.join("\n\n", partials), true);
    }

    /** 부분 요약들을 chunkChars 안에 들어가게 묶어서 각각 다시 요약 */
    private List<String> shrink(List<String> partials) {
        List<String> next = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        for (String p : partials) {
            if (!buf.isEmpty() && buf.length() + p.length() > chunkChars) {
                next.add(ai.summarizeSection(buf.toString(), 0, 0));
                buf.setLength(0);
            }
            buf.append(p).append("\n\n");
        }
        if (!buf.isEmpty()) {
            next.add(ai.summarizeSection(buf.toString(), 0, 0));
        }
        return next;
    }

    private static int totalLength(List<String> texts) {
        return texts.stream().mapToInt(String::length).sum();
    }

    /** AI가 형식을 조금 어겨도 화면이 깨지지 않게 정리: 빈 줄 제거, 앞의 "- "/"1." 제거, 최대 5줄 */
    private static List<String> cleanLines(SummaryAi.SummaryResult result) {
        if (result == null || result.summary() == null) {
            throw new AiUnavailableException("요약을 만들지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
        List<String> lines = result.summary().stream()
                .filter(Objects::nonNull)
                .map(s -> s.strip().replaceFirst("^([-•*]|\\d+[.)])\\s*", ""))
                .filter(s -> !s.isEmpty())
                .limit(MAX_SUMMARY_LINES)
                .toList();
        if (lines.isEmpty()) {
            throw new AiUnavailableException("요약을 만들지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
        return lines;
    }

    private static List<KeyConcept> cleanConcepts(SummaryAi.SummaryResult result) {
        if (result.concepts() == null) {
            return List.of();
        }
        return result.concepts().stream()
                .filter(c -> c != null && c.name() != null && !c.name().isBlank())
                .map(c -> new KeyConcept(c.name().strip(), c.description() == null ? "" : c.description().strip()))
                .limit(MAX_CONCEPTS)
                .toList();
    }
}
