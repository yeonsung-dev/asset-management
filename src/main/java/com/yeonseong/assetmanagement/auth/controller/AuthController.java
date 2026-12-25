package com.yeonseong.assetmanagement.auth.controller;

import com.yeonseong.assetmanagement.auth.dto.LoginRequest;
import com.yeonseong.assetmanagement.auth.dto.LoginUserResponse;
import com.yeonseong.assetmanagement.auth.service.AuthService;
import com.yeonseong.assetmanagement.auth.service.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

// 로그아웃(POST /auth/logout)은 Spring Security 필터가 처리한다(SecurityConfig).
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;

    @PostMapping("/login")
    public LoginUserResponse login(@Valid @RequestBody LoginRequest loginRequest,
                                   HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authService.authenticate(loginRequest);

        // 로그인 전에 쓰던 세션 ID와 CSRF 토큰을 새것으로 바꾼다(미리 심어 둔 세션을 가로채는 공격 방지).
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);

        // 로그인 정보를 세션에 저장한다. 브라우저에는 JSESSIONID 쿠키만 간다.
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        return LoginUserResponse.from((LoginUser) authentication.getPrincipal());
    }

    @GetMapping("/me")
    public LoginUserResponse me(@AuthenticationPrincipal LoginUser user) {
        return LoginUserResponse.from(user);
    }
}
