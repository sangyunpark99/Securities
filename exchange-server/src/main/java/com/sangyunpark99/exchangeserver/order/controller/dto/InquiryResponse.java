package com.sangyunpark99.exchangeserver.order.controller.dto;

import com.sangyunpark99.exchangeserver.order.OrderReceiptStatus;

public record InquiryResponse(long orderId, OrderReceiptStatus status) {
}
