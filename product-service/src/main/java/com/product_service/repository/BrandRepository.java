package com.product_service.repository;

import com.product_service.entity.Brand;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrandRepository extends JpaRepository<Brand, Integer> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select b from Brand b where b.id = :id")
    java.util.Optional<Brand> lockById(@org.springframework.data.repository.query.Param("id") Integer id);
}