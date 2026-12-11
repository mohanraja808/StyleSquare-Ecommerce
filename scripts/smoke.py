"""Run against a fresh or disposable StyleSquare demo deployment."""
import argparse
import json
import os
import re
import time
import urllib.error
import urllib.request
import uuid


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base", nargs="?", default="http://localhost:8080")
    parser.add_argument("--skip-sandbox", action="store_true")
    parser.add_argument("--mailpit", help="Optional Mailpit base URL for verifying password recovery")
    args = parser.parse_args()
    base = args.base.rstrip("/")

    def call(method, path, body=None, token=None, expect=200, key=None):
        headers = {"Accept": "application/json"}
        data = None
        if body is not None:
            data = json.dumps(body).encode()
            headers["Content-Type"] = "application/json"
        if token:
            headers["Authorization"] = f"Bearer {token}"
        if key:
            headers["Idempotency-Key"] = key
        request = urllib.request.Request(base + "/api" + path, data=data, headers=headers, method=method)
        try:
            response = urllib.request.urlopen(request, timeout=15)
        except urllib.error.HTTPError as failure:
            response = failure
        with response:
            content = response.read().decode()
            if response.status != expect:
                raise AssertionError(f"{method} {path}: expected {expect}; got {response.status} {content}")
            return json.loads(content) if content else None

    unique = uuid.uuid4().hex[:12]
    email = f"customer-{unique}@stylesquare.test"
    password = uuid.uuid4().hex
    identity = {"email": email, "password": password}
    customer = call("POST", "/auth/register", {**identity, "name": "Sample shopper"}, expect=201)["token"]
    call("POST", "/auth/login", {**identity, "password": "incorrect-password"}, expect=401)
    call("GET", "/admin/dashboard", token=customer, expect=403)
    call("GET", "/cart", expect=401)
    outsider = call("POST", "/auth/register", {
        "email": f"other-{unique}@stylesquare.test", "name": "Another shopper", "password": password
    }, expect=201)["token"]

    catalog = call("GET", "/products?q=Northline&category=Men&brand=Northline&size=M&color=Blue"
                           "&min=1000&max=2000&sort=price-asc&limit=3")
    assert catalog["total"] == 1, catalog
    product = call("GET", f"/products/{catalog['items'][0]['id']}", token=customer)
    assert product["category"] == "Men" and product["images"], product
    product_id = product["id"]
    variant = next(v for v in product["variants"] if v["size"] == "M" and v["color"] == "Blue")
    variant_id = variant["id"]
    call("POST", f"/products/{product_id}/view", token=customer)
    assert call("GET", "/recommendations/recently-viewed", token=customer)[0]["id"] == product_id
    assert call("GET", "/recommendations/recently-viewed", token=outsider) == []
    for route in ("trending", f"similar/{product_id}", f"frequently-bought-together/{product_id}", "personalized"):
        assert call("GET", "/recommendations/" + route, token=customer), route

    call("PUT", f"/wishlist/{product_id}", token=customer)
    call("PUT", f"/wishlist/{product_id}", token=customer)
    assert len(call("GET", "/wishlist", token=customer)) == 1
    path = f"/cart/items/{variant_id}"
    assert call("POST", f"/wishlist/{product_id}/cart", {"variantId": variant_id}, customer)["count"] == 1
    assert call("GET", "/wishlist", token=customer) == []
    call("POST", path, {"quantity": 99}, customer, expect=409)
    bag = call("POST", path, {"quantity": 1}, customer)
    assert len(bag["items"]) == 1 and bag["count"] == 2
    assert call("PUT", path, {"quantity": 1}, customer)["count"] == 1
    assert call("PUT", "/cart/coupon", {"code": "unknown"}, customer, expect=400) is not None
    assert call("PUT", "/cart/coupon", {"code": "FIRSTLOOK"}, customer)["couponDiscount"] == 169.90
    assert call("GET", "/recommendations/cart", token=customer)
    call("POST", "/auth/logout", token=customer, expect=204)
    call("GET", "/cart", token=customer, expect=401)
    customer = call("POST", "/auth/login", identity)["token"]
    assert call("GET", "/cart", token=customer)["count"] == 1

    address_id = call("POST", "/addresses", {
        "recipient": "Sample shopper", "line": "12 Sample Road", "city": "Pune", "state": "Maharashtra",
        "postal": "411001", "phone": "9999999999"
    }, customer, expect=201)["id"]
    call("POST", "/orders", {"addressId": address_id, "method": "COD"}, outsider, expect=404, key=uuid.uuid4().hex)
    checkout = {"addressId": address_id, "method": "COD"}
    key = uuid.uuid4().hex
    placed = call("POST", "/orders", checkout, customer, key=key)
    order_id = placed["id"]
    assert placed["status"] == "PLACED" and placed["total"] == 1529.10
    repeat = call("POST", "/orders", checkout, customer, key=key)
    assert repeat["id"] == order_id
    call("GET", f"/orders/{order_id}", token=outsider, expect=404)
    assert call("GET", "/cart", token=customer)["count"] == 0

    admin_email = os.environ.get("STYLESQUARE_TEST_ADMIN_EMAIL")
    admin_password = os.environ.get("STYLESQUARE_TEST_ADMIN_PASSWORD")
    if admin_email and admin_password:
        admin = call("POST", "/auth/login", {"email": admin_email, "password": admin_password})["token"]
        call("GET", "/admin/dashboard", token=admin)
        options = call("GET", "/catalog/options")
        new_product = call("POST", "/admin/products", {
            "name": f"Smoke test {unique}", "brandId": options["brands"][0]["id"],
            "categoryId": options["categories"][0]["id"], "description": "Temporary product", "specifications": "Cotton",
            "productType": "T-shirt", "originalPrice": 1000, "price": 500, "active": True, "images": []
        }, admin)["id"]
        new_variant = call("POST", f"/admin/products/{new_product}/variants", {
            "sku": f"SMOKE-{unique}", "size": "M", "color": "Green", "stock": 1
        }, admin)["id"]
        call("PUT", f"/admin/variants/{new_variant}/stock", {"stock": 5}, admin)
        assert call("GET", f"/products/{new_product}")["variants"][0]["stock"] == 5
        call("DELETE", f"/admin/products/{new_product}", token=admin)
        call("GET", f"/products/{new_product}", expect=404)
        call("PATCH", f"/admin/orders/{order_id}", {"status": "DELIVERED"}, admin, expect=409)
        for status in ("CONFIRMED", "PACKED", "SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED"):
            moved = call("PATCH", f"/admin/orders/{order_id}", {"status": status}, admin)
            assert moved["status"] == status
        assert moved["payment_status"] == "PAID" and len(moved["timeline"]) == 6
        call("PUT", f"/products/{product_id}/review", {"rating": 4, "body": "Great fit."}, customer)
        assert call("GET", "/products?q=Northline&rating=4")["total"] == 1
        call("PATCH", f"/admin/reviews/{product_id}/{call('GET', '/account', token=customer)['id']}",
             {"enabled": False}, admin)
    else:
        assert call("POST", f"/orders/{order_id}/cancel", token=customer)["status"] == "CANCELLED"

    if not args.skip_sandbox:
        assert "SANDBOX" in call("GET", "/orders/methods", token=customer)
        call("POST", path, {"quantity": 1}, customer)
        online = call("POST", "/orders", {**checkout, "method": "SANDBOX"}, customer, key=uuid.uuid4().hex)
        online_id = online["id"]
        assert online["status"] == "AWAITING_PAYMENT"
        call("POST", f"/payments/{online_id}/sandbox", token=outsider, expect=404)
        paid = call("POST", f"/payments/{online_id}/sandbox", token=customer)
        assert paid["payment_status"] == "PAID"
        still_paid = call("POST", f"/payments/{online_id}/sandbox", token=customer)
        assert paid["transaction_id"] == still_paid["transaction_id"]
        cancelled = call("POST", f"/orders/{online_id}/cancel", token=customer)
        assert cancelled["payment_status"] == "REFUNDED"
        call("POST", f"/orders/{online_id}/cancel", token=customer)
        current = call("GET", f"/products/{product_id}")["variants"]
        final_stock = next(item["stock"] for item in current if item["id"] == variant_id)
        assert final_stock == variant["stock"] - (1 if admin_email and admin_password else 0)

    if args.mailpit:
        mailpit = args.mailpit.rstrip("/")
        call("POST", "/auth/forgot", {"email": email}, expect=204)
        message_id = None
        for _ in range(8):
            with urllib.request.urlopen(mailpit + "/api/v1/messages", timeout=5) as response:
                messages = json.load(response)["messages"]
            message_id = next((message["ID"] for message in messages
                               if any(receiver["Address"] == email for receiver in message["To"])), None)
            if message_id:
                break
            time.sleep(0.5)
        assert message_id, "Password reset email did not arrive."
        with urllib.request.urlopen(mailpit + "/api/v1/message/" + message_id, timeout=5) as response:
            body = json.load(response)["Text"]
        reset = re.search(r"/reset\?token=([a-f0-9-]+)", body)
        assert reset, "Email did not contain a password reset link."
        updated = {"token": reset.group(1), "password": uuid.uuid4().hex}
        call("POST", "/auth/reset", updated, expect=204)
        call("POST", "/auth/reset", updated, expect=400)
        call("GET", "/account", token=customer, expect=401)
        call("POST", "/auth/login", identity, expect=401)
        assert call("POST", "/auth/login", {"email": email, "password": updated["password"]})["token"]

    print("StyleSquare API smoke test passed.")


if __name__ == "__main__":
    main()


