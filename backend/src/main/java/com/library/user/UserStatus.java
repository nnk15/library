package com.library.user;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Locale;

public enum UserStatus {
    ACTIVE("active"),
    LOCKED("locked");

    private final String dbValue;

    UserStatus(String dbValue) {
        this.dbValue = dbValue;
    }

    public String getDbValue() {
        return dbValue;
    }

    public static UserStatus fromDbValue(String value) {
        if (value == null) return null;
        String lower = value.toLowerCase(Locale.ROOT);
        for (UserStatus s : values()) {
            if (s.dbValue.equals(lower)) return s;
        }
        throw new IllegalArgumentException("Unknown UserStatus: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<UserStatus, String> {
        @Override
        public String convertToDatabaseColumn(UserStatus attribute) {
            return attribute == null ? null : attribute.getDbValue();
        }

        @Override
        public UserStatus convertToEntityAttribute(String dbData) {
            return fromDbValue(dbData);
        }
    }
}
