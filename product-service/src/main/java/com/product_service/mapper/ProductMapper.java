package com.product_service.mapper;

import com.product_service.dto.ProductDto;
import com.product_service.entity.Products;
import org.modelmapper.ModelMapper;

public class ProductMapper {
        private static final ModelMapper mapper = new ModelMapper();
        public static ProductDto convertToProductDto(Products product) {
            return mapper.map(product, ProductDto.class);
        }
    }

