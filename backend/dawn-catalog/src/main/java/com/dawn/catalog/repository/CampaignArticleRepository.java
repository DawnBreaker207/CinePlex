package com.dawn.catalog.repository;

import com.dawn.catalog.model.CampaignArticle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CampaignArticleRepository extends JpaRepository<CampaignArticle, CampaignArticle.PK> {
    List<CampaignArticle> findByCampaignId(Long campaignId);

    void deleteByCampaignIdAndArticleId(Long campaignId, Long articleId);
}
