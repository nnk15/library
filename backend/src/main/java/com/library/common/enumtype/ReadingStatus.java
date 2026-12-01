package com.library.common.enumtype;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

public enum ReadingStatus {
    ONGOING("ongoing"),
    COMPLETED("completed"),
    HIATUS("hiatus");

    private final String dbValue;

    ReadingStatus(String dbValue) { this.dbValue = dbValue; }

    public String dbValue() { return dbValue; }

    public static ReadingStatus fromDbValue(String value) {
        if (value == null) return null;
        for (ReadingStatus s : values()) {
            if (s.dbValue.equals(value)) return s;
        }
        throw new IllegalArgumentException("Unknown ReadingStatus: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<ReadingStatus, String> {
        @Override public String convertToDatabaseColumn(ReadingStatus attr) { return attr == null ? null : attr.dbValue(); }
        @Override public ReadingStatus convertToEntityAttribute(String dbData) { return fromDbValue(dbData); }
    }
}
