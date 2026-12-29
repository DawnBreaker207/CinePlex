package com.dawn.catalog.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@Entity
@Table(name = "campaign_articles")
@IdClass(CampaignArticle.PK.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CampaignArticle {

    @Id
    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Id
    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Getter
    @Setter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PK implements Serializable {
        private Long campaignId;
        private Long articleId;
    }
}
