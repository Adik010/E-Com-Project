# Checkout and inventory

The [OpenAPI contract](checkout.yaml) covers the changed checkout routes. The gateway listens on port 8080. Only the explicitly configured routes should be public. Keep the service ports and discovery server private.

## Deployment

1. Start MySQL 8, Eureka, Kafka and Redis. Use separate schemas per service. For an existing PROD-109 installation, back up the schemas and check that the earlier Product, Cart and Order SQL scripts have been applied. Resolve duplicate cart variants or invalid quantities before migrating.
2. Enable MIGRATE_EXISTING=true and SPRING_JPA_HIBERNATE_DDL_AUTO=validate on the existing schemas for Product, Cart, Order and Payment. Flyway baselines at 1 and applies each service’s V2 once. For an empty local environment use the default Hibernate update mode with migrations off. Do not apply the upgrade scripts to a schema already generated from these entities.
3. Configure the existing datasource and S3 settings. Set JWT_SECRET consistently in Gateway, Auth and Product. Supply a private random INTERNAL_KEY to Product, Order and Payment. Send internal traffic over a trusted network using TLS. Rotate all credentials before deployment.
4. Configure STRIPE_SECRET_KEY and STRIPE_WEBHOOK_SECRET in Payment. Point CHECKOUT_RETURN_URL to the storefront. Send checkout.session.completed and checkout.session.expired to POST /api/v1/payment/webhook with the API version matching stripe-java 30. Preserve the raw body. Only card sessions are enabled. Prices are in DZD with two fractional digits.
5. Create order-events and order-events.DLT. Configure SPRING_KAFKA_BOOTSTRAP_SERVERS, mail and Twilio. Set SPRING_DATA_REDIS_HOST and SPRING_DATA_REDIS_PORT in Notification and Product. CATALOGUE_CACHE=true enables a 30-second cache for anonymous catalogue and detail requests without an Origin header. Product writes rotate the cache namespace. Cart and checkout always use live data.
6. Start Auth, Product, Cart, Order, Payment, Notification and Gateway. Set METRICS_PORT separately per process for a stable loopback /actuator/prometheus endpoint. The default uses an ephemeral port. The gateway issues X-Correlation-ID and limits each direct peer to 120 requests per minute per instance. Configure proxy handling before deploying behind a shared proxy.

## State and recovery

Send the customer bearer token, X-CART-ID and a fresh Idempotency-Key to POST /api/v1/order/place. Reuse the key for retries of that same attempt. A unique customer/key pair prevents replay and a unique cart/version prevents two keys buying the same snapshot. A failed or cancelled attempt requires a new key.

Order persists STARTED, reserves stock by ascending variant ID, then conditionally clears the cart. A changed cart causes compensation. CREATED means stock is held for payment. A worker retries releases and cancels unstarted checkouts after 15 minutes. A committed clear whose response is lost can leave the cart empty after compensation. The order items retain the snapshot for support.

POST /api/v1/payment/checkout/{orderId} transitions to PAYING. Stripe receives an order-scoped idempotency key. Session expiry releases stock. A checkout URL is returned only after binding the session. The worker also releases unbound attempts an hour after order creation. Completion checks the session, paid status, currency and amount before confirming. Reconcile PAYING orders with Stripe if session creation fails or webhooks stop. Retry the same request promptly for an unbound session and replay missing webhooks from Stripe. Never release a potentially paid reservation based only on local elapsed time.

Payment records a pending notice before acknowledging Stripe. A worker sends it to Kafka keyed by order ID and marks it sent after acknowledgement. Redelivery between acknowledgement and that update is possible. Notification validates the event and tracks successful channels separately in Redis for 30 days. A provider success followed by a crash before recording completion can duplicate delivery. Replay DLT messages only after investigating failures. SMS requires a mobile number, which the current customer profile does not supply.

## Verification

Run mvn test in each changed service with JDK 17 or newer. Spring context tests use isolated settings. InventoryTest races two orders for one unit using H2. Set TESTCONTAINERS_MYSQL=true with Docker running to repeat on MySQL 8.4. Existing conditional migration and repository suites require disposable databases and their own environment variables. Before release, exercise real gateway routing, migrations on a restored snapshot, Stripe test webhooks, Redis outages and Kafka redelivery in staging.
