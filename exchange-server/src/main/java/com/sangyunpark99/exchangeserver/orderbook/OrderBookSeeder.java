package com.sangyunpark99.exchangeserver.orderbook;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.exchangeserver.order.OrderCommand;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Component
@ConditionalOnProperty(name = "engine.seed.enabled", havingValue = "true")
@EnableConfigurationProperties(SeedProperties.class)
@RequiredArgsConstructor
public class OrderBookSeeder implements ApplicationRunner {

    private final OrderRouter orderRouter;
    private final SeedProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        List<CompletableFuture<?>> results = new ArrayList<>();
        long orderId = 0L;

        for (SeedProperties.Stock stock : properties.stocks()) {
            for (int level = 1; level <= stock.levels(); level++) {
                long offset = stock.tick() * level;
                results.add(orderRouter.route(command(--orderId, stock, OrderSide.SELL, stock.basePrice() + offset)));
                results.add(orderRouter.route(command(--orderId, stock, OrderSide.BUY, stock.basePrice() - offset)));
            }
        }

        CompletableFuture.allOf(results.toArray(CompletableFuture[]::new)).join();
    }

    private static OrderCommand command(long orderId, SeedProperties.Stock stock, OrderSide side, long price) {
        return new OrderCommand(orderId, stock.code(), side, OrderType.LIMIT, price,
                stock.quantity(), stock.quantity(), System.currentTimeMillis());
    }
}
