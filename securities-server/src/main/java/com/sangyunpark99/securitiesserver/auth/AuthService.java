package com.sangyunpark99.securitiesserver.auth;

import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.AccountNumberGenerator;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.user.User;
import com.sangyunpark99.securitiesserver.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final PasswordHasher passwordHasher;
    private final AccountNumberGenerator accountNumberGenerator;
    private final JwtProvider jwtProvider;

    @Transactional
    public SignUpResult signUp(String email, String name, String rawPassword) {
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }

        User user = userRepository.save(User.create(email, name, passwordHasher.hash(rawPassword)));
        Account account = accountRepository.save(Account.open(user, accountNumberGenerator.generate()));

        return new SignUpResult(user.getId(), account.getAccountNumber());
    }

    @Transactional(readOnly = true)
    public String login(String email, String rawPassword) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        if (!passwordHasher.matches(rawPassword, user.getPassword())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        return jwtProvider.issue(user.getId());
    }

    public record SignUpResult(Long userId, String accountNumber) {
    }
}
