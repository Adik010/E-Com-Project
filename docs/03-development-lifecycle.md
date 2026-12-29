# From a business request to a maintained feature

## Scope of this exercise

Use **TapQuik** as the example delivery company and **Wissal Store** as the case-study project. This is a realistic planning exercise for a Java full-stack developer with 2–2.5 years of experience. No TapQuik staffing, ceremonies, commercial relationship, delivery dates or production incidents have been verified. The repository identifies Product and Cart as its central scope. The scenario below illustrates how a developer could deliver related work with a team.

## 1 · Clarify the requirement

A useful problem statement is *I need to know exactly which laptop I am ordering and what I will owe on receipt.* The [published terms](https://www.wiunivers.com/generalconditions) justify examining the basket, delivery, confirmation and payment. The following is a proposed discovery conversation, not a transcript.

| Ask the product owner or client representative | Why this changes implementation | Local assumption |
|---|---|---|
| Can two configurations share a manufacturer reference? | Determines uniqueness, cart keys and search results. | Keep a unique merchant SKU and a separate searchable reference. |
| When is the price binding? | Controls re-quoting and the order snapshot. | Revalidate on checkout and freeze the accepted unit price and delivery fee on the order. |
| Which wilayas, agencies and product classes are supported? | Determines allowed destinations, extra charges and product restrictions. | Physical items only. Two demo destinations, an illustrative 600 DZD for Alger home delivery, other demo combinations free. |
| Does the advisor's call reserve stock or confirm a reservation? How long may it take? | Determines timeout and cancellation rules. | Reserve at order placement. Allow cancellation until staff confirmation. Release unconfirmed holds after 24 hours. |
| What proves receipt and who records the money? | Separates a pending order from a paid or collected order. | A STORE user simulates confirmation and collection. Real receipt and reconciliation rules are unresolved. |
| Is online card acceptance live? Which provider and test merchant are authorised? | Prevents promising a gateway the shop cannot use. | Preserve the existing isolated Stripe integration. No CIB or Edahabia connection is claimed. |

A developer can prepare an example payload, identify unanswered questions and flag risky assumptions. Product or client representatives approve tariffs and policy. A senior engineer should review changes that affect inventory, security or settlement.

## 2 · Turn the request into stories

The IDs below are examples for planning. Historical ticket labels such as PROD-109 and CART-112 appear in Git. The new planning IDs do not represent a corporate tracker.

| Proposed sprint | Story | Acceptance example | How to verify |
|---|---|---|---|
| 1 · WS-01 | A shopper searches by reference and selects an exact configuration. | Given SP667 is sold out, searching SP667 shows that variant and disables add. SP662 remains available. | [ElectronicsCatalogueTest](../product-service/src/test/java/com/product_service/controller/ElectronicsCatalogueTest.java) plus the browser test |
| 1 · WS-02 | A customer keeps guest selections after login. | Given i5 and i7 lines, adding another i5 changes only that quantity. Login rotates the guest ID. Another account cannot read the owned basket. | [Cart service tests](../cart-service/src/test/java/com/cart_service/service/CartServiceTest.java) and the gateway smoke script |
| 2 · WS-03 | A buyer sees the payable total before deciding. | Given a 163,065.79 DZD basket, Alger home delivery shows 163,665.79. Pickup shows 163,065.79. A quantity change invalidates the quote. | [Order HTTP tests](../order-service/src/test/java/com/order_service/OrderServiceApplicationTests.java) and [gateway checks](../scripts/check-demo.py) |
| 2 · WS-04 | A buyer submits once and can cancel while pending. | Replaying a successful request returns its ID. Cancellation releases once. A different customer's request returns 404. | Order tests and [browser exercise](../scripts/check-browser.py) |
| 2 · WS-05 | Staff distinguish order confirmation from collecting cash. | A customer cannot confirm. Staff cannot collect before confirmation. Repeating collection cannot consume a second unit. | Order HTTP tests and the staff scenario in check-demo.py |
| Future · WS-06 | A buyer tracks a real shipment. | Given an authorised carrier event, the owner sees the new status and receives one eligible notice. Repeated or out-of-order events do not regress status. | Blocked on actual carrier contract, approved tracking data and messaging policy. |

**How to plan.** Start with one story, identify the UI, API, persistence, tests and review work, then estimate with the team using its past throughput. WS-03 depends on a validated Cart snapshot. WS-04 depends on stock release and a quote. A review of the cash state machine belongs before implementation. Split courier integration from local checkout so provider access does not block work on the basket. No estimates, sprint velocity or elapsed project duration are claimed here.

**Example daily update for rehearsal.** “The two laptop configurations now stay separate through login. Today I am testing a cart change between quote and placement. We still need a decision on when an unconfirmed reservation should expire.” This illustrates how to communicate progress, next work and a decision needed.

## 3 · Design and implement

### Keep service ownership clear

| Data | Authority | Why |
|---|---|---|
| Customer ID, email, role | Auth | Derive the identity from a valid token. Never rely on a submitted user ID. |
| SKU, manufacturer reference, price, available stock and holds | Product | Only one service updates the stock for a variant. A cache can speed up browsing but live validation protects checkout. |
| Quantity, stored unit price, owner and version | Cart | The basket is mutable. A version detects a change between validation and clearing. |
| Accepted line prices, address, contact, delivery fee, mode and order status | Order | The buyer needs a stable historical amount and a clear order state. The current model stores status, not a full audit log. |
| Hosted session and payment notice | Payment | Card settlement needs provider evidence. Cash collection currently remains in the Order workflow. |
| Channel delivery markers | Notification | Payment event retries and channel-level deduplication have different lifetimes from order records. |

The code retains Product → Brand → Variant under the existing category hierarchy. It does not move legacy data into a new service. Two nullable Product columns preserve older products. Order V3 classifies earlier records as CARD, which matches the previous code path. Confirm that assumption on any real legacy data before an upgrade.

### Trace one decision

If the browser displays 100 DZD while Product now says 120, accepting a submitted price is unsafe and silently charging 120 is surprising. Cart compares its stored unit price with the authoritative amount and returns a conflict. The shopper reviews the current price, refreshes the line and requests a new quote. A price change after that check is caught when Product reserves stock.

The authenticated order request carries two different safeguards. A **request key** identifies a retry of the same purchase by one customer. A **cart version** identifies what the buyer reviewed. A unique snapshot stops two keys buying the same cart version. A conditional clear catches concurrent edits. These solve different problems.

### Understand the transaction boundary

A database transaction cannot roll back an HTTP call to another service. Order persists an intent, asks Product to reserve and asks Cart to clear the expected version. If that sequence fails, a compensating release restores stock. A worker retries incomplete cancellations. If Cart commits a clear but its response is lost, the order may be cancelled while the basket remains empty. Support can inspect the saved order lines. Automatic basket restoration is a future decision.

| Cash state | Allowed transition | Stock effect |
|---|---|---|
| STARTED | Reserve, clear successfully and enter PENDING_CONFIRMATION | Product decrements available units once |
| PENDING_CONFIRMATION | Owner cancels, timeout expires or staff confirms | Cancellation releases the hold. Confirmation keeps it. |
| CONFIRMED | STORE records receipt of cash | Product finalises the hold without subtracting stock twice |
| COLLECTED | Repeated collection returns current result | No additional deduction |
| CANCELLING → CANCELLED | Recovery retries a pending release | Repeated release leaves stock unchanged |

Card checkout retains its separate CREATED → PAYING → PAID path or cancellation. A bound session, signed webhook, amount and currency must match. A successful browser redirect alone cannot settle it.

## 4 · Test, debug and review

**Worked defect from the repository.** On main, two variants of a laptop could collapse into one line because the lookup used product ID. Reproduce with an i5, an i7 and a second i5. Inspect cart line IDs, variant IDs and totals before changing code. The branch history shows the move to variant matching and server pricing in [55ad096](https://github.com/Adik010/E-Com-Project/commit/55ad096), then regression coverage in [56effbd](https://github.com/Adik010/E-Com-Project/commit/56effbd). Expected result is two lines, with quantities 2 and 1. The local HTTP check also submits a misleading unit price of 1 and verifies it is ignored. Use this as a code-history example unless you can substantiate your own role in the fix.

**Worked integration defect from this adaptation.** The initial Gateway was started before the Angular build existed. It served /index.html after compilation while / still returned 404. The launcher now builds first, checks the returned document and falls back to the explicit path if required. A clean start returned 200 at /. This is a local debugging example, not an outage.

| Symptom | First checks | Fix or escalation |
|---|---|---|
| 401 after login | Verify that the bearer header is present, the JWT is current and services share the configured secret. | Reauthenticate or correct configuration. Keep tokens out of tickets and logs. |
| 404 on a guest basket after login | Compare the old and new UUID without sharing them. | Use the new ID returned by the Cart association endpoint. The old UUID is intentionally invalid. |
| 409 during placement | Compare cartVersion, accepted total, current Product price and available quantity. Follow X-Correlation-ID across logs. | Review line changes, refresh and re-quote. Never silently change the displayed total. |
| Two buyers want the last unit | Reproduce using [InventoryTest](../product-service/src/test/java/com/product_service/InventoryTest.java) and a disposable MySQL database. | Check sorted row locking and release idempotency. A valid result has one winner, one conflict and no negative stock. |
| Repeated payment notification | Inspect the event ID, payment_notice row, channel marker and retry history. | Check provider delivery before replay. A crash between sending and recording success can duplicate a notice. |

**Sample review exchange.** A reviewer asks, “Why accept totalAmount in the request if the server computes the price?” A useful answer is, “It captures the amount the customer agreed to. I recompute the amount from validated lines and the server fee. A mismatch returns 409 before any reservation. The tampered-total test verifies the absence of stock calls.” This is rehearsal, not a review attributed to another person.

**Pull request checklist**

- State the user-visible change and link the story, contracts, migration and test evidence.
- Include a desktop and phone screenshot, a normal request, a declined request and the expected HTTP statuses.
- Verify that public DTOs omit delivery phone, full address, email, tokens, session IDs and request keys.
- Check that a previous catalogue row still loads and that the existing card path cannot charge a cash order.
- Request a review of concurrency, config and rollback. Respond to feedback with a focused change and rerun affected checks. A draft PR alone is no evidence of reviewer approval.

## 5 · Release and operate

This is a proposed release process. The workspace contains a local implementation and tests. There was no staging or production deployment.

1. **Prepare.** Review the source diff, dependency advisories, access controls and private service networking. Use environment-managed credentials, separate MySQL schemas and approved test accounts. Remove demo data and credentials. Disable SQL logging of sensitive details. Ensure a backup can be restored.
2. **Migrate.** Inspect the actual schema and the Flyway history first. For existing installations validate the original Product, Cart and Order manual upgrades, then per-service V2. Apply [Product V3](../product-service/src/main/resources/db/migration/V3__variant_manufacturer_reference_and_color.sql) and [Order V3](../order-service/src/main/resources/db/migration/V3__cash_checkout.sql) in the correct schemas. Payment has its own V3. Never rerun upgrade SQL against generated tables. Rehearse on a restored snapshot before real traffic.
3. **Stage.** Verify discovery and routing with the normal profiles. Validate the new backend contracts before enabling the client. Run smoke, concurrency and authorised sandbox checks. Confirm actual dispatch, notification, returns and customer support procedures with their owners. The local demo disables those provider calls.
4. **Roll out.** A release owner would approve the change, enable the client for a small group, compare request volume and failure rates, and verify reconciliation. No rollout scale or SLA is established here.
5. **Recover.** Disable new cash placements if a defect appears. Preserve pending orders and holds. Do not blindly revert Order to a version that cannot recover new cash states. Drain or reconcile affected orders first. Prefer compatible fixes, retain additive columns and rehearse rollback. Never overwrite later orders with an old database backup.
6. **Maintain.** Monitor 401, 409 and 5xx rates separately, latency, ageing pending orders, held stock, unsent payment notices and dead letters. The inherited metrics endpoint supplies infrastructure metrics. Domain-specific alerts and dashboards are a proposed addition. Triage with correlation IDs, document impact, add a regression test, verify a fix and communicate the outcome.

## Definition of done for this exercise

A peer can build the demo from the source, reproduce the two-configuration scenario, explain a rejected quote, cancel safely, inspect the staff transition and identify what remains simulated. Deployment requires additional acceptance evidence. An interview claim requires your own contribution evidence.
