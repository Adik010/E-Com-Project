package com.order_service.repository;

import com.order_service.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {
    java.util.Optional<Order> findByUserIdAndRequestKey(Long userId,String requestKey);
    java.util.List<Order> findTop100ByOrderStatusAndSessionIdIsNullAndCreatedAtBefore(String state,java.time.Instant cutoff);
    java.util.List<Order> findTop100ByOrderStatusInAndCreatedAtBefore(java.util.List<String> states, java.time.Instant cutoff);

}