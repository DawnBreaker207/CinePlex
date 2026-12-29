package com.dawn.identity.service;

import com.dawn.identity.dto.response.NotificationPreferenceDto;

public interface AccountPrivacyService {
    NotificationPreferenceDto getNotificationPreferences(Long userId);

    NotificationPreferenceDto updateNotificationPreferences(Long userId, NotificationPreferenceDto dto);

    void acceptTerms(Long userId, String version);

    void deleteAndAnonymizeAccount(Long userId, String password);
}
