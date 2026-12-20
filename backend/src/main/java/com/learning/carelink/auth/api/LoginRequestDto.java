package com.learning.carelink.auth.api;
import lombok.*;
import jakarta.validation.constraints.NotBlank;
@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequestDto {
    @NotBlank(message ="Email is required")
    @jakarta.validation.constraints.Email
    @jakarta.validation.constraints.Size(max=254)
    private String email;
    @NotBlank(message ="password is required")
    @jakarta.validation.constraints.Size(max=72)
    private String password;
}
