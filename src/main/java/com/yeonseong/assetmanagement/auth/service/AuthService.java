package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.dto.LoginRequest;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;

    // 없는 아이디·틀린 비밀번호·잠긴 계정을 모두 같은 응답으로 돌려준다.
    // 구분해 주면 어떤 아이디가 존재하는지 알아낼 수 있기 때문이다. 실제 이유는 로그로 확인한다.
    public Authentication authenticate(LoginRequest request) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(request.loginId(), request.password()));
            log.info("로그인 성공: loginId={}", request.loginId());
            return authentication;
        } catch (BadCredentialsException | AccountStatusException e) {
            log.warn("로그인 실패: loginId={}, 이유={}", request.loginId(), e.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
    }
}
