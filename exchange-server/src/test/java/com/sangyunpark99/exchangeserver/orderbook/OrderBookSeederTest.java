package com.sangyunpark99.exchangeserver.orderbook;

import com.sangyunpark99.common.OrderBookMirror;
import com.sangyunpark99.common.OrderBookSnapshot;
import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.PriceLevel;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class OrderBookSeederTest {

    private final List<OrderBookUpdate> updates = new CopyOnWriteArrayList<>();
    private final OrderRouter orderRouter = new OrderRouter(1, 100, updates::add);

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(OrderBookSeeder.class)
            .withBean(OrderRouter.class, () -> orderRouter);

    @AfterEach
    void tearDown() {
        orderRouter.shutdown();
    }

    @Test
    @DisplayName("기준가 위로 매도, 아래로 매수 호가를 단계마다 설정한 수량만큼 깔고 서로 체결되지 않는다")
    void seed_levelsAroundBasePrice() {
        SeedProperties properties = new SeedProperties(true,
                List.of(new SeedProperties.Stock("005930", 70_000L, 100L, 3, 50L)));

        new OrderBookSeeder(orderRouter, properties).run(null);

        OrderBookMirror mirror = new OrderBookMirror("005930");
        updates.forEach(mirror::apply);
        OrderBookSnapshot snapshot = mirror.snapshot();
        assertThat(snapshot.asks()).containsExactly(
                new PriceLevel(OrderSide.SELL, 70_100L, 50L),
                new PriceLevel(OrderSide.SELL, 70_200L, 50L),
                new PriceLevel(OrderSide.SELL, 70_300L, 50L));
        assertThat(snapshot.bids()).containsExactly(
                new PriceLevel(OrderSide.BUY, 69_900L, 50L),
                new PriceLevel(OrderSide.BUY, 69_800L, 50L),
                new PriceLevel(OrderSide.BUY, 69_700L, 50L));
    }

    @Test
    @DisplayName("설정이 켜져 있으면 시더가 등록된다")
    void enabled_registered() {
        contextRunner
                .withPropertyValues("engine.seed.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(OrderBookSeeder.class));
    }

    @Test
    @DisplayName("설정이 꺼져 있거나 없으면 시더가 등록되지 않는다")
    void disabled_notRegistered() {
        contextRunner
                .withPropertyValues("engine.seed.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OrderBookSeeder.class));
        contextRunner
                .run(context -> assertThat(context).doesNotHaveBean(OrderBookSeeder.class));
    }
}
