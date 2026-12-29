# Interview guide | Wissal Store electronics case study

## Decide what you can claim

The repository describes an independent learning project with Product and Cart at its centre. It does not establish a TapQuik engagement, employment dates, a retailer contract, team size, production access or customer impact. The instructor-led project provides background. This adaptation was created with coding assistance. The user’s earlier project conversations could not be read here. Attribute experience only to work you can substantiate.

| Evidence | Safe way to describe it |
|---|---|
| A feature exists on main | “The starting application contained…” |
| A feature exists on a feature branch | “The branch adds… Here is the implementation and the test.” Attribute authorship only when you can identify your own work. |
| A feature was added during this assisted session | “The current prototype includes… I used coding assistance for the adaptation.” Explain your personal input precisely. |
| You personally reproduced or modified a feature | “I reproduced…” or “I changed…” followed by the exact code, a before/after example and your own result. |
| A policy appears on the retailer’s website | “The published terms describe…” Include any uncertainty, particularly for card activation and location coverage. |
| A sprint, client discussion, review or incident is hypothetical | “In a delivery team I would…” Use your real employment examples for behavioural questions that ask what happened. |

For each résumé bullet, prepare an answer to four questions. Which file changed? Which decision was yours? What failed before the change? What test did you personally run? If one is unclear, describe the design or the exercise without asserting ownership.

## A 60–90 second project explanation

> Wissal Store is an independent electronics retail case study based on an existing Java e-commerce project. The business reference is the public storefront linked from wissalstore.com. The project uses Java 17, Spring Boot, Spring Cloud Gateway, JPA and MySQL, with an Angular storefront. The local demonstration uses separate H2 databases.
>
> The flow I would demonstrate starts with a laptop sold in two configurations. Each configuration has a unique SKU, its own price and stock. The basket groups by variant ID, so an i5 and an i7 stay separate. On login, the guest basket becomes a customer basket. Cart rechecks current prices and stock against Product before Order calculates the delivery quote.
>
> For payment on receipt, Order checks the accepted amount and cart version, reserves stock and clears only that version. A retry uses the same request key. A pending order can be cancelled, which releases stock. Staff confirmation and cash collection are separate steps. The existing Stripe integration is an independent card exercise. The demonstration uses fictional data and no real money, courier or customer communication.

Then give one sentence about a contribution **you can verify**. For example, after completing the practical lab you could describe your own implementation of pickup-point validation and the rejected-location test. Leave that sentence out until you have done it.

## Résumé entry

**Wissal Store | Independent Java full-stack electronics commerce case study**

Java 17 · Spring Boot · Spring Cloud Gateway · OpenFeign · JPA/Hibernate · MySQL · Angular · JUnit

- Electronics catalogue with searchable manufacturer references, SKU-level price and stock, and a DZD basket that preserves separate configurations.
- Guest-to-customer cart association, server-side price checks, versioned delivery quotes, cash-on-receipt ordering and cancellation with inventory release.
- Local test coverage for duplicate requests, cross-customer access, stock contention, schema upgrades and desktop/mobile checkout.

These bullets describe project capabilities. Place the project under **Projects**. Add action verbs only for your own verified contribution. Do not use résumé metrics from Spring test counts as business outcomes.

## Technical round

### 1. Why does the cart use variant ID instead of product ID or SKU?

The laptop is a product. The i5 and i7 configurations have different prices and stocks. The stable database ID points to the exact sellable row. The merchant SKU is unique for business lookup, while a manufacturer's reference can be reused. Adding the i5 twice should increase one line. Adding an i7 should create a second.

### 2. How can you prove the client cannot set the price?

Read [CartService.addToCart](../cart-service/src/main/java/com/cart_service/service/CartService.java). It retrieves Product's variant, checks availability and assigns the returned price. The [gateway check](../scripts/check-demo.py) submits a price of 1 for a 74,900 DZD laptop and verifies the authoritative subtotal. The production DTO could later drop redundant legacy input fields.

### 3. What happens if the price changes twice during checkout?

Cart compares the saved price with a live Product response. The shopper can refresh and accept the new amount. Order checks the updated quote and Product rechecks unit prices under a stock lock. A later mismatch prevents the reservation. Prices accepted on a successful order stay on its lines.

### 4. Why BigDecimal? Where do you round?

A price such as 88,165.79 DZD must remain exact. Multiply BigDecimal by an integer quantity, sum the lines and add the fee. Compare amounts with compareTo. The application rejects excess decimal places. The separate card path converts the validated amount to minor units using an exact conversion. Angular formats server results for display.

### 5. How do guest association and merging differ?

Association attaches one guest cart to an authenticated owner and rotates the guest ID. Merge combines a guest cart and an existing owned cart, combines matching variants, checks stock, locks in stable order and removes the guest cart on successful completion. A failed transaction should roll back both sides. The browser demo exercises association. The Cart suite also tests merge.

