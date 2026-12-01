package com.library.common.enums;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Locale;

public enum ReadingStatus {
    ONGOING("ongoing"),
    COMPLETED("completed"),
    HIATUS("hiatus");

    private final String dbValue;

    ReadingStatus(String dbValue) {
        this.dbValue = dbValue;
    }

    public String getDbValue() {
        return dbValue;
    }

    public static ReadingStatus fromDbValue(String value) {
        if (value == null) return null;
        String lower = value.toLowerCase(Locale.ROOT);
        for (ReadingStatus s : values()) {
            if (s.dbValue.equals(lower)) return s;
        }
        throw new IllegalArgumentException("Unknown ReadingStatus: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<ReadingStatus, String> {
        @Override
        public String convertToDatabaseColumn(ReadingStatus attribute) {
            return attribute == null ? null : attribute.getDbValue();
        }

        @Override
        public ReadingStatus convertToEntityAttribute(String dbData) {
            return fromDbValue(dbData);
        }
    }
}
