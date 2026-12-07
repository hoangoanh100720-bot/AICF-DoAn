package vn.aicf.mobile.common;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Converter(autoApply = true)
public class LocalDateTimeConverter implements AttributeConverter<LocalDateTime, String> {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public String convertToDatabaseColumn(LocalDateTime value) {
        return value == null ? null : value.format(FORMAT);
    }

    @Override
    public LocalDateTime convertToEntityAttribute(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String s = text.trim().replace('T', ' ');
        if (s.length() > 19) {
            s = s.substring(0, 19);
        }
        if (s.length() == 10) {
            s = s + " 00:00:00";
        }
        return LocalDateTime.parse(s, FORMAT);
    }
}
