package com.library.security;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Enforces MVP password policy (BR-02, Architecture v1.3 §5.1):
 * - Length 8 to 128 characters
 * - Blocks common weak/leaked passwords, repeated single-character passwords, and email reuse
 * Note: MVP intentionally retains 8-128 chars per SRS v1.2 BR-02 (does not claim full NIST 800-63B-4 15-char length).
 */
@Component
public class PasswordPolicyValidator {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> WEAK_PASSWORDS = Set.of(
        "12345678", "123456789", "1234567890", "0123456789", "987654321", "87654321",
        "password", "password1", "password123", "passw0rd", "p@ssword", "p@ssw0rd",
        "qwerty123", "qwertyui", "qwertyuiop", "asdfghjk", "asdfghjkl", "zxcvbnm1",
        "11111111", "00000000", "22222222", "66666666", "88888888", "99999999",
        "admin123", "admin1234", "administrator", "root1234", "letmein1", "welcome1",
        "iloveyou", "abc12345", "abcdef12", "abcdefgh", "1q2w3e4r", "1qaz2wsx",
        "matkhau1", "matkhau123", "thuvien123", "library123", "changeme", "default1"
    );

    public List<String> validate(String password, String email) {
        List<String> errors = new ArrayList<>();
        if (password == null || password.isEmpty()) {
            errors.add("Mật khẩu không được để trống.");
            return errors;
        }
        if (password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            errors.add("Mật khẩu phải từ 8 đến 128 ký tự.");
            return errors;
        }
        if (password.isBlank()) {
            errors.add("Mật khẩu không được chỉ gồm khoảng trắng.");
            return errors;
        }

        String lower = password.toLowerCase(Locale.ROOT).trim();
        if (WEAK_PASSWORDS.contains(lower) || isSingleRepeatedChar(password)) {
            errors.add("Mật khẩu quá phổ biến hoặc dễ đoán. Vui lòng chọn mật khẩu mạnh hơn.");
            return errors;
        }

        if (email != null && !email.isBlank()) {
            String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
            if (lower.equals(normalizedEmail)) {
                errors.add("Mật khẩu không được trùng với địa chỉ email.");
                return errors;
            }
            int atIndex = normalizedEmail.indexOf('@');
            if (atIndex >= 4) {
                String localPart = normalizedEmail.substring(0, atIndex);
                if (lower.equals(localPart)) {
                    errors.add("Mật khẩu không được trùng với phần tên email.");
                }
            }
        }
        return errors;
    }

    private boolean isSingleRepeatedChar(String s) {
        char first = s.charAt(0);
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) != first) {
                return false;
            }
        }
        return true;
    }
}
