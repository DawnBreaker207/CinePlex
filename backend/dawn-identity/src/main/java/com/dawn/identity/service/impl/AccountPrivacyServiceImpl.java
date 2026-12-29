package com.dawn.identity.service.impl;

import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.constant.URole;
import com.dawn.common.core.dto.event.UserAnonymizedEvent;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.infra.security.TokenRevocationService;
import com.dawn.identity.dto.response.NotificationPreferenceDto;
import com.dawn.identity.model.NotificationPreference;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.NotificationPreferenceRepository;
import com.dawn.identity.repository.UserRepository;
import com.dawn.identity.service.AccountPrivacyService;
import com.dawn.identity.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountPrivacyServiceImpl implements AccountPrivacyService {

    private static final Set<URole> STAFF_ROLES = Set.of(URole.STAFF, URole.MANAGER, URole.ADMIN, URole.OWNER);

    private final UserRepository userRepository;
    private final NotificationPreferenceRepository prefRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final TokenRevocationService tokenRevocationService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public NotificationPreferenceDto getNotificationPreferences(Long userId) {
        return prefRepository.findById(userId)
                .map(p -> new NotificationPreferenceDto(
                        Boolean.TRUE.equals(p.getMarketingEmail()),
                        Boolean.TRUE.equals(p.getPromoPush()),
                        Boolean.TRUE.equals(p.getBookingReminder())))
                .orElseGet(() -> new NotificationPreferenceDto(false, false, true));
    }

    @Override
    @Transactional
    public NotificationPreferenceDto updateNotificationPreferences(Long userId, NotificationPreferenceDto dto) {
        NotificationPreference pref = prefRepository.findById(userId)
                .orElseGet(() -> {
                    NotificationPreference np = new NotificationPreference();
                    np.setUserId(userId);
                    return np;
                });
        pref.setMarketingEmail(dto.marketingEmail());
        pref.setPromoPush(dto.promoPush());
        pref.setBookingReminder(dto.bookingReminder());
        pref.setUpdatedAt(clock.instant());
        prefRepository.save(pref);
        return dto;
    }

    @Override
    @Transactional
    public void acceptTerms(Long userId, String version) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.USER_NOT_FOUND.format()));
        user.setTermsVersion(version.trim());
        user.setTermsAcceptedAt(clock.instant());
        userRepository.save(user);
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.UPDATE_STATUS, entity = LogConstant.Entity.USER,
            entityId = "#userId", metadata = "'SELF_DELETE_ANONYMIZE'")
    public void deleteAndAnonymizeAccount(Long userId, String password) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.USER_NOT_FOUND.format()));

        boolean isPrivileged = user.getRoles().stream().anyMatch(r -> STAFF_ROLES.contains(r.getName()));
        if (isPrivileged) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.PERMISSION_FORBIDDEN.format());
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.PASSWORD_NOT_MATCH.format());
        }

        // Decree 13/2023 anonymization: keep user row ID for ticket/ledger integrity, wipe PII.
        user.setUsername("deleted_user_" + userId);
        user.setEmail("deleted_" + userId + "@anonymized.local");
        user.setPhone(null);
        user.setAddress(null);
        user.setAvatar(null);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setIsActive(false);
        user.setEmailVerified(false);
        userRepository.save(user);
        eventPublisher.publishEvent(new UserAnonymizedEvent(userId));

        refreshTokenService.revokeAllForUser(userId);
        tokenRevocationService.revokeUser(userId);
    }
}
