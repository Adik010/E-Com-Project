# Electronics commerce — project handover

> Historical document. See the [current service comparison](01-research-and-gap-analysis.md) and [local run instructions](02-practical-guide.md) for the wissal-store branch.
Independent Wissal Store-inspired case study, not work performed for the retailer.

## Ownership
Product: catalogue, variant SKU, search/filter/pagination, admin, image upload validation, JWT access, product validation API.
Cart: guest and customer carts, authoritative prices, variant identity, quantity/stock checks, subtotal, ownership, association, merge and checkout validation.
Auth, Gateway and Order changes support these two services. Payment and Notification remain baseline integrations.

## Evidence
Product 47/47: https://github.com/Adik010/E-Com-Project/actions/runs/51021355383
Cart 19/19, Auth 3/3, MySQL migration and locking 2/2: https://github.com/Adik010/E-Com-Project/actions/runs/51022155409
71 of 72 tests verified passing across runs. Merge rollback test blocked by Maven Central HTTP 429 before execution. Retry: https://github.com/Adik010/E-Com-Project/actions/runs/51023527252
BUG-CART-001 variant collision, BUG-CART-002 compilation, BUG-CART-003 guest retrieval regression fixes verified.

## Handover
Draft PR: https://github.com/Adik010/E-Com-Project/pull/1
Read release-startup.md and electronics-release-checklist.md. The latter is the earlier baseline checklist; this handover supersedes its outdated guest-cart/public-catalogue implementation status.
Apply migrations only after backups and schema inspection. Release profiles validate schemas. Execute scripts/acceptance-smoke.ps1 against disposable staging data.
Guest association and merge are implemented, not yet live-tested. Guest UUID is a bearer capability; expiry, rate limits and log redaction remain open. Legacy ownerless carts require review.
Public catalogue is implemented. Public STORE registration is blocked; controlled provisioning remains open.
S3 live validation, image count race and batch atomicity remain open.
Order stock reservation, idempotency, versioned cart clearing, payment verification and notification contact data remain open. Angular UI and production deployment are not delivered.

## Release decision
Keep PR in draft. Do not merge or deploy on the basis of unit tests alone. Require remaining CI, live acceptance, review, secure configuration and migration rehearsal. No production release or real retailer employment is claimed.
