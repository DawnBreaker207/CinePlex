package com.dawn.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

public record SelfDeleteRequest(@NotBlank String password) {
}
