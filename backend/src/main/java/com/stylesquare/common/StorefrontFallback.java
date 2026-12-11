package com.stylesquare.common;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Forwards React BrowserRouter routes to the bundled SPA entrypoint.
 */
@Controller
public class StorefrontFallback {
    @GetMapping({
        "/shop",
        "/product/{id}",
        "/login",
        "/register",
        "/forgot",
        "/reset",
        "/profile",
        "/bag",
        "/wishlist",
        "/checkout",
        "/orders",
        "/orders/{id}",
        "/orders/{id}/payment",
        "/admin"
    })
    public String index() {
        return "forward:/index.html";
    }
}
