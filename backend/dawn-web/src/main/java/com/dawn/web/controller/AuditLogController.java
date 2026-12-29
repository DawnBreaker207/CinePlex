package com.dawn.web.controller;

import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.model.AuditLog;
import com.dawn.common.core.service.AuditLogService;
import com.dawn.common.core.service.AuditLogService.AuditChainVerificationResult;
import com.dawn.common.core.service.AuditLogService.AuditCursorPage;
import com.dawn.common.infra.web.PageSpec;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping
    @PreAuthorize(AuthorizationExpressions.CAN_VIEW_REPORTS)
    public ResponseObject<ResponsePage<AuditLog>> list(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entity,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageSpec(defaultSize = 20, maxSize = 100, defaultSort = "id", descending = true) Pageable pageable) {

        Page<AuditLog> logs = auditLogService.search(action, entity, userId, status, from, to, pageable);
        return ResponseObject.success(ResponsePage.of(logs));
    }

    @GetMapping("/cursor")
    @PreAuthorize(AuthorizationExpressions.CAN_VIEW_REPORTS)
    public ResponseObject<AuditCursorPage> listCursor(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entity,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) Long beforeId,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseObject.success(
                auditLogService.searchCursor(action, entity, userId, status, from, to, beforeId, size));
    }

    @GetMapping("/verify")
    @PreAuthorize(AuthorizationExpressions.ROLE_ADMIN)
    public ResponseObject<AuditChainVerificationResult> verifyChain() {
        return ResponseObject.success(auditLogService.verifyChain());
    }
}
