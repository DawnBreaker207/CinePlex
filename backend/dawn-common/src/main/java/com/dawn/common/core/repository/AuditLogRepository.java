package com.dawn.common.core.repository;

import com.dawn.common.core.model.AuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    Optional<AuditLog> findTopByEntryHashIsNotNullOrderByIdDesc();

    @Query("SELECT a FROM AuditLog a WHERE a.entryHash IS NOT NULL AND a.id > :afterId ORDER BY a.id ASC")
    List<AuditLog> findChainedAfter(@Param("afterId") long afterId, Pageable pageable);
}
