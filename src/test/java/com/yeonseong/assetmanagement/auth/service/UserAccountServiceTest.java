package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.dto.UserAccountCreateRequest;
import com.yeonseong.assetmanagement.auth.dto.UserAccountResponse;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserAccountServiceTest {

    @InjectMocks
    private UserAccountService userAccountService;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Spy
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private final Employee employee = Employee.builder()
            .empNo("E2026001").name("홍길동").email("hong@example.com")
            .department(Department.builder().code("IT01").name("IT운영팀").build()).build();

    private UserAccountCreateRequest request(Long employeeId) {
        return new UserAccountCreateRequest("hong", "password1!", Role.USER, employeeId);
    }

    private void assertCreateFails(Long employeeId, ErrorCode expected) {
        assertThatThrownBy(() -> userAccountService.create(request(employeeId)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    @DisplayName("계정 등록 성공 - 비밀번호는 BCrypt 해시로 저장")
    void create_success() {
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        given(userAccountRepository.save(any(UserAccount.class))).willAnswer(inv -> inv.getArgument(0));

        UserAccountResponse response = userAccountService.create(request(1L));

        ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(saved.capture());
        assertThat(saved.getValue().getPasswordHash()).startsWith("$2").isNotEqualTo("password1!");
        assertThat(passwordEncoder.matches("password1!", saved.getValue().getPasswordHash())).isTrue();
        assertThat(response.enabled()).isTrue();
    }

    @Test
    @DisplayName("아이디 중복 시 DUPLICATE_LOGIN_ID 예외")
    void create_duplicateLoginId() {
        given(userAccountRepository.existsByLoginId("hong")).willReturn(true);
        assertCreateFails(null, ErrorCode.DUPLICATE_LOGIN_ID);
    }

    @Test
    @DisplayName("없는 직원과 연결 시 EMPLOYEE_NOT_FOUND 예외")
    void create_employeeNotFound() {
        given(employeeRepository.findById(999L)).willReturn(Optional.empty());
        assertCreateFails(999L, ErrorCode.EMPLOYEE_NOT_FOUND);
    }

    @Test
    @DisplayName("이미 계정이 있는 직원이면 EMPLOYEE_ACCOUNT_EXISTS 예외")
    void create_employeeAccountExists() {
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        given(userAccountRepository.existsByEmployeeId(1L)).willReturn(true);
        assertCreateFails(1L, ErrorCode.EMPLOYEE_ACCOUNT_EXISTS);
    }

    @Test
    @DisplayName("퇴사한 직원이면 EMPLOYEE_RESIGNED 예외")
    void create_resignedEmployee() {
        employee.resign();
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        assertCreateFails(1L, ErrorCode.EMPLOYEE_RESIGNED);
    }
}
