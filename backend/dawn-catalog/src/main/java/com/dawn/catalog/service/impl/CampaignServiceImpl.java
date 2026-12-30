package com.dawn.catalog.service.impl;

import com.dawn.catalog.dto.request.CampaignRequest;
import com.dawn.catalog.dto.response.CampaignResponse;
import com.dawn.catalog.model.Campaign;
import com.dawn.catalog.model.CampaignArticle;
import com.dawn.catalog.model.Voucher;
import com.dawn.catalog.repository.ArticleRepository;
import com.dawn.catalog.repository.CampaignArticleRepository;
import com.dawn.catalog.repository.CampaignRepository;
import com.dawn.catalog.repository.VoucherRepository;
import com.dawn.catalog.service.CampaignService;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.AfterCommit;
import com.dawn.common.infra.redis.service.TwoTierCache;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CampaignServiceImpl implements CampaignService {

    private final CampaignRepository campaignRepository;
    private final CampaignArticleRepository campaignArticleRepository;
    private final ArticleRepository articleRepository;
    private final VoucherRepository voucherRepository;
    private final TwoTierCache twoTierCache;
    private final Clock clock;

    private static final String PUBLIC_CAMPAIGNS_CACHE_KEY = "cineplex:campaigns:public";
    private static final Duration PUBLIC_CAMPAIGNS_L2_TTL = Duration.ofSeconds(60);

    private void invalidatePublicCache() {
        AfterCommit.run("evict-public-campaigns", () -> twoTierCache.evict(PUBLIC_CAMPAIGNS_CACHE_KEY));
    }

    @Override
    public List<CampaignResponse> listPublicActive() {
        return twoTierCache.getOrLoad(
                PUBLIC_CAMPAIGNS_CACHE_KEY,
                CampaignResponse[].class,
                PUBLIC_CAMPAIGNS_L2_TTL,
                () -> {
                    Instant now = clock.instant();
                    return campaignRepository
                            .findByActiveTrueAndStartsAtLessThanEqualAndEndsAtGreaterThanEqualOrderByEndsAtAsc(now, now)
                            .stream()
                            .map(c -> toResponse(c, now))
                            .toArray(CampaignResponse[]::new);
                }
        ).map(List::of).orElseGet(List::of);
    }

    @Override
    @Transactional(readOnly = true)
    public CampaignResponse getById(Long id, boolean adminView) {
        Campaign campaign = findOrThrow(id);
        Instant now = clock.instant();
        if (!adminView && !isLive(campaign, now)) {
            throw new ResourceNotFoundException(ErrorCode.CAMPAIGN_NOT_FOUND.format());
        }
        return toResponse(campaign, now);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CampaignResponse> listAllAdmin() {
        Instant now = clock.instant();
        return campaignRepository.findAllByOrderByStartsAtDescIdDesc().stream()
                .map(c -> toResponse(c, now))
                .toList();
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.CAMPAIGN_CREATE, entity = LogConstant.Entity.CAMPAIGN,
            entityClass = Campaign.class, metadata = "'CREATE name=' + #request.name()")
    public CampaignResponse create(CampaignRequest request) {
        validateWindow(request.startsAt(), request.endsAt());
        Campaign saved = campaignRepository.save(Campaign.builder()
                .name(request.name().trim())
                .description(blankToNull(request.description()))
                .startsAt(request.startsAt())
                .endsAt(request.endsAt())
                .active(Boolean.TRUE.equals(request.active()))
                .perUserLimit(request.perUserLimit() != null ? request.perUserLimit() : 1)
                .build());
        invalidatePublicCache();
        return toResponse(saved, clock.instant());
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.CAMPAIGN_UPDATE, entity = LogConstant.Entity.CAMPAIGN,
            entityId = "#id", entityClass = Campaign.class, metadata = "'UPDATE name=' + #request.name()")
    public CampaignResponse update(Long id, CampaignRequest request) {
        validateWindow(request.startsAt(), request.endsAt());
        Campaign campaign = findOrThrow(id);
        campaign.setName(request.name().trim());
        campaign.setDescription(blankToNull(request.description()));
        campaign.setStartsAt(request.startsAt());
        campaign.setEndsAt(request.endsAt());
        if (request.active() != null) {
            campaign.setActive(request.active());
        }
        if (request.perUserLimit() != null) {
            campaign.setPerUserLimit(request.perUserLimit());
        }
        Campaign saved = campaignRepository.save(campaign);
        invalidatePublicCache();
        return toResponse(saved, clock.instant());
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.CAMPAIGN_DELETE, entity = LogConstant.Entity.CAMPAIGN,
            entityId = "#id", entityClass = Campaign.class, metadata = "'DELETE'")
    public void delete(Long id) {
        Campaign campaign = findOrThrow(id);
        campaign.setActive(false);
        campaignRepository.save(campaign);
        invalidatePublicCache();
    }

    @Override
    @Transactional
    public CampaignResponse attachArticle(Long campaignId, Long articleId) {
        Campaign campaign = findOrThrow(campaignId);
        if (!articleRepository.existsById(articleId)) {
            throw new ResourceNotFoundException("Article not found");
        }
        campaignArticleRepository.save(new CampaignArticle(campaignId, articleId));
        invalidatePublicCache();
        return toResponse(campaign, clock.instant());
    }

    @Override
    @Transactional
    public CampaignResponse detachArticle(Long campaignId, Long articleId) {
        Campaign campaign = findOrThrow(campaignId);
        campaignArticleRepository.deleteByCampaignIdAndArticleId(campaignId, articleId);
        invalidatePublicCache();
        return toResponse(campaign, clock.instant());
    }

    @Override
    @Transactional
    public CampaignResponse attachVoucher(Long campaignId, Long voucherId) {
        Campaign campaign = findOrThrow(campaignId);
        Voucher voucher = voucherRepository.findById(voucherId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));
        voucher.setCampaignId(campaignId);
        voucherRepository.save(voucher);
        invalidatePublicCache();
        return toResponse(campaign, clock.instant());
    }

    @Override
    @Transactional
    public CampaignResponse detachVoucher(Long campaignId, Long voucherId) {
        Campaign campaign = findOrThrow(campaignId);
        Voucher voucher = voucherRepository.findById(voucherId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.VOUCHER_NOT_FOUND.format()));
        if (campaignId.equals(voucher.getCampaignId())) {
            voucher.setCampaignId(null);
            voucherRepository.save(voucher);
            invalidatePublicCache();
        }
        return toResponse(campaign, clock.instant());
    }

    private Campaign findOrThrow(Long id) {
        return campaignRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.CAMPAIGN_NOT_FOUND.format()));
    }

    private void validateWindow(Instant startsAt, Instant endsAt) {
        if (startsAt == null || endsAt == null || !endsAt.isAfter(startsAt)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.CAMPAIGN_INVALID_WINDOW.format());
        }
    }

    private boolean isLive(Campaign c, Instant now) {
        return Boolean.TRUE.equals(c.getActive())
                && !now.isBefore(c.getStartsAt())
                && !now.isAfter(c.getEndsAt());
    }

    private CampaignResponse toResponse(Campaign c, Instant now) {
        List<Long> articleIds = campaignArticleRepository.findByCampaignId(c.getId()).stream()
                .map(CampaignArticle::getArticleId)
                .toList();
        List<CampaignResponse.VoucherSummary> vouchers = voucherRepository.findByCampaignId(c.getId()).stream()
                .map(v -> new CampaignResponse.VoucherSummary(v.getId(), v.getCode(), v.getName(), v.getStatus().name()))
                .toList();
        return new CampaignResponse(
                c.getId(), c.getName(), c.getDescription(),
                c.getStartsAt(), c.getEndsAt(), c.getActive(), isLive(c, now),
                c.getPerUserLimit(), articleIds, vouchers,
                c.getCreatedAt(), c.getUpdatedAt()
        );
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
