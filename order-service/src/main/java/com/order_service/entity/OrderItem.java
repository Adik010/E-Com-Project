package com.order_service.entity;

import jakarta.persistence.*;
import lombok.*;


import java.math.BigDecimal;


@Entity
@Table(name = "order_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long variantId;
    private Long productId;
    private Long brandId;
    private Integer quantity;
    private BigDecimal price;


    @ManyToOne
    @JoinColumn(name = "order_id")
    private Order order;

}