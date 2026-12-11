package com.stylesquare.security;

import com.stylesquare.common.Rows;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static com.stylesquare.common.ApiErrors.*;

@RestController
@RequestMapping("/api")
public class Accounts {
    private final Rows rows;
    private final BCryptPasswordEncoder bcrypt;
    private final JwtEncoder jwt;
    private final JavaMailSender mail;
    private final String from;
    private final String storefront;
    private final String dummyHash;

    public Accounts(Rows rows, BCryptPasswordEncoder bcrypt, JwtEncoder jwt, JavaMailSender mail,
                    @Value("${shop.mail-from}") String from, @Value("${shop.storefront}") String storefront) {
        this.rows = rows;
        this.bcrypt = bcrypt;
        this.jwt = jwt;
        this.mail = mail;
        this.from = from;
        this.storefront = storefront;
        this.dummyHash = bcrypt.encode(UUID.randomUUID().toString());
    }

    public record Register(@NotBlank @Size(max=120) String name, @NotBlank @jakarta.validation.constraints.Email @Size(max=254) String email,
                           @NotBlank @Size(min=10,max=72) String password) {}
    public record Login(@NotBlank @jakarta.validation.constraints.Email @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}
    public record Email(@NotBlank @jakarta.validation.constraints.Email @Size(max=254) String email) {}
    public record Reset(@NotBlank @Size(max=80) String token, @NotBlank @Size(min=10,max=72) String password) {}
    public record Change(@NotBlank @Size(max=72) String current, @NotBlank @Size(min=10,max=72) String password) {}
    public record Name(@NotBlank @Size(max=120) String name) {}
    public record Address(@NotBlank @Size(max=120) String recipient, @NotBlank @Size(max=255) String line,
                          @NotBlank @Size(max=100) String city, @NotBlank @Size(max=100) String state,
                          @NotBlank @Size(max=12) String postal, @Pattern(regexp="[+0-9 ()-]{7,20}") @NotBlank String phone) {}

    @Bean
    ApplicationRunner adminBootstrap(@Value("${shop.admin-email}") String email,
                                     @Value("${shop.admin-password}") String password) {
        return args -> {
            if (email.isBlank() && password.isBlank()) return;
            if (email.isBlank() || password.length() < 12) throw new IllegalStateException("Set ADMIN_EMAIL and a 12+ character ADMIN_PASSWORD.");
            if (!rows.list("SELECT id FROM users WHERE email=?", normalized(email)).isEmpty()) return;
            new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(
                    Objects.requireNonNull(rows.jdbc().getDataSource()))).executeWithoutResult(status ->
                        create("Store administrator", email, password, "ADMIN"));
        };
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String, Object> register(@Valid @RequestBody Register body) {
        return session(create(body.name(), body.email(), body.password(), "CUSTOMER"));
    }

    private long create(String name, String email, String password, String role) {
        long user = rows.insert("INSERT INTO users(email,name,password_hash) VALUES(?,?,?)", normalized(email), name.trim(), encode(password));
        rows.update("INSERT INTO user_roles VALUES(?,?)", user, role);
        rows.update("INSERT INTO carts(user_id) VALUES(?)", user);
        rows.update("INSERT INTO wishlists VALUES(?)", user);
        return user;
    }

    @PostMapping("/auth/login")
    @Transactional
    Map<String, Object> login(@Valid @RequestBody Login body) {
        var user = rows.list("SELECT id,password_hash,enabled FROM users WHERE email=? FOR UPDATE", normalized(body.email()))
            .stream().findFirst().orElse(Map.of());
        boolean matches = body.password().getBytes(StandardCharsets.UTF_8).length <= 72 &&
            bcrypt.matches(body.password(), (String) user.getOrDefault("password_hash", dummyHash));
        if (!matches || user.isEmpty() || !Rows.flag(user, "enabled"))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        return session(Rows.id(user, "id"));
    }

    private Map<String, Object> session(long user) {
        var profile = profile(user);
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(SecurityConfiguration.ISSUER).subject(Long.toString(user))
            .issuedAt(now).expiresAt(now.plusSeconds(3600)).claim("roles", profile.get("roles"))
            .claim("ver", rows.one("SELECT token_version FROM users WHERE id=?", user).get("token_version")).build();
        var token = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return Map.of("token", token.getTokenValue(), "user", profile);
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt principal) {
        rows.update("UPDATE users SET token_version=token_version+1 WHERE id=?", userId(principal));
    }

