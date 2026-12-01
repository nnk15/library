package com.library.common.enumtype;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

public enum PublishStatus {
    DRAFT("draft"),
    PUBLISHED("published"),
    HIDDEN("hidden");

    private final String dbValue;

    PublishStatus(String dbValue) { this.dbValue = dbValue; }

    public String dbValue() { return dbValue; }

    public static PublishStatus fromDbValue(String value) {
        if (value == null) return null;
        for (PublishStatus s : values()) {
            if (s.dbValue.equals(value)) return s;
        }
        throw new IllegalArgumentException("Unknown PublishStatus: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<PublishStatus, String> {
        @Override public String convertToDatabaseColumn(PublishStatus attr) { return attr == null ? null : attr.dbValue(); }
        @Override public PublishStatus convertToEntityAttribute(String dbData) { return fromDbValue(dbData); }
    }
}
