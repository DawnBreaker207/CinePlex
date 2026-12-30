package com.dawn.notification.config;

import com.dawn.common.core.utils.JWTUtils;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class DashboardStompAuthorizationInterceptor implements ChannelInterceptor {

    private static final Set<String> DASHBOARD_ROLES = Set.of("ROLE_MANAGER", "ROLE_ADMIN", "ROLE_OWNER");

    private final JWTUtils jwtUtils;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticate(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())
                && isDashboardDestination(accessor.getDestination())
                && !hasDashboardRole(accessor)) {
            throw new AccessDeniedException("Dashboard subscriptions require a manager role");
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String authorization = accessor.getFirstNativeHeader("Authorization");
        if (!StringUtils.hasText(authorization)) {
            return;
        }
        if (!authorization.startsWith("Bearer ")) {
            throw new AccessDeniedException("Invalid STOMP authorization header");
        }

        String token = authorization.substring(7);
        try {
            if (!jwtUtils.validateToken(token)) {
                throw new AccessDeniedException("Invalid STOMP access token");
            }
            List<GrantedAuthority> authorities = jwtUtils.getRolesFromToken(token).stream()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .map(GrantedAuthority.class::cast)
                    .toList();
            accessor.setUser(new UsernamePasswordAuthenticationToken(
                    jwtUtils.getUserNameFromToken(token), null, authorities));
        } catch (JwtException | IllegalArgumentException exception) {
            throw new AccessDeniedException("Invalid STOMP access token", exception);
        }
    }

    private boolean hasDashboardRole(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof UsernamePasswordAuthenticationToken authentication)
                || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(DASHBOARD_ROLES::contains);
    }

    private boolean isDashboardDestination(String destination) {
        return destination != null
                && (destination.equals("/topic/dashboard") || destination.startsWith("/topic/dashboard/"));
    }
}
