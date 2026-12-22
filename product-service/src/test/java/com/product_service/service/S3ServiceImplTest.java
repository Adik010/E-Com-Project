package com.product_service.service;
import com.product_service.entity.Brand;
import com.product_service.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class S3ServiceImplTest {
    private S3Client s3;
    private BrandRepository brands;
    private ImageRepository images;
    private S3ServiceImpl service;
    @BeforeEach void setup() {
        s3=mock(S3Client.class); brands=mock(BrandRepository.class); images=mock(ImageRepository.class);
        service=new S3ServiceImpl(s3,brands,images);
        when(brands.lockById(1)).thenReturn(Optional.of(new Brand()));
    }
    @Test void rejectsMissingBrand() {
        var file=new MockMultipartFile("file","x.png","image/png",new byte[]{1});
        assertEquals(404,assertThrows(ResponseStatusException.class,()->service.uploadFile(file,99)).getStatusCode().value());
        verifyNoInteractions(s3,images);
    }
    @Test void rejectsEmptyFile() {
        var file=new MockMultipartFile("file","x.png","image/png",new byte[0]);
        assertEquals(400,assertThrows(ResponseStatusException.class,()->service.uploadFile(file,1)).getStatusCode().value());
        verifyNoInteractions(s3,images);
    }
    @Test void rejectsOversizedFile() {
        var file=new MockMultipartFile("file","x.png","image/png",new byte[5*1024*1024+1]);
        assertEquals(400,assertThrows(ResponseStatusException.class,()->service.uploadFile(file,1)).getStatusCode().value());
        verifyNoInteractions(s3,images);
    }
    @Test void rejectsSpoofedContentType() {
        var file=new MockMultipartFile("file","x.png","image/png",new byte[]{1,2,3});
        assertEquals(415,assertThrows(ResponseStatusException.class,()->service.uploadFile(file,1)).getStatusCode().value());
        verifyNoInteractions(s3,images);
    }
    @Test void rejectsSixthImage() {
        when(images.countByBrand_Id(1)).thenReturn(5L);
        var file=new MockMultipartFile("file","x.png","image/png",new byte[]{(byte)137,80,78,71,13,10,26,10});
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.uploadFile(file,1)).getStatusCode().value());
        verifyNoInteractions(s3);
        var order=inOrder(brands,images);
        order.verify(brands).lockById(1);
        order.verify(images).countByBrand_Id(1);
    }
}
