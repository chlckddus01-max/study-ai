package com.studyai.backend.quiz;

import com.studyai.backend.ai.AiUsage;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 퀴즈 생성용 LLM 호출만 모아 둔 곳 (SummaryAi와 같은 구조). 테스트에서는 이 클래스를 가짜로 바꾼다.
 * 응답은 JSON → QuizDraft 객체로 받지만, 형식이 맞는지는 믿지 않고 QuizService가 다시 검사한다.
 */
@Component
@RequiredArgsConstructor
public class QuizAi {

    private static final String SYSTEM = """
            너는 대학생 스터디를 위한 객관식 시험 문제 출제자다.
            - 반드시 주어진 자료의 내용만 근거로 출제한다. 자료에 없는 내용은 묻지 않는다.
            - 한국어로 쓴다. 전문 용어는 자료에 쓰인 표기를 따른다.
            - 단순 암기보다 개념 이해를 확인하는 문제를 우선한다. 문제끼리 같은 내용을 반복하지 않는다.
            - 오답 보기도 그럴듯하게 만들되, 정답은 자료에 근거해 하나만 분명히 맞아야 한다.
            """;

    /** AI가 돌려줄 형식. Spring AI가 이 모양의 JSON을 요청하고 응답을 이 객체로 바꿔 준다 */
    public record QuizDraft(List<DraftQuestion> questions) {
    }

    public record DraftQuestion(String question, List<String> options, Integer answerIndex,
                                String explanation, Integer sourcePage, String hint) {
    }

    private final ChatClient chatClient;

    /**
     * @param material 자료. "[N쪽]" 머리말 아래 그 쪽의 내용이 이어진다
     * @param feedback 이전 응답이 형식 검사에 걸렸을 때 그 이유 (첫 요청은 null)
     */
    public QuizDraft generate(String material, int count, int pageCount, String feedback) {
        String prompt = "다음 자료로 객관식 문제 " + count + "개를 만들어라.\n\n"
                + "형식 (questions 배열에 정확히 " + count + "개):\n"
                + "- question: 문제 문장\n"
                + "- options: 보기 정확히 4개 (번호나 기호 없이 내용만, 서로 달라야 함)\n"
                + "- answerIndex: 정답 보기의 위치. 0, 1, 2, 3 중 하나 (0이 첫 번째 보기)\n"
                + "- explanation: 왜 그 보기가 정답인지 자료에 근거한 해설 1~2문장\n"
                + "- sourcePage: 근거가 된 쪽 번호. 자료의 [N쪽] 표시 중 하나 (1~" + pageCount + ")\n"
                + "- hint: 막힌 사람에게 줄 한 문장 힌트. 정답을 말하지 않고 떠올려야 할 개념이나 생각할 방향만 "
                + "알려 준다. 정답 보기의 문장이나 정답 단어를 그대로 쓰지 않는다\n"
                + "정답 위치가 한쪽으로 몰리지 않게 섞어라.\n"
                + (feedback == null ? "" : "\n이전 응답에 다음 문제가 있었다. 고쳐서 다시 만들어라:\n" + feedback + "\n")
                + "\n---\n" + material;
        // 객체와 함께 원래 응답(토큰 사용량)도 받아 AiUsage에 기록한다 (SummaryAi와 같은 방식)
        ResponseEntity<ChatResponse, QuizDraft> result = chatClient.prompt()
                .system(SYSTEM)
                .user(prompt)
                .call()
                .responseEntity(QuizDraft.class);
        AiUsage.record(result.response());
        return result.entity();
    }
}
