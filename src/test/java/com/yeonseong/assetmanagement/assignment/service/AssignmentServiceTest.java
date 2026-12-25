package com.yeonseong.assetmanagement.assignment.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.assignment.domain.Assignment;
import com.yeonseong.assetmanagement.assignment.dto.AssignmentCreateRequest;
import com.yeonseong.assetmanagement.assignment.dto.AssignmentResponse;
import com.yeonseong.assetmanagement.assignment.repository.AssignmentRepository;
import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AssignmentServiceTest {

    @InjectMocks
    private AssignmentService assignmentService;

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private AssetRepository assetRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    private final Asset asset = Asset.builder()
            .assetTag("HW-001").category(AssetCategory.LAPTOP).modelName("gram 16").build();
    private final Employee employee = Employee.builder()
            .empNo("E2026001").name("홍길동").email("hong@example.com")
            .department(Department.builder().code("IT01").name("IT운영팀").build()).build();
    private final AssignmentCreateRequest request = new AssignmentCreateRequest(1L, "신규 입사");

    private void givenAssetAndEmployee() {
        given(assetRepository.findById(1L)).willReturn(Optional.of(asset));
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
    }

    private Assignment activeAssignment(String note) {
        asset.changeStatus(AssetStatus.IN_USE);
        return Assignment.builder().asset(asset).employee(employee)
                .assignedAt(LocalDateTime.now().minusDays(1)).note(note).build();
    }

    private void assertErrorCode(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("지급 성공 - 이력이 생기고 자산 상태가 IN_USE로 바뀜")
    void assign_success() {
        givenAssetAndEmployee();
        given(userAccountRepository.getReferenceById(7L)).willReturn(
                UserAccount.builder().loginId("admin").passwordHash("hash").role(Role.ADMIN).build());
        given(assignmentRepository.save(any(Assignment.class))).willAnswer(inv -> inv.getArgument(0));

        AssignmentResponse response = assignmentService.assign(1L, request, 7L);

        assertThat(asset.getStatus()).isEqualTo(AssetStatus.IN_USE);
        assertThat(response.empNo()).isEqualTo("E2026001");
        assertThat(response.assignedAt()).isNotNull();
        assertThat(response.returnedAt()).isNull();
        assertThat(response.assignedBy()).isEqualTo("admin");
    }

    @Test
    @DisplayName("IN_USE 자산 지급 시 ASSET_ALREADY_ASSIGNED 예외")
    void assign_alreadyInUse() {
        asset.changeStatus(AssetStatus.IN_USE);
        givenAssetAndEmployee();

        assertErrorCode(() -> assignmentService.assign(1L, request, 7L), ErrorCode.ASSET_ALREADY_ASSIGNED);
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("상태는 IN_STOCK이어도 회수 안 된 이력이 있으면 ASSET_ALREADY_ASSIGNED 예외")
    void assign_activeHistoryExists() {
        givenAssetAndEmployee();
        given(assignmentRepository.existsByAssetIdAndReturnedAtIsNull(1L)).willReturn(true);

        assertErrorCode(() -> assignmentService.assign(1L, request, 7L), ErrorCode.ASSET_ALREADY_ASSIGNED);
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("동시 지급으로 version이 어긋나면 ASSET_ALREADY_ASSIGNED 예외, 이력은 저장하지 않음")
    void assign_concurrentConflict() {
        givenAssetAndEmployee();
        willThrow(new OptimisticLockingFailureException("version 불일치")).given(assetRepository).flush();

        assertErrorCode(() -> assignmentService.assign(1L, request, 7L), ErrorCode.ASSET_ALREADY_ASSIGNED);
        verify(assignmentRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = AssetStatus.class, names = {"REPAIR", "LOST", "DISPOSED"})
    @DisplayName("수리·분실·폐기 자산 지급 시 ASSET_NOT_AVAILABLE 예외")
    void assign_notAvailable(AssetStatus status) {
        asset.changeStatus(status);
        givenAssetAndEmployee();

        assertErrorCode(() -> assignmentService.assign(1L, request, 7L), ErrorCode.ASSET_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("퇴사한 직원에게 지급 시 EMPLOYEE_RESIGNED 예외, 자산 상태는 그대로")
    void assign_resignedEmployee() {
        employee.resign();
        givenAssetAndEmployee();

        assertErrorCode(() -> assignmentService.assign(1L, request, 7L), ErrorCode.EMPLOYEE_RESIGNED);
        assertThat(asset.getStatus()).isEqualTo(AssetStatus.IN_STOCK);
    }

    @Test
    @DisplayName("없는 자산 지급 시 ASSET_NOT_FOUND 예외")
    void assign_assetNotFound() {
        given(assetRepository.findById(1L)).willReturn(Optional.empty());

        assertErrorCode(() -> assignmentService.assign(1L, request, 7L), ErrorCode.ASSET_NOT_FOUND);
    }

    @Test
    @DisplayName("없는 직원에게 지급 시 EMPLOYEE_NOT_FOUND 예외")
    void assign_employeeNotFound() {
        given(assetRepository.findById(1L)).willReturn(Optional.of(asset));
        given(employeeRepository.findById(1L)).willReturn(Optional.empty());

        assertErrorCode(() -> assignmentService.assign(1L, request, 7L), ErrorCode.EMPLOYEE_NOT_FOUND);
    }

    @Test
    @DisplayName("회수 성공 - 회수 시각 기록, 자산 IN_STOCK, 지급 메모 보존")
    void return_success() {
        given(assignmentRepository.findById(10L)).willReturn(Optional.of(activeAssignment("신규 입사")));

        AssignmentResponse response = assignmentService.returnAsset(10L, "장비 교체");

        assertThat(response.returnedAt()).isNotNull();
        assertThat(response.note()).isEqualTo("신규 입사 / 회수: 장비 교체");
        assertThat(asset.getStatus()).isEqualTo(AssetStatus.IN_STOCK);
    }

    @Test
    @DisplayName("회수 메모가 없으면 지급 메모를 그대로 둠")
    void return_withoutNote() {
        given(assignmentRepository.findById(10L)).willReturn(Optional.of(activeAssignment("신규 입사")));

        assertThat(assignmentService.returnAsset(10L, null).note()).isEqualTo("신규 입사");
    }

    @Test
    @DisplayName("이미 회수한 건을 다시 회수하면 ASSIGNMENT_ALREADY_RETURNED 예외")
    void return_alreadyReturned() {
        Assignment assignment = activeAssignment(null);
        assignment.returnAsset(LocalDateTime.now(), null);
        given(assignmentRepository.findById(10L)).willReturn(Optional.of(assignment));

        assertErrorCode(() -> assignmentService.returnAsset(10L, null), ErrorCode.ASSIGNMENT_ALREADY_RETURNED);
    }

    @Test
    @DisplayName("없는 지급 건 회수 시 ASSIGNMENT_NOT_FOUND 예외")
    void return_notFound() {
        given(assignmentRepository.findById(999L)).willReturn(Optional.empty());

        assertErrorCode(() -> assignmentService.returnAsset(999L, null), ErrorCode.ASSIGNMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("직원과 연결되지 않은 계정의 내 자산은 빈 목록")
    void listMyAssets_withoutEmployee() {
        assertThat(assignmentService.listMyAssets(null, PageRequest.of(0, 20)).content()).isEmpty();
    }

    @Test
    @DisplayName("없는 자산·직원의 이력 조회 시 404 예외")
    void list_notFound() {
        PageRequest pageable = PageRequest.of(0, 20);

        assertErrorCode(() -> assignmentService.listByAsset(999L, false, pageable), ErrorCode.ASSET_NOT_FOUND);
        assertErrorCode(() -> assignmentService.listByEmployee(999L, false, pageable), ErrorCode.EMPLOYEE_NOT_FOUND);
    }
}
