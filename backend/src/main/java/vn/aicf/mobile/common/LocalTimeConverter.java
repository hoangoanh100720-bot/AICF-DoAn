package vn.aicf.mobile.common;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Chuyển LocalTime (Java) <-> TEXT 'HH:mm' (SQLite) cho giờ bắt đầu / kết thúc ca trong lịch làm việc.
 * Lưu 'HH:mm' (không giây) thì '07:00' < '13:30' so theo chữ cũng đúng thứ tự giờ.            [Khối 10 - TV4]
 */
@Converter(autoApply = true)
public class LocalTimeConverter implements AttributeConverter<LocalTime, String> {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    @Override
    public String convertToDatabaseColumn(LocalTime value) {
        return value == null ? null : value.format(HM);
    }

    @Override
    public LocalTime convertToEntityAttribute(String text) {
        return text == null || text.isBlank() ? null : LocalTime.parse(text.trim().substring(0, 5), HM);
    }
}
