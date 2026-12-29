package com.dawn.identity.service.impl;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.constant.URole;
import com.dawn.common.core.utils.AfterCommit;
import com.dawn.common.core.dto.event.EmailVerificationEvent;
import com.dawn.common.core.dto.event.PasswordResetEvent;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceAlreadyExistedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.service.AuditLogService;
import com.dawn.common.core.utils.JWTUtils;
import com.dawn.common.infra.redis.service.RedisService;
import com.dawn.common.infra.redis.service.VelocityGuard;
import com.dawn.common.infra.security.TokenRevocationService;
import com.dawn.common.infra.web.ClientIps;
import com.dawn.identity.dto.request.LoginRequest;
import com.dawn.identity.dto.request.RegisterRequest;
import com.dawn.identity.dto.response.JwtResponse;
import com.dawn.identity.dto.response.TokenRefreshResponse;
import com.dawn.identity.model.RefreshToken;
import com.dawn.identity.model.Role;
import com.dawn.identity.model.User;
import com.dawn.identity.model.UserDetailsImpl;
import com.dawn.identity.repository.RoleRepository;
import com.dawn.identity.repository.UserRepository;
import com.dawn.identity.service.AuthService;
import com.dawn.identity.service.LoginLockoutService;
import com.dawn.identity.service.RefreshTokenService;
import com.dawn.identity.service.TotpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;

    private final RoleRepository roleRepository;

    private final PasswordEncoder passwordEncoder;

    private final AuthenticationManager authenticationManager;

    private final JWTUtils jWTUtils;

    private final RefreshTokenService refreshTokenService;

    private final AuditLogService auditLogService;

    private final RedisService redisService;

    private final RabbitTemplate rabbitTemplate;

    private final VelocityGuard velocityGuard;

    private final LoginLockoutService loginLockoutService;

    private final TokenRevocationService tokenRevocationService;

    private final TotpService totpService;

    private static final String VERIFY_EMAIL_PREFIX = "verify:email:";
    private static final Duration VERIFY_EMAIL_TTL = Duration.ofHours(24);
    private static final String RESET_PASSWORD_PREFIX = "reset:password:";
    private static final Duration RESET_PASSWORD_TTL = Duration.ofMinutes(30);

    @Override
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

    @Override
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

    @Override
    public void resendVerification(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()));
        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            return;
        }
        issueVerificationEmail(user);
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

    private Long parseUserId(Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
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

    @Override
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

    @Override
    @Transactional
    public JwtResponse login(LoginRequest user) {
        String identifier = user.getIdentifier().trim().toLowerCase();
        String clientIp = ClientIps.currentRequestIp();
        loginLockoutService.checkAllowed(identifier, clientIp);
        try {
            JwtResponse response = doLogin(identifier, user.getPassword(), user.getTotpCode());
            loginLockoutService.clearFailures(identifier, clientIp);
            return response;
        } catch (InvalidRequestException e) {
            if (e.getErrorCode() == ErrorCode.EMAIL_NOT_VERIFIED
                    || e.getErrorCode() == ErrorCode.MFA_REQUIRED
                    || e.getErrorCode() == ErrorCode.MFA_SETUP_REQUIRED) {
                throw e;
            }
            loginLockoutService.recordFailure(identifier, clientIp);
            throw e;
        } catch (RuntimeException e) {
            loginLockoutService.recordFailure(identifier, clientIp);
            throw e;
        }
    }

    private JwtResponse doLogin(String identifier, String rawPassword, String totpCode) {
        String loginKey = identifier.contains("@")
                ? userRepository
                .findByEmail(identifier)
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()))
                .getEmail()
                : identifier;
        Authentication authentication = authenticationManager
                .authenticate(
                        new UsernamePasswordAuthenticationToken(loginKey, rawPassword));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

        User loginUser = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()));
        if (!Boolean.TRUE.equals(loginUser.getEmailVerified())) {
            throw new InvalidRequestException(ErrorCode.EMAIL_NOT_VERIFIED);
        }

        if (totpService.isEnabled(loginUser.getId())) {
            if (totpCode == null || totpCode.isBlank()) {
                throw new InvalidRequestException(ErrorCode.MFA_REQUIRED);
            }
            if (!totpService.verifyUserCodeOrBackup(loginUser.getId(), totpCode)) {
                throw new InvalidRequestException(ErrorCode.MFA_INVALID_CODE);
            }
        } else if (totpService.requiresSetup(loginUser)) {
            throw new InvalidRequestException(ErrorCode.MFA_SETUP_REQUIRED);
        }

        List<String> roles = userDetails
                .getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .map(role -> role.contains("_")
                        ? role.split("_")[1]
                        : role)
                .toList();

        String jwt = jWTUtils.generateToken(userDetails.getId(), userDetails.getUsername(), userDetails.getEmail(), roles);

        RefreshToken refreshToken = refreshTokenService.createRefreshToken(userDetails.getId());
        recordCurrentSessionMeta(refreshToken.getId());
        return JwtResponse
                .builder()
                .userId(userDetails.getId())
                .username(userDetails.getUsername())
                .email(userDetails.getEmail())
                .accessToken(jwt)
                .refreshToken(refreshToken.getRawToken())
                .build();
    }

    @Override
    @Transactional
    public void changePassword(String email, String oldPassword, String newPassword) {
        User user = userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()));
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new PermissionDeniedException(ErrorCode.PASSWORD_NOT_MATCH.format());
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        refreshTokenService.revokeAllForUser(user.getId());
        tokenRevocationService.revokeUser(user.getId());
    }

    @Override
    @Transactional(noRollbackFor = {com.dawn.common.core.exception.wrapper.RefreshTokenReuseException.class, PermissionDeniedException.class})
    public TokenRefreshResponse refreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            throw new ResourceNotFoundException(ErrorCode.REFRESH_TOKEN_EXPIRED.format());
        }
        RefreshToken rotated = refreshTokenService.rotateRefreshToken(refreshToken);
        recordCurrentSessionMeta(rotated.getId());
        User user = rotated.getUser();
        if (Boolean.FALSE.equals(user.getIsActive())) {
            refreshTokenService.revokeAllForUser(user.getId());
            tokenRevocationService.revokeUser(user.getId());
            throw new PermissionDeniedException(ErrorCode.PERMISSION_FORBIDDEN.format());
        }
        List<String> roles = user.getRoles() == null ? List.of() : user.getRoles()
                .stream()
                .map(r -> r.getName().name())
                .toList();
        String jwtCookie = jWTUtils.generateToken(user.getId(), user.getUsername(), user.getEmail(), roles);
        return TokenRefreshResponse
                .builder()
                .accessToken(jwtCookie)
                .refreshToken(rotated.getRawToken())
                .build();
    }

    private void recordCurrentSessionMeta(Long tokenId) {
        if (tokenId == null) {
            return;
        }
        String userAgent = null;
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sra) {
            userAgent = sra.getRequest().getHeader("User-Agent");
        }
        String ip = com.dawn.common.infra.web.ClientIps.currentRequestIp();
        refreshTokenService.recordSessionMeta(tokenId, userAgent, ip);
    }
}
