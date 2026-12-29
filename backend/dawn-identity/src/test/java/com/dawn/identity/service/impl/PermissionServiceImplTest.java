package com.dawn.identity.service.impl;

import com.dawn.common.core.constant.PermissionKey;
import com.dawn.common.core.constant.URole;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.identity.model.AdminPermission;
import com.dawn.identity.model.Role;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.AdminPermissionRepository;
import com.dawn.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PermissionServiceImplTest {

    @Mock AdminPermissionRepository adminPermissionRepository;
    @Mock UserRepository userRepository;
    @InjectMocks PermissionServiceImpl service;

    @Test
    void checksGrantRevokeAndOwnerGuard() {
        Role ownerRole = new Role();
        ownerRole.setName(URole.OWNER);
        User owner = new User();
        owner.setId(1L);
        owner.setRoles(Set.of(ownerRole));

        User staff = new User();
        staff.setId(2L);
        staff.setRoles(Set.of());

        PermissionKey key = PermissionKey.values()[0];
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(adminPermissionRepository.existsByUserIdAndPermissionKey(2L, key)).thenReturn(false);

        assertThat(service.hasPermission(null, key)).isFalse();
        assertThat(service.isOwner(null)).isFalse();
        assertThat(service.isOwner(1L)).isTrue();
        assertThat(service.isOwner(2L)).isFalse();

        service.grantPermission(1L, 2L, key);
        verify(adminPermissionRepository).save(any(AdminPermission.class));

        when(adminPermissionRepository.findByUserId(2L))
                .thenReturn(List.of(AdminPermission.builder().userId(2L).permissionKey(key).build()));
        assertThat(service.listPermissions(2L)).containsExactly(key);

        service.revokePermission(1L, 2L, key);
        verify(adminPermissionRepository).delete(any(AdminPermission.class));

        assertThatThrownBy(() -> service.grantPermission(2L, 2L, key))
                .isInstanceOf(PermissionDeniedException.class);
    }
}
