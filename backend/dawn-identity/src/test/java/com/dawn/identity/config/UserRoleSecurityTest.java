package com.dawn.identity.config;

import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.infra.security.SecurityPolicy;
import com.dawn.identity.model.Role;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Optional;
import java.util.Set;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserRoleSecurity")
class UserRoleSecurityTest {

    @Mock
    UserRepository userRepository;

    @Mock
    SecurityPolicy securityPolicy;

    @InjectMocks
    UserRoleSecurity roleSecurity;

    @BeforeEach
    void enableSecurity() {
        lenient().when(securityPolicy.isEnabled()).thenReturn(true);
    }

    private Authentication authAs(String username, String... roles) {
        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn(username);
        List<GrantedAuthority> authorities = Arrays.stream(roles)
                .<GrantedAuthority>map(SimpleGrantedAuthority::new)
                .toList();
        lenient().doReturn(authorities).when(auth).getAuthorities();
        return auth;
    }

    private static User user(Long id) {
        User u = User.builder().username("u" + id).build();
        u.setId(id);
        return u;
    }

    @Nested
    @DisplayName("canView")
    class CanView {

        @Test
        @DisplayName("self → allow")
        void self_allow() {
            when(userRepository.findByUsername("me")).thenReturn(Optional.of(user(7L)));

            assertThat(roleSecurity.canView(7L, authAs("me"))).isTrue();
        }

        @Test
        @DisplayName("other user → deny")
        void other_deny() {
            when(userRepository.findByUsername("me")).thenReturn(Optional.of(user(7L)));

            assertThat(roleSecurity.canView(9L, authAs("me"))).isFalse();
        }

        @Test
        @DisplayName("ADMIN → allow viewing another user")
        void admin_canViewOthers() {
            User admin = user(1L);
            when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

            assertThat(roleSecurity.canView(9L, authAs("admin", "ROLE_ADMIN"))).isTrue();
        }
    }

    @Nested
    @DisplayName("canViewEmail")
    class CanViewEmail {

        @Test
        @DisplayName("own email → allow")
        void ownEmail_allow() {
            User currentUser = user(7L);
            currentUser.setEmail("me@example.com");
            when(userRepository.findByUsername("me")).thenReturn(Optional.of(currentUser));
            when(userRepository.findByEmail("me@example.com")).thenReturn(Optional.of(currentUser));

            assertThat(roleSecurity.canViewEmail("me@example.com", authAs("me"))).isTrue();
        }

        @Test
        @DisplayName("another user's email → deny")
        void anotherEmail_deny() {
            User currentUser = user(7L);
            User targetUser = user(9L);
            targetUser.setEmail("other@example.com");
            when(userRepository.findByUsername("me")).thenReturn(Optional.of(currentUser));
            when(userRepository.findByEmail("other@example.com")).thenReturn(Optional.of(targetUser));

            assertThat(roleSecurity.canViewEmail("other@example.com", authAs("me"))).isFalse();
        }
    }

    @Nested
    @DisplayName("canUpdateProfile")
    class CanUpdateProfile {

        @Test
        @DisplayName("self → allow")
        void self_allow() {
            when(userRepository.findByUsername("me")).thenReturn(Optional.of(user(7L)));

            assertThat(roleSecurity.canUpdateProfile(7L, authAs("me"))).isTrue();
        }

        @Test
        @DisplayName("other user → deny, even without admin check")
        void other_deny() {
            when(userRepository.findByUsername("me")).thenReturn(Optional.of(user(7L)));

            assertThatThrownBy(() -> roleSecurity.canUpdateProfile(9L, authAs("me")))
                    .isInstanceOf(PermissionDeniedException.class);
        }

        @Test
        @DisplayName("admin editing another user → still deny")
        void adminOther_deny() {
            User admin = user(1L);
            admin.setRoles(Set.of(Role.builder().name(com.dawn.common.core.constant.URole.ADMIN).build()));
            when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

            assertThatThrownBy(() -> roleSecurity.canUpdateProfile(9L, authAs("admin")))
                    .isInstanceOf(PermissionDeniedException.class);
        }
    }
}
