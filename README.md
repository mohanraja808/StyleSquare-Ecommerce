# StyleSquare

StyleSquare is an INR fashion storefront for customers and store administrators. The application uses a modular monolith and a separate React frontend.

[Windows setup and project walkthrough in Tenglish](docs/Windows-Guide-Tenglish.md)

## Phases 1–3 · Requirements, architecture and database design

| Module | Responsibilities |
| --- | --- |
| Accounts | Registration, authentication, profiles, delivery addresses and administrator authorization |
| Catalog | Brands, categories, product search, product media and size/color inventory |
| Shopping | Saved bag, wishlist, server-side quotes and coupons |
| Fulfillment | Transactional checkout, order snapshots, tracking and cancellation |
| Recommendations | Product affinity, purchase pairings and customer-specific browsing history |
| Administration | Catalog, fulfillment, coupons and store metrics |

Customers browse → select a variant → save it to their bag → pick an address → check out → track fulfillment. Administrators control stock and advance orders through fulfillment. The public catalog is readable without an account.

```mermaid
flowchart LR
  Customer --> React
  Admin --> React
  React -->|Same-origin REST| Nginx
  Nginx --> SpringBoot
  SpringBoot --> Security
  SpringBoot --> Commerce
  SpringBoot --> Catalog
  Commerce --> MySQL
  Catalog --> MySQL
  Security --> MySQL
```

```mermaid
erDiagram
  USERS ||--o{ USER_ROLES : has
  ROLES ||--o{ USER_ROLES : grants
  USERS ||--o{ ADDRESSES : saves
  USERS ||--|| CARTS : owns
  USERS ||--|| WISHLISTS : owns
  CARTS ||--o{ CART_ITEMS : contains
  WISHLISTS ||--o{ WISHLIST_ITEMS : contains
  BRANDS ||--o{ PRODUCTS : labels
  CATEGORIES ||--o{ PRODUCTS : classifies
  PRODUCTS ||--o{ PRODUCT_IMAGES : displays
  PRODUCTS ||--o{ PRODUCT_VARIANTS : offers
  PRODUCTS ||--o{ WISHLIST_ITEMS : saves
  PRODUCT_VARIANTS ||--o{ CART_ITEMS : selects
  USERS ||--o{ ORDERS : places
  COUPONS ||--o{ ORDERS : discounts
  ORDERS ||--o{ ORDER_ITEMS : snapshots
  ORDERS ||--|| PAYMENTS : records
  PRODUCTS ||--o{ REVIEWS : receives
  USERS ||--o{ PRODUCT_VIEWS : browses
  USERS ||--o{ USER_INTERACTIONS : generates
  PRODUCTS ||--o{ PRODUCT_RECOMMENDATIONS : relates
```

## Development order

1. Establish the schema and sample catalog.
2. Build authorization, catalog search, account persistence and shopping transactions.
3. Build the React routes and connect them to the APIs.
4. Build, test the purchase lifecycle and deploy with Docker Compose.

Flyway applies database changes on startup. Product availability belongs to a variant. Checkout snapshots item names, prices and address, applies an idempotency key, and writes stock and order changes in a single database transaction.


## Run locally with Docker Compose

Install Docker with Linux containers and Docker Compose v2. Open this project directory and copy `.env.example` to `.env`. Set unique values for `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, and `JWT_SECRET`. Use at least 32 random bytes for the JWT secret. Set `ADMIN_EMAIL` and a strong password of at least 12 characters to bootstrap an administrator on an empty database. The bootstrap process leaves an existing account's role and password intact.

```powershell
Copy-Item .env.example .env
# Edit .env with your own secrets before running Compose.
docker compose --profile mail config --quiet
docker compose --profile mail up --build -d --wait
docker compose ps
```

Open [StyleSquare](http://localhost:8080), [Swagger UI](http://localhost:8080/swagger-ui/index.html), or the [local mail inbox](http://localhost:8025). The demo catalog includes the `FIRSTLOOK` coupon. The `SANDBOX` checkout method simulates a payment without external credentials. For cash on delivery, the payment is recorded as paid when the administrator marks the order delivered.

The published storefront port binds to localhost by default. MySQL and the API run on the Compose network. MySQL's named volume persists customers, media, bag contents, and orders between restarts. Stop the stack with `docker compose --profile mail down`.

## Native development

Provide Java 21, Maven 3.9+, Node 22, and a running MySQL 8 service. Use a dedicated database and account with permissions on that schema. For example, execute the following as a MySQL administrator, replacing the example password with a random value.

```sql
CREATE DATABASE stylesquare CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'stylesquare'@'localhost' IDENTIFIED BY '<random-password>';
GRANT ALL ON stylesquare.* TO 'stylesquare'@'localhost';
```

Set `DB_URL=jdbc:mysql://127.0.0.1:3306/stylesquare`, `DB_USER`, `DB_PASSWORD`, and `JWT_SECRET` in the backend process environment. Set `SERVER_PORT=8081` and `STOREFRONT_URL=http://127.0.0.1:5173` for Vite development. To enable demo data on a fresh schema set `SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/demo`, and enable `SHOP_SANDBOX_PAYMENTS=true` if desired.

```sh
mvn -f backend/pom.xml spring-boot:run
```

In a second terminal:

```sh
cd frontend
npm ci
npm run dev
```

The Vite proxy uses `http://127.0.0.1:8081` by default and accepts a `STYLESQUARE_API` override. Frontend and backend requests share a browser origin in development and deployment. Spring Security uses bearer tokens with a one-hour lifetime and revocation on logout, account disablement, or password change.

