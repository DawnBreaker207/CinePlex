package com.dawn.notification.config;

import com.dawn.common.core.utils.JWTUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardStompAuthorizationInterceptorTest {

    @Mock
    private JWTUtils jwtUtils;

    @Test
    void managerCanSubscribeToDashboardTopic() {
        DashboardStompAuthorizationInterceptor interceptor =
                new DashboardStompAuthorizationInterceptor(jwtUtils);
        when(jwtUtils.validateToken("manager-token")).thenReturn(true);
        when(jwtUtils.getUserNameFromToken("manager-token")).thenReturn("manager");
        when(jwtUtils.getRolesFromToken("manager-token")).thenReturn(List.of("MANAGER"));

        StompHeaderAccessor connect = StompHeaderAccessor.create(StompCommand.CONNECT);
        connect.addNativeHeader("Authorization", "Bearer manager-token");
        connect.setLeaveMutable(true);
        Message<byte[]> connectMessage = MessageBuilder.createMessage(new byte[0], connect.getMessageHeaders());
        interceptor.preSend(connectMessage, null);
        Authentication authentication = (Authentication) connect.getUser();

        StompHeaderAccessor subscribe = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subscribe.setDestination("/topic/dashboard/update");
        subscribe.setUser(authentication);
        Message<byte[]> subscribeMessage = MessageBuilder.createMessage(new byte[0], subscribe.getMessageHeaders());

        assertThat(interceptor.preSend(subscribeMessage, null)).isSameAs(subscribeMessage);
    }

    @Test
    void anonymousSubscriberIsDenied() {
        DashboardStompAuthorizationInterceptor interceptor =
                new DashboardStompAuthorizationInterceptor(jwtUtils);
        StompHeaderAccessor subscribe = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subscribe.setDestination("/topic/dashboard/update");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], subscribe.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(message, null))
                .isInstanceOf(AccessDeniedException.class);
    }
}
