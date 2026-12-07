package com.sangyunpark99.securitiesserver.auth.controller;

import com.sangyunpark99.securitiesserver.auth.AuthService;
import com.sangyunpark99.securitiesserver.auth.AuthService.SignUpResult;
import com.sangyunpark99.securitiesserver.auth.JwtProvider;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import(JwtProvider.class)
class AuthControllerTest {

    private static final String SIGN_UP_JSON = """
            {"email":"user@example.com","name":"홍길동","password":"password123"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    @DisplayName("가입에 성공하면 201과 사용자 ID, 계좌 번호로 응답한다")
    void signUp_created() throws Exception {
        given(authService.signUp("user@example.com", "홍길동", "password123"))
                .willReturn(new SignUpResult(1L, "110-1234-5678"));

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGN_UP_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.accountNumber").value("110-1234-5678"));
    }

    @Test
    @DisplayName("이미 가입된 이메일이면 409와 DUPLICATE_EMAIL로 응답한다")
    void duplicateEmail_conflict() throws Exception {
        given(authService.signUp(anyString(), anyString(), anyString()))
                .willThrow(new BusinessException(ErrorCode.DUPLICATE_EMAIL));

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGN_UP_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"홍길동\",\"password\":\"password123\"}",
            "{\"email\":\"not-an-email\",\"name\":\"홍길동\",\"password\":\"password123\"}",
            "{\"email\":\"user@example.com\",\"password\":\"password123\"}",
            "{\"email\":\"user@example.com\",\"name\":\" \",\"password\":\"password123\"}",
            "{\"email\":\"user@example.com\",\"name\":\"홍길동\"}",
            "{\"email\":\"user@example.com\",\"name\":\"홍길동\",\"password\":\"short\"}"
    })
    @DisplayName("요청 검증에 실패하면 서비스를 호출하지 않고 400으로 응답한다")
    void invalidRequest_badRequest(String body) throws Exception {
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verify(authService, never()).signUp(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("로그인에 성공하면 토큰 없이도 200과 액세스 토큰으로 응답한다")
    void login_ok() throws Exception {
        given(authService.login("user@example.com", "password123")).willReturn("issued-token");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("issued-token"));
    }

    @Test
    @DisplayName("이메일이나 비밀번호가 틀리면 401과 INVALID_CREDENTIALS로 응답한다")
    void login_invalidCredentials_unauthorized() throws Exception {
        given(authService.login(anyString(), anyString()))
                .willThrow(new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"password\":\"password123\"}",
            "{\"email\":\"not-an-email\",\"password\":\"password123\"}",
            "{\"email\":\"user@example.com\"}",
            "{\"email\":\"user@example.com\",\"password\":\" \"}"
    })
    @DisplayName("로그인 요청 검증에 실패하면 서비스를 호출하지 않고 400으로 응답한다")
    void login_invalidRequest_badRequest(String body) throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verify(authService, never()).login(anyString(), anyString());
    }
}
