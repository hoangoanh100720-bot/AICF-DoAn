package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.aicf.mobile.domain.DiningTable;

public interface DiningTableRepository extends JpaRepository<DiningTable, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
