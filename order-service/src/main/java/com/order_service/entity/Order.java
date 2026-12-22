package com.order_service.entity;


import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders",uniqueConstraints=@UniqueConstraint(columnNames={"user_id","request_key"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    @Version private long version;
    @Column(name="request_key",length=100) private String requestKey;
    @Column(unique=true) private String snapshot;
    private String currency;
    private String email;
    private java.time.Instant createdAt;
    private String sessionId;
    private String cartUuid;
    private String orderStatus;
    private BigDecimal totalAmount;

    @OneToMany(mappedBy = "order",
            cascade = CascadeType.ALL,
            orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

}

