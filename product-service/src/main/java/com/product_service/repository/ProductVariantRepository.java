package com.product_service.repository;

import com.product_service.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {
    boolean existsBySku(String sku);
    Optional<ProductVariant> findBySku(String sku);
    List<ProductVariant> findByBrand_Id(Integer brandId);

    @Query("select v from ProductVariant v join fetch v.brand b join fetch b.products p " +
           "where p.id = :productId and v.active = true order by v.id")
    List<ProductVariant> findActiveByProductId(@Param("productId") Integer productId);
}
