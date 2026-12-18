package com.auth.service;

import org.springframework.beans.BeanUtils;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.auth.dto.APIResponseDto;
import com.auth.dto.UpdatePasswordDto;
import com.auth.dto.UserDto;
import com.auth.entity.User;
import com.auth.repository.UserRepository;


@Service
public class AuthService {

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }


    public APIResponseDto<String> register(UserDto dto) {

        if(userRepository.existsByUsername(dto.getUsername())) {
            APIResponseDto<String> response = new APIResponseDto<>();
            response.setMessage("Registration Failed");
            response.setStatus(500);
            response.setData("User with username exists");
            return response;
        }
        if(userRepository.existsByEmail(dto.getEmail())) {
            APIResponseDto<String> response = new APIResponseDto<>();
            response.setMessage("Registration Failed");
            response.setStatus(500);
            response.setData("User with Email Id exists");
            return response;
        }

        User user = new User();
        BeanUtils.copyProperties(dto, user);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));

        userRepository.save(user);

        APIResponseDto<String> response = new APIResponseDto<>();
        response.setMessage("Registration Done");
        response.setStatus(201);
        response.setData("User is registered");

        return response;


    }


    public APIResponseDto<String> setNewPassword(UpdatePasswordDto updatePasswordDto) {
        if(!userRepository.existsByUsername(updatePasswordDto.getUsername())) {
            APIResponseDto<String> response = new APIResponseDto<>();
            response.setMessage("Failed");
            response.setStatus(500);
            response.setData("User with username does not exists");
            return response;
        }
        if(!userRepository.existsByEmail(updatePasswordDto.getEmail())) {
            APIResponseDto<String> response = new APIResponseDto<>();
            response.setMessage("Failed");
            response.setStatus(500);
            response.setData("User with Email Id does not exists");
            return response;
        }

        User user = userRepository.findByEmail(updatePasswordDto.getEmail());

        if(BCrypt.checkpw(updatePasswordDto.getOldPassword(), user.getPassword())) {
            user.setPassword(updatePasswordDto.getNewPassword());
            userRepository.save(user);
            APIResponseDto<String> response = new APIResponseDto<>();
            response.setMessage("Done");
            response.setStatus(200);
            response.setData("User password is updated");
            return response;
        }

        return null;


    }

}
