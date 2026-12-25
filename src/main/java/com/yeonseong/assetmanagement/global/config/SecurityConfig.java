package com.yeonseong.assetmanagement.global.config;

import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import com.yeonseong.assetmanagement.auth.service.ActiveAccountFilter;
import com.yeonseong.assetmanagement.global.error.SecurityErrorHandler;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            SecurityContextRepository securityContextRepository,
                                            CsrfTokenRepository csrfTokenRepository,
                                            CsrfTokenRequestAttributeHandler csrfTokenRequestHandler,
                                            SecurityErrorHandler securityErrorHandler,
                                            UserAccountRepository userAccountRepository) throws Exception {
        return http
                // 위에서부터 먼저 맞는 규칙이 적용된다. 새 API는 따로 열지 않으면 관리자 전용이다.
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // 화면 파일에는 데이터가 없다. 데이터는 아래 API 규칙이 지킨다.
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/css/**", "/js/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        .requestMatchers("/api/v1/auth/me", "/api/v1/me/**").authenticated()
                        .requestMatchers("/api/v1/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfTokenRequestHandler))
                // 이 서버가 준 스크립트만 실행하게 한다. 악성 스크립트가 끼어들어도 브라우저가 막는다.
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'none'; "
                                + "form-action 'self'; frame-ancestors 'none'")))
                // 로그인 화면으로 보냈다가 되돌리는 기능. API 서버라 필요 없고, 미로그인 요청마다 세션이 생긴다.
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout
                        .logoutUrl("/api/v1/auth/logout")
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler))
                .addFilterBefore(new ActiveAccountFilter(userAccountRepository), AuthorizationFilter.class)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    // CSRF: 다른 사이트가 로그인된 브라우저를 이용해 몰래 요청을 보내는 공격.
    // 토큰을 XSRF-TOKEN 쿠키로 주고, 변경 요청은 같은 값을 X-XSRF-TOKEN 헤더로 보내야 통과시킨다.
    // 다른 사이트는 이 쿠키를 읽을 수 없어 헤더를 채우지 못한다. 화면의 JS가 읽어야 하므로 HttpOnly는 끈다.
    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    // null로 두면 토큰을 바로 만들어서, 첫 GET 응답부터 쿠키가 내려간다.
    @Bean
    CsrfTokenRequestAttributeHandler csrfTokenRequestHandler() {
        CsrfTokenRequestAttributeHandler handler = new CsrfTokenRequestAttributeHandler();
        handler.setCsrfRequestAttributeName(null);
        return handler;
    }

    // 로그인할 때 할 일: 세션 ID 교체 + CSRF 토큰 교체.
    // 기본 제공 CsrfAuthenticationStrategy는 쿠키를 삭제용·새 값으로 두 번 보내서,
    // 새 토큰까지 지우는 클라이언트(IntelliJ HTTP Client)가 있다. 그래서 새 값만 한 번 보낸다.
    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(CsrfTokenRepository csrfTokenRepository) {
        SessionAuthenticationStrategy renewCsrfToken = (authentication, request, response) ->
                csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(request), request, response);
        return new CompositeSessionAuthenticationStrategy(
                List.of(new ChangeSessionIdAuthenticationStrategy(), renewCsrfToken));
    }
}
