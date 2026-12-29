package com.dawn.identity.dto.response;

public record NotificationPreferenceDto(
        boolean marketingEmail,
        boolean promoPush,
        boolean bookingReminder
) {
}
