package com.stylesquare.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.stylesquare.common.Rows;
import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {
    static final String ISSUER = "stylesquare";

    @Bean
    SecretKeySpec signingKey(@Value("${shop.jwt-secret}") String value) {
        var bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes.");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKeySpec key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKeySpec key, Rows rows) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(
            new JwtIssuerValidator(ISSUER), jwt -> {
                var active = rows.list("SELECT id FROM users WHERE id=? AND enabled=TRUE AND token_version=?",
                    jwt.getSubject(), jwt.getClaims().get("ver"));
                return active.isEmpty()
                    ? org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.failure(
                        new org.springframework.security.oauth2.core.OAuth2Error("invalid_token"))
                    : org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success();
            }));
        return decoder;
    }

    @Bean
    BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        var jwt = new JwtAuthenticationConverter();
        jwt.setJwtGrantedAuthoritiesConverter(roles);
        return http.csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                    "/api/auth/forgot", "/api/auth/reset", "/api/payments/webhook").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/products/**", "/api/recommendations/similar/**",
                    "/api/recommendations/frequently-bought-together/**", "/api/recommendations/trending",
                    "/api/catalog/**", "/actuator/health", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                .requestMatchers("/api/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/editorial/**", "/placeholder.svg",
                    "/shop", "/product/**", "/login", "/register", "/forgot", "/reset",
                    "/profile", "/bag", "/wishlist", "/checkout", "/orders", "/orders/**", "/admin").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth.jwt(config -> config.jwtAuthenticationConverter(jwt)))
            .build();
    }
}

