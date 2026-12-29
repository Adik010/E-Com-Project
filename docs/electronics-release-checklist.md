# Electronics catalogue and cart — release candidate

> Historical document. See the [current service comparison](01-research-and-gap-analysis.md) and [local run instructions](02-practical-guide.md) for the wissal-store branch.

Independent Wissal Store-inspired case study; not the retailer's production system.

## Scope
Product variants, catalogue filters, administration, image validation, authenticated carts, server-side pricing, stock checks and Order integration. Auth and Order changes support the Product/Cart scope.

## Deployment prerequisites
- Review draft PR #1 and require green Product and Cart CI.
- Configure matching nonempty JWT secrets securely across services; do not commit credentials.
- Configure MySQL, Eureka, S3 permissions and multipart limits.
- Back up databases and stop writers before applying the manual SQL migrations.
- Apply Product PROD-109 migration, Cart CART-101 migration and Order CART-112 migration before starting changed services. Inspect existing schemas first; do not rerun already applied migrations.
- Seed category, subcategory, product, brand and active variants with explicit stock and DZD prices.
- Start Eureka, Auth, Product, Cart, Order and Gateway; verify registration and health.

## Acceptance checks (not yet executed against live services)
- Authenticate a customer and a store user; verify role restrictions.
- Create product/brand/variants, search and filter, retrieve details.
- Upload allowed image and reject invalid image.
- Add two variants of same product; verify separate lines and subtotal.
- Repeat same variant; verify merged quantity; reject excess stock.
- Verify another customer cannot read or mutate cart.
- Change price or stock; verify checkout rejects stale cart.
- Place valid order; verify owner and variant IDs persisted and cart cleared.

## Release blockers
Guest carts and merge are not implemented. Legacy ownerless carts require a migration policy. No stock reservation, checkout idempotency or atomic order/cart clearing. Image count check is not concurrency-safe and batch uploads may partially succeed. Public catalogue and controlled staff provisioning remain unresolved. Stripe sandbox currency/amount and redirect-based payment confirmation are not suitable for DZD production checkout. Live AWS, MySQL migration and end-to-end verification are outstanding. Do not merge or deploy as production-ready.

## Rollback
Stop writers; restore reviewed database backups if required; redeploy prior compatible service versions. Preserve new order records before any destructive restoration. Test rollback in a disposable environment first.
