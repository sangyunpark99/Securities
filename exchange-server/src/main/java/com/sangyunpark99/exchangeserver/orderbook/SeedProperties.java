package com.sangyunpark99.exchangeserver.orderbook;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties("engine.seed")
public record SeedProperties(boolean enabled, List<Stock> stocks) {

    public SeedProperties {
        stocks = stocks == null ? List.of() : List.copyOf(stocks);
    }

    public record Stock(String code, long basePrice, long tick, int levels, long quantity) {
    }
}
