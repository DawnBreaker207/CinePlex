package com.dawn.common.infra.security;

import com.dawn.common.core.utils.SecurityUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component("securityPolicy")
public class SecurityPolicy {

    private final boolean enabled;

    public SecurityPolicy(
            @Value("${app.security.enabled:true}") boolean enabled,
            Environment environment) {
        if (!enabled && !environment.acceptsProfiles(Profiles.of("local", "dev", "test"))) {
            throw new IllegalStateException(
                    "app.security.enabled=false is only permitted under local, dev, or test profiles");
        }
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean hasRole(String role) {
        if (!enabled) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_" + role));
    }

    public boolean hasAnyRole(String... roles) {
        if (!enabled) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        var authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        for (String role : roles) {
            if (authorities.contains("ROLE_" + role)) return true;
        }
        return false;
    }

    public Long requireAuthenticated() {
        if (!enabled) return 1L;
        Long uid = SecurityUtils.getCurrentUserId();
        if (uid == null) throw new AccessDeniedException("Not authenticated");
        return uid;
    }
}
