package com.library.common.enumtype;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

public enum UserRole {
    READER("reader"),
    ADMIN("admin");

    private final String dbValue;

    UserRole(String dbValue) { this.dbValue = dbValue; }

    public String dbValue() { return dbValue; }

    public static UserRole fromDbValue(String value) {
        if (value == null) return null;
        for (UserRole r : values()) {
            if (r.dbValue.equals(value)) return r;
        }
        throw new IllegalArgumentException("Unknown UserRole: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<UserRole, String> {
        @Override public String convertToDatabaseColumn(UserRole attr) { return attr == null ? null : attr.dbValue(); }
        @Override public UserRole convertToEntityAttribute(String dbData) { return fromDbValue(dbData); }
    }
}
