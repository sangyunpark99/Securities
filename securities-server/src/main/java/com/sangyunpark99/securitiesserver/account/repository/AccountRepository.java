package com.sangyunpark99.securitiesserver.account.repository;

import com.sangyunpark99.securitiesserver.account.Account;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {

    boolean existsByAccountNumber(String accountNumber);
}
