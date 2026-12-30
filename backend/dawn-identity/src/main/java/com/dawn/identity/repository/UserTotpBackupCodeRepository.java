package com.dawn.identity.repository;

import com.dawn.identity.model.UserTotpBackupCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserTotpBackupCodeRepository extends JpaRepository<UserTotpBackupCode, Long> {
    List<UserTotpBackupCode> findByUserIdAndUsedFalse(Long userId);

    void deleteByUserId(Long userId);
}
