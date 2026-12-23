package com.cart_service.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;



@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "cart_items", uniqueConstraints=@jakarta.persistence.UniqueConstraint(columnNames={"cart_id","variant_id"}))
public class CartItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @jakarta.persistence.Column(name="variant_id")
    private Long variantId;
    private Long productId;
    private Long brandId;
    private Integer quantity;
    private BigDecimal price;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne
    @JoinColumn(name = "cart_id")
    private Cart cart;
}
