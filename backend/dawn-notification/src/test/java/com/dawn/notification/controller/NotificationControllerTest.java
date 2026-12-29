package com.dawn.notification.controller;

import com.dawn.notification.service.ShowtimeSseTokenStore;
import com.dawn.notification.service.SseService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class NotificationControllerTest {

    @Test
    void issuesTokenAndGuardsInvalidSubscribeToken() {
        SseService sseService = mock(SseService.class);
        ShowtimeSseTokenStore store = mock(ShowtimeSseTokenStore.class);
        NotificationController controller = new NotificationController(sseService, store);

        when(store.issue(eq(5L), any())).thenReturn("tok-123");
        when(store.getTtlSeconds()).thenReturn(30L);
        var issued = controller.issueShowtimeToken(5L);
        assertThat(issued.getData()).containsEntry("token", "tok-123").containsEntry("expiresInSeconds", 30L);

        ReflectionTestUtils.setField(controller, "requireToken", true);
        when(store.validate("bad", 5L)).thenReturn(false);
        assertThat(controller.subscribe(5L, "c1", "bad").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        when(store.validate("good", 5L)).thenReturn(true);
        when(sseService.subscribe(anyString(), eq("c1"))).thenReturn(new SseEmitter());
        var ok = controller.subscribe(5L, "c1", "good");
        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ok.getHeaders().getFirst("X-Accel-Buffering")).isEqualTo("no");
    }
}
