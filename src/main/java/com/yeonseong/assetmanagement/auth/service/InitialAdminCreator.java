package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.dto.UserAccountCreateRequest;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

// 계정 등록 API는 관리자만 쓸 수 있어서 첫 관리자는 앱이 만들어야 한다.
// 관리자가 한 명이라도 있으면 아무것도 하지 않으므로, 이후 .env 값을 바꿔도 비밀번호는 바뀌지 않는다.
@Slf4j
@Component
public class InitialAdminCreator implements ApplicationRunner {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final String loginId;
    private final String password;

    public InitialAdminCreator(UserAccountRepository userAccountRepository,
                               PasswordEncoder passwordEncoder,
                               @Value("${app.initial-admin.login-id:}") String loginId,
                               @Value("${app.initial-admin.password:}") String password) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginId = loginId;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userAccountRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        if (loginId.isBlank() || password.isBlank()) {
            log.warn("관리자 계정이 없습니다. .env에 ADMIN_LOGIN_ID와 ADMIN_PASSWORD를 넣고 다시 실행하세요.");
            return;
        }
        if (!password.matches(UserAccountCreateRequest.PASSWORD_PATTERN)) {
            throw new IllegalStateException("ADMIN_PASSWORD는 영문·숫자·기호 8~64자여야 합니다(공백 불가).");
        }
        userAccountRepository.save(UserAccount.builder()
                .loginId(loginId)
                .passwordHash(passwordEncoder.encode(password))
                .role(Role.ADMIN)
                .build());
        log.info("초기 관리자 계정을 만들었습니다: loginId={}", loginId);
    }
}
