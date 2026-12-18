package com.payment_service.dto;


import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class OrderEvent {
    private long orderId;
    private String email;
    private String mobile;
    private String status;
}
