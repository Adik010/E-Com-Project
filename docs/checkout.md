# Checkout and inventory

> These notes cover the inherited card path. For the local cash workflow see the [practical guide](02-practical-guide.md). Existing installations also need Product V3 for electronics attributes and Order V3 for cash checkout. Apply these after each module’s V2. The [release guide](03-development-lifecycle.md) describes the rollout assumptions.

The [OpenAPI contract](checkout.yaml) covers the changed checkout routes. The gateway listens on port 8080. Only the explicitly configured routes should be public. Keep the service ports and discovery server private.

## Deployment

1. Start MySQL 8, Eureka, Kafka and Redis. Use separate schemas per service. For an existing PROD-109 installation, back up the schemas and check that the earlier Product, Cart and Order SQL scripts have been applied. Resolve duplicate cart variants or invalid quantities before migrating.
2. Enable MIGRATE_EXISTING=true and SPRING_JPA_HIBERNATE_DDL_AUTO=validate on the existing schemas for Product, Cart, Order and Payment. Flyway baselines at 1 and applies each service's V2 once. Payment V3 adds a nullable mobile number to payment_notice. Apply V3 even if V2 is already deployed. An installation that previously used Hibernate update without a Flyway history needs a verified baseline matching its current schema. For an empty local environment use the default Hibernate update mode with migrations off. Do not apply the upgrade scripts to a schema already generated from these entities.
3. Configure the existing datasource and S3 settings. Set JWT_SECRET consistently in Gateway, Auth and Product. Supply a private random INTERNAL_KEY to Product, Order and Payment. Send internal traffic over a trusted network using TLS. Rotate all credentials before deployment.
4. Configure STRIPE_SECRET_KEY and STRIPE_WEBHOOK_SECRET in Payment. Point CHECKOUT_RETURN_URL to the storefront. Send checkout.session.completed and checkout.session.expired to POST /api/v1/payment/webhook with API version 2025-09-30.clover, the version used by the payment test. Preserve the raw body. Only card sessions are enabled. Prices are in DZD with two fractional digits.
5. Create order-events and order-events.DLT. Configure SPRING_KAFKA_BOOTSTRAP_SERVERS, mail and Twilio. Set SPRING_DATA_REDIS_HOST and SPRING_DATA_REDIS_PORT in Notification and Product. CATALOGUE_CACHE=true enables a 30-second cache for anonymous catalogue and detail requests without an Origin header. Product writes rotate the cache namespace. Cart and checkout always use live data.
6. Start Auth, Product, Cart, Order, Payment, Notification and Gateway. Set METRICS_PORT separately per process for a stable loopback /actuator/prometheus endpoint. The default uses an ephemeral port. The gateway issues X-Correlation-ID and limits each direct peer to 120 requests per minute per instance. Configure proxy handling before deploying behind a shared proxy.

## State and recovery

Send the customer bearer token, X-CART-ID and a fresh Idempotency-Key to POST /api/v1/order/place. Reuse the key for retries of that same attempt. A unique customer/key pair prevents replay and a unique cart/version prevents two keys buying the same snapshot. A failed or cancelled attempt requires a new key.

Order persists STARTED, reserves stock by ascending variant ID, then conditionally clears the cart. A changed cart causes compensation. CREATED means stock is held for payment. A worker retries releases and cancels unstarted checkouts after 15 minutes. A committed clear whose response is lost can leave the cart empty after compensation. The order items retain the snapshot for support.

POST /api/v1/payment/checkout/{orderId} transitions to PAYING. Stripe receives an order-scoped idempotency key. Session expiry releases stock. A checkout URL is returned only after binding the session. The worker also releases unbound attempts an hour after order creation. Completion checks the session, paid status, currency and amount before confirming. Reconcile PAYING orders with Stripe if session creation fails or webhooks stop. Retry the same request promptly for an unbound session and replay missing webhooks from Stripe. Never release a potentially paid reservation based only on local elapsed time.

