package com.notification_service.dto;


import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class SmsRequest {
    private String to;
    private String message;
}
