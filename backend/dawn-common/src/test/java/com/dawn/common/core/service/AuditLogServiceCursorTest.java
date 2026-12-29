package com.dawn.common.core.service;

import com.dawn.common.core.model.AuditLog;
import com.dawn.common.core.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditLogServiceCursorTest {

    @Test
    @SuppressWarnings("unchecked")
    void searchCursorFetchesSizePlusOneAndSetsNextCursorAndHasMore() {
        AuditLogRepository repo = mock(AuditLogRepository.class);
        AuditBatchWriter writer = mock(AuditBatchWriter.class);
        AuditLogService service = new AuditLogService(repo, writer);

        AuditLog a1 = AuditLog.builder().id(100L).build();
        AuditLog a2 = AuditLog.builder().id(99L).build();
        AuditLog a3 = AuditLog.builder().id(98L).build();
        when(repo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(a1, a2, a3)));

        var page = service.searchCursor(null, null, null, null, null, null, 101L, 2);

        assertThat(page.hasMore()).isTrue();
        assertThat(page.items()).extracting(AuditLog::getId).containsExactly(100L, 99L);
        assertThat(page.nextCursor()).isEqualTo(99L);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isEqualTo(0);
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(3);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchCursorClampsOversizedPageRequestTo100() {
        AuditLogRepository repo = mock(AuditLogRepository.class);
        AuditBatchWriter writer = mock(AuditBatchWriter.class);
        AuditLogService service = new AuditLogService(repo, writer);

        when(repo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        var page = service.searchCursor(null, null, null, null, null, null, null, 5000);

        assertThat(page.hasMore()).isFalse();
        assertThat(page.nextCursor()).isNull();

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(101);
    }
}
