package com.studyai.backend.rag;

import org.springframework.ai.embedding.EmbeddingModel;

import java.util.List;
import java.util.Locale;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;

/**
 * 테스트용 가짜 임베딩: 실제 AI 없이 "같은 단어가 많을수록 비슷한" 벡터를 만든다.
 * 단어마다 768칸 중 한 칸(해시)에 1을 더하는 bag-of-words 방식 → 코사인 유사도로 검색 순서를 검증할 수 있다.
 */
public final class FakeEmbeddings {

    private FakeEmbeddings() {
    }

    public static float[] vectorOf(String text) {
        float[] v = new float[EmbeddingClient.DIMENSIONS];
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!word.isEmpty()) {
                v[Math.floorMod(word.hashCode(), v.length)] += 1;
            }
        }
        v[v.length - 1] += 0.01f; // 영벡터면 코사인 거리가 정의되지 않으므로 아주 작은 값을 하나 둔다
        return v;
    }

    /** Mockito 목 EmbeddingModel이 위 방식으로 답하게 한다 */
    public static void stub(EmbeddingModel model) {
        // doAnswer(...).when(목).메서드 형태: 이미 예외를 던지게 해 둔 목에도 다시 설정할 수 있다
        doAnswer(inv -> {
            List<String> texts = inv.getArgument(0);
            return texts.stream().map(FakeEmbeddings::vectorOf).toList();
        }).when(model).embed(anyList());
    }
}
