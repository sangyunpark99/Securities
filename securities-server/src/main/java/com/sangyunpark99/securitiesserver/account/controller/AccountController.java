package com.sangyunpark99.securitiesserver.account.controller;

import com.sangyunpark99.securitiesserver.account.AccountService;
import com.sangyunpark99.securitiesserver.account.controller.dto.DepositRequest;
import com.sangyunpark99.securitiesserver.account.controller.dto.DepositResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping("/{accountId}/deposit")
    public DepositResponse deposit(@PathVariable Long accountId, @Valid @RequestBody DepositRequest request) {
        long balance = accountService.deposit(accountId, request.amount());
        return new DepositResponse(accountId, balance);
    }
}
