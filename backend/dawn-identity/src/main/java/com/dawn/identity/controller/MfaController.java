package com.dawn.identity.controller;

import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.identity.service.TotpService;
import com.dawn.identity.service.TotpService.SetupPayload;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/auth/mfa")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class MfaController {

    private final TotpService totpService;

    @GetMapping("/status")
    public ResponseObject<Map<String, Object>> status() {
        Long userId = SecurityUtils.getCurrentUserId();
        boolean enabled = userId != null && totpService.isEnabled(userId);
        return ResponseObject.success(Map.of(
                "enabled", enabled,
                "enforceAdmins", totpService.isEnforceAdmins()
        ));
    }

    @PostMapping("/setup")
    public ResponseObject<SetupPayload> setup() {
        Long userId = SecurityUtils.getCurrentUserId();
        String label = SecurityUtils.getCurrentUsername();
        return ResponseObject.success(totpService.beginSetup(userId, label));
    }

    @PostMapping("/enable")
    public ResponseObject<Map<String, List<String>>> enable(@Valid @RequestBody TotpCodeRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        List<String> backupCodes = totpService.enable(userId, request.code());
        return ResponseObject.success(Map.of("backupCodes", backupCodes));
    }

    @PostMapping("/disable")
    public ResponseObject<String> disable(@Valid @RequestBody TotpCodeRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        totpService.disable(userId, request.code());
        return ResponseObject.success("MFA disabled");
    }

    @PostMapping("/backup-codes/regenerate")
    public ResponseObject<Map<String, List<String>>> regenerateBackupCodes(@Valid @RequestBody TotpCodeRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        List<String> backupCodes = totpService.regenerateBackupCodes(userId, request.code());
        return ResponseObject.success(Map.of("backupCodes", backupCodes));
    }

    public record TotpCodeRequest(@NotBlank String code) {
    }
}
