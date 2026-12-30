package com.dawn.identity.config;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.infra.security.SecurityPolicy;
import com.dawn.identity.model.Role;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component("roleSecurity")
@RequiredArgsConstructor
public class UserRoleSecurity {

    private final UserRepository userRepository;
    private final SecurityPolicy securityPolicy;

    public boolean canUpdate(Long userId, Authentication auth) {
        if (!securityPolicy.isEnabled()) return true;
        String currentUsername = auth.getName();
        User currentUser = userRepository
                .findByUsername(currentUsername)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.CAN_NOT_FIND_USER_BY_USERNAME.format()));

        if (currentUser == null) return false;

        if (currentUser.getId().equals(userId)) {
            throw new PermissionDeniedException(ErrorCode.USER_CANNOT_UPDATE_SELF);
        }

        User targetUser = userRepository.findById(userId).orElse(null);
        if (targetUser == null) return false;


        int currentUserRole = getMaxRole(currentUser.getRoles());
        int targetUserRole = getMaxRole(targetUser.getRoles());

        if (currentUserRole <= targetUserRole) {
            throw new PermissionDeniedException(ErrorCode.PERMISSION_NOT_ENOUGH);
        }
        ;
        return true;
    }

    public boolean canUpdateProfile(Long userId, Authentication auth) {
        if (!securityPolicy.isEnabled()) return true;
        String currentUsername = auth.getName();
        User currentUser = userRepository
                .findByUsername(currentUsername)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.CAN_NOT_FIND_USER_BY_USERNAME.format()));

        if (!currentUser.getId().equals(userId)) {
            throw new PermissionDeniedException(ErrorCode.PERMISSION_NOT_ENOUGH);
        }
        return true;
    }

    public boolean canView(Long userId, Authentication auth) {
        if (!securityPolicy.isEnabled()) return true;
        User currentUser = findCurrentUser(auth);
        if (hasElevatedRole(auth)) return true;
        return currentUser.getId().equals(userId);
    }

    public boolean canViewEmail(String email, Authentication auth) {
        if (!securityPolicy.isEnabled()) return true;
        User currentUser = findCurrentUser(auth);
        if (hasElevatedRole(auth)) return true;
        return userRepository.findByEmail(email)
                .map(target -> target.getId().equals(currentUser.getId()))
                .orElse(false);
    }

    private User findCurrentUser(Authentication auth) {
        return userRepository
                .findByUsername(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException(
                        ErrorCode.CAN_NOT_FIND_USER_BY_USERNAME.format()));
    }

    private boolean hasElevatedRole(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .anyMatch(role -> "ROLE_ADMIN".equals(role) || "ROLE_OWNER".equals(role));
    }

    private int getMaxRole(Set<Role> roles) {
        return roles
                .stream()
                .map(role -> role
                        .getName()
                        .getLevel())
                .max(Integer::compare)
                .orElse(0);
    }
}