Payment records a pending notice before acknowledging Stripe. A worker sends it to Kafka keyed by order ID and marks it sent after acknowledgement. Redelivery between acknowledgement and that update is possible. Notification validates the event and tracks successful channels separately in Redis for 30 days. A provider success followed by a crash before recording completion can duplicate delivery. Replay DLT messages only after investigating failures. SMS is off by default. Enable CHECKOUT_COLLECT_PHONE=true in Payment and pass smsNotifications=true to the checkout endpoint only after the buyer opts in. The signed session must carry the opt-in metadata and a valid phone number. A customer who declines still receives email.

## Notification settings

Configure Notification with SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME and SPRING_MAIL_PASSWORD for authenticated SMTP with STARTTLS. NOTIFICATION_MAIL_FROM defaults to the username. Supply TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN and TWILIO_PHONE_NUMBER for SMS. Use a sender authorized by your provider. Keep credentials in a secret store. Restrict access to Kafka, Redis, dead letters and the payment outbox because messages contain contact information.

Notification uses up to three retries at 1.5 second intervals for temporary failures. Invalid messages go directly to order-events.DLT. Monitor DLT growth and unsent payment_notice rows. Investigate before replay, especially after a provider timeout. A Redis outage can leave other Product replicas with cached prices or quantities for the remaining 30-second TTL. Stock reservation and checkout always recheck live data.

## Repeatable isolated verification

From the repository root, with JDK 17+, Maven, Python 3.9+ and a local redis-server executable, run

```sh
python scripts/verify-checkout.py
```

Use --redis-server followed by the executable path if Redis is outside PATH. The script starts its own loopback Redis on a free port and stops it on exit. It does not require provider credentials. The Maven tests start real embedded Kafka brokers, isolated HTTP services, H2 and a loopback SMTP server. The Stripe and Twilio SDKs call local HTTP fixtures. No external checkout, email or SMS is created.

| Check | Expected result |
| --- | --- |
| Gateway | Body bytes and Stripe-Signature survive proxying. Internal headers are stripped and checkout requires authentication. |
| Order | Only a previously bound session can settle. Repeated completion or expiry confirms or releases inventory once. |
| Payment | Signed test events check currency, amount, session and status. The outbox emits paid and expired events. A simulated broker timeout leaves the notice pending. |
| Notification | Payment exports Kafka values to a temporary directory. Notification replays those exact values on a second broker. Duplicate events and a throttled SMS yield two emails for two orders and one successful text. Malformed JSON reaches the dead-letter topic. |
| Product | Redis hits, query isolation, invalidation, database fallback and recovery are checked over HTTP. |

The script fails if a selected suite is skipped. The GitHub Actions checkout integration workflow runs it on Linux. The suites test the service boundaries separately. They do not exercise a deployed discovery server or external accounts.

## Other tests and rollout

Run mvn test in each changed service with JDK 17 or newer. Spring context tests use isolated settings. InventoryTest races two orders for one unit five times using H2. Stock changes use READ COMMITTED to avoid holding InnoDB gap locks on missing reservation IDs. Each requested variant is locked for update in ascending ID order. A primary key on the reservation prevents duplicate inserts. Set TESTCONTAINERS_MYSQL=true with Docker running to repeat on MySQL 8.4. For the additional MySQL migration and repository suites, create empty disposable databases cart_ci and variant_ci with matching users. Grant each user access only to its corresponding test database. Set CART_TEST_MYSQL=true, CART_TEST_PASSWORD, VARIANT_TEST_MYSQL=true and VARIANT_TEST_PASSWORD. MYSQL_TEST_PORT defaults to 3306 on loopback. These tests create and remove tables. Use a fresh schema after any interrupted test. Before a production rollout, rehearse Flyway on a restored snapshot, check service discovery and proxy routing in the target environment, and validate provider accounts and sender permissions with authorized test recipients.
