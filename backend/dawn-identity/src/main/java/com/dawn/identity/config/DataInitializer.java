package com.dawn.identity.config;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.PermissionKey;
import com.dawn.common.core.constant.URole;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.identity.model.AdminPermission;
import com.dawn.identity.model.Role;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.AdminPermissionRepository;
import com.dawn.identity.repository.RoleRepository;
import com.dawn.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

// Demo bootstrap only: seeds admin/user accounts. Not for production.
@Component
@Profile({"local", "dev", "test"})
@Slf4j
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;

    private final RoleRepository roleRepository;

    private final PasswordEncoder passwordEncoder;

    private final AdminPermissionRepository adminPermissionRepository;

    @Value("${dawn.app.setup.admin.username}")
    private String adminUsername;

    @Value("${dawn.app.setup.admin.email}")
    private String adminEmail;

    @Value("${dawn.app.setup.admin.password}")
    private String adminPassword;

    @Value("${dawn.app.setup.user.username}")
    private String userUsername;

    @Value("${dawn.app.setup.user.email}")
    private String userEmail;

    @Value("${dawn.app.setup.user.password}")
    private String userPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createAdminAccountIfNotExist();
        createUserAccountIfNotExist();
    }

    private void createAdminAccountIfNotExist() {
        if (userRepository.existsByRolesName(URole.ADMIN)) {
            log.info("Admin account already exists");
            return;
        }

        Role role = roleRepository
                .findByName(URole.ADMIN)
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.ROLE_NOT_FOUND.format()));
        Role ownerRole = roleRepository
                .findByName(URole.OWNER)
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.ROLE_NOT_FOUND.format()));

        User user = User
                .builder()
                .username(adminUsername)
                .email(adminEmail)
                .password(passwordEncoder.encode(adminPassword))
                .roles(Set.of(ownerRole, role))
                .isActive(true)
                .emailVerified(true)
                .build();

        User saved = userRepository.save(user);
        for (PermissionKey key : PermissionKey.values()) {
            if (!adminPermissionRepository.existsByUserIdAndPermissionKey(saved.getId(), key)) {
                adminPermissionRepository.save(AdminPermission.builder()
                        .userId(saved.getId())
                        .permissionKey(key)
                        .build());
            }
        }

        log.info("========================================");
        log.info("   DEMO ADMIN ACCOUNT CREATED");
        log.info("   Username: {}", adminUsername);
        log.info("   Email: {}", adminEmail);
        log.info("   Password: {} (change it after first login)", "********");
        log.info("========================================");
    }

    private void createUserAccountIfNotExist() {
        if (userRepository.existsByRolesName(URole.USER)) {
            log.info("User account already created");
            return;
        }
        Role role = roleRepository
                .findByName(URole.USER)
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.ROLE_NOT_FOUND.format()));

        User user = User
                .builder()
                .username(userUsername)
                .email(userEmail)
                .password(passwordEncoder.encode(userPassword))
                .roles(Set.of(role))
                .isActive(true)
                .emailVerified(true)
                .build();
        userRepository.save(user);

        log.info("========================================");
        log.info("   DEMO USER ACCOUNT CREATED");
        log.info("   Username: {}", userUsername);
        log.info("   Email: {}", userEmail);
        log.info("   Password: {} (change it after first login)", "********");
        log.info("========================================");
    }
}
