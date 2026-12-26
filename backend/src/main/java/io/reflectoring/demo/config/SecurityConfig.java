package io.reflectoring.demo.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpMethod;

@Configuration
@EnableScheduling
public class SecurityConfig {

    private final SecretKey key;

    public SecurityConfig(@Value("${app.jwt.secret}") String secret) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters long");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/**", "/error").permitAll()
                .requestMatchers("/api/providers/me").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.POST, "/api/jobs").hasRole("CUSTOMER")
                .requestMatchers("/api/jobs/mine").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.GET, "/api/jobs/open").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.POST, "/api/bookings/apply").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.POST,
                        "/api/bookings/*/price/approve",
                        "/api/bookings/*/price/decline",
                        "/api/bookings/*/reschedule/approve",
                        "/api/bookings/*/reschedule/decline").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.PATCH,
                        "/api/bookings/*/accept-quote",
                        "/api/bookings/*/decline-quote",
                        "/api/bookings/*/cancel",
                        "/api/bookings/*/reopen",
                        "/api/bookings/*/dispute").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.PATCH,
                        "/api/bookings/*/accept",
                        "/api/bookings/*/decline",
                        "/api/bookings/*/price").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.POST,
                        "/api/bookings/*/release",
                        "/api/bookings/*/reschedule").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.GET, "/api/images/**").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/providers/me/verification",
                        "/api/providers/me/verification/**").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.GET, "/api/verification/documents/*/content")
                        .hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/verification/documents/*")
                        .hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers("/api/verification/**").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.POST, "/api/jobs/*/photos").hasAnyRole("CUSTOMER", "PROVIDER")
                .requestMatchers(HttpMethod.DELETE,
                        "/api/notifications", "/api/notifications/**")
                        .hasAnyRole("CUSTOMER", "PROVIDER")
                .requestMatchers("/api/popia/**").authenticated()
                .requestMatchers("/api/security/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
            /*
             * Document endpoints answer 403 (not 401) for anonymous callers:
             * a vault file must never look like a login prompt.
             */
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setContentType("application/json");
                    if (request.getRequestURI().startsWith("/api/verification/")) {
                        response.setStatus(403);
                        response.getWriter().write("{\"message\":\"You cannot open this document\",\"status\":403}");
                    } else {
                        response.setStatus(401);
                        response.getWriter().write("{\"message\":\"Sign in to continue\",\"status\":401}");
                    }
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(403);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"You do not have access to this resource\",\"status\":403}");
                }));
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        String allowedOrigins = System.getenv("CORS_ALLOWED_ORIGINS");
        if (allowedOrigins == null || allowedOrigins.isBlank()) {
            allowedOrigins = "http://localhost:5173";
        }
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (origins.isEmpty()) {
            origins = List.of("http://localhost:5173");
        }
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(java.util.List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}