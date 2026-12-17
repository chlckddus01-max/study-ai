package com.studyai.backend.notification;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 알림 저장이 실패해도 예외가 밖(원래 작업)으로 나가지 않는다 */
class NotificationEventListenerTest {

    @Test
    void failureToSaveIsSwallowed() {
        NotificationService service = mock(NotificationService.class);
        NotificationRecipients recipients = mock(NotificationRecipients.class);
        when(recipients.membersExcept(anyLong(), anyLong())).thenReturn(List.of(2L, 3L));
        when(recipients.groupName(anyLong())).thenReturn(Optional.of("운영체제"));
        when(recipients.nickname(anyLong())).thenReturn(Optional.of("alice"));
        doThrow(new IllegalStateException("DB 끊김")).when(service).saveAll(any());
        NotificationEventListener listener = new NotificationEventListener(service, recipients);

        assertThatCode(() -> listener.on(new NotificationEvents.DocumentUploaded(1, 1, 1, "a.pdf")))
                .doesNotThrowAnyException();
    }

    @Test
    void failureToFindRecipientsIsSwallowed() {
        NotificationRecipients recipients = mock(NotificationRecipients.class);
        when(recipients.owner(anyLong())).thenThrow(new IllegalStateException("조회 실패"));
        NotificationEventListener listener = new NotificationEventListener(mock(NotificationService.class), recipients);

        assertThatCode(() -> listener.on(new NotificationEvents.MemberJoined(1, 2))).doesNotThrowAnyException();
    }
}
