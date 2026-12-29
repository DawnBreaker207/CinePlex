package com.dawn.catalog.controller;

import com.dawn.catalog.dto.request.CampaignRequest;
import com.dawn.catalog.dto.response.CampaignResponse;
import com.dawn.catalog.service.CampaignService;
import com.dawn.common.core.constant.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "Campaigns", description = "Holiday promotion campaigns linking vouchers and articles")
@RequiredArgsConstructor
@Validated
public class CampaignController {

    private final CampaignService campaignService;

    @GetMapping("/campaigns")
    @Operation(summary = "List active campaigns within their live window")
    public ResponseObject<List<CampaignResponse>> listPublic(
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL,
                "public, max-age=30, stale-while-revalidate=60");
        return ResponseObject.success(campaignService.listPublicActive());
    }

    @GetMapping("/campaigns/{id}")
    @Operation(summary = "Get a live campaign by ID")
    public ResponseObject<CampaignResponse> getPublic(@PathVariable Long id) {
        return ResponseObject.success(campaignService.getById(id, false));
    }

    @GetMapping("/admin/campaigns")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "List all campaigns (admin)")
    public ResponseObject<List<CampaignResponse>> listAdmin() {
        return ResponseObject.success(campaignService.listAllAdmin());
    }

    @GetMapping("/admin/campaigns/{id}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Get any campaign by ID (admin)")
    public ResponseObject<CampaignResponse> getAdmin(@PathVariable Long id) {
        return ResponseObject.success(campaignService.getById(id, true));
    }

    @PostMapping("/admin/campaigns")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Create a campaign")
    public ResponseObject<CampaignResponse> create(@Valid @RequestBody CampaignRequest request) {
        return ResponseObject.created(campaignService.create(request));
    }

    @PutMapping("/admin/campaigns/{id}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Update a campaign")
    public ResponseObject<CampaignResponse> update(@PathVariable Long id,
                                                   @Valid @RequestBody CampaignRequest request) {
        return ResponseObject.success(campaignService.update(id, request));
    }

    @DeleteMapping("/admin/campaigns/{id}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Deactivate a campaign (soft-delete)")
    public ResponseObject<Void> delete(@PathVariable Long id) {
        campaignService.delete(id);
        return ResponseObject.success(null);
    }

    @PostMapping("/admin/campaigns/{id}/articles/{articleId}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Attach an article to a campaign")
    public ResponseObject<CampaignResponse> attachArticle(@PathVariable Long id, @PathVariable Long articleId) {
        return ResponseObject.success(campaignService.attachArticle(id, articleId));
    }

    @DeleteMapping("/admin/campaigns/{id}/articles/{articleId}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Detach an article from a campaign")
    public ResponseObject<CampaignResponse> detachArticle(@PathVariable Long id, @PathVariable Long articleId) {
        return ResponseObject.success(campaignService.detachArticle(id, articleId));
    }

    @PostMapping("/admin/campaigns/{id}/vouchers/{voucherId}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Attach a voucher to a campaign")
    public ResponseObject<CampaignResponse> attachVoucher(@PathVariable Long id, @PathVariable Long voucherId) {
        return ResponseObject.success(campaignService.attachVoucher(id, voucherId));
    }

    @DeleteMapping("/admin/campaigns/{id}/vouchers/{voucherId}")
    @PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
    @Operation(summary = "Detach a voucher from a campaign")
    public ResponseObject<CampaignResponse> detachVoucher(@PathVariable Long id, @PathVariable Long voucherId) {
        return ResponseObject.success(campaignService.detachVoucher(id, voucherId));
    }
}
