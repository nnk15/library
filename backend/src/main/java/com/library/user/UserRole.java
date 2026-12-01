package com.library.user;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Locale;

public enum UserRole {
    READER("reader"),
    ADMIN("admin");

    private final String dbValue;

    UserRole(String dbValue) {
        this.dbValue = dbValue;
    }

    public String getDbValue() {
        return dbValue;
    }

    public static UserRole fromDbValue(String value) {
        if (value == null) return null;
        String lower = value.toLowerCase(Locale.ROOT);
        for (UserRole r : values()) {
            if (r.dbValue.equals(lower)) return r;
        }
        throw new IllegalArgumentException("Unknown UserRole: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<UserRole, String> {
        @Override
        public String convertToDatabaseColumn(UserRole attribute) {
            return attribute == null ? null : attribute.getDbValue();
        }

        @Override
        public UserRole convertToEntityAttribute(String dbData) {
            return fromDbValue(dbData);
        }
    }
}
