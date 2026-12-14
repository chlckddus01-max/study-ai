package com.studyai.backend.summary;

import com.studyai.backend.ai.AiUsage;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 요약용 LLM 호출만 모아 둔 곳. (서비스는 "어떻게 나누고 합칠지"만, 여기는 "AI에게 뭐라고 물을지"만 담당)
 * 테스트에서는 이 클래스를 가짜(mock)로 바꿔 실제 AI 없이 서비스 로직을 검증한다.
 *
 * 문서 텍스트는 .param()으로 템플릿에 끼워 넣지 않고 문자열로 그대로 붙인다.
 * Spring AI 템플릿은 {이름}을 변수로 해석하므로, 본문에 코드 같은 { } 가 있으면 오류가 나기 때문.
 */
@Component
@RequiredArgsConstructor
public class SummaryAi {

    private static final String SYSTEM = """
            너는 대학생 스터디를 돕는 학습 자료 요약 도우미다.
            - 반드시 한국어로 쓴다. 원문이 영어여도 한국어로 쓰되, 전문 용어는 괄호에 원어를 함께 적는다.
            - 자료에 없는 내용은 지어내지 않는다.
            - 군더더기 없이 핵심만, 시험 공부에 바로 쓸 수 있게 쓴다.
            """;

    /** 최종 결과 형식. Spring AI가 이 모양의 JSON을 요청하고 응답을 이 객체로 바꿔 준다 (structured output) */
    public record SummaryResult(List<String> summary, List<KeyConcept> concepts) {
    }

    private final ChatClient chatClient;

    /**
     * 1단계(나누기): 문서의 일부(fromPage~toPage)를 부분 요약. 다음 단계의 재료라 자유 형식 bullet로 받는다.
     * fromPage가 0이면 원문이 아니라 "부분 요약 여러 개"를 다시 줄이는 경우.
     */
    public String summarizeSection(String text, int fromPage, int toPage) {
        String what = fromPage > 0
                ? "다음은 한 문서의 " + fromPage + "~" + toPage + "쪽 내용이다.\n"
                : "다음은 한 문서의 여러 부분을 각각 요약한 것들이다. 겹치는 내용은 합쳐라.\n";
        String prompt = what
                + "이 부분의 핵심 내용과 등장하는 중요한 개념을 bullet(- ) 5~10개로 요약해라.\n"
                + "나중에 다른 부분 요약들과 합쳐 전체 요약을 만들 재료이므로, 중요한 용어·정의·수치는 빠뜨리지 마라.\n\n"
                + "---\n" + text;
        // content() 대신 chatResponse(): 글과 함께 토큰 사용량(metadata)도 받아 AiUsage에 기록한다
        ChatResponse response = chatClient.prompt()
                .system(SYSTEM)
                .user(prompt)
                .call()
                .chatResponse();
        AiUsage.record(response);
        return response == null || response.getResult() == null ? null : response.getResult().getOutput().getText();
    }

    /**
     * 2단계(합치기) 또는 짧은 문서는 바로: 재료를 받아 최종 요약(핵심 요약 3~5줄 + 주요 개념 목록)을 만든다.
     * @param fromPartialSummaries true면 재료가 원문이 아니라 "부분 요약들"이라는 걸 AI에게 알려 준다
     */
    public SummaryResult summarizeFinal(String material, boolean fromPartialSummaries) {
        String what = fromPartialSummaries
                ? "다음은 한 문서를 여러 부분으로 나눠 각각 요약한 결과들이다. 이 부분 요약들을 종합해 문서 전체의 요약을 만들어라."
                : "다음 문서 전체를 요약해라.";
        String prompt = what + "\n\n"
                + "형식:\n"
                + "- summary: 문서 전체의 핵심을 담은 문장 3~5개 (한 문장씩, 번호나 기호 없이)\n"
                + "- concepts: 이 문서에서 꼭 알아야 할 주요 개념 3~8개. name은 개념 이름, description은 한 문장 설명\n\n"
                + "---\n" + material;
        // responseEntity(): 응답 JSON → SummaryResult 객체로 바꾼 것(entity)과 원래 응답(토큰 사용량 포함)을 함께 준다
        ResponseEntity<ChatResponse, SummaryResult> result = chatClient.prompt()
                .system(SYSTEM)
                .user(prompt)
                .call()
                .responseEntity(SummaryResult.class);
        AiUsage.record(result.response());
        return result.entity();
    }
}
