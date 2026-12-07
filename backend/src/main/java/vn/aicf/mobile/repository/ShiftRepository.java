package vn.aicf.mobile.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.aicf.mobile.domain.Shift;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ShiftRepository extends JpaRepository<Shift, Long> {

    Optional<Shift> findFirstByStatus(Shift.Status status);

    List<Shift> findByOrderByIdDesc(Pageable page);

    List<Shift> findByClosedAtGreaterThanEqualAndClosedAtLessThan(LocalDateTime from, LocalDateTime to);
}
