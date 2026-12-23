package com.product_service.repository;

import com.product_service.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {
    @Query("select v from ProductVariant v join fetch v.brand b join fetch b.products where v.id in :ids")
    List<ProductVariant> batch(@Param("ids") java.util.Collection<Long> ids);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from ProductVariant v where v.id = :id")
    java.util.Optional<ProductVariant> lock(@Param("id") Long id);

    boolean existsBySku(String sku);
    Optional<ProductVariant> findBySku(String sku);
    List<ProductVariant> findByBrand_Id(Integer brandId);

    @Query("select v from ProductVariant v join fetch v.brand b join fetch b.products p " +
           "where p.id = :productId and v.active = true order by v.id")
    List<ProductVariant> findActiveByProductId(@Param("productId") Integer productId);
}
