package com.product_service.service;

import com.product_service.entity.Brand;
import com.product_service.entity.Image;
import com.product_service.repository.BrandRepository;
import com.product_service.repository.ImageRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import java.io.IOException;

@Service
public class S3ServiceImpl implements S3Service {

    private final S3Client s3Client;
    private final BrandRepository brandRepository;
    private final ImageRepository imageRepository;


    public S3ServiceImpl(S3Client s3Client, BrandRepository brandRepository, ImageRepository imageRepository) {
        this.s3Client = s3Client;
        this.brandRepository = brandRepository;
        this.imageRepository = imageRepository;
    }

    @Value("${aws.region}")
    private String region;

    @Value("${aws.bucket-name}")
    private String bucketName;

    @Override
    @org.springframework.transaction.annotation.Transactional(rollbackFor = IOException.class)
    public String uploadFile(MultipartFile file, int brandId) throws IOException {

        Brand brand = brandRepository.lockById(brandId).orElseThrow(() ->
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Brand not found"));
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Image must be between 1 byte and 5 MB");
        byte[] bytes = file.getBytes();
        boolean png = bytes.length >= 8 && java.util.Arrays.equals(java.util.Arrays.copyOf(bytes, 8),
                new byte[]{(byte)137,80,78,71,13,10,26,10});
        boolean jpeg = bytes.length >= 3 && bytes[0] == (byte)255 && bytes[1] == (byte)216 && bytes[2] == (byte)255;
        if (!(png && "image/png".equals(file.getContentType())) && !(jpeg && "image/jpeg".equals(file.getContentType())))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only PNG and JPEG supported");
        if (imageRepository.countByBrand_Id(brandId) >= 5)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Maximum five images per brand");
        String fileName = java.util.UUID.randomUUID() + (png ? ".png" : ".jpg");

        PutObjectRequest request =
                PutObjectRequest.builder()
                        .bucket(bucketName)
                        .key(fileName)
                        .contentType(file.getContentType())
                        .build();

        s3Client.putObject(
                request,
                RequestBody.fromBytes(bytes)
        );

        String url = String.format(
                "https://%s.s3.%s.amazonaws.com/%s",
                bucketName,
                region,
                fileName
        );

        Image image = new Image();
        image.setBrand(brand);
        image.setUrl(url);
        try {
            imageRepository.saveAndFlush(image);
        } catch (RuntimeException ex) {
            try {
                s3Client.deleteObject(b -> b.bucket(bucketName).key(fileName));
            } catch (RuntimeException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }

        return url;
    }
}


