package com.product_service.controller;

import com.product_service.dto.APIResponseDto;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import java.sql.SQLException;

@RestControllerAdvice(assignableTypes = ProductVariantController.class)
public class ProductVariantExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<APIResponseDto<Void>> handleStatus(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode())
                .body(new APIResponseDto<>(ex.getReason(), ex.getStatusCode().value(), null));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<APIResponseDto<Void>> handleIntegrity(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getErrorCode() == 1062
                    && sql.getMessage() != null
                    && sql.getMessage().contains("uk_product_variant_sku")) {
                return ResponseEntity.status(409)
                        .body(new APIResponseDto<>("SKU already exists", 409, null));
            }
        }
        return ResponseEntity.internalServerError()
                .body(new APIResponseDto<>("Unable to persist variant", 500, null));
    }
}
