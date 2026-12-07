package com.sangyunpark99.securitiesserver.auth.controller;

import com.sangyunpark99.securitiesserver.auth.AuthService;
import com.sangyunpark99.securitiesserver.auth.AuthService.SignUpResult;
import com.sangyunpark99.securitiesserver.auth.controller.dto.LoginRequest;
import com.sangyunpark99.securitiesserver.auth.controller.dto.LoginResponse;
import com.sangyunpark99.securitiesserver.auth.controller.dto.SignUpRequest;
import com.sangyunpark99.securitiesserver.auth.controller.dto.SignUpResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public SignUpResponse signUp(@Valid @RequestBody SignUpRequest request) {
        SignUpResult result = authService.signUp(request.email(), request.name(), request.password());
        return new SignUpResponse(result.userId(), result.accountNumber());
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return new LoginResponse(authService.login(request.email(), request.password()));
    }
}
