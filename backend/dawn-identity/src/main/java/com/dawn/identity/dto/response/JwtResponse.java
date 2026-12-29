package com.dawn.identity.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class JwtResponse {
    private String accessToken;

    @JsonIgnore
    private String refreshToken;

    private Long userId;

    private String username;

    private String email;

    private Boolean mfaRequired;

    private Boolean mfaSetupRequired;
}