### 6. How do you prevent another user from seeing a basket or order?

The Gateway validates signed tokens on protected paths. Services resolve identity and check ownership. A valid login alone cannot read another user's data. The order summary omits phone, address and session identifiers. Anonymous cart IDs behave like bearer credentials, so expiry, careful logging and privacy controls matter.

### 7. Why use a cart version, an idempotency key and a row lock?

The version detects a change to what the buyer reviewed. The key recognises a retry of one request. The snapshot constraint prevents a second key buying the same basket version. A lock serialises competing updates to a particular stock row. None of these replaces the other three.

### 8. Two users want the last unit. Who wins?

Both baskets might show one available item. During reservation the first transaction locks the variant, verifies availability and decrements the quantity. The next transaction sees no remaining stock and fails. Sorting locks by variant ID reduces deadlock risk for multi-line orders. [InventoryTest](../product-service/src/test/java/com/product_service/InventoryTest.java) synchronises two attempts and checks exactly one winner.

### 9. Why not put @Transactional on the whole order method?

The participating services have separate data stores. One local transaction cannot undo remote HTTP operations. The order intent is persisted first. If clearing fails after a reservation, Order requests a release. A recovery worker retries incomplete releases. A lost response after a committed clear can still leave an empty basket. Explain this limitation.

### 10. Why add a cash path when Stripe already exists?

The terms explicitly describe payment on receipt. Cash is still outstanding when an order is placed or confirmed. The cash flow records collection as a separate staff action. The old card flow verifies a signed provider event, a bound session, currency and amount. Neither integration establishes the retailer's actual processor.

### 11. What does Kafka do in this repository?

The Payment outbox records a notification to send. A worker publishes to Kafka. Notification retries transient failures and handles email and opted-in SMS separately, with Redis delivery markers and a dead-letter topic. A crash after provider success and before marking delivery can cause a duplicate. The cash demo does not emit these card-payment notices.

### 12. What is cached and what must stay live?

The optional Redis catalogue cache accelerates eligible public reads for 30 seconds. A write changes its namespace. During an outage, an old result can remain visible briefly. Cart validation and stock reservation use current Product data. The five-service demo leaves caching off. A separate integration suite verifies it.

### 13. How is the Angular client structured?

The standalone component uses signals for catalogue, active filters, basket, quote and order state. A typed HttpClient service sends the API requests. It groups configurations only after applying filters. The server owns prices and authorisation. Demo images are original illustrations matched to fixture SKU groups. Future work includes server pagination, durable account history and production image handling.

### 14. How would you test the migration?

First inspect the schema and history. Apply the intended versions to a disposable copy. Confirm that old variants retain their SKU and gain nullable attributes, and existing card orders retain their totals. Test a new cash order and a pre-existing card checkout. Confirm rollback and reconcile pending holds before release. The local MySQL checks are narrower than a restored production snapshot.

### 15. Which architectural change did you avoid?

Inventory already has the variant and stock transaction in Product. Delivery quoting needs a small deterministic rule for two demo destinations. Keeping those behaviours in Product and Order avoids another deployment and another failure boundary. A real provider with independent credentials, events and reconciliation would justify a separate design discussion.

## Managerial round

| Question | Grounded response to practise |
|---|---|
| Was Wissal Store your client at TapQuik? | “This is an independent case study. I used published retail journeys to adapt an existing project. I can distinguish the website evidence, starting code and new prototype.” Only describe a separate client relationship if you have real evidence. |
| What did you own? | Start with your own traceable commits and decisions. The handover centres on Product and Cart. Explain how Order consumes their contracts. Avoid claiming ownership of every service. |
| Tell me about a difficult defect. | Use the variant-collision history as a technical walkthrough. Describe a personal incident only if it is yours. Give the symptom, reproduction, cause, change and test, then the remaining risk. |
| How do you handle ambiguity? | “I found conflicting payment messages. I would show both sources to the product owner, request the supported merchant flow, and keep card activation outside the acceptance criteria until confirmed.” |
| What would you deliver under a tight deadline? | “I would protect exact configuration selection, authoritative totals, ownership and recoverable orders. I would defer financing, recommendations and courier automation until the dependencies were clear.” |
| How do you respond to review feedback? | “I would reproduce the concern, agree on the expected result, add a regression test and explain the smallest change that fixes it.” Give a separate true example if asked for a past event. |
| What was the business impact? | “The prototype demonstrates that two configurations remain separate, a changed amount is rejected and a cancellation restores stock. There is no verified production conversion, revenue or latency impact.” |

## Final rehearsal

Open the running app, show one reference search, create two lines and calculate the total out loud. Switch the delivery method and explain the extra 600 DZD. Cancel the order. Show the two functions that reserve and release stock, then the test that covers duplicate requests. Finish by naming one limitation and the next change you would personally implement.
