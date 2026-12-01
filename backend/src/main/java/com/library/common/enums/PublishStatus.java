package com.library.common.enums;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Locale;

public enum PublishStatus {
    DRAFT("draft"),
    PUBLISHED("published"),
    HIDDEN("hidden");

    private final String dbValue;

    PublishStatus(String dbValue) {
        this.dbValue = dbValue;
    }

    public String getDbValue() {
        return dbValue;
    }

    public static PublishStatus fromDbValue(String value) {
        if (value == null) return null;
        String lower = value.toLowerCase(Locale.ROOT);
        for (PublishStatus s : values()) {
            if (s.dbValue.equals(lower)) return s;
        }
        throw new IllegalArgumentException("Unknown PublishStatus: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<PublishStatus, String> {
        @Override
        public String convertToDatabaseColumn(PublishStatus attribute) {
            return attribute == null ? null : attribute.getDbValue();
        }

        @Override
        public PublishStatus convertToEntityAttribute(String dbData) {
            return fromDbValue(dbData);
        }
    }
}
