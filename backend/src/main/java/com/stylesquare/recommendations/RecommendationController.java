package com.stylesquare.recommendations;

import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.stylesquare.security.Accounts.userId;

@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {
    private final RecommendationService service;
    private final ProductSimilarityService similarity;
    private final TrendingProductService trending;

    public RecommendationController(RecommendationService service, ProductSimilarityService similarity, TrendingProductService trending) {
        this.service = service;
        this.similarity = similarity;
        this.trending = trending;
    }

    @GetMapping("/personalized")
    List<Map<String,Object>> personalized(@AuthenticationPrincipal Jwt user) {
        return service.personalized(userId(user));
    }

    @GetMapping("/recently-viewed")
    List<Map<String,Object>> recent(@AuthenticationPrincipal Jwt user) {
        return service.recentlyViewed(userId(user));
    }

    @GetMapping("/cart")
    List<Map<String,Object>> cart(@AuthenticationPrincipal Jwt user) {
        return service.cart(userId(user));
    }

    @GetMapping("/trending")
    List<Map<String,Object>> trending() { return trending.trending(); }

    @GetMapping("/similar/{id}")
    List<Map<String,Object>> similar(@PathVariable long id) { return similarity.similar(id); }

    @GetMapping("/frequently-bought-together/{id}")
    List<Map<String,Object>> together(@PathVariable long id) { return similarity.together(id); }
}

