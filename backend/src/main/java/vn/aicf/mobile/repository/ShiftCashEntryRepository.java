package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.ShiftCashEntry;

import java.util.List;

/** Truy vấn bảng SHIFT_CASH_ENTRIES (thu thêm / chi ra trong ca).                          [Khối 9 - TV2] */
public interface ShiftCashEntryRepository extends JpaRepository<ShiftCashEntry, Long> {

    /** Các lần thu / chi của 1 ca, cũ trước. */
    @Query("SELECT e FROM ShiftCashEntry e WHERE e.shift.id = :shiftId ORDER BY e.id")
    List<ShiftCashEntry> entriesOf(@Param("shiftId") Long shiftId);

    /** Tổng thu thêm (IN) hoặc chi ra (OUT) của 1 ca. COALESCE: ca chưa có lần nào thì SUM = NULL -> 0. */
    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM ShiftCashEntry e WHERE e.shift.id = :shiftId AND e.type = :type")
    long sumEntries(@Param("shiftId") Long shiftId, @Param("type") ShiftCashEntry.Type type);
}
