package com.studyai.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KeywordScorerTest {

    @Test
    void hangulIsSplitIntoTwoCharacterPiecesSoParticlesDoNotMatter() {
        assertThat(KeywordScorer.tokenize("호위 효과가")).containsExactly("호위", "효과", "과가");
        assertThat(KeywordScorer.tokenize("TIME_WAIT 상태, lsof로 8080")).containsExactly(
                "time", "wait", "상태", "lsof", "로", "8080");
    }

    @Test
    void chunkContainingTheTermScoresHigher() {
        double[] scores = KeywordScorer.score("호위 효과가 뭐야?", List.of(
                "FCFS는 긴 작업 뒤의 짧은 작업이 오래 기다리는 호위 효과가 생긴다",
                "교착 상태는 서로의 자원을 기다리는 상태다",
                "인터럽트는 CPU가 즉시 처리해야 할 사건을 알린다"));

        assertThat(scores[0]).isGreaterThan(0);
        assertThat(scores[1]).isZero();
        assertThat(scores[2]).isZero();
    }

    @Test
    void rareTermsWeighMoreThanCommonOnes() {
        // "프로세스"는 모든 조각에, "기아"는 한 조각에만 있다 → "기아"가 있는 조각이 더 높다
        double[] scores = KeywordScorer.score("프로세스 기아", List.of(
                "프로세스 생성",
                "프로세스 기아",
                "프로세스 종료"));

        assertThat(scores[1]).isGreaterThan(scores[0]);
        assertThat(scores[0]).isEqualTo(scores[2]);
    }
}
