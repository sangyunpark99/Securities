package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.exchangeserver.order.OrderIdRegistry;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryOrderIdRegistry implements OrderIdRegistry {

    private final Set<Long> orderIds = ConcurrentHashMap.newKeySet();

    @Override
    public boolean register(long orderId) {
        return orderIds.add(orderId);
    }
}
