package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.dto.LoginRequest;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final LoginAttemptLimiter loginAttemptLimiter;

    // 없는 아이디·틀린 비밀번호·잠긴 계정을 모두 같은 응답으로 돌려준다.
    // 구분해 주면 어떤 아이디가 존재하는지 알아낼 수 있기 때문이다. 실제 이유는 로그로 확인한다.
    public Authentication authenticate(LoginRequest request) {
        // 없는 아이디도 똑같이 막는다. 있는 아이디만 막으면 아이디가 존재하는지 드러난다.
        if (!loginAttemptLimiter.tryAcquire(request.loginId())) {
            log.warn("로그인 차단: loginId={}, 이유=시도 횟수 초과", request.loginId());
            throw new BusinessException(ErrorCode.LOGIN_BLOCKED);
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(request.loginId(), request.password()));
            loginAttemptLimiter.reset(request.loginId());
            log.info("로그인 성공: loginId={}", request.loginId());
            return authentication;
        } catch (BadCredentialsException | AccountStatusException e) {
            log.warn("로그인 실패: loginId={}, 이유={}", request.loginId(), e.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        } catch (InternalAuthenticationServiceException e) {
            loginAttemptLimiter.release(request.loginId());
            // DB 장애처럼 확인 자체를 못 한 경우. 그대로 두면 401로 나가 로그인 문제로 오해하므로 500으로 알린다.
            // e를 통째로 담으면 Spring Security가 원인 목록에서 인증 예외를 찾아 다시 401로 바꾼다. 실제 원인만 담는다.
            throw new IllegalStateException("로그인 확인 중 서버 오류", e.getCause());
        }
    }
}
