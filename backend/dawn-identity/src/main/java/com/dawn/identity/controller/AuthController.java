package com.dawn.identity.controller;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.JWTUtils;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.identity.dto.request.ChangePasswordRequest;
import com.dawn.identity.dto.request.LoginRequest;
import com.dawn.identity.dto.request.RegisterRequest;
import com.dawn.identity.dto.request.ResetPasswordRequest;
import com.dawn.identity.dto.response.JwtResponse;
import com.dawn.identity.dto.response.SessionResponse;
import com.dawn.identity.dto.response.TokenRefreshResponse;
import com.dawn.identity.service.AuthService;
import com.dawn.identity.service.RefreshTokenService;
import com.dawn.identity.service.UserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication", description = "Operations related to auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    private final RefreshTokenService refreshTokenService;

    private final UserService userService;

    private final JWTUtils jWTUtils;

    @PostMapping("/register")
    public ResponseObject<String> register(@Valid @RequestBody RegisterRequest newUser) {
        authService.register(newUser);
        return ResponseObject.success("");
    }

    @GetMapping("/verify-email")
    public ResponseObject<String> verifyEmail(@RequestParam String token) {
        authService.verifyEmail(token);
        return ResponseObject.success("Email verified");
    }

    @PostMapping("/resend-verification")
    public ResponseObject<String> resendVerification(@RequestParam String email) {
        authService.resendVerification(email);
        return ResponseObject.success("");
    }

    @PostMapping("/forgot-password")
    public ResponseObject<String> forgotPassword(@RequestParam String email) {
        authService.forgotPassword(email);
        return ResponseObject.success("");
    }

    @PostMapping("/reset-password")
    public ResponseObject<String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseObject.success("Password reset");
    }

    @PostMapping("/login")
    public ResponseObject<JwtResponse> login(@Valid @RequestBody LoginRequest user) {
        JwtResponse jwt = authService.login(user);
        return new ResponseObject<>(
                HttpStatus.OK,
                "Success",
                jwt,
                new HttpHeaders() {{
                    add(
                            HttpHeaders.SET_COOKIE,
                            jWTUtils.generateJwtRefreshCookie(jwt.getRefreshToken())
                                    .toString());
                }}
        );
    }

    @PostMapping("/refresh-token")
    public ResponseObject<TokenRefreshResponse> refreshToken(@CookieValue(value = "${dawn.app.jwtRefreshCookieName}", required = false) String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseObject.deleted();
        }
        TokenRefreshResponse token = authService.refreshToken(refreshToken);
        return new ResponseObject<>(HttpStatus.OK, "Success", token,
                new HttpHeaders() {{
                    add(
                            HttpHeaders.SET_COOKIE,
                            jWTUtils.generateJwtRefreshCookie(token.getRefreshToken())
                                    .toString());
                }});
    }

    @PutMapping("/password")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<String> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        String email = userService.findOne(userId).getEmail();
        authService.changePassword(email, request.currentPassword(), request.newPassword());
        return ResponseObject.success("Password updated");
    }

    @GetMapping("/sessions")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<List<SessionResponse>> listSessions(
            @CookieValue(value = "${dawn.app.jwtRefreshCookieName}", required = false) String refreshToken) {
        Long userId = SecurityUtils.getCurrentUserId();
        return ResponseObject.success(refreshTokenService.listActiveSessions(userId, refreshToken));
    }

    @DeleteMapping("/sessions/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<String> revokeSession(@PathVariable Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        boolean revoked = refreshTokenService.revokeSession(userId, id);
        if (!revoked) {
            throw new ResourceNotFoundException(ErrorCode.REFRESH_TOKEN_NOT_FOUND.format());
        }
        return ResponseObject.success("Session revoked");
    }
}
