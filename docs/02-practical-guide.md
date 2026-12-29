# Build, trace and explain one order

Start with [the business evidence and inherited code](01-research-and-gap-analysis.md). The local branch adds a French Angular 21 client, two catalogue fields, an order quote and a cash-on-receipt workflow. Your original Product, Cart, Auth, Order and Gateway applications do the work.

## 1 · Establish the baseline

Run these commands in the cloned repository. A source ZIP contains the working files only. The history commands need the Git checkout.

```bash
git status -sb
git log -5 --oneline
git rev-list --left-right --count origin/main...origin/feature/PROD-109-product-variants
git rev-list --left-right --count origin/feature/PROD-109-product-variants...origin/feature/production-readiness
git diff --stat 879f994..HEAD
```

The comparison at the audit date was 0/106 then 0/4. The second feature branch already contains the first. Compare [main CartService](https://github.com/Adik010/E-Com-Project/blob/7681e71/cart-service/src/main/java/com/cart_service/service/CartService.java) with [the current service](../cart-service/src/main/java/com/cart_service/service/CartService.java). Locate the line match and the source of the unit price. Predict what two configurations of the same laptop would do in each version.

## 2 · Start the demo

Use JDK 17 with javac, Maven 3.9 or the included per-service wrappers, Node 22.12+ on the 22.x line or Node 24, npm and Python 3.10+. The first build downloads dependencies from Maven Central and the npm registry. Run from the repository root.

```bash
java -version
javac -version
node --version
python3 scripts/demo.py
```

Open the local URL printed after the catalogue and storefront checks. The direct address is [the demo page](http://127.0.0.1:19080/index.html) on the machine running the script. Ctrl+C stops the five Java processes and discards the data. For an unchanged build, use `python3 scripts/demo.py --skip-build`. Rebuild after code changes. Logs live in the ignored directory `.wissal-run/`.

| Process | Local port | What it does in this exercise |
|---|---:|---|
| Gateway | 19080 | Serves the Angular build and routes same-origin API requests |
| Auth | 19086 | Issues JWTs, resolves customer and staff identity |
| Product | 19082 | Lists configurations, validates live prices and reserves stock |
| Cart | 19083 | Maintains guest or customer lines and validates snapshots |
| Order | 19084 | Quotes, saves order lines, coordinates reservations and enforces transitions |

[The launcher](../scripts/demo.py) uses separate in-memory H2 databases in MySQL mode, the existing test dependency classpath, fixed loopback URLs, generated secrets and [synthetic seed data](../scripts/demo/product-service.sql). No additional runtime service is required. Never load these demo SQL files or accounts into a shared environment. Discovery, MySQL, Redis, S3, Stripe, Kafka, SMTP and SMS are outside this five-process demonstration. Normal deployment profiles keep their existing integrations.

## 3 · Give a five-minute walkthrough

1. **Find a reference.** Search for SP667. The sold-out configuration cannot be added. Search for SP662, then select the phone and compare both references. The demo groups two configurations into one product. The public store lists them separately. Star a product, filter favourites and clear the filter.
2. **Check identity.** Open *Voir les configurations*. Add the i7 at 88,165.79 DZD. Choose *Continuer mes achats* and add the i5 at 74,900 DZD. Two distinct lines should total **163,065.79 DZD**. Increase then decrease the i5 quantity. Stock is checked at mutation time. No units are held yet.
3. **Associate the guest cart.** Click *Commander*. Use `client` and the local-only password `demo-local-only`. The returned cart UUID rotates. The UI associates a guest cart with the signed-in user. The pre-existing two-cart merge endpoint is separate and is tested in Cart.
4. **Check the quote.** Leave the fictional address and phone. Sétif home delivery or either pickup option gives a zero fee. Choose Alger and home delivery for **163,665.79 DZD**. The 600 DZD fee is sample data. The selections and the 24-hour hold policy are project choices. No actual serviceability lookup occurs.
5. **Place once.** Select *Valider la commande*. Read the order number and pending status. The order holds stock and clears the validated cart version. There is no automatic cash collection, telephone call, parcel, email or card charge.
6. **Cancel or confirm.** Use *Annuler la commande* while pending. Reopen the last order via *Mon compte*. A cancellation restores stock. To see the staff path, use the isolated API exercise below, which creates a second order and records test collection. The customer cannot perform staff actions.
7. **Explain the boundaries.** Browser state, favourites and the most recent order link last only for the current page session. The order itself remains in the running Order database until shutdown. A reload loses the in-memory cart capability and token. Never enter personal details. The full demo catalogue fits on one API page with a 100-variant limit. Search, grouping, sorting and filters in this client run locally. A larger store needs server paging and filtering.

## 4 · Trace the code in this order

```mermaid
sequenceDiagram
    actor Buyer
    participant UI as Angular
    participant G as Gateway
    participant A as Auth
    participant C as Cart
    participant P as Product
    participant O as Order
    Buyer->>UI: Choose an exact configuration
    UI->>G: Add variant and quantity
    G->>C: Add to guest basket
    C->>P: Read price and availability
    C-->>UI: Cart ID and DZD subtotal through Gateway
    UI->>G: Login, then associate guest cart
    G->>A: Validate credentials
    G->>C: Associate and rotate UUID
    UI->>G: Request a delivery quote
    G->>O: Mode, wilaya and cart ID
    O->>C: Validate customer cart
    C->>P: Recheck price and stock
    O-->>UI: Cart version and total through Gateway
    UI->>G: Confirm cash order with request key
    G->>O: Validate identity, quote and snapshot again
    O->>P: Reserve stock
    O->>C: Clear only the quoted version
    alt Cart changed or clear failed
        O->>P: Compensate by releasing the hold
    else Success
        O-->>UI: Pending confirmation through Gateway
    end
```

| Stop | What to inspect in your IDE |
|---|---|
| [Angular component](../storefront/src/main.ts) and [API client](../storefront/src/api.ts) | The selected variant is sent with quantity. Pricing and authorisation stay on the server. The same attempted order keeps its idempotency key on retry. |
| [CatalogueController](../product-service/src/main/java/com/product_service/controller/CatalogueController.java) | A Criteria query filters active variants and projects list fields. Manufacturer reference is searchable. The unique merchant SKU and variant primary key serve different purposes. |
| [CartService](../cart-service/src/main/java/com/cart_service/service/CartService.java) | Break at addToCart, associate, validateCheckout and checkout. Observe variantId, owner, stored price, incoming version and the quantity of a repeated configuration. A two-line basket invokes batch validation. |
| [OrderService](../order-service/src/main/java/com/order_service/service/OrderService.java) and [CashCheckout](../order-service/src/main/java/com/order_service/dto/CashCheckout.java) | Follow quote → validatedCart → subtotal, then placeCashOrder → place. Prices are BigDecimal. The browser total is a confirmation check. Order calculates the final amount again. The payment method distinguishes a cash order from a card order. |
| [Inventory](../product-service/src/main/java/com/product_service/Inventory.java) | Hold lines lock in ascending variant ID order. Validate active status, quantity and expected price. A release restores the quantities. Confirm consumes the reservation without another decrement. |

To use breakpoints, launch the target module's main class from your IDE with equivalent demo options, or temporarily add a loopback JDWP argument to **one** Java process in the launcher. Inspect the browser Network panel during checkout. Record only correlation IDs, HTTP status, order number and non-sensitive fields in debugging notes.

### Request contract

Use [the OpenAPI file](checkout.yaml) and [the executable HTTP examples](../scripts/check-demo.py). Paths below have the common prefix `/api/v1`.

| Request | Why it matters |
|---|---|
| GET /product/catalogue?keyword=SP662&inStock=true | Verify the backend search directly, independently of the browser filter. |
| POST /cart/add | Send only variantId and quantity. A follow-up uses X-CART-ID. |
| POST /auth/login then POST /cart/{uuid}/associate | Issue a bearer token and replace the guest capability with a new user-owned ID. |
| POST /order/quote | Bearer token and X-CART-ID with mode and wilaya. The response includes cartVersion, deliveryFee and totalAmount. |
| POST /order/cash | Same headers plus Idempotency-Key. Supply the returned version and amount, destination, address and phone. A stale version or wrong total returns 409. |
| GET /order/{id} and POST /order/{id}/cancel | Owner-only summary and pending cancellation. A different customer receives 404. |
| POST /order/{id}/confirm and POST /order/{id}/collect | STORE-only transitions. The demo staff identity is provisioned in the disposable Auth seed. The browser implements customer actions. |

The seed contains `staff` with the same demo password. To simulate staff confirmation for an active, pending order through a REST client, log in as staff in a separate session. Use its bearer token for the two staff POSTs in sequence, then refresh customer status. Do not store tokens in source or shared screenshots.

## 5 · Prove the unhappy paths

From a stopped demo, run this repeatable, self-contained check. It builds the app, starts the services, tests real HTTP calls on loopback, then stops them.

```bash
python3 scripts/demo.py --check
```

If the demo is already running, use a second terminal and run `python3 scripts/check-demo.py` on a fresh session. This changes disposable data, including collecting one demo toner order. The assertions cover tampered client prices, two laptop variants, guest ID rotation, login and ownership, stale quotes, replay, restored stock after cancellation and staff-only confirmation and collection.

For optional browser checks on a running demo, install Playwright in a virtual environment and install its Chromium browser or set CHROMIUM_PATH to an installed Chromium executable.

```bash
python3 -m pip install playwright
python3 -m playwright install chromium
python3 scripts/check-browser.py
```

The browser test checks desktop and phone checkout and cancellation, plus a 320 px layout. Review screenshots in `.wissal-run/`. To run Java suites, execute `mvn test` in a module. The [checkout verification notes](checkout.md) describe external test prerequisites and gating. A skipped database test does not verify MySQL.

## 6 · Practise a change yourself

Try this exercise in a local branch. It is a proposed learning task and is **not implemented**.

1. Ask what should happen to a pickup order when the selected agency closes. Decide whether to re-quote, switch agency or cancel. Write a failing test for an unsupported agency before accepting addresses from a dropdown.
2. In Order, introduce a small allowlist of fictional agency IDs per supported wilaya. Keep the free delivery rule shared between quote and placement. Refuse a mismatched wilaya with 400. Store an immutable display label on the order.
3. Add the selector in the Angular delivery form, invalidate the quote on change and keep home address input separate. Do not enable pickup if no locations are available.
4. Test the valid agency, wrong wilaya, stale quote and retry with a different agency. Repeat the two-configuration browser walkthrough. Review the diff before describing this change as personal work.

**Readiness check.** Without notes, explain why one button click can result in several transactions, why a reservation must be reversible and how you prove that a second click cannot buy the same version twice.
