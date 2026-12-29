package com.dawn.identity.repository;

import com.dawn.identity.model.UserTotpSecret;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserTotpSecretRepository extends JpaRepository<UserTotpSecret, Long> {
    Optional<UserTotpSecret> findByUserId(Long userId);
}
