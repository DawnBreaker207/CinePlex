package com.dawn.identity.repository;

import com.dawn.identity.model.JwkKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface JwkKeyRepository extends JpaRepository<JwkKey, Long> {

    Optional<JwkKey> findFirstByStatusOrderByIdDesc(String status);

    List<JwkKey> findByStatusInOrderByIdDesc(Collection<String> statuses);

    List<JwkKey> findByStatus(String status);
}
