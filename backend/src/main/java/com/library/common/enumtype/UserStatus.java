package com.library.common.enumtype;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

public enum UserStatus {
    ACTIVE("active"),
    LOCKED("locked");

    private final String dbValue;

    UserStatus(String dbValue) { this.dbValue = dbValue; }

    public String dbValue() { return dbValue; }

    public static UserStatus fromDbValue(String value) {
        if (value == null) return null;
        for (UserStatus s : values()) {
            if (s.dbValue.equals(value)) return s;
        }
        throw new IllegalArgumentException("Unknown UserStatus: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<UserStatus, String> {
        @Override public String convertToDatabaseColumn(UserStatus attr) { return attr == null ? null : attr.dbValue(); }
        @Override public UserStatus convertToEntityAttribute(String dbData) { return fromDbValue(dbData); }
    }
}
