package com.learning.carelink.common.security;

import java.util.Locale;
import java.util.Set;

public final class PasswordPolicy {
    private static final Set<String> COMMON=Set.of("password1234","password12345","123456789012","qwertyuiop12",
            "letmein12345","admin12345678","welcome12345","1234567890","passwordpassword","qwerty123456",
            "iloveyou1234","111111111111","123456789123","abc123abc123","changeme1234","carelink1234");
    private PasswordPolicy() {}
    public static void check(String password) {
        if (password==null || COMMON.contains(password.toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Choose a less common password.");
    }
}
