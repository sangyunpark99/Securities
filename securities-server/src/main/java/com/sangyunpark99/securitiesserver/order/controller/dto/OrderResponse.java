package com.sangyunpark99.securitiesserver.order.controller.dto;

import com.sangyunpark99.securitiesserver.order.OrderStatus;

public record OrderResponse(Long orderId, OrderStatus status, long filledQuantity, long remainingQuantity) {
}
