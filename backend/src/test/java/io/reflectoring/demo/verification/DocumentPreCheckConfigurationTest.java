package io.reflectoring.demo.verification;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/*
 * The feature flag is the only switch: disabled (the default) keeps the NoOp
 * seam and needs no API key; enabled without a key fails fast with a clear
 * message instead of a vague 401 later.
 */
class DocumentPreCheckConfigurationTest {

    @Test
    void noOpStaysActiveWhenAiIsDisabled() {
        new ApplicationContextRunner()
                .withUserConfiguration(NoOpDocumentPreCheckService.class)
                .withPropertyValues("fixr.verification.ai.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(DocumentPreCheckService.class);
                    assertThat(context.getBean(DocumentPreCheckService.class))
                            .isInstanceOf(NoOpDocumentPreCheckService.class);
                });
    }

    @Test
    void noOpIsAlsoTheDefaultWhenThePropertyIsMissing() {
        new ApplicationContextRunner()
                .withUserConfiguration(NoOpDocumentPreCheckService.class)
                .run(context -> assertThat(context).hasSingleBean(DocumentPreCheckService.class));
    }

    @Test
    void geminiConfigurationIsNotLoadedWhenAiIsDisabled() {
        new ApplicationContextRunner()
                .withUserConfiguration(VerificationAiConfig.class, NoOpDocumentPreCheckService.class)
                .withPropertyValues("fixr.verification.ai.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(DocumentPreCheckService.class);
                    assertThat(context.getBean(DocumentPreCheckService.class))
                            .isInstanceOf(NoOpDocumentPreCheckService.class);
                });
    }

    @Test
    void geminiConfigurationIsTheSingleSeamWhenEnabled() {
        new ApplicationContextRunner()
                /* Real Boot auto-configuration supplies RestClient.Builder. */
                .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class))
                .withUserConfiguration(VerificationAiConfig.class, NoOpDocumentPreCheckService.class)
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withPropertyValues(
                        "fixr.verification.ai.enabled=true",
                        "fixr.verification.ai.gemini.api-key=test-key-not-real")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(RestClient.Builder.class);
                    assertThat(context).hasSingleBean(DocumentPreCheckService.class);
                    assertThat(context.getBean(DocumentPreCheckService.class))
                            .isInstanceOf(GeminiDocumentPreCheckService.class);
                });
    }

    @Test
    void enabledWithoutAnApiKeyFailsFastWithAClearMessage() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class))
                .withUserConfiguration(VerificationAiConfig.class, NoOpDocumentPreCheckService.class)
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withPropertyValues(
                        "fixr.verification.ai.enabled=true",
                        "fixr.verification.ai.gemini.api-key=")
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = context.getStartupFailure();
                    while (root.getCause() != null) {
                        root = root.getCause();
                    }
                    assertThat(root).hasMessageContaining("GEMINI_API_KEY");
                });
    }

    @Test
    void theConditionalAnnotationsDocumentTheFlag() {
        ConditionalOnProperty noOp = NoOpDocumentPreCheckService.class
                .getAnnotation(ConditionalOnProperty.class);
        assertThat(noOp).isNotNull();
        assertThat(noOp.name()).containsExactly("fixr.verification.ai.enabled");
        assertThat(noOp.havingValue()).isEqualTo("false");
        assertThat(noOp.matchIfMissing()).isTrue();

        ConditionalOnProperty aiConfig = VerificationAiConfig.class
                .getAnnotation(ConditionalOnProperty.class);
        assertThat(aiConfig).isNotNull();
        assertThat(aiConfig.havingValue()).isEqualTo("true");
    }
}
