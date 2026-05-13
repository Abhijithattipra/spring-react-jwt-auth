package com.authapp.util;

public final class PasswordValidator {

    private static final String PASSWORD_PATTERN =
            "^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!])(?=\\S+$).{8,}$";

    private PasswordValidator() {
    }

    public static void validate(String password) {
        if (password == null || !password.matches(PASSWORD_PATTERN)) {
            throw new IllegalArgumentException(
                    "Password must be at least 8 characters and contain: " +
                            "uppercase letter, lowercase letter, number, and special character (@#$%^&+=!)"
            );
        }
    }
}
