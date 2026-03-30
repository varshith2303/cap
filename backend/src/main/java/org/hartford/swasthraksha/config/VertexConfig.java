package org.hartford.swasthraksha.config;

import com.google.api.gax.retrying.RetrySettings;
import com.google.cloud.discoveryengine.v1.SearchServiceClient;
import com.google.cloud.discoveryengine.v1.SearchServiceSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.threeten.bp.Duration;

import java.io.IOException;

@Configuration
public class VertexConfig {

    @org.springframework.beans.factory.annotation.Value("${vertex.location:global}")
    private String location;

    @Bean
    public SearchServiceClient searchServiceClient() throws IOException {
        // 1. Configure Retries and Timeouts
        RetrySettings retrySettings = RetrySettings.newBuilder()
                .setInitialRetryDelay(Duration.ofMillis(100))
                .setRetryDelayMultiplier(1.3)
                .setMaxRetryDelay(Duration.ofSeconds(5))
                .setInitialRpcTimeout(Duration.ofSeconds(30)) // Increase timeout to 30s
                .setRpcTimeoutMultiplier(1.0)
                .setMaxRpcTimeout(Duration.ofSeconds(30))
                .setTotalTimeout(Duration.ofSeconds(30))
                .build();

        String endpoint = "global".equalsIgnoreCase(location) ?
                "discoveryengine.googleapis.com:443" :
                location + "-discoveryengine.googleapis.com:443";

        // 2. Configure Service Settings with Endpoint
        SearchServiceSettings.Builder settingsBuilder = SearchServiceSettings.newBuilder()
                .setEndpoint(endpoint);

        // Apply our custom retry/timeout settings to the search RPC
        settingsBuilder.searchSettings().setRetrySettings(retrySettings);

        // 3. Create and return a singleton client
        return SearchServiceClient.create(settingsBuilder.build());
    }
}
