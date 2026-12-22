package com.payment_service.service;
import com.payment_service.feign.OrderClient;
import com.payment_service.dto.OrderEvent;
import com.payment_service.kafka.OrderProducer;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@lombok.RequiredArgsConstructor
public class PaymentService {
    private final OrderClient orders;
    private final com.payment_service.Delivery delivery;
    @Value("${INTERNAL_KEY}") String key;
    @Value("${STRIPE_WEBHOOK_SECRET}") String webhook;
    @Value("${CHECKOUT_RETURN_URL:http://localhost:8085/api/v1/payment/return}") String redirect;

    public String checkout(Long id,String token) throws StripeException {
        var quote = orders.payment(id,"start",key,token,null);
        if (quote.sessionId()!=null) return Session.retrieve(quote.sessionId()).getUrl();
        var price = SessionCreateParams.LineItem.PriceData.builder()
                .setCurrency(quote.currency().toLowerCase(java.util.Locale.ROOT))
                .setUnitAmount(quote.amount())
                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                        .setName("Order "+id).build()).build();
        var params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .addPaymentMethodType(SessionCreateParams.PaymentMethodType.CARD)
                .setClientReferenceId(id.toString()).setCustomerEmail(quote.email())
                .setSuccessUrl(redirect).setCancelUrl(redirect)
                .addLineItem(SessionCreateParams.LineItem.builder().setQuantity(1L).setPriceData(price).build())
                .build();
        var session = Session.create(params,RequestOptions.builder().setIdempotencyKey("checkout-"+id).build());
        orders.payment(id,"bind",key,null,session.getId());
        return session.getUrl();
    }

    public void handle(String body,String signature) throws StripeException {
        com.stripe.model.Event event;
        try { event = Webhook.constructEvent(body,signature,webhook); }
        catch (com.stripe.exception.SignatureVerificationException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        boolean expired = "checkout.session.expired".equals(event.getType());
        if (!expired && !"checkout.session.completed".equals(event.getType())) return;
        var data = event.getDataObjectDeserializer().getObject().orElseThrow();
        if (!(data instanceof Session session)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        settle(session,expired);
    }

    void settle(Session session,boolean expired) {
        Long id = Long.valueOf(session.getClientReferenceId());
        String sid = session.getId();
        if (!expired) {
            var quote = orders.payment(id,"bind",key,null,sid);
            if (!"paid".equals(session.getPaymentStatus()) || session.getAmountTotal()==null
                    || quote.amount()!=session.getAmountTotal() || !quote.currency().equalsIgnoreCase(session.getCurrency()))
                throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        var result = orders.payment(id,expired?"expired":"paid",key,null,sid);
        delivery.enqueue(new OrderEvent(id,result.email(),null,expired?"failed":"success"));
    }
}
