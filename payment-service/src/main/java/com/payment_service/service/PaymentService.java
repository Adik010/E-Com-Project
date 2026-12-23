package com.payment_service.service;

import com.payment_service.Delivery;
import com.payment_service.dto.OrderEvent;
import com.payment_service.feign.OrderClient;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class PaymentService {
    private final OrderClient orders;
    private final Delivery delivery;
    private final StripeClient stripe;
    private final boolean live;
    private final String webhook;
    @Value("${INTERNAL_KEY}") String key;
    @Value("${CHECKOUT_COLLECT_PHONE:false}") boolean collectPhone;
    @Value("${CHECKOUT_RETURN_URL:http://localhost:8080/api/v1/payment/return}") String redirect;

    public PaymentService(OrderClient orders, Delivery delivery, StripeClient stripe,
                          @Value("${stripe.secret.key}") String secretKey,
                          @Value("${STRIPE_WEBHOOK_SECRET}") String webhook) {
        this.orders = orders;
        this.delivery = delivery;
        this.stripe = stripe;
        this.live = secretKey.startsWith("sk_live_") || secretKey.startsWith("rk_live_");
        if (webhook.isBlank()) throw new IllegalStateException("Stripe webhook secret is required");
        this.webhook = webhook;
    }

    public String checkout(Long id, String token, boolean smsNotifications) throws StripeException {
        if (id <= 0 || (smsNotifications && !collectPhone)) throw new ResponseStatusException(BAD_REQUEST);
        var quote = orders.payment(id,"start",key,token,null);
        var sessions = stripe.v1().checkout().sessions();
        Session session;
        if (quote.sessionId() == null) {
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
                    .addLineItem(SessionCreateParams.LineItem.builder().setQuantity(1L).setPriceData(price).build());
            if (smsNotifications) {
                params.putMetadata("sms_notifications","true")
                      .setPhoneNumberCollection(SessionCreateParams.PhoneNumberCollection.builder()
                              .setEnabled(true).build());
            }
            session = sessions.create(params.build(),RequestOptions.builder()
                    .setIdempotencyKey("checkout-"+id).build());
        } else {
            session = sessions.retrieve(quote.sessionId());
        }
        if (!"open".equals(session.getStatus()) || session.getUrl()==null || session.getUrl().isBlank()
                || session.getId()==null || !id.toString().equals(session.getClientReferenceId())
                || !Boolean.valueOf(live).equals(session.getLivemode())
                || !matches(session,quote) || optedIn(session)!=smsNotifications)
            throw new ResponseStatusException(CONFLICT);
        if (quote.sessionId()==null) orders.payment(id,"bind",key,null,session.getId());
        return session.getUrl();
    }

    private static boolean matches(Session session, OrderClient.Quote quote) {
        return session.getAmountTotal()!=null && quote.amount()==session.getAmountTotal()
                && quote.currency().equalsIgnoreCase(session.getCurrency())
                && (quote.sessionId()==null || quote.sessionId().equals(session.getId()));
    }

    public void handle(String body, String signature) {
        Session session;
        boolean expired;
        try {
            Event event = stripe.constructEvent(body,signature,webhook);
            expired = "checkout.session.expired".equals(event.getType());
            if (!expired && !"checkout.session.completed".equals(event.getType())) return;
            if (!Boolean.valueOf(live).equals(event.getLivemode())) throw new IllegalArgumentException();
            session = (Session)event.getDataObjectDeserializer().getObject().orElseThrow();
        } catch (SignatureVerificationException | RuntimeException invalidPayload) {
            // The SDK can also reject malformed JSON, an incompatible API version or a truncated header.
            throw new ResponseStatusException(BAD_REQUEST,"Invalid Stripe event");
        }
        settle(session,expired);
    }

    void settle(Session session, boolean expired) {
        String sid = session.getId();
        if (sid==null || sid.isBlank() || !"payment".equals(session.getMode())
                || !Boolean.valueOf(live).equals(session.getLivemode()))
            throw new ResponseStatusException(BAD_REQUEST);
        long id;
        try {
            id = Long.parseLong(session.getClientReferenceId());
            if (id<=0) throw new NumberFormatException();
        } catch (NumberFormatException invalid) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        if (expired ? !"expired".equals(session.getStatus()) || !"unpaid".equals(session.getPaymentStatus())
                : !"complete".equals(session.getStatus()) || !"paid".equals(session.getPaymentStatus()))
            throw new ResponseStatusException(CONFLICT);
        var quote = orders.payment(id,"verify",key,null,sid);
        if (!sid.equals(quote.sessionId()) || !matches(session,quote))
            throw new ResponseStatusException(CONFLICT);
        var result = orders.payment(id,expired?"expired":"paid",key,null,sid);
        String phone = null;
        if (collectPhone && optedIn(session) && session.getCustomerDetails()!=null) {
            String candidate = session.getCustomerDetails().getPhone();
            if (candidate!=null && candidate.matches("[+][1-9][0-9]{7,14}")) phone = candidate;
        }
        delivery.enqueue(new OrderEvent(id,result.email(),phone,expired?"failed":"success"));
    }

    private static boolean optedIn(Session session) {
        return session.getMetadata()!=null && "true".equals(session.getMetadata().get("sms_notifications"));
    }
}
