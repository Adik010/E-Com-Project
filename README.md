# Wissal Store | Electronics retail case study

An independent Java and Angular implementation using the public shopping journey as a reference. This is a local prototype built on [Adik010/E-Com-Project](https://github.com/Adik010/E-Com-Project) at [879f994](https://github.com/Adik010/E-Com-Project/commit/879f994). It makes no claim of retailer employment or deployment.

## Start here

1. [Research, sources, branches and service comparison](docs/01-research-and-gap-analysis.md)
2. [Run a two-configuration checkout and trace the code](docs/02-practical-guide.md)
3. [Practise a delivery lifecycle in a hypothetical TapQuik team](docs/03-development-lifecycle.md)
4. [Prepare an evidence-based interview narrative](docs/04-interview-guide.md)

## Run locally

On the machine with the repository, use JDK 17, Python 3.10+, Node 24 and npm. Maven 3.9 is recommended. Maven wrappers are included. From the repository root run

```bash
python3 scripts/demo.py
```

Open the printed URL. Use the disposable account **client** with password **demo-local-only**. Keep the fictional contact details. Stop with Ctrl+C. To run the scripted gateway exercise and shut down automatically, use `python3 scripts/demo.py --check` instead. On an unchanged build add `--skip-build`. The [practical guide](docs/02-practical-guide.md) covers browser testing and debugging.

[Desktop catalogue](docs/screens/catalogue.png) · [Mobile checkout](docs/screens/checkout.png) · [OpenAPI definition](docs/checkout.yaml)

The local build runs five real JVMs and the Angular client on loopback, using ephemeral H2 storage and direct service URLs. It does not connect to providers. The demo supports physical goods, Sétif and Alger, manual confirmation and cash collection via API. All prices, availability, shipping rules and hold durations used here are examples. The original Stripe and notification integration remains separate.

## What changed

| Inherited scope | New local work |
|---|---|
| Java 17 services, gateway, identity, variant catalogue, authoritative cart prices, merge, locking and checkout validation | Colour and manufacturer reference across variant writes, search, product details and catalogue projection |
| Order idempotency, versioned clear, inventory holds and card settlement | Delivery quote, cash order snapshot, owner status and cancellation, staff confirmation and collection, 24-hour unconfirmed hold recovery |
| Existing CI, migration fixtures and integration tests | Angular storefront with eight illustrated models and ten configurations, separate local profiles through launch arguments, gateway and browser exercises, new migrations and test coverage |

## Verification on the local branch

| Scope | Observed result |
|---|---|
| Product | 59 passed, including MySQL migration/repository and Redis checks. The separate Testcontainers wrapper was skipped. Its underlying last-unit race was run directly against isolated MySQL 8.4 and passed five repetitions. |
| Cart | 26 passed including MySQL migration, concurrent locking and merge rollback. |
| Auth | 4 passed. |
| Isolated checkout integration script | 23 passed with no skips across Gateway (1), Order (11), Payment (5), Notification (4) and Product (2). Some overlap other suites. Stripe, SMS and email use local fixtures. |
| Order upgrade | V2 and V3 SQL applied to a disposable MySQL 8.4 orders table. A sample historical card row preserved its total, with no delivery data. H2 migration coverage is also part of the Order tests. |
| Full local journey | Gateway checks passed for stale quotes, repeated submissions, ownership, release, pickup and collection. Chromium placed and cancelled at 1440 px and 390 px, with an additional horizontal-overflow check at 320 px. |

## Before any release

The older handover, startup instructions and checklist document earlier stages. For the current code use the [lifecycle and release guide](docs/03-development-lifecycle.md) alongside the [card integration notes](docs/checkout.md). Product and Order now each have their own V3 migration. The demo does not cover a restored live schema, discovery-enabled staging, provider credentials, real dispatch, digital fulfilment, customer verification emails or nationwide rates. The working Git branch is local.
