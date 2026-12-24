package io.reflectoring.demo.verification;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI pre-check configuration ({@code fixr.verification.ai.*}).
 *
 * <p>The feature is off by default, so the app starts and tests pass without
 * any API key. The key is only read from the environment and is never logged
 * or placed in a URL.</p>
 */
@ConfigurationProperties(prefix = "fixr.verification.ai")
public class VerificationAiProperties {

    private boolean enabled = false;
    private String provider = "gemini";
    private String promptVersion = "v1";
    private final Gemini gemini = new Gemini();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }

    public Gemini getGemini() { return gemini; }

    public static class Gemini {

        private String apiKey = "";
        private String model = "gemini-3.5-flash-lite";
        private String baseUrl = "https://generativelanguage.googleapis.com";
        private int timeoutSeconds = 30;

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }

        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    }
}
