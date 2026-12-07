package com.sangyunpark99.securitiesserver.account;

import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

@Component
@RequiredArgsConstructor
public class AccountNumberGenerator {

    private static final int MAX_ATTEMPTS = 5;

    private final AccountRepository accountRepository;

    public String generate() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String accountNumber = randomAccountNumber();
            if (!accountRepository.existsByAccountNumber(accountNumber)) {
                return accountNumber;
            }
        }
        throw new BusinessException(ErrorCode.ACCOUNT_NUMBER_GENERATION_FAILED);
    }

    private String randomAccountNumber() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "%03d-%04d-%04d".formatted(random.nextInt(1000), random.nextInt(10000), random.nextInt(10000));
    }
}
