package com.studyai.backend.rag;

import com.studyai.backend.rag.DocumentChunkRepository.ScoredChunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 검색 결과 순위 정하기. 운영(DocumentChatService)과 평가(RetrievalEvaluation)가 같은 코드를 쓴다.
 *
 * <ol>
 *   <li>하이브리드면 벡터 순위와 키워드(BM25) 순위를 RRF로 합친다. 아니면 벡터 순위 그대로</li>
 *   <li>앞에서 topK × 3개를 후보로 두고, 짧은 조각(슬라이드 제목 등)을 뒤로 보내 topK개를 고른다</li>
 * </ol>
 */
public final class ChunkRanker {

    /** 후보를 topK의 몇 배까지 볼지. 짧은 조각을 뒤로 보낼 여유 */
    public static final int CANDIDATE_FACTOR = 3;
    /** RRF 상수. 순위가 1위든 3위든 점수 차이가 너무 크지 않게 하는 값으로, 흔히 60을 쓴다 */
    static final int RRF_K = 60;

    private ChunkRanker() {
    }

    /**
     * @param byVector 코사인 유사도 내림차순으로 정렬된 조각. 하이브리드면 문서의 조각 전부가 필요하다
     *                 (벡터 순위가 낮아도 키워드가 맞는 조각을 찾아야 하므로)
     */
    public static List<ScoredChunk> rank(String question, List<ScoredChunk> byVector, boolean hybrid, int topK,
                                         int minChars) {
        List<ScoredChunk> ordered = hybrid ? fuse(question, byVector) : byVector;
        List<ScoredChunk> candidates = ordered.subList(0, Math.min(ordered.size(), topK * CANDIDATE_FACTOR));
        return preferSubstantialChunks(candidates, topK, minChars);
    }

    /**
     * Reciprocal Rank Fusion: 점수 = 1/(60 + 벡터 순위) + 1/(60 + 키워드 순위).
     * 코사인 유사도(0~1)와 BM25(0~수십)는 크기가 달라 그대로 더할 수 없으므로 순위만 쓴다.
     * 질문 단어가 하나도 없는 조각은 키워드 점수를 받지 않는다.
     */
    static List<ScoredChunk> fuse(String question, List<ScoredChunk> byVector) {
        double[] bm25 = KeywordScorer.score(question, byVector.stream().map(ScoredChunk::content).toList());
        Integer[] byKeyword = new Integer[byVector.size()];
        for (int i = 0; i < byKeyword.length; i++) byKeyword[i] = i;
        Arrays.sort(byKeyword, Comparator.comparingDouble((Integer i) -> bm25[i]).reversed());

        double[] fused = new double[byVector.size()];
        for (int i = 0; i < fused.length; i++) fused[i] = 1.0 / (RRF_K + i + 1);
        for (int rank = 0; rank < byKeyword.length && bm25[byKeyword[rank]] > 0; rank++) {
            fused[byKeyword[rank]] += 1.0 / (RRF_K + rank + 1);
        }

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < fused.length; i++) order.add(i);
        order.sort(Comparator.comparingDouble((Integer i) -> fused[i]).reversed());  // 같으면 벡터 순위가 앞선 쪽
        return order.stream().map(byVector::get).toList();
    }

    /**
     * 슬라이드 제목처럼 짧은 조각이 상위를 차지해 내용 있는 조각이 밀리지 않게 한다.
     * 짧은 조각은 모든 내용 조각보다 앞 순위일 때만 앞에 두고, 자리가 남으면 마지막에 채운다. 결과는 원래 순위 순서.
     *
     * @param ordered 순위대로 정렬된 후보
     */
    public static List<ScoredChunk> preferSubstantialChunks(List<ScoredChunk> ordered, int topK, int minChars) {
        int firstSubstantial = 0;
        while (firstSubstantial < ordered.size() && !isSubstantial(ordered.get(firstSubstantial), minChars)) {
            firstSubstantial++;
        }

        List<Integer> picked = new ArrayList<>();
        for (int i = 0; i < firstSubstantial && picked.size() < topK; i++) picked.add(i);
        for (int i = firstSubstantial; i < ordered.size() && picked.size() < topK; i++) {
            if (isSubstantial(ordered.get(i), minChars)) picked.add(i);
        }
        for (int i = 0; i < ordered.size() && picked.size() < topK; i++) {
            if (!picked.contains(i)) picked.add(i);
        }
        picked.sort(null);
        return picked.stream().map(ordered::get).toList();
    }

    private static boolean isSubstantial(ScoredChunk c, int minChars) {
        return c.content().strip().length() >= minChars;
    }
}