## Testing and API documentation

```sh
mvn -f backend/pom.xml verify
npm --prefix frontend ci
npm --prefix frontend run build
python scripts/smoke.py http://localhost:8080
```

Run the smoke script against a disposable demo database. It creates customer accounts, orders, and optional admin-managed records. Set `STYLESQUARE_TEST_ADMIN_EMAIL` and `STYLESQUARE_TEST_ADMIN_PASSWORD` to cover administrator fulfillment and product operations. Pass `--skip-sandbox` if cash on delivery is the only configured method. Pass a Mailpit URL with `--mailpit http://localhost:8025` to verify one-time password recovery. Follow [Postman checks](docs/Postman.md) for individual API requests.

## Production deployment

Run Compose on a Linux Docker host behind a TLS-enabled reverse proxy. Bind the Compose storefront to the proxy's private interface and set `STOREFRONT_URL` to the final HTTPS origin. Forward HTTPS metadata and overwrite client-supplied forwarding headers at the external proxy. Configure encrypted and authenticated SMTP for password recovery. Keep `SHOP_SANDBOX_PAYMENTS=false` and `SPRING_FLYWAY_LOCATIONS=classpath:db/migration` on a fresh production database, then create the catalog in the admin interface. Restrict access to administrative domains and API documentation through your deployment controls where appropriate. Back up the MySQL volume before releasing updates. Keep `.env` and all environment secrets outside source control.

### Razorpay

Set `RAZORPAY_KEY`, `RAZORPAY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET`. Configure automatic capture and an HTTPS webhook to `/api/payments/webhook` for `payment.captured`, `refund.processed` and `refund.failed`. Start with provider test keys. Verification checks the checkout HMAC plus the provider's captured status, order, currency, and amount. The webhook validates the signature over the original request bytes. Unpaid reservations expire after 30 minutes. A late captured payment on a cancelled order triggers a refund. Reconcile failed refunds or external request timeouts from the payment provider dashboard. [Razorpay Web Checkout documentation](https://razorpay.com/docs/payments/payment-gateway/web-integration/standard/integration-steps/)

## Important files

| Path | Purpose |
| --- | --- |
| `backend/src/main/resources/db/migration/` | Flyway schema and versioned database changes |
| `backend/src/main/resources/db/demo/` | Opt-in catalog, inventory, pairing rules and sample coupon |
| `backend/src/main/java/com/stylesquare/security/` | JWT security, role checks, account creation and password recovery |
| `backend/src/main/java/com/stylesquare/catalog/` | JPA product detail, filtered catalog queries, reviews and image streaming |
| `backend/src/main/java/com/stylesquare/commerce/` | Bag, wishlist, pricing, checkout, payment, refund and fulfillment |
| `backend/src/main/java/com/stylesquare/recommendations/` | Behavior tracking, affinity scoring and product pairings |
| `backend/src/main/java/com/stylesquare/admin/` | Catalog, inventory, coupon, review, and order administration |
| `frontend/src/pages/` | React storefront, account, checkout, tracking, and admin screens |
| `frontend/nginx.conf` | SPA routing, same-origin API proxy, and authentication rate limiting |
| `compose.yml` | Storefront, Java API, MySQL and optional local mail inbox |
| `.github/workflows/build.yml` | Java and React build checks for GitHub |

## Follow-on work

Add carrier tracking, inventory audit history, a background jobs outbox for gateway reconciliation, and consent and retention controls for browsing history. The demo uses illustrative Unsplash photos. Replace them with product-specific photography for a commercial store.

## Photography

The illustrations use images distributed under the [Unsplash License](https://unsplash.com/license). The files are bundled with the frontend so the sample catalog works without an image server.

[Storefront hero](https://images.unsplash.com/photo-1483985988355-763728e1935b) ·
[Weekend shirt](https://images.unsplash.com/photo-1539109136881-3be0616acf4b) ·
[Midi dress](https://images.unsplash.com/photo-1595777457583-95e059d581b8) ·
[Oxford shirt](https://images.unsplash.com/photo-1598033129183-c4f50c736f10) ·
[Denim](https://images.unsplash.com/photo-1541099649105-f69ad21f3246) ·
[Carryall](https://images.unsplash.com/photo-1548036328-c9fa89d128fa) ·
[Sneakers](https://images.unsplash.com/photo-1549298916-b41d501d3772) ·
[Kids](https://images.unsplash.com/photo-1518831959646-742c3a14ebf7) ·
[Beauty](https://images.unsplash.com/photo-1608248543803-ba4f8c70ae0b) ·
[Home](https://images.unsplash.com/photo-1490312278390-ab64016e0aa9) ·
[Socks](https://images.unsplash.com/photo-1586350977771-b3b0abd50c82).


## Screenshots

[Desktop storefront](docs/screenshots/storefront.png) · [Mobile storefront](docs/screenshots/mobile.png) · [Shopping bag](docs/screenshots/shopping-bag.png) · [Admin dashboard](docs/screenshots/admin.png)

## Verified locally

The Java 21 package and three JUnit/Mockito tests passed. Vite created a production build. The API smoke test ran against MySQL 8.0.42 through Nginx and checked catalog filters, shopping bag persistence, authorized fulfillment, idempotent orders, simulated payment and refund, and password reset through Mailpit. Desktop and mobile Chromium checks covered the storefront, browser checkout, password recovery, and admin dashboard. Compose configuration and base image tags were validated. The Windows host had no available Docker engine, so the running local deployment used native Nginx, Spring Boot, and MySQL. Live Razorpay testing requires provider credentials.
