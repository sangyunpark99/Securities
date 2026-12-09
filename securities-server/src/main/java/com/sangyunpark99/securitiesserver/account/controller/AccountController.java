package com.sangyunpark99.securitiesserver.account.controller;

import com.sangyunpark99.securitiesserver.account.AccountService;
import com.sangyunpark99.securitiesserver.account.AccountService.DepositResult;
import com.sangyunpark99.securitiesserver.account.controller.dto.DepositRequest;
import com.sangyunpark99.securitiesserver.account.controller.dto.DepositResponse;
import com.sangyunpark99.securitiesserver.account.controller.dto.MyAccountResponse;
import com.sangyunpark99.securitiesserver.auth.JwtAuthenticationFilter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @GetMapping("/me")
    public MyAccountResponse myAccount(@RequestAttribute(JwtAuthenticationFilter.USER_ID_ATTRIBUTE) Long userId) {
        return MyAccountResponse.from(accountService.findMyAccount(userId));
    }

    @PostMapping("/me/deposit")
    public DepositResponse deposit(@RequestAttribute(JwtAuthenticationFilter.USER_ID_ATTRIBUTE) Long userId,
                                   @Valid @RequestBody DepositRequest request) {
        DepositResult result = accountService.deposit(userId, request.amount());
        return new DepositResponse(result.accountId(), result.balance());
    }
}
