package com.sangyunpark99.securitiesserver.notification.controller;

import com.sangyunpark99.securitiesserver.auth.JwtProvider;
import com.sangyunpark99.securitiesserver.notification.NotificationEmitters;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({JwtProvider.class, NotificationEmitters.class})
class NotificationControllerTest {

    private static final long USER_ID = 7L;
    private static final long OTHER_USER_ID = 8L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private NotificationEmitters notificationEmitters;

    @Test
    @DisplayName("연결하면 connected 이벤트를 받고, 이후 내게 보낸 알림을 받는다")
    void stream_receivesConnectedAndTrade() throws Exception {
        MvcResult result = mockMvc.perform(get("/notifications/stream")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(USER_ID)))
                .andExpect(request().asyncStarted())
                .andReturn();

        notificationEmitters.send(USER_ID, "trade", "mine");

        String body = result.getResponse().getContentAsString();
        assertThat(body).contains("event:connected").contains("event:trade").contains("data:mine");
    }

    @Test
    @DisplayName("다른 사용자에게 보낸 알림은 받지 않는다")
    void stream_ignoresOtherUsers() throws Exception {
        MvcResult result = mockMvc.perform(get("/notifications/stream")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(USER_ID)))
                .andExpect(request().asyncStarted())
                .andReturn();

        notificationEmitters.send(OTHER_USER_ID, "trade", "others");

        assertThat(result.getResponse().getContentAsString()).doesNotContain("others");
    }

    @Test
    @DisplayName("토큰이 없으면 연결하지 않고 401과 UNAUTHORIZED로 응답한다")
    void noToken_unauthorized() throws Exception {
        mockMvc.perform(get("/notifications/stream"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
