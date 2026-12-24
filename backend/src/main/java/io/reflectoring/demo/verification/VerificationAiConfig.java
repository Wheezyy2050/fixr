package io.reflectoring.demo.verification;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Locale;

/**
 * Wires the Gemini adapter only when AI pre-check is explicitly enabled.
 *
 * <p>With {@code VERIFICATION_AI_ENABLED=false} (the default) this configuration
 * is skipped and {@link NoOpDocumentPreCheckService} stays the active seam, so
 * the app starts and tests pass without an API key.</p>
 */
@Configuration
@EnableConfigurationProperties(VerificationAiProperties.class)
@ConditionalOnProperty(name = "fixr.verification.ai.enabled", havingValue = "true")
public class VerificationAiConfig {

    @Bean
    @ConditionalOnProperty(name = "fixr.verification.ai.provider",
            havingValue = "gemini", matchIfMissing = true)
    public DocumentPreCheckService geminiDocumentPreCheckService(
            VerificationAiProperties properties,
            ObjectMapper mapper,
            RestClient.Builder restClientBuilder,
            @Value("${fixr.verification.ai.gemini.timeout-seconds:30}") int timeoutSeconds) {
        String apiKey = properties.getGemini().getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            /*
             * Fail fast with a clear, key-free message instead of a vague 401
             * later. The default (disabled) configuration never reaches here.
             */
            throw new IllegalStateException(
                    "VERIFICATION_AI_ENABLED=true but GEMINI_API_KEY is blank. "
                            + "Set GEMINI_API_KEY or set VERIFICATION_AI_ENABLED=false.");
        }
        String provider = properties.getProvider();
        if (provider != null && !"gemini".equals(provider.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException("Unsupported verification AI provider: " + provider);
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(Math.max(1, timeoutSeconds)));
        requestFactory.setReadTimeout(Duration.ofSeconds(Math.max(1, timeoutSeconds)));
        RestClient restClient = restClientBuilder.requestFactory(requestFactory).build();
        return new GeminiDocumentPreCheckService(properties, mapper, restClient);
    }
}
