package com.dawn.identity.api;

import com.dawn.common.core.constant.PermissionKey;
import com.dawn.identity.dto.response.UserResponse;

import java.util.List;

public interface IdentityModuleApi {

    UserResponse findUserById(Long id);

    List<UserResponse> findUsersByIds(List<Long> ids);

    boolean hasPermission(Long userId, PermissionKey key);

    boolean isOwner(Long userId);

    List<UserResponse> searchUsers(String keyword);
}