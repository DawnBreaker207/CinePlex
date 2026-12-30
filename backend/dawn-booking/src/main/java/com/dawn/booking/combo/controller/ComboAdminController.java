package com.dawn.booking.combo.controller;

import com.dawn.booking.combo.dto.request.AdminComboRequest;
import com.dawn.booking.combo.dto.response.AdminComboResponse;
import com.dawn.booking.combo.service.ComboService;
import com.dawn.common.core.constant.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/combos")
@Tag(name = "Admin Combos", description = "Manage popcorn/drink combo catalog")
@PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
@RequiredArgsConstructor
@Validated
public class ComboAdminController {

    private final ComboService comboService;

    @GetMapping("")
    @Operation(summary = "List all combos (including inactive)")
    public ResponseObject<List<AdminComboResponse>> listAll() {
        return ResponseObject.success(comboService.listAllAdmin());
    }

    @PostMapping("")
    @Operation(summary = "Create a new combo")
    public ResponseObject<AdminComboResponse> create(@Valid @RequestBody AdminComboRequest request) {
        return ResponseObject.created(comboService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing combo")
    public ResponseObject<AdminComboResponse> update(@PathVariable Long id,
                                                     @Valid @RequestBody AdminComboRequest request) {
        return ResponseObject.success(comboService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Activate or deactivate a combo (soft-delete)")
    public ResponseObject<AdminComboResponse> updateStatus(@PathVariable Long id,
                                                           @RequestParam boolean active) {
        return ResponseObject.success(comboService.updateStatus(id, active));
    }
}
