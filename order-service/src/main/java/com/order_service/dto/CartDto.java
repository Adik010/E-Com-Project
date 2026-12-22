package com.order_service.dto;

import lombok.*;

import java.util.List;


@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor

public class CartDto {
    private String uuid;
    private long version;
    private String currency;
    private Long userId;
    private List<CartItemDto> items;
}
