package com.sangyunpark99.securitiesserver.order.exchange;

public record ExchangeInquiryResponse(long orderId, ExchangeReceiptStatus status) {
}
