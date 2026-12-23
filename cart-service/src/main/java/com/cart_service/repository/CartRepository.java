package com.cart_service.repository;

import com.cart_service.entity.Cart;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {
    @org.springframework.data.jpa.repository.Query("select c from Cart c left join fetch c.items where c.uuid = :uuid")
    Optional<Cart> fetchForMerge(@org.springframework.data.repository.query.Param("uuid") String uuid);

    Optional<Cart> findByUuid(String uuid);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select c from Cart c where c.uuid = :uuid")
    Optional<Cart> lockByUuid(@org.springframework.data.repository.query.Param("uuid") String uuid);
}