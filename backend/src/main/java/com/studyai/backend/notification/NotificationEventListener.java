package com.studyai.backend.notification;

import com.studyai.backend.notification.NotificationEvents.DocumentUploaded;
import com.studyai.backend.notification.NotificationEvents.EmbeddingFinished;
import com.studyai.backend.notification.NotificationEvents.MemberJoined;
import com.studyai.backend.notification.NotificationEvents.MemberRemoved;
import com.studyai.backend.notification.NotificationEvents.OwnerAssigned;
import com.studyai.backend.notification.NotificationEvents.QuizCreated;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.function.Supplier;

/**
 * 일이 일어났다는 이벤트를 받아 알림을 만든다.
 *
 * @TransactionalEventListener: 이벤트를 보낸 쪽의 트랜잭션이 <b>커밋된 뒤</b>에 실행된다 (기본 phase = AFTER_COMMIT).
 *   → 방장 넘기기가 롤백되면 "방장이 됐어요" 알림도 생기지 않는다.
 *   fallbackExecution = true: 트랜잭션 없이 보낸 이벤트(업로드, 임베딩 등 저장이 이미 끝난 뒤 보내는 것)도 바로 실행한다.
 * 알림 저장이 실패해도 원래 작업은 이미 커밋됐고, 여기서 예외를 잡아 로그만 남기므로 원래 요청도 실패하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class NotificationEventListener {

    private final NotificationService notifications;
    private final NotificationRecipients recipients;

    @TransactionalEventListener(fallbackExecution = true)
    void on(DocumentUploaded e) {
        safely(e, () -> {
            String group = recipients.groupName(e.groupId()).orElse("그룹");
            String who = recipients.nickname(e.actorId()).orElse("멤버");
            return recipients.membersExcept(e.groupId(), e.actorId()).stream()
                    .map(userId -> new Notification(userId, NotificationType.DOCUMENT_UPLOADED,
                            group + "에 새 문서", who + "님이 " + e.fileName() + "을(를) 올렸어요",
                            "/documents/" + e.documentId()))
                    .toList();
        });
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(EmbeddingFinished e) {
        safely(e, () -> recipients.document(e.documentId())
                .map(doc -> List.of(e.success()
                        ? new Notification(doc.uploaderId(), NotificationType.EMBEDDING_DONE,
                                "문서 준비 완료", doc.fileName() + "에 이제 질문하고 퀴즈를 만들 수 있어요",
                                "/documents/" + doc.id())
                        : new Notification(doc.uploaderId(), NotificationType.EMBEDDING_FAILED,
                                "문서 처리 실패", doc.fileName() + "을(를) 처리하지 못했어요. 문서 화면에서 다시 시도해 주세요",
                                "/documents/" + doc.id())))
                .orElse(List.of()));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(QuizCreated e) {
        safely(e, () -> recipients.document(e.documentId())
                .filter(doc -> doc.groupId() != null)
                .map(doc -> {
                    String who = recipients.nickname(e.actorId()).orElse("멤버");
                    return recipients.membersExcept(doc.groupId(), e.actorId()).stream()
                            .map(userId -> new Notification(userId, NotificationType.QUIZ_CREATED,
                                    "새 퀴즈 " + e.questionCount() + "문제",
                                    who + "님이 " + doc.fileName() + "으로 퀴즈를 만들었어요",
                                    "/quizzes/" + e.quizId()))
                            .toList();
                })
                .orElse(List.of()));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(MemberJoined e) {
        safely(e, () -> recipients.owner(e.groupId())
                .filter(ownerId -> ownerId != e.actorId())
                .map(ownerId -> List.of(new Notification(ownerId, NotificationType.MEMBER_JOINED,
                        recipients.groupName(e.groupId()).orElse("그룹") + "에 새 멤버",
                        recipients.nickname(e.actorId()).orElse("새 멤버") + "님이 들어왔어요",
                        "/groups/" + e.groupId() + "/documents")))
                .orElse(List.of()));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(OwnerAssigned e) {
        if (e.newOwnerId() == e.actorId()) return;
        safely(e, () -> List.of(new Notification(e.newOwnerId(), NotificationType.OWNER_ASSIGNED,
                "방장이 됐어요",
                recipients.nickname(e.actorId()).orElse("이전 방장") + "님이 "
                        + recipients.groupName(e.groupId()).orElse("그룹") + "의 방장을 넘겼어요",
                "/groups/" + e.groupId() + "/documents")));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(MemberRemoved e) {
        if (e.removedUserId() == e.actorId()) return;
        // 더 이상 그룹 화면에 들어갈 수 없으므로 메인 화면으로 보낸다
        safely(e, () -> List.of(new Notification(e.removedUserId(), NotificationType.MEMBER_REMOVED,
                "그룹에서 내보내졌어요",
                recipients.groupName(e.groupId()).orElse("그룹") + "의 방장이 나를 그룹에서 내보냈어요",
                "/")));
    }

    /** 받는 사람·문구를 만들고 저장한다. 무엇이 실패하든 로그만 남기고 삼킨다 (원래 작업에 영향 없음) */
    private void safely(Object event, Supplier<List<Notification>> build) {
        try {
            List<Notification> list = build.get();
            if (!list.isEmpty()) {
                notifications.saveAll(list);
            }
        } catch (RuntimeException ex) {
            log.warn("알림 저장 실패 {}: {}", event, ex.toString());
        }
    }
}
