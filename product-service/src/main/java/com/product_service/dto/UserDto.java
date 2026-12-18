package com.product_service.dto;


import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class UserDto {

    private long id;

    private String name;

    private String username;

    private String email;

    private String password;

    private String role;


}
