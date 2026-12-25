package com.yeonseong.assetmanagement.department.service;

import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.department.dto.DepartmentRequest;
import com.yeonseong.assetmanagement.department.dto.DepartmentResponse;
import com.yeonseong.assetmanagement.department.repository.DepartmentRepository;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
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
class DepartmentServiceTest {

    @InjectMocks
    private DepartmentService departmentService;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    private Department department() {
        return Department.builder().code("IT01").name("IT운영팀").build();
    }

    @Test
    @DisplayName("부서 등록 성공 - 코드 앞뒤 공백은 제거해서 저장")
    void create_success() {
        given(departmentRepository.existsByCode("IT01")).willReturn(false);
        given(departmentRepository.save(any(Department.class))).willAnswer(inv -> inv.getArgument(0));

        DepartmentResponse response = departmentService.create(new DepartmentRequest(" IT01 ", "IT운영팀"));

        assertThat(response.code()).isEqualTo("IT01");
        assertThat(response.name()).isEqualTo("IT운영팀");
    }

    @Test
    @DisplayName("부서 코드 중복 등록 시 DUPLICATE_DEPARTMENT_CODE 예외")
    void create_duplicateCode() {
        given(departmentRepository.existsByCode("IT01")).willReturn(true);

        assertThatThrownBy(() -> departmentService.create(new DepartmentRequest("IT01", "IT운영팀")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_DEPARTMENT_CODE);
        verify(departmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("수정 시 다른 부서와 코드가 겹치면 DUPLICATE_DEPARTMENT_CODE 예외")
    void update_duplicateCode() {
        given(departmentRepository.findById(1L)).willReturn(Optional.of(department()));
        given(departmentRepository.existsByCodeAndIdNot("HR01", 1L)).willReturn(true);

        assertThatThrownBy(() -> departmentService.update(1L, new DepartmentRequest("HR01", "인사팀")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_DEPARTMENT_CODE);
    }

    @Test
    @DisplayName("없는 부서 수정 시 DEPARTMENT_NOT_FOUND 예외")
    void update_notFound() {
        given(departmentRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> departmentService.update(999L, new DepartmentRequest("IT01", "IT운영팀")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DEPARTMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("소속 직원이 없는 부서는 삭제 성공")
    void delete_success() {
        Department department = department();
        given(departmentRepository.findById(1L)).willReturn(Optional.of(department));
        given(employeeRepository.existsByDepartmentId(1L)).willReturn(false);

        departmentService.delete(1L);

        verify(departmentRepository).delete(department);
    }

    @Test
    @DisplayName("소속 직원이 있는 부서 삭제 시 DEPARTMENT_HAS_EMPLOYEES 예외")
    void delete_hasEmployees() {
        given(departmentRepository.findById(1L)).willReturn(Optional.of(department()));
        given(employeeRepository.existsByDepartmentId(1L)).willReturn(true);

        assertThatThrownBy(() -> departmentService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DEPARTMENT_HAS_EMPLOYEES);
        verify(departmentRepository, never()).delete(any());
    }
}
