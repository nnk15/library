package com.library.common.enumtype;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

public enum BookLanguage {
    VI("vi"),
    EN("en");

    private final String dbValue;

    BookLanguage(String dbValue) { this.dbValue = dbValue; }

    public String dbValue() { return dbValue; }

    public static BookLanguage fromDbValue(String value) {
        if (value == null) return null;
        for (BookLanguage l : values()) {
            if (l.dbValue.equals(value)) return l;
        }
        throw new IllegalArgumentException("Unknown BookLanguage: " + value);
    }

    @Converter(autoApply = true)
    public static class JpaConverter implements AttributeConverter<BookLanguage, String> {
        @Override public String convertToDatabaseColumn(BookLanguage attr) { return attr == null ? null : attr.dbValue(); }
        @Override public BookLanguage convertToEntityAttribute(String dbData) { return fromDbValue(dbData); }
    }
}
