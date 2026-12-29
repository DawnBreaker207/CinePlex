package com.dawn.identity.service.impl;

import com.dawn.common.core.constant.URole;
import com.dawn.common.core.dto.event.UserAnonymizedEvent;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.infra.security.TokenRevocationService;
import com.dawn.identity.dto.response.NotificationPreferenceDto;
import com.dawn.identity.model.NotificationPreference;
import com.dawn.identity.model.Role;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.NotificationPreferenceRepository;
import com.dawn.identity.repository.UserRepository;
import com.dawn.identity.service.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountPrivacyServiceImplTest {

    @Mock UserRepository userRepository;
    @Mock NotificationPreferenceRepository prefRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock RefreshTokenService refreshTokenService;
    @Mock TokenRevocationService tokenRevocationService;
    @Mock ApplicationEventPublisher eventPublisher;

    private AccountPrivacyServiceImpl service() {
        return new AccountPrivacyServiceImpl(
                userRepository, prefRepository, passwordEncoder,
                refreshTokenService, tokenRevocationService, eventPublisher,
                Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void returnsDefaultsAndUpdatesNotificationPreferences() {
        when(prefRepository.findById(10L)).thenReturn(Optional.empty());
        assertThat(service().getNotificationPreferences(10L))
                .isEqualTo(new NotificationPreferenceDto(false, false, true));

        NotificationPreferenceDto updated = new NotificationPreferenceDto(true, true, false);
        when(prefRepository.save(any(NotificationPreference.class))).thenAnswer(i -> i.getArgument(0));
        assertThat(service().updateNotificationPreferences(10L, updated)).isEqualTo(updated);
    }

    @Test
    void acceptsTermsAndSavesVersion() {
        User user = new User();
        user.setId(5L);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        service().acceptTerms(5L, " 2026.1 ");
        assertThat(user.getTermsVersion()).isEqualTo("2026.1");
        assertThat(user.getTermsAcceptedAt()).isEqualTo(Instant.parse("2026-12-29T10:00:00Z"));
    }

    @Test
    void blocksPrivilegedAccountSelfDelete() {
        Role adminRole = new Role();
        adminRole.setName(URole.ADMIN);
        User admin = new User();
        admin.setId(1L);
        admin.setRoles(Set.of(adminRole));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service().deleteAndAnonymizeAccount(1L, "secret"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void anonymizesCustomerPiiAndRevokesTokens() {
        Role userRole = new Role();
        userRole.setName(URole.USER);
        User customer = new User();
        customer.setId(42L);
        customer.setUsername("john");
        customer.setEmail("john@example.com");
        customer.setPassword("hashed");
        customer.setPhone("0901234567");
        customer.setRoles(Set.of(userRole));
        when(userRepository.findById(42L)).thenReturn(Optional.of(customer));
        when(passwordEncoder.matches("ok", "hashed")).thenReturn(true);
        when(passwordEncoder.encode(anyString())).thenReturn("random-hash");

        service().deleteAndAnonymizeAccount(42L, "ok");

        assertThat(customer.getUsername()).isEqualTo("deleted_user_42");
        assertThat(customer.getEmail()).isEqualTo("deleted_42@anonymized.local");
        assertThat(customer.getPhone()).isNull();
        assertThat(customer.getIsActive()).isFalse();
        verify(eventPublisher).publishEvent(new UserAnonymizedEvent(42L));
        verify(refreshTokenService).revokeAllForUser(42L);
        verify(tokenRevocationService).revokeUser(42L);
    }
}
