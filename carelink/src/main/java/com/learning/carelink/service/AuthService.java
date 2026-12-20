package com.learning.carelink.service;
import com.learning.carelink.dto.AuthResponseDto;
import com.learning.carelink.dto.LoginRequestDto;
public interface AuthService {
    AuthResponseDto login(LoginRequestDto dto);
}
