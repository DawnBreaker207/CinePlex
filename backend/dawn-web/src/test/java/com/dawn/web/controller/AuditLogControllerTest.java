package com.dawn.web.controller;

import com.dawn.common.core.service.AuditLogService;
import com.dawn.common.core.service.AuditLogService.AuditChainVerificationResult;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditLogControllerTest {

    @Test
    void listsAndVerifiesAuditChain() {
        AuditLogService service = mock(AuditLogService.class);
        AuditLogController controller = new AuditLogController(service);

        when(service.search(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        when(service.verifyChain())
                .thenReturn(new AuditChainVerificationResult(true, 0L, null, "OK"));

        assertThat(controller.list(null, null, null, null, null, null, PageRequest.of(0, 20)).getStatusCode().value())
                .isEqualTo(200);
        assertThat(controller.verifyChain().getData().valid()).isTrue();
    }
}
