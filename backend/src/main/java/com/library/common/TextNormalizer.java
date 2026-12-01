package com.library.common;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Chuẩn hóa chuỗi tìm kiếm và tạo slug tiếng Việt không dấu (VI/EN).
 */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    public static String normalizeSearch(String input) {
        if (input == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "");
        return decomposed
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .toLowerCase(Locale.ROOT)
            .replaceAll("\\s+", " ")
            .strip();
    }

    public static String toSlug(String input) {
        String normalized = normalizeSearch(input);
        return normalized
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-+|-+$", "");
    }
}
