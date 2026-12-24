# agence-admin

Spring Modulith backend for Agence Colis. The Next.js portal and the Expo shipper app call this single app on port **8080**.

Open this folder in IntelliJ IDEA: **File → Open** and choose the project root. Trust the project, then set the Project SDK to Temurin 21:

`C:\Program Files\Eclipse Adoptium\jdk-21.0.12.8-hotspot`

IntelliJ imports the root `pom.xml` (`platform` + `app`).

| Module (package) | Role |
| --- | --- |
| `config` | Security, CORS, correlation headers, API errors (open) |
| `identity` | SHIPPER and PROVIDER accounts, shipper profile and address, agency travelers (`/api/agency/travelers`) |
| `provider` | Public agency card, verification, and agency analytics (`GET /api/providers/me/analytics`, `POST /api/providers/{id}/reviews`) |
| `media` | Signed uploads (Cloudflare R2) |
| `notification` | OTP mail, contact form, and the traveler welcome mail (login and password). Sends through Envoy `POST /api/v1/send` when `ENVOY_API_KEY` is set, otherwise SMTP. `POST /api/webhooks/envoy` receives signed delivery events |
| `payments` | Stripe Billing, Connect, parcel PaymentIntent |
| `logistics` | Feed, requests, kilos, tracking, agency handovers (`/api/agency/handovers`) |
| `messaging` | Threads with subject OFFER or SHIPMENT |
| `platform` | Shared library: `Money`, `ApiError`, JWT helpers, event types |

## Dependencies

- Java 21, Spring Boot 3.4.13, Spring Modulith 1.3.5
- One PostgreSQL database (`agence`) with **schema per module**
- Flyway, Spring Data JPA
- Stripe Java SDK on payments
- AWS SDK S3 client for Cloudflare R2 on media
- Cross-module work uses in-process Spring application events (no RabbitMQ)
- Transactional mail uses [Envoy](https://envoy.flowenagency.com/docs) when `ENVOY_API_KEY` is set (`ENVOY_BASE_URL` defaults to `https://envoy.flowenagency.com/api/v1`). Mail still stays off until `AGENCE_NOTIFY_EMAIL_ENABLED=true`. Without an Envoy key, SMTP (`MAIL_HOST`, `MAIL_PASSWORD`) is used instead. Delivery events come back on `POST /api/webhooks/envoy`, checked with `ENVOY_WEBHOOK_SECRET` (`whsec_…`, shown once in Console → Webhooks).

Infrastructure is in `docker-compose.yml` (Postgres). File storage uses Cloudflare R2 through the `AGENCE_R2_*` variables. Start Docker Desktop, then from this folder:

```powershell
docker compose up -d
```

`spring.docker.compose.enabled` is false so the app can still be compiled when the Docker daemon is stopped. Run configuration: `.run/agence-admin.run.xml`.

Route handlers are mapped and validated. They answer `501` until the use cases are filled in. Schemas and tables are in `app/src/main/resources/db/migration`.

## Stripe (single API)

Copy `.env.example` to `.env` or `app/.env` (both are gitignored). `application.yml` reads every deployment value as `${ENV_NAME:default}`. Stripe uses **two key sets** (`STRIPE_*_TEST` and `STRIPE_*_LIVE`); the active one is selected with `STRIPE_ACTIVE_ENVIRONMENT=test|live` (shown in Azence → Paramètres). Restart the API after switching.

CORS origins come from `AGENCE_CORS_ALLOWED_ORIGINS`. Stripe Connect return origins come from `PAYMENTS_CONNECT_TRUSTED_ORIGINS`. If the request `Origin` is in that list, the Account Link returns to that portal; otherwise the API uses `PAYMENTS_CONNECT_RETURN_URL`.

Clients read the publishable key for the active mode from `GET /api/billing/stripe-config` (no auth).
