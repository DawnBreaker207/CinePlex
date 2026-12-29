package com.dawn.identity.service.impl;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.RefreshTokenReuseException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.JWTUtils;
import com.dawn.common.infra.security.TokenRevocationService;
import com.dawn.common.infra.web.ClientIps;
import com.dawn.identity.dto.request.LoginRequest;
import com.dawn.identity.dto.request.RegisterRequest;
import com.dawn.identity.dto.response.JwtResponse;
import com.dawn.identity.dto.response.TokenRefreshResponse;
import com.dawn.identity.model.RefreshToken;
import com.dawn.identity.model.User;
import com.dawn.identity.model.UserDetailsImpl;
import com.dawn.identity.repository.UserRepository;
import com.dawn.identity.service.AuthService;
import com.dawn.identity.service.LoginLockoutService;
import com.dawn.identity.service.TotpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final AuthenticationManager authenticationManager;
    private final LoginLockoutService loginLockoutService;
    private final TotpService totpService;
    private final AuthAccountService accountService;
    private final AuthTokenSupport tokenSupport;

    @Override
    @Transactional
    public void register(RegisterRequest newUser) {
        accountService.register(newUser);
    }

    @Override
    @Transactional
    public void verifyEmail(String token) {
        accountService.verifyEmail(token);
    }

    @Override
    public void resendVerification(String email) {
        accountService.resendVerification(email);
    }

    @Override
    public void forgotPassword(String email) {
        accountService.forgotPassword(email);
    }

    @Override
    @Transactional
    public void resetPassword(String token, String newPassword) {
        accountService.resetPassword(token, newPassword);
    }

    @Override
    @Transactional
    public void changePassword(String email, String oldPassword, String newPassword) {
        accountService.changePassword(email, oldPassword, newPassword);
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
                        .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMAIL_NOT_FOUND.format()))
                        .getEmail()
                : identifier;
        Authentication authentication = authenticationManager
                .authenticate(new UsernamePasswordAuthenticationToken(loginKey, rawPassword));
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
                .map(role -> role.contains("_") ? role.split("_")[1] : role)
                .toList();

        String jwt = tokenSupport.generateToken(
                userDetails.getId(), userDetails.getUsername(), userDetails.getEmail(), roles);

        RefreshToken refreshToken = tokenSupport.createRefreshTokenWithMeta(userDetails.getId());
        return JwtResponse.builder()
                .userId(userDetails.getId())
                .username(userDetails.getUsername())
                .email(userDetails.getEmail())
                .accessToken(jwt)
                .refreshToken(refreshToken.getRawToken())
                .build();
    }

    @Override
    @Transactional(noRollbackFor = {RefreshTokenReuseException.class, PermissionDeniedException.class})
    public TokenRefreshResponse refreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            throw new ResourceNotFoundException(ErrorCode.REFRESH_TOKEN_EXPIRED.format());
        }
        RefreshToken rotated = tokenSupport.rotateRefreshTokenWithMeta(refreshToken);
        User user = rotated.getUser();
        if (Boolean.FALSE.equals(user.getIsActive())) {
            tokenSupport.revokeAllSessions(user.getId());
            throw new PermissionDeniedException(ErrorCode.PERMISSION_FORBIDDEN.format());
        }
        List<String> roles = user.getRoles() == null ? List.of() : user.getRoles()
                .stream()
                .map(r -> r.getName().name())
                .toList();
        String jwtCookie = tokenSupport.generateToken(user.getId(), user.getUsername(), user.getEmail(), roles);
        return TokenRefreshResponse.builder()
                .accessToken(jwtCookie)
                .refreshToken(rotated.getRawToken())
                .build();
    }
}
