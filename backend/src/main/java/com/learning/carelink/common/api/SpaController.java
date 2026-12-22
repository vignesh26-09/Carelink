package com.learning.carelink.common.api;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaController {
    @GetMapping({"/signin","/signin/**","/register","/register/**","/doctor/apply","/doctor/approval","/verify-email","/forgot-password","/mfa","/recovery-codes","/hospitals","/hospitals/**","/doctors","/doctors/**","/book/**","/workspace","/workspace/**","/terms","/privacy","/not-found"})
    public String application() {return "forward:/index.html";}
}
