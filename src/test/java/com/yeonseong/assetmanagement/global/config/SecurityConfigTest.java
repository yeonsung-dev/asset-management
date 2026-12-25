package com.yeonseong.assetmanagement.global.config;

import com.yeonseong.assetmanagement.asset.controller.AssetController;
import com.yeonseong.assetmanagement.asset.service.AssetService;
import com.yeonseong.assetmanagement.assignment.controller.MyAssetController;
import com.yeonseong.assetmanagement.assignment.service.AssignmentService;
import com.yeonseong.assetmanagement.auth.controller.AuthController;
import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import com.yeonseong.assetmanagement.auth.service.AuthService;
import com.yeonseong.assetmanagement.auth.service.LoginAttemptLimiter;
import com.yeonseong.assetmanagement.auth.service.LoginUserDetailsService;
import com.yeonseong.assetmanagement.global.error.SecurityErrorHandler;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 보안 필터를 실제로 통과시켜 로그인·권한·CSRF 규칙을 확인한다. DB만 가짜로 둔다.
@WebMvcTest({AuthController.class, AssetController.class, MyAssetController.class})
@Import({SecurityConfig.class, SecurityErrorHandler.class, AuthService.class, LoginAttemptLimiter.class, LoginUserDetailsService.class})
class SecurityConfigTest {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final Cookie CSRF_COOKIE = new Cookie("XSRF-TOKEN", "test-token");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserAccountRepository userAccountRepository;

    @MockitoBean
    private AssetService assetService;

    @MockitoBean
    private AssignmentService assignmentService;

    @BeforeEach
    void setUp() {
        givenAccount(1L, "admin", Role.ADMIN);
        givenAccount(2L, "user", Role.USER);
    }

    private UserAccount givenAccount(Long id, String loginId, Role role) {
        UserAccount account = UserAccount.builder()
                .loginId(loginId).passwordHash(passwordEncoder.encode("password1!")).role(role).build();
        ReflectionTestUtils.setField(account, "id", id);
        given(userAccountRepository.findByLoginId(loginId)).willReturn(Optional.of(account));
        given(userAccountRepository.existsByIdAndRoleAndEnabledTrue(id, role)).willReturn(true);
        return account;
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) {
        return request.cookie(CSRF_COOKIE).header("X-XSRF-TOKEN", CSRF_COOKIE.getValue());
    }

    private MockHttpServletRequestBuilder loginRequest(String loginId, String password) {
        return withCsrf(post(LOGIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"loginId\":\"" + loginId + "\",\"password\":\"" + password + "\"}");
    }

    private MockHttpSession login(String loginId) throws Exception {
        MvcResult result = mockMvc.perform(loginRequest(loginId, "password1!"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loginId").value(loginId))
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    @DisplayName("로그인하지 않으면 401 LOGIN_REQUIRED, 세션은 만들지 않음")
    void anonymous_unauthorized() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/assets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("화면 파일은 로그인 없이 열리고, 외부 스크립트를 막는 헤더가 붙음")
    void staticFiles_public() throws Exception {
        for (String path : new String[]{"/", "/index.html", "/js/app.js", "/css/style.css"}) {
            mockMvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.startsWith("default-src 'self'")));
        }
    }

    @Test
    @DisplayName("관리자는 자산 API 사용 가능")
    void admin_allowed() throws Exception {
        MockHttpSession session = login("admin");
        mockMvc.perform(get("/api/v1/assets").session(session)).andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete("/api/v1/assets/1")).session(session)).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("일반 사용자는 관리자 API 403 ACCESS_DENIED, 내 정보·내 자산은 200")
    void user_onlyOwnData() throws Exception {
        MockHttpSession session = login("user");
        mockMvc.perform(get("/api/v1/assets").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mockMvc.perform(withCsrf(delete("/api/v1/assets/1")).session(session)).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(post("/api/v1/user-accounts")).session(session)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
        mockMvc.perform(get("/api/v1/me/assets").session(session)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("관리자라도 CSRF 토큰이 없으면 403 CSRF_TOKEN_INVALID")
    void csrf_required() throws Exception {
        mockMvc.perform(delete("/api/v1/assets/1").session(login("admin")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("5번 틀리면 맞는 비밀번호도 429 LOGIN_BLOCKED, 없는 아이디도 똑같이 막음")
    void login_blocked() throws Exception {
        givenAccount(4L, "target", Role.USER);

        for (String loginId : new String[]{"target", "ghost"}) {
            for (int i = 0; i < 5; i++) {
                mockMvc.perform(loginRequest(loginId, "wrong")).andExpect(status().isUnauthorized());
            }
            mockMvc.perform(loginRequest(loginId, "password1!"))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.code").value("LOGIN_BLOCKED"));
        }
    }

    @Test
    @DisplayName("DB 장애로 계정을 확인하지 못하면 401이 아니라 서버 오류로 처리")
    void login_databaseDown() {
        given(userAccountRepository.findByLoginId("admin")).willThrow(new DataAccessResourceFailureException("db down"));

        // 보안 필터가 401 응답으로 바꾸지 않고 예외가 그대로 나와야 서버가 500으로 응답한다.
        assertThatThrownBy(() -> mockMvc.perform(withCsrf(post(LOGIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"loginId\":\"admin\",\"password\":\"password1!\"}")))
                .hasRootCauseInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    @DisplayName("틀린 비밀번호·없는 아이디·잠긴 계정은 모두 같은 401 LOGIN_FAILED")
    void login_failed() throws Exception {
        ReflectionTestUtils.setField(givenAccount(3L, "locked", Role.USER), "enabled", false);

        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{
                loginRequest("admin", "wrong"), loginRequest("nobody", "password1!"), loginRequest("locked", "password1!")}) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        }
    }

    @Test
    @DisplayName("로그인하면 CSRF 토큰이 새것으로 바뀌고, 쿠키는 한 번만 내려감")
    void login_rotatesCsrfToken() throws Exception {
        MvcResult result = mockMvc.perform(loginRequest("admin", "password1!")).andReturn();
        assertThat(result.getResponse().getHeaders("Set-Cookie"))
                .filteredOn(c -> c.startsWith("XSRF-TOKEN="))
                .singleElement().asString().matches("XSRF-TOKEN=[0-9a-f-]{36};.*");
    }

    @Test
    @DisplayName("로그인 중에 계정이 잠기면 다음 요청부터 401, 세션 종료")
    void lockedAccount_losesSession() throws Exception {
        MockHttpSession session = login("admin");
        given(userAccountRepository.existsByIdAndRoleAndEnabledTrue(1L, Role.ADMIN)).willReturn(false);

        mockMvc.perform(get("/api/v1/assets").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("로그아웃은 204, 세션 종료")
    void logout() throws Exception {
        MockHttpSession session = login("admin");
        mockMvc.perform(withCsrf(post("/api/v1/auth/logout")).session(session)).andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }
}
