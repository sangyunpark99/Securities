package com.sangyunpark99.securitiesserver.user;

import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private User(String email, String name, String password, LocalDateTime createdAt) {
        this.email = email;
        this.name = name;
        this.password = password;
        this.createdAt = createdAt;
    }

    public static User create(String email, String name, String password) {
        checkEmail(email);
        checkName(name);
        checkPassword(password);
        return new User(email, name, password, LocalDateTime.now());
    }

    private static void checkEmail(String email) {
        if(email == null || email.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_EMAIL);
        }
    }

    private static void checkName(String name) {
        if(name == null || name.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_NAME);
        }
    }

    private static void checkPassword(String password) {
        if(password == null || password.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_PASSWORD);
        }
    }
}
