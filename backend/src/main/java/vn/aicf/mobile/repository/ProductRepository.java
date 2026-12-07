package vn.aicf.mobile.repository;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.Product;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @Override
    @EntityGraph(attributePaths = "category")
    List<Product> findAll(Sort sort);

    @Query("""
            SELECT p FROM Product p JOIN FETCH p.category c
            WHERE (:categoryId IS NULL OR c.id = :categoryId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE CONCAT('%', :keyword, '%'))
              AND (:onlyAvailable = FALSE OR p.available = TRUE)
            ORDER BY c.sortOrder, p.name
            """)
    List<Product> search(@Param("categoryId") Long categoryId,
                         @Param("keyword") String keyword,
                         @Param("onlyAvailable") boolean onlyAvailable);

    long countByCategoryId(Long categoryId);
}
