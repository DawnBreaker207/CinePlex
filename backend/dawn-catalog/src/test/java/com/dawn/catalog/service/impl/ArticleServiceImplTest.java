package com.dawn.catalog.service.impl;

import com.dawn.catalog.constant.ArticleStatus;
import com.dawn.catalog.constant.ArticleType;
import com.dawn.catalog.dto.request.ArticleRequest;
import com.dawn.catalog.dto.response.ArticleResponse;
import com.dawn.catalog.model.Article;
import com.dawn.catalog.repository.ArticleRepository;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.ResourceAlreadyExistedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.service.AuditLogService;
import com.dawn.common.core.utils.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ArticleServiceImpl Unit Tests")
class ArticleServiceImplTest {

    @Mock
    private ArticleRepository articleRepository;

    @Mock
    private AuditLogService auditLogService;

    private ArticleServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ArticleServiceImpl(articleRepository, auditLogService);
    }

    @Test
    @DisplayName("getAll returns mapped ResponsePage")
    void getAll_returnsPage() {
        Article article = buildArticle(1L, "News Title", "news-title", true);
        PageRequest pageable = PageRequest.of(0, 10);
        when(articleRepository.findByStatusAndIsActiveTrue(ArticleStatus.PUBLISHED, pageable))
                .thenReturn(new PageImpl<>(List.of(article), pageable, 1));

        ResponsePage<ArticleResponse> page = service.getAll(pageable);

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("News Title");
    }

    @Test
    @DisplayName("getById returns article when present and throws when missing")
    void getById_foundAndNotFound() {
        Article article = buildArticle(1L, "News Title", "news-title", true);
        when(articleRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(article));
        when(articleRepository.findByIdAndIsActiveTrue(99L)).thenReturn(Optional.empty());

        ArticleResponse found = service.getById(1L);
        assertThat(found.getId()).isEqualTo(1L);

        assertThatThrownBy(() -> service.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("create new article sets slug and authorId")
    void create_newArticle_setsSlugAndAuthor() {
        ArticleRequest req = buildRequest("New Movie News!");
        when(articleRepository.findBySlug("new-movie-news")).thenReturn(Optional.empty());
        when(articleRepository.save(any(Article.class))).thenAnswer(inv -> {
            Article saved = inv.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(42L);

            ArticleResponse res = service.create(req);

            assertThat(res.getId()).isEqualTo(10L);
            assertThat(res.getSlug()).isEqualTo("new-movie-news");
            verify(articleRepository).save(argThat(a -> a.getAuthorId().equals(42L) && "new-movie-news".equals(a.getSlug())));
        }
    }

    @Test
    @DisplayName("create reactivates soft-deleted article with same slug and records audit")
    void create_inactiveExisting_reactivatesAndAudits() {
        ArticleRequest req = buildRequest("Promo Event");
        Article inactive = buildArticle(5L, "Old Title", "promo-event", false);
        when(articleRepository.findBySlug("promo-event")).thenReturn(Optional.of(inactive));
        when(articleRepository.save(any(Article.class))).thenAnswer(inv -> inv.getArgument(0));

        ArticleResponse res = service.create(req);

        assertThat(res.getTitle()).isEqualTo("Promo Event");
        assertThat(inactive.getIsActive()).isTrue();
        verify(auditLogService).record(eq("ARTICLE_REACTIVATED"), eq("ARTICLE"), eq("5"), any(),
                eq("INACTIVE"), eq("ACTIVE"), eq("slug=promo-event"), any(), any(), any(), any());
    }

    @Test
    @DisplayName("create rejects an active duplicate slug")
    void create_activeDuplicateSlug_throws() {
        Article active = buildArticle(5L, "Promo Event", "promo-event", true);
        when(articleRepository.findBySlug("promo-event")).thenReturn(Optional.of(active));

        assertThatThrownBy(() -> service.create(buildRequest("Promo Event")))
                .isInstanceOf(ResourceAlreadyExistedException.class);
        verify(articleRepository, never()).save(any(Article.class));
    }

    @Test
    @DisplayName("update updates fields when found and throws when missing")
    void update_foundAndNotFound() {
        Article existing = buildArticle(1L, "Old Title", "old-title", true);
        ArticleRequest req = buildRequest("Updated Title");
        when(articleRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(articleRepository.findById(99L)).thenReturn(Optional.empty());
        when(articleRepository.findBySlug("updated-title")).thenReturn(Optional.empty());
        when(articleRepository.save(any(Article.class))).thenAnswer(inv -> inv.getArgument(0));

        ArticleResponse updated = service.update(1L, req);

        assertThat(updated.getTitle()).isEqualTo("Updated Title");
        assertThat(updated.getSlug()).isEqualTo("updated-title");
        assertThat(updated.getThumbnail()).isEqualTo(req.getThumbnail());
        assertThat(updated.getType()).isEqualTo(req.getType());
        assertThatThrownBy(() -> service.update(99L, req))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("delete soft-deletes article when exists and throws when missing")
    void delete_existsAndNotFound() {
        Article existing = Article.builder().id(1L).title("T").isActive(true).build();
        when(articleRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(articleRepository.findById(99L)).thenReturn(Optional.empty());
        when(articleRepository.save(any(Article.class))).thenAnswer(inv -> inv.getArgument(0));

        service.delete(1L);
        assertThat(existing.getIsActive()).isFalse();
        verify(articleRepository).save(existing);
        verify(articleRepository, never()).deleteById(any());

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private ArticleRequest buildRequest(String title) {
        return ArticleRequest.builder()
                .title(title)
                .summary("Summary")
                .thumbnail("https://img.test/a.jpg")
                .content("Body content")
                .type(ArticleType.NEWS)
                .status(ArticleStatus.PUBLISHED)
                .build();
    }

    private Article buildArticle(Long id, String title, String slug, boolean active) {
        return Article.builder()
                .id(id)
                .title(title)
                .slug(slug)
                .summary("Summary")
                .thumbnail("https://img.test/a.jpg")
                .content("Body content")
                .authorId(1L)
                .type(ArticleType.NEWS)
                .status(ArticleStatus.PUBLISHED)
                .isActive(active)
                .build();
    }
}
