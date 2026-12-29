package com.dawn.identity.service.impl;

import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.constant.URole;
import com.dawn.common.core.dto.event.EmailVerificationEvent;
import com.dawn.common.core.dto.event.PasswordResetEvent;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceAlreadyExistedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.service.AuditLogService;
import com.dawn.common.core.utils.AfterCommit;
import com.dawn.common.infra.redis.service.RedisService;
import com.dawn.common.infra.redis.service.VelocityGuard;
import com.dawn.common.infra.security.TokenRevocationService;
import com.dawn.identity.dto.request.RegisterRequest;
import com.dawn.identity.model.Role;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.RoleRepository;
import com.dawn.identity.repository.UserRepository;
import com.dawn.identity.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthAccountService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final RedisService redisService;
    private final RabbitTemplate rabbitTemplate;
    private final VelocityGuard velocityGuard;
    private final TokenRevocationService tokenRevocationService;

    private static final String VERIFY_EMAIL_PREFIX = "verify:email:";
    private static final Duration VERIFY_EMAIL_TTL = Duration.ofHours(24);
    private static final String RESET_PASSWORD_PREFIX = "reset:password:";
    private static final Duration RESET_PASSWORD_TTL = Duration.ofMinutes(30);

    @Transactional
    public void register(RegisterRequest newUser) {
        if (!velocityGuard.tryAcquire("register:" + AuditLogService.clientIp(),
                Constants.REGISTER_MAX_INITS,
                Duration.ofMinutes(Constants.REGISTER_WINDOW_MINUTES))) {
            throw new InvalidRequestException(ErrorCode.REGISTER_TOO_MANY_ATTEMPTS);
        }

        if (userRepository.findByEmail(newUser.getEmail()).isPresent()) {
            throw new ResourceAlreadyExistedException(ErrorCode.EMAIL_EXISTED.format());
        }
        if (userRepository.findByUsername(newUser.getUsername()).isPresent()) {
            throw new ResourceAlreadyExistedException(ErrorCode.USERNAME_EXISTED.format());
        }

        Role userRole = roleRepository
                .findByName(URole.USER)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ROLE_NOT_FOUND.format()));

        User user = User.builder()
                .username(newUser.getUsername())
                .email(newUser.getEmail())
                .password(passwordEncoder.encode(newUser.getPassword()))
                .emailVerified(false)
                .build();
        user.setRoles(Set.of(userRole));

        User saved = userRepository.save(user);
        AfterCommit.run("verification email user " + saved.getId(), () -> issueVerificationEmail(saved));
        log.info("User registered successfully: {}", newUser.getUsername());
    }

    @Transactional
    public void verifyEmail(String token) {
        Object raw = null;
        try {
            raw = redisService.get(VERIFY_EMAIL_PREFIX + token);
        } catch (RuntimeException e) {
            log.warn("Verification lookup failed for token", e);
        }
        Long userId = parseUserId(raw);
        if (userId == null) {
            throw new InvalidRequestException(ErrorCode.EMAIL_VERIFICATION_INVALID);
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()));
        user.setEmailVerified(true);
        userRepository.save(user);
        try {
            redisService.delete(VERIFY_EMAIL_PREFIX + token);
        } catch (RuntimeException e) {
            log.warn("Verification token cleanup failed for user {}", userId, e);
        }
    }

    public void resendVerification(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()));
        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            return;
        }
        issueVerificationEmail(user);
    }

    public void forgotPassword(String email) {
        var userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) {
            log.info("Password reset requested for unknown email");
            return;
        }
        User user = userOpt.orElseThrow();
        try {
            String token = UUID.randomUUID().toString();
            redisService.set(RESET_PASSWORD_PREFIX + token, user.getId().toString(), RESET_PASSWORD_TTL);
            rabbitTemplate.convertAndSend(
                    RabbitMQConstants.EXCHANGE_NOTIFICATION,
                    RabbitMQConstants.RK_NOTIFICATION_PASSWORD_RESET,
                    PasswordResetEvent.builder().to(user.getEmail()).token(token).build());
        } catch (RuntimeException e) {
            log.warn("Password reset mail not queued for user {}", user.getId(), e);
        }
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new InvalidRequestException(ErrorCode.PASSWORD_TOO_SHORT);
        }
        Object raw = null;
        try {
            raw = redisService.get(RESET_PASSWORD_PREFIX + token);
        } catch (RuntimeException e) {
            log.warn("Password reset lookup failed for token", e);
        }
        Long userId = parseUserId(raw);
        if (userId == null) {
            throw new InvalidRequestException(ErrorCode.PASSWORD_RESET_INVALID);
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()));
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        refreshTokenService.revokeAllForUser(user.getId());
        tokenRevocationService.revokeUser(user.getId());
        try {
            redisService.delete(RESET_PASSWORD_PREFIX + token);
        } catch (RuntimeException e) {
            log.warn("Password reset token cleanup failed for user {}", userId, e);
        }
    }

    @Transactional
    public void changePassword(String email, String oldPassword, String newPassword) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()));
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new PermissionDeniedException(ErrorCode.PASSWORD_NOT_MATCH.format());
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        refreshTokenService.revokeAllForUser(user.getId());
        tokenRevocationService.revokeUser(user.getId());
    }

    private void issueVerificationEmail(User user) {
        try {
            String token = UUID.randomUUID().toString();
            redisService.set(VERIFY_EMAIL_PREFIX + token, user.getId().toString(), VERIFY_EMAIL_TTL);
            rabbitTemplate.convertAndSend(
                    RabbitMQConstants.EXCHANGE_NOTIFICATION,
                    RabbitMQConstants.RK_NOTIFICATION_EMAIL_VERIFICATION,
                    EmailVerificationEvent.builder().to(user.getEmail()).token(token).build());
        } catch (RuntimeException e) {
            log.warn("Verification email not queued for user {}", user.getId(), e);
        }
    }

    private static Long parseUserId(Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
