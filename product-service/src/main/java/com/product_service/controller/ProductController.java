package com.product_service.controller;


import com.product_service.dto.APIResponseDto;
import com.product_service.dto.CategoryDto;
import com.product_service.dto.ProductDto;
import com.product_service.service.CategoryService;
import com.product_service.service.ProductService;
import com.product_service.service.S3Service;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/product")
public class ProductController {

    private final ProductService productService;
    private final CategoryService categoryService;
    private final S3Service s3Service;

    public ProductController(CategoryService categoryService, ProductService productService, S3Service s3Service) {
        this.categoryService = categoryService;
        this.productService = productService;
        this.s3Service = s3Service;
    }

    // Just for testing
    @PostMapping("/add")
    public ResponseEntity<APIResponseDto<String>> addProduct(){
            APIResponseDto<String> response = new APIResponseDto<>();
            response.setMessage("Added");
            response.setStatus(201);
            response.setData("Product is successfully added");
            return new ResponseEntity<>(response, HttpStatus.CREATED);
    }



    @GetMapping("/list/categories")
    public ResponseEntity<APIResponseDto<List<CategoryDto>>> getAllCategories() {
        List<CategoryDto> categoriesDto = categoryService.findAll();
        APIResponseDto<List<CategoryDto>> response = new APIResponseDto<>();
        if (categoriesDto != null) {
            response.setMessage("All Categories data is fetched successfully");
            response.setStatus(200);
            response.setData(categoriesDto);
            return new ResponseEntity<>(response, HttpStatus.OK);
        }
        response.setMessage("No categories data found");
        response.setStatus(500);
        response.setData(null);
        return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @GetMapping("/list/search")
    public ResponseEntity<APIResponseDto<List<ProductDto>>> searchProducts(@RequestParam String keyword) {
        List<ProductDto> productDtos = productService.searchProducts(keyword);
        APIResponseDto<List<ProductDto>> response = new APIResponseDto<>();
        if (productDtos != null) {
            response.setMessage("All Products data is fetched successfully");
            response.setStatus(200);
            response.setData(productDtos);
            return new ResponseEntity<>(response, HttpStatus.OK);
        }
        response.setMessage("No Products data found");
        response.setStatus(500);
        response.setData(null);
        return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @PostMapping("/upload")
    public ResponseEntity<APIResponseDto<List<String>>> upload(
            @RequestParam("file") MultipartFile[] files,
            @RequestParam ("brandId") int brandId) {

        List<String> imagePaths = new ArrayList<>();

        try {
            for (MultipartFile file : files) {
                String url = s3Service.uploadFile(file,brandId);
                if (url != null) {
                    imagePaths.add(url);
                }
            }
            APIResponseDto<List<String>> response =
                    new APIResponseDto<>(
                            "Images uploaded successfully",
                            200,
                            imagePaths
                    );
            return ResponseEntity.ok(response);

        } catch (org.springframework.web.server.ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(new APIResponseDto<>(e.getReason(), e.getStatusCode().value(), null));
        } catch (Exception e) {
            APIResponseDto<List<String>> response =
                    new APIResponseDto<>(
                            "Upload failed",
                            500,
                            null
                    );

            return ResponseEntity.internalServerError().body(response);
        }
    }
}
