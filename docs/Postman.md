# API checks in Postman

Use a disposable demo database. The examples assume **baseUrl** is `http://localhost:8080`. Set the Postman collection authorization to **Bearer Token** with value `{{token}}`. Set public requests to **No Auth**. Send JSON for requests with bodies.

| Step | Method and URL | Body or expected result |
| --- | --- | --- |
| Register | `POST {{baseUrl}}/api/auth/register` | `{"name":"Demo Shopper","email":"shopper@example.test","password":"choose-a-long-test-password"}`. Expect 201. Save `token` from the response. |
| Sign in | `POST {{baseUrl}}/api/auth/login` | `{"email":"shopper@example.test","password":"choose-a-long-test-password"}`. Expect 200 and a JWT. |
| Browse | `GET {{baseUrl}}/api/products?q=Oxford&size=M&color=Blue&sort=price-asc` | Expect 200 and a paginated result. Save a product ID. |
| View details | `GET {{baseUrl}}/api/products/{{productId}}` | Save the chosen variant's ID from `variants`. |
| Record a view | `POST {{baseUrl}}/api/products/{{productId}}/view` | Expect 200. |
| View recommendations | `GET {{baseUrl}}/api/recommendations/personalized` | Expect 200 and product cards. |
| Save to wishlist | `PUT {{baseUrl}}/api/wishlist/{{productId}}` | Expect 200. Repeat it and verify a single saved product. |
| Add a variant | `POST {{baseUrl}}/api/cart/items/{{variantId}}` | `{"quantity":1}`. Expect 200 and a server-calculated quote. |
| Check stock enforcement | `PUT {{baseUrl}}/api/cart/items/{{variantId}}` | `{"quantity":99}`. Expect 409 when fewer than 99 units remain. |
| Apply a coupon | `PUT {{baseUrl}}/api/cart/coupon` | `{"code":"FIRSTLOOK"}`. For eligible demo bags, expect a nonzero coupon discount. |
| Save an address | `POST {{baseUrl}}/api/addresses` | `{"recipient":"Demo Shopper","line":"12 Sample Road","city":"Pune","state":"Maharashtra","postal":"411001","phone":"9999999999"}`. Expect 201. Save `id` as `addressId`. |
| Place order | `POST {{baseUrl}}/api/orders` | Add `Idempotency-Key: postman-demo-order-001`. Send `{"addressId":{{addressId}},"method":"COD"}`. Expect 200 and `PLACED`. Save `id` as `orderId`. Replay the same request and compare IDs. |
| Track order | `GET {{baseUrl}}/api/orders/{{orderId}}` | Expect 200 with the item, delivery snapshot, and status timeline. |
| Test authorization | `GET {{baseUrl}}/api/admin/dashboard` | Expect 403 for a customer. Sign in as the configured administrator and retry for 200. |
| Advance status | `PATCH {{baseUrl}}/api/admin/orders/{{orderId}}` | With the admin token, send `{"status":"CONFIRMED"}`. Expect 200 and a new timeline entry. |

To test the local payment simulator, start a new checkout with method `SANDBOX` and a fresh idempotency key. The result starts at `AWAITING_PAYMENT`. Send `POST /api/payments/{id}/sandbox`, check for `PAID`, then send `POST /api/orders/{id}/cancel` and check for `REFUNDED`.

Save a session token from an authentication response using Postman's **Tests** script.

```javascript
pm.collectionVariables.set('token', pm.response.json().token);
```

The OpenAPI description is served at `/v3/api-docs`. Import that URL to browse the remaining endpoints, including admin CRUD and the Razorpay payment callbacks.

