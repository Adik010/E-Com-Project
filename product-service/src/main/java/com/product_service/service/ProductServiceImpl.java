package com.product_service.service;

import com.product_service.dto.ProductDto;
import com.product_service.entity.Products;
import com.product_service.mapper.ProductMapper;
import com.product_service.repository.ProductsRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;


@Service
public class ProductServiceImpl implements ProductService {

    private final ProductsRepository productsRepository;

    public ProductServiceImpl(ProductsRepository productsRepository) {
        this.productsRepository = productsRepository;
    }


    @Override
    public List<ProductDto> searchProducts(String keyword) {
        List<Products> products = productsRepository.searchProducts(keyword);
        List<ProductDto> productDtos = new ArrayList<>();
        for (Products p : products) {
            productDtos.add( ProductMapper.convertToProductDto(p));
        }
        return productDtos;
    }
}
