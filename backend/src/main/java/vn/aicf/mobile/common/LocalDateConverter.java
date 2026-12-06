package vn.aicf.mobile.common;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalDate;

/**
 * Chuyển LocalDate (Java) <-> TEXT 'yyyy-MM-dd' (SQLite), cùng lý do với {@link LocalDateTimeConverter}:
 * SQLite không có kiểu ngày, lưu chữ theo định dạng ISO thì đọc được bằng mắt và so sánh theo chữ đúng thứ tự ngày.
 * Dùng cho cột work_date (chấm công, lịch ca) và from_date / to_date (đơn xin nghỉ).          [Khối 10 - TV4]
 */
@Converter(autoApply = true)
public class LocalDateConverter implements AttributeConverter<LocalDate, String> {

    @Override
    public String convertToDatabaseColumn(LocalDate value) {
        return value == null ? null : value.toString();          // 2026-12-05
    }

    @Override
    public LocalDate convertToEntityAttribute(String text) {
        return text == null || text.isBlank() ? null : LocalDate.parse(text.trim().substring(0, 10));
    }
}
