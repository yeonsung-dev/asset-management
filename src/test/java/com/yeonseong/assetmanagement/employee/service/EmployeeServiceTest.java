package com.yeonseong.assetmanagement.employee.service;

import com.yeonseong.assetmanagement.assignment.repository.AssignmentRepository;
import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.department.repository.DepartmentRepository;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.domain.EmployeeStatus;
import com.yeonseong.assetmanagement.employee.dto.EmployeeRequest;
import com.yeonseong.assetmanagement.employee.dto.EmployeeResponse;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @InjectMocks
    private EmployeeService employeeService;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private LicenseAllocationRepository licenseAllocationRepository;

    private final Department department = Department.builder().code("IT01").name("IT운영팀").build();

    private EmployeeRequest request() {
        return new EmployeeRequest("E2026001", "홍길동", "hong@example.com", 1L);
    }

    private Employee employee() {
        return Employee.builder()
                .empNo("E2026001").name("홍길동").email("hong@example.com").department(department)
                .build();
    }

    @Test
    @DisplayName("직원 등록 성공 - 상태는 ACTIVE, 응답에 부서 정보 포함")
    void create_success() {
        given(employeeRepository.existsByEmpNo("E2026001")).willReturn(false);
        given(employeeRepository.existsByEmail("hong@example.com")).willReturn(false);
        given(departmentRepository.findById(1L)).willReturn(Optional.of(department));
        given(employeeRepository.save(any(Employee.class))).willAnswer(inv -> inv.getArgument(0));

        EmployeeResponse response = employeeService.create(request());

        assertThat(response.status()).isEqualTo(EmployeeStatus.ACTIVE);
        assertThat(response.departmentCode()).isEqualTo("IT01");
    }

    @Test
    @DisplayName("사번 중복 시 DUPLICATE_EMP_NO 예외")
    void create_duplicateEmpNo() {
        given(employeeRepository.existsByEmpNo("E2026001")).willReturn(true);

        assertThatThrownBy(() -> employeeService.create(request()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_EMP_NO);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    @DisplayName("이메일 중복 시 DUPLICATE_EMAIL 예외")
    void create_duplicateEmail() {
        given(employeeRepository.existsByEmpNo("E2026001")).willReturn(false);
        given(employeeRepository.existsByEmail("hong@example.com")).willReturn(true);

        assertThatThrownBy(() -> employeeService.create(request()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_EMAIL);
    }

    @Test
    @DisplayName("없는 부서로 등록 시 DEPARTMENT_NOT_FOUND 예외")
    void create_departmentNotFound() {
        given(employeeRepository.existsByEmpNo("E2026001")).willReturn(false);
        given(employeeRepository.existsByEmail("hong@example.com")).willReturn(false);
        given(departmentRepository.findById(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> employeeService.create(request()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DEPARTMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("없는 직원 조회 시 EMPLOYEE_NOT_FOUND 예외")
    void get_notFound() {
        given(employeeRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> employeeService.get(999L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.EMPLOYEE_NOT_FOUND);
    }

    @Test
    @DisplayName("퇴사 처리 성공 - 삭제가 아니라 상태가 RESIGNED로 바뀜")
    void resign_success() {
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee()));

        EmployeeResponse response = employeeService.resign(1L);

        assertThat(response.status()).isEqualTo(EmployeeStatus.RESIGNED);
        verify(employeeRepository, never()).delete(any(Employee.class));
    }

    @Test
    @DisplayName("퇴사 처리하면 연결된 로그인 계정도 잠김")
    void resign_disablesAccount() {
        UserAccount account = UserAccount.builder().loginId("hong").passwordHash("hash").role(Role.ADMIN).build();
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee()));
        given(userAccountRepository.findByEmployeeId(1L)).willReturn(Optional.of(account));

        employeeService.resign(1L);

        assertThat(account.isEnabled()).isFalse();
    }

    @Test
    @DisplayName("사용 중인 자산이 있으면 퇴사 처리 시 EMPLOYEE_HAS_ACTIVE_ASSETS 예외")
    void resign_hasActiveAssets() {
        Employee employee = employee();
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        given(assignmentRepository.existsByEmployeeIdAndReturnedAtIsNull(1L)).willReturn(true);

        assertThatThrownBy(() -> employeeService.resign(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.EMPLOYEE_HAS_ACTIVE_ASSETS);
        assertThat(employee.isResigned()).isFalse();
        verify(userAccountRepository, never()).findByEmployeeId(any());
    }

    @Test
    @DisplayName("사용 중인 라이선스가 있으면 퇴사 처리 시 EMPLOYEE_HAS_ACTIVE_LICENSES 예외")
    void resign_hasActiveLicenses() {
        Employee employee = employee();
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        given(licenseAllocationRepository.existsByEmployeeIdAndRevokedAtIsNull(1L)).willReturn(true);

        assertThatThrownBy(() -> employeeService.resign(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.EMPLOYEE_HAS_ACTIVE_LICENSES);
        assertThat(employee.isResigned()).isFalse();
    }

    @Test
    @DisplayName("이미 퇴사한 직원을 다시 퇴사 처리하면 EMPLOYEE_ALREADY_RESIGNED 예외")
    void resign_alreadyResigned() {
        Employee employee = employee();
        employee.resign();
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));

        assertThatThrownBy(() -> employeeService.resign(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.EMPLOYEE_ALREADY_RESIGNED);
    }
}
