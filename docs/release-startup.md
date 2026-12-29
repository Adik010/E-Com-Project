# Release candidate startup (local staging only)

> Historical document. See the [current service comparison](01-research-and-gap-analysis.md) and [local run instructions](02-practical-guide.md) for the wissal-store branch.

Use disposable databases and test AWS resources. Do not deploy to production.

## Prerequisites
Java 17, Maven or Maven wrapper, MySQL, PowerShell, Eureka.
Back up existing databases and follow electronics-release-checklist.md.
Create the baseline schemas before applying the manual migrations; release profiles validate rather than create schemas. Inspect legacy cart items and provision a STORE account through a trusted administrator; public store signup is disabled.

## Environment
In each service's separate terminal set SPRING_PROFILES_ACTIVE=release, EUREKA_URL=http://localhost:8761/eureka/, DB_URL to its own database, DB_USERNAME and DB_PASSWORD to its dedicated credentials. Set the same randomly generated JWT_SECRET (at least 32 UTF-8 bytes) for Auth, Product and Gateway. Product also needs AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_REGION and AWS_BUCKET_NAME. Never commit credentials.

## Startup order
Start MySQL, then the existing Eureka server on 8761 using its existing configuration. Start Auth (8086), Product (8082), Cart (8083), Order (8084), then Gateway (8080). From each service directory use mvn spring-boot:run (or its Maven wrapper). Confirm Eureka registrations and inspect startup logs. Payment and Notification are not required for the Product/Cart smoke test.

## Smoke test
Seed an active variant with at least two available units and a positive price using authorized catalogue administration. From repository root:
```powershell
./scripts/acceptance-smoke.ps1 -VariantId 101
```
Replace 101 with the actual seeded ID. The script creates and clears a disposable guest cart; it leaves the empty cart record. Run only in a test environment. Additional manual acceptance: login, associate guest cart, merge into owned cart, reject foreign ownership, validate checkout, test S3 upload and verify database rows. No live execution has yet been verified.

## Release gate
Require passing CI, review of migration and configuration, and successful live acceptance. Order/payment consistency and inventory reservation remain blockers for production.
