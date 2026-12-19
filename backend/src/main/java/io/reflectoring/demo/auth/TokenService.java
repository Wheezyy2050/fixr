package io.reflectoring.demo.auth;

import io.reflectoring.demo.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final long expirationMinutes;
    private final Set<String> adminEmails;

    public TokenService(JwtEncoder encoder,
                        @Value("${app.jwt.expiration-minutes:60}") long expirationMinutes,
                        @Value("${app.admin-emails:}") String adminEmails) {
        this.encoder = encoder;
        this.expirationMinutes = expirationMinutes;
        this.adminEmails = Arrays.stream(adminEmails.split(","))
                .map(String::trim)
                .map(String::toLowerCase)
                .filter(email -> !email.isEmpty())
                .collect(Collectors.toSet());
    }

    public String generate(User user) {
        Instant now = Instant.now();
        String role = adminEmails.contains(user.getEmail()) ? "ADMIN" : user.getRole().name();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("fixr")
                .issuedAt(now)
                .expiresAt(now.plus(expirationMinutes, ChronoUnit.MINUTES))
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", role)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
