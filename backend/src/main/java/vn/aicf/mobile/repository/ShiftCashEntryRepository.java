package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.ShiftCashEntry;

import java.util.List;

public interface ShiftCashEntryRepository extends JpaRepository<ShiftCashEntry, Long> {

    @Query("SELECT e FROM ShiftCashEntry e WHERE e.shift.id = :shiftId ORDER BY e.id")
    List<ShiftCashEntry> entriesOf(@Param("shiftId") Long shiftId);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM ShiftCashEntry e WHERE e.shift.id = :shiftId AND e.type = :type")
    long sumEntries(@Param("shiftId") Long shiftId, @Param("type") ShiftCashEntry.Type type);
}
