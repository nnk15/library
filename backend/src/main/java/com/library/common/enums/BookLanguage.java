package com.library.common.enums;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Locale;

public enum BookLanguage {
    VI("vi"),
    EN("en");

    private final String dbValue;

    BookLanguage(String dbValue) {
        this.dbValue = dbValue;
    }

    public String getDbValue() {
        return dbValue;
    }

    public static BookLanguage fromDbValue(String value) {
        if (value == null) return null;
        String lower = value.toLowerCase(Locale.ROOT);
        for (BookLanguage l : values()) {
            if (l.dbValue.equals(lower)) return l;
        }
        throw new IllegalArgumentException("Unknown BookLanguage: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<BookLanguage, String> {
        @Override
        public String convertToDatabaseColumn(BookLanguage attribute) {
            return attribute == null ? null : attribute.getDbValue();
        }

        @Override
        public BookLanguage convertToEntityAttribute(String dbData) {
            return fromDbValue(dbData);
        }
    }
}
