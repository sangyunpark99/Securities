package com.sangyunpark99.securitiesserver.account;

import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.holding.repository.HoldingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final HoldingRepository holdingRepository;

    @Transactional
    public DepositResult deposit(Long userId, long amount) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        account.deposit(amount);

        return new DepositResult(account.getId(), account.getBalance());
    }

    @Transactional(readOnly = true)
    public AccountSummary findMyAccount(Long userId) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        List<HoldingSummary> holdings = holdingRepository.findByAccountIdOrderByStockCode(account.getId()).stream()
                .filter(holding -> holding.getQuantity() > 0)
                .map(holding -> new HoldingSummary(holding.getStockCode(), holding.getQuantity(),
                        holding.getReservedQuantity(), holding.getAvailableQuantity()))
                .toList();

        return new AccountSummary(account.getAccountNumber(), account.getBalance(), account.getReserved(),
                account.getAvailable(), holdings);
    }

    public record DepositResult(Long accountId, long balance) {
    }

    public record AccountSummary(String accountNumber, long balance, long reserved, long available,
                                 List<HoldingSummary> holdings) {
    }

    public record HoldingSummary(String stockCode, long quantity, long reservedQuantity, long availableQuantity) {
    }
}
