package com.product_service.dto;


import lombok.*;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class APIResponseDto<T> {
    private String message;
    private int status;
    private T data;
}

