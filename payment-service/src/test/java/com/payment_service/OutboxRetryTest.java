package com.payment_service;

import com.payment_service.kafka.OrderProducer;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboxRetryTest {
    @Test void brokerTimeoutLeavesAnUnsentNoticeForTheNextPoll() {
        var notices = mock(Notices.class);
        var producer = mock(OrderProducer.class);
        var delivery = new Delivery(notices,producer);
        var notice = new PaymentNotice();
        notice.orderId = 41L;
        notice.email = "buyer@example.com";
        notice.status = "success";
        when(notices.findTop100BySentFalseOrderByOrderId()).thenReturn(List.of(notice));
        doThrow(new CompletionException(new TimeoutException("Broker unavailable")))
                .doNothing().when(producer).sendOrderEvent(any());

        assertThrows(CompletionException.class, delivery::publish);
        assertFalse(notice.sent);
        verify(notices,never()).save(any());
        delivery.publish();
        verify(producer,times(2)).sendOrderEvent(argThat(event ->
                event.getOrderId()==41L && event.getStatus().equals("success")));
        assertTrue(notice.sent);
        verify(notices).save(notice);
    }
}
