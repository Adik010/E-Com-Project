package com.payment_service.service;

import com.payment_service.Delivery;
import com.payment_service.feign.OrderClient;
import com.stripe.model.checkout.Session;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentTest {
    @Test void rejectsWrongAmount() {
        var client=mock(OrderClient.class);
        var delivery=mock(Delivery.class);
        var service=new PaymentService(client,delivery,null,"sk_test_dummy","test-only");
        service.key="key";
        var session=new Session();
        session.setId("cs_test");
        session.setMode("payment");
        session.setStatus("complete");
        session.setLivemode(false);
        session.setClientReferenceId("5");
        session.setPaymentStatus("paid");
        session.setAmountTotal(1L);
        session.setCurrency("dzd");
        when(client.payment(5L,"verify","key",null,"cs_test"))
            .thenReturn(new OrderClient.Quote(500L,"DZD","buyer@example.com","cs_test"));
        assertThrows(ResponseStatusException.class,()->service.settle(session,false));
        verify(client,never()).payment(5L,"paid","key",null,"cs_test");
        verifyNoInteractions(delivery);
    }
}
