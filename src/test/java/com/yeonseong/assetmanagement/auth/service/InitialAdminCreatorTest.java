package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class InitialAdminCreatorTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    private InitialAdminCreator creator(String loginId, String password) {
        return new InitialAdminCreator(userAccountRepository, new BCryptPasswordEncoder(4), loginId, password);
    }

    @Test
    @DisplayName("관리자가 없으면 설정값으로 ADMIN 계정 생성")
    void run_createsAdmin() {
        creator("admin", "admin-pass1").run(null);

        ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("admin-pass1");
    }

    @Test
    @DisplayName("관리자가 이미 있으면 만들지 않음")
    void run_adminExists() {
        given(userAccountRepository.existsByRole(Role.ADMIN)).willReturn(true);
        creator("admin", "admin-pass1").run(null);
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    @DisplayName("설정값이 없으면 만들지 않고 앱은 계속 실행")
    void run_notConfigured() {
        creator("", "").run(null);
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    @DisplayName("비밀번호가 규칙에 안 맞으면 앱 시작 실패")
    void run_weakPassword() {
        assertThatThrownBy(() -> creator("admin", "1234").run(null)).isInstanceOf(IllegalStateException.class);
        verify(userAccountRepository, never()).save(any());
    }
}
