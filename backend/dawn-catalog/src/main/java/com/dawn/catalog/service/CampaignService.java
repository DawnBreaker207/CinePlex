package com.dawn.catalog.service;

import com.dawn.catalog.dto.request.CampaignRequest;
import com.dawn.catalog.dto.response.CampaignResponse;

import java.util.List;

public interface CampaignService {
    List<CampaignResponse> listPublicActive();

    CampaignResponse getById(Long id, boolean adminView);

    List<CampaignResponse> listAllAdmin();

    CampaignResponse create(CampaignRequest request);

    CampaignResponse update(Long id, CampaignRequest request);

    void delete(Long id);

    CampaignResponse attachArticle(Long campaignId, Long articleId);

    CampaignResponse detachArticle(Long campaignId, Long articleId);

    CampaignResponse attachVoucher(Long campaignId, Long voucherId);

    CampaignResponse detachVoucher(Long campaignId, Long voucherId);
}
