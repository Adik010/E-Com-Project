package com.product_service.service;

import com.product_service.dto.ProductDto;

import java.util.*;

public interface ProductService {
    List<ProductDto> searchProducts(String keyword);
}
