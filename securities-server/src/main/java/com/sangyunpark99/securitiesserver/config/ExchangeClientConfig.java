package com.sangyunpark99.securitiesserver.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class ExchangeClientConfig {

    @Bean
    public RestClient exchangeRestClient(
            RestClient.Builder builder,
            @Value("${exchange.base-url}") String baseUrl,
            @Value("${exchange.connect-timeout}") Duration connectTimeout,
            @Value("${exchange.read-timeout}") Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);

        return builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