    @PostMapping("/auth/forgot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void forgot(@Valid @RequestBody Email body) {
        if (from.isBlank()) return;
        var matches = rows.list("SELECT id FROM users WHERE email=? AND enabled=TRUE", normalized(body.email()));
        if (matches.isEmpty()) return;
        long user = Rows.id(matches.getFirst(), "id");
        rows.lockUser(user);
        var token = UUID.randomUUID().toString() + UUID.randomUUID();
        rows.update("DELETE FROM password_resets WHERE user_id=?", user);
        rows.update("INSERT INTO password_resets VALUES(?,?,DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 30 MINUTE))", digest(token), user);
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(normalized(body.email()));
        message.setSubject("Reset your StyleSquare password");
        message.setText("Open this link within 30 minutes: " + storefront + "/reset?token=" + token);
        try {
            mail.send(message);
        } catch (org.springframework.mail.MailException failure) {
            rows.update("DELETE FROM password_resets WHERE user_id=?", user);
            org.slf4j.LoggerFactory.getLogger(Accounts.class).warn("Password reset email could not be delivered");
        }
    }

    @PostMapping("/auth/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void reset(@Valid @RequestBody Reset body) {
        var hash = digest(body.token());
        var matches = rows.list("SELECT user_id FROM password_resets WHERE token_hash=?", hash);
        if (matches.isEmpty()) throw invalid("Reset token is invalid or expired.");
        long user = Rows.id(matches.getFirst(), "user_id");
        rows.lockUser(user);
        if (rows.update("DELETE FROM password_resets WHERE token_hash=? AND expires_at > CURRENT_TIMESTAMP", hash) != 1)
            throw invalid("Reset token is invalid or expired.");
        updatePassword(user, body.password());
    }

    @PutMapping("/account/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void password(@AuthenticationPrincipal Jwt principal, @Valid @RequestBody Change body) {
        long user = userId(principal);
        rows.lockUser(user);
        if (body.current().getBytes(StandardCharsets.UTF_8).length > 72 ||
            !bcrypt.matches(body.current(), (String) rows.one("SELECT password_hash FROM users WHERE id=?", user).get("password_hash")))
            throw invalid("Current password is incorrect.");
        updatePassword(user, body.password());
    }

    private void updatePassword(long user, String password) {
        rows.update("UPDATE users SET password_hash=?,token_version=token_version+1 WHERE id=?", encode(password), user);
        rows.update("DELETE FROM password_resets WHERE user_id=?", user);
    }

    private String encode(String value) {
        if (value.getBytes(StandardCharsets.UTF_8).length > 72) throw invalid("Password must fit in 72 UTF-8 bytes.");
        return bcrypt.encode(value);
    }

    @GetMapping("/account")
    Map<String, Object> account(@AuthenticationPrincipal Jwt principal) {
        return profile(userId(principal));
    }

    @PutMapping("/account")
    Map<String, Object> rename(@AuthenticationPrincipal Jwt principal, @Valid @RequestBody Name body) {
        long user = userId(principal);
        rows.update("UPDATE users SET name=? WHERE id=?", body.name().trim(), user);
        return profile(user);
    }

    private Map<String, Object> profile(long user) {
        var data = new LinkedHashMap<>(rows.one("SELECT id,email,name FROM users WHERE id=?", user));
        data.put("roles", rows.jdbc().queryForList("SELECT role_name FROM user_roles WHERE user_id=?", String.class, user));
        return data;
    }

    @GetMapping("/addresses")
    List<Map<String, Object>> addresses(@AuthenticationPrincipal Jwt principal) {
        return rows.list("SELECT id,recipient,line,city,state,postal,phone FROM addresses WHERE user_id=? ORDER BY id", userId(principal));
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> addAddress(@AuthenticationPrincipal Jwt principal, @Valid @RequestBody Address body) {
        return Map.of("id", rows.insert("INSERT INTO addresses(user_id,recipient,line,city,state,postal,phone) VALUES(?,?,?,?,?,?,?)",
            userId(principal), body.recipient(), body.line(), body.city(), body.state(), body.postal(), body.phone()));
    }

    @PutMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void editAddress(@AuthenticationPrincipal Jwt principal, @PathVariable long id, @Valid @RequestBody Address body) {
        if (rows.update("UPDATE addresses SET recipient=?,line=?,city=?,state=?,postal=?,phone=? WHERE id=? AND user_id=?",
                body.recipient(), body.line(), body.city(), body.state(), body.postal(), body.phone(), id, userId(principal)) == 0)
            throw missing("Address not found.");
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeAddress(@AuthenticationPrincipal Jwt principal, @PathVariable long id) {
        rows.update("DELETE FROM addresses WHERE id=? AND user_id=?", id, userId(principal));
    }

    public static long userId(Jwt principal) {
        return Long.parseLong(principal.getSubject());
    }

    private static String normalized(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }
}




