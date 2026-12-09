package com.sangyunpark99.securitiesserver.account.controller.dto;

import com.sangyunpark99.securitiesserver.account.AccountService.AccountSummary;

import java.util.List;

public record MyAccountResponse(
        String accountNumber,
        long balance,
        long reserved,
        long available,
        List<HoldingResponse> holdings
) {

    public static MyAccountResponse from(AccountSummary summary) {
        List<HoldingResponse> holdings = summary.holdings().stream()
                .map(holding -> new HoldingResponse(holding.stockCode(), holding.quantity(),
                        holding.reservedQuantity(), holding.availableQuantity()))
                .toList();
        return new MyAccountResponse(summary.accountNumber(), summary.balance(), summary.reserved(),
                summary.available(), holdings);
    }

    public record HoldingResponse(String stockCode, long quantity, long reservedQuantity, long availableQuantity) {
    }
}
