package com.studyai.backend.notification;

/**
 * 알림을 만들 "일이 일어났다"는 신호(이벤트)들. 각 서비스는 이 신호만 보내고(publishEvent),
 * 누구에게 어떤 문구로 알릴지는 NotificationEventListener가 정한다 → 문서·그룹·퀴즈 코드가 알림 코드를 몰라도 된다.
 * 행동한 사람(actorId)은 받는 사람에서 뺀다.
 */
public final class NotificationEvents {

    private NotificationEvents() {
    }

    public record DocumentUploaded(long documentId, long groupId, long actorId, String fileName) {
    }

    /** 임베딩이 끝남. success = false면 실패 */
    public record EmbeddingFinished(long documentId, boolean success) {
    }

    public record QuizCreated(long quizId, long documentId, long actorId, int questionCount) {
    }

    public record MemberJoined(long groupId, long actorId) {
    }

    public record OwnerAssigned(long groupId, long newOwnerId, long actorId) {
    }

    public record MemberRemoved(long groupId, long removedUserId, long actorId) {
    }
}
