package com.sangyunpark99.securitiesserver.account.controller;

import com.sangyunpark99.securitiesserver.account.AccountService;
import com.sangyunpark99.securitiesserver.account.AccountService.AccountSummary;
import com.sangyunpark99.securitiesserver.account.AccountService.DepositResult;
import com.sangyunpark99.securitiesserver.account.AccountService.HoldingSummary;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccountController.class)
@Import(JwtProvider.class)
class AccountControllerTest {

    private static final long USER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private AccountService accountService;

    @Test
    @DisplayName("입금에 성공하면 200과 토큰 사용자의 계좌 ID, 바뀐 잔고로 응답한다")
    void deposit_ok() throws Exception {
        given(accountService.deposit(USER_ID, 10_000L)).willReturn(new DepositResult(1L, 15_000L));

        mockMvc.perform(post("/accounts/me/deposit")
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(1))
                .andExpect(jsonPath("$.balance").value(15_000));
    }

    @Test
    @DisplayName("내 계좌 조회는 잔고와 보유 주식으로 응답한다")
    void myAccount_ok() throws Exception {
        given(accountService.findMyAccount(USER_ID)).willReturn(new AccountSummary("110-1234-5678",
                100_000L, 30_000L, 70_000L, List.of(new HoldingSummary("005930", 10L, 4L, 6L))));

        mockMvc.perform(get("/accounts/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value("110-1234-5678"))
                .andExpect(jsonPath("$.balance").value(100_000))
                .andExpect(jsonPath("$.reserved").value(30_000))
                .andExpect(jsonPath("$.available").value(70_000))
                .andExpect(jsonPath("$.holdings[0].stockCode").value("005930"))
                .andExpect(jsonPath("$.holdings[0].quantity").value(10))
                .andExpect(jsonPath("$.holdings[0].availableQuantity").value(6));
    }

    @Test
    @DisplayName("계좌가 없으면 404와 ACCOUNT_NOT_FOUND로 응답한다")
    void unknownAccount_notFound() throws Exception {
        given(accountService.deposit(anyLong(), anyLong()))
                .willThrow(new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        mockMvc.perform(post("/accounts/me/deposit")
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10000}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"amount\":0}", "{\"amount\":-1}"})
    @DisplayName("입금액이 없거나 0 이하이면 서비스를 호출하지 않고 400으로 응답한다")
    void invalidAmount_badRequest(String body) throws Exception {
        mockMvc.perform(post("/accounts/me/deposit")
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verify(accountService, never()).deposit(anyLong(), anyLong());
    }

    @Test
    @DisplayName("토큰이 없으면 서비스를 호출하지 않고 401과 UNAUTHORIZED로 응답한다")
    void noToken_unauthorized() throws Exception {
        mockMvc.perform(post("/accounts/me/deposit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10000}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verify(accountService, never()).deposit(anyLong(), anyLong());
    }

    @Test
    @DisplayName("토큰이 유효하지 않으면 서비스를 호출하지 않고 401과 INVALID_TOKEN으로 응답한다")
    void invalidToken_unauthorized() throws Exception {
        mockMvc.perform(post("/accounts/me/deposit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10000}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        verify(accountService, never()).deposit(anyLong(), anyLong());
    }

    private String bearer() {
        return "Bearer " + jwtProvider.issue(USER_ID);
    }
}
