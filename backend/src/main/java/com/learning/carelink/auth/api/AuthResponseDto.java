package com.learning.carelink.auth.api;
import com.learning.carelink.account.domain.Role;

import lombok.*;
@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthResponseDto {
    private String emailNotification;
    private String token;
    private String email;
    private Role role;
    private String mfaChallenge;
    private String mfaSetupKey;
    private java.util.List<String> recoveryCodes;
}
