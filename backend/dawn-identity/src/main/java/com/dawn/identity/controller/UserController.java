package com.dawn.identity.controller;

import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.InternalServiceException;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.service.ImageUploadPort;
import com.dawn.common.infra.security.SecurityPolicy;
import com.dawn.identity.dto.request.SelfDeleteRequest;
import com.dawn.identity.dto.request.UserRequest;
import com.dawn.identity.dto.response.NotificationPreferenceDto;
import com.dawn.identity.dto.response.UserResponse;
import com.dawn.identity.model.Role;
import com.dawn.identity.service.AccountPrivacyService;
import com.dawn.identity.service.UserService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/user")
@Validated
@Tag(name = "User", description = "Operations related to user")
@RequiredArgsConstructor
public class UserController {

    private static final long MAX_AVATAR_SIZE = 10 * 1024 * 1024;

    private final UserService userService;
    private final AccountPrivacyService accountPrivacyService;
    private final ImageUploadPort imageUploadPort;
    private final SecurityPolicy securityPolicy;

    @GetMapping("")
    @RateLimiter(name = "limit")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_SYSTEM)
    public ResponseObject<ResponsePage<UserResponse>> getAll(Pageable pageable) {
        return ResponseObject.success(userService.findAll(pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@roleSecurity.canView(#id, authentication)")
    public ResponseObject<UserResponse> getOne(@PathVariable Long id) {
        return ResponseObject.success(userService.findOne(id));
    }

    @GetMapping("/email/{email}")
    @PreAuthorize("@roleSecurity.canViewEmail(#email, authentication)")
    public ResponseObject<UserResponse> getEmail(@PathVariable String email) {
        return ResponseObject.success(userService.findByEmail(email));
    }

    @PostMapping("/batch")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_SYSTEM)
    public ResponseObject<List<UserResponse>> findAllByIds(
            @RequestBody @NotEmpty @Size(max = 100) List<Long> ids) {
        return ResponseObject.success(userService.findAllByIds(ids));
    }

    @PutMapping("/update/{id}/status")
    @PreAuthorize("@roleSecurity.canUpdate(#id, authentication)")
    public ResponseObject<UserResponse> updateStatus(@PathVariable Long id, @RequestBody @NotNull Boolean status) {
        return ResponseObject.success(userService.updateStatus(id, status));
    }

    @PutMapping("/update/{id}/profile")
    @PreAuthorize("@roleSecurity.canUpdateProfile(#id, authentication)")
    public ResponseObject<UserResponse> updateUserInfo(@PathVariable Long id, @Valid @RequestBody UserRequest req) {
        return ResponseObject.success(userService.update(id, req));
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<UserResponse> uploadAvatar(@RequestParam("image") MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE);
        }
        if (image.getSize() > MAX_AVATAR_SIZE) {
            throw new InvalidRequestException(ErrorCode.IMAGE_TOO_LARGE);
        }
        try {
            String avatarUrl = imageUploadPort.uploadImage(image.getBytes());
            return ResponseObject.success(userService.updateAvatar(
                    securityPolicy.requireAuthenticated(), avatarUrl));
        } catch (IOException e) {
            throw new InternalServiceException("Could not read uploaded avatar", e);
        }
    }

    @GetMapping("/me/notification-preferences")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<NotificationPreferenceDto> getNotificationPreferences() {
        return ResponseObject.success(
                accountPrivacyService.getNotificationPreferences(securityPolicy.requireAuthenticated()));
    }

    @PutMapping("/me/notification-preferences")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<NotificationPreferenceDto> updateNotificationPreferences(
            @Valid @NotNull @RequestBody NotificationPreferenceDto dto) {
        return ResponseObject.success(
                accountPrivacyService.updateNotificationPreferences(securityPolicy.requireAuthenticated(), dto));
    }

    @PostMapping("/me/terms-accept")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<String> acceptTerms(@RequestParam String version) {
        accountPrivacyService.acceptTerms(securityPolicy.requireAuthenticated(), version);
        return ResponseObject.success("Accepted");
    }

    @DeleteMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<String> deleteAccount(@Valid @RequestBody SelfDeleteRequest request) {
        accountPrivacyService.deleteAndAnonymizeAccount(
                securityPolicy.requireAuthenticated(), request.password());
        return ResponseObject.success("Account anonymized");
    }

    @GetMapping("/role/{roleName}")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_SYSTEM)
    public ResponseObject<Role> getRoleName(@PathVariable String roleName) {
        return ResponseObject.success(userService.findByRoleName(roleName));
    }

    @GetMapping("/role/existed/{roleName}")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_SYSTEM)
    public ResponseObject<Boolean> checkExistsByRoleName(@PathVariable String roleName) {
        return ResponseObject.success(userService.existsByRolesName(roleName));
    }

}
