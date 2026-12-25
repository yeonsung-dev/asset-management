package com.yeonseong.assetmanagement.license.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.license.domain.LicenseAllocation;
import com.yeonseong.assetmanagement.license.domain.LicenseType;
import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;
import com.yeonseong.assetmanagement.license.dto.LicenseAllocationRequest;
import com.yeonseong.assetmanagement.license.dto.LicenseAllocationResponse;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import com.yeonseong.assetmanagement.license.repository.SoftwareLicenseRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class LicenseAllocationServiceTest {

    @InjectMocks
    private LicenseAllocationService service;

    @Mock
    private SoftwareLicenseRepository licenseRepository;

    @Mock
    private LicenseAllocationRepository allocationRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private AssetRepository assetRepository;

    private final Employee employee = Employee.builder().empNo("E1").name("홍길동").email("hong@example.com")
            .department(Department.builder().code("IT01").name("IT운영팀").build()).build();
    private final Asset asset = Asset.builder()
            .assetTag("HW-001").category(AssetCategory.LAPTOP).modelName("gram 16").build();
    private final LicenseAllocationRequest toEmployee = new LicenseAllocationRequest(1L, null);
    private final LicenseAllocationRequest toAsset = new LicenseAllocationRequest(null, 2L);

    private SoftwareLicense givenLicense(LicenseType type, LocalDate expiresAt) {
        SoftwareLicense license = SoftwareLicense.builder()
                .name("Office").licenseType(type).totalSeats(2).expiresAt(expiresAt).build();
        given(licenseRepository.findByIdForUpdate(10L)).willReturn(Optional.of(license));
        return license;
    }

    private void assertAllocateFails(LicenseAllocationRequest request, ErrorCode expected) {
        assertErrorCode(() -> service.allocate(10L, request), expected);
        verify(allocationRepository, never()).save(any());
    }

    private void assertErrorCode(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("마지막 남은 좌석을 직원에게 배정 성공 - 만료일 당일까지 가능")
    void allocate_toEmployee() {
        givenLicense(LicenseType.PER_USER, LocalDate.now());
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        given(allocationRepository.countByLicenseIdAndRevokedAtIsNull(10L)).willReturn(1L);
        given(allocationRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        LicenseAllocationResponse response = service.allocate(10L, toEmployee);

        assertThat(response.empNo()).isEqualTo("E1");
        assertThat(response.assetTag()).isNull();
    }

    @Test
    @DisplayName("장비 단위 라이선스는 자산에 배정 성공")
    void allocate_toAsset() {
        givenLicense(LicenseType.PER_DEVICE, null);
        given(assetRepository.findById(2L)).willReturn(Optional.of(asset));
        given(allocationRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        LicenseAllocationResponse response = service.allocate(10L, toAsset);

        assertThat(response.assetTag()).isEqualTo("HW-001");
        assertThat(response.empNo()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"PER_USER,,2", "PER_USER,1,2", "PER_USER,,", "PER_DEVICE,1,", "PER_DEVICE,1,2", "PER_DEVICE,,"})
    @DisplayName("유형과 대상이 안 맞거나 둘 다 보내거나 비우면 400 LICENSE_TARGET_MISMATCH")
    void allocate_targetMismatch(LicenseType type, Long employeeId, Long assetId) {
        givenLicense(type, null);
        assertAllocateFails(new LicenseAllocationRequest(employeeId, assetId), ErrorCode.LICENSE_TARGET_MISMATCH);
        assertThat(ErrorCode.LICENSE_TARGET_MISMATCH.getStatus().value()).isEqualTo(400);
    }

    @Test
    @DisplayName("좌석이 다 찼으면 LICENSE_SEATS_EXCEEDED 예외")
    void allocate_seatsExceeded() {
        givenLicense(LicenseType.PER_USER, null);
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        given(allocationRepository.countByLicenseIdAndRevokedAtIsNull(10L)).willReturn(2L);
        assertAllocateFails(toEmployee, ErrorCode.LICENSE_SEATS_EXCEEDED);
    }

    @Test
    @DisplayName("만료된 라이선스는 LICENSE_EXPIRED 예외")
    void allocate_expired() {
        givenLicense(LicenseType.PER_USER, LocalDate.now().minusDays(1));
        assertAllocateFails(toEmployee, ErrorCode.LICENSE_EXPIRED);
    }

    @Test
    @DisplayName("같은 직원에게 중복 배정하면 LICENSE_ALREADY_ALLOCATED 예외")
    void allocate_duplicate() {
        givenLicense(LicenseType.PER_USER, null);
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        given(allocationRepository.existsByLicenseIdAndEmployeeIdAndRevokedAtIsNull(10L, 1L)).willReturn(true);
        assertAllocateFails(toEmployee, ErrorCode.LICENSE_ALREADY_ALLOCATED);
    }

    @Test
    @DisplayName("퇴사한 직원에게 배정하면 EMPLOYEE_RESIGNED 예외")
    void allocate_resignedEmployee() {
        employee.resign();
        givenLicense(LicenseType.PER_USER, null);
        given(employeeRepository.findById(1L)).willReturn(Optional.of(employee));
        assertAllocateFails(toEmployee, ErrorCode.EMPLOYEE_RESIGNED);
    }

    @ParameterizedTest
    @EnumSource(value = AssetStatus.class, names = {"DISPOSED", "LOST"})
    @DisplayName("폐기·분실된 자산에 배정하면 ASSET_NOT_AVAILABLE 예외")
    void allocate_unavailableAsset(AssetStatus status) {
        asset.changeStatus(status);
        givenLicense(LicenseType.PER_DEVICE, null);
        given(assetRepository.findById(2L)).willReturn(Optional.of(asset));
        assertAllocateFails(toAsset, ErrorCode.ASSET_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("없는 라이선스에 배정하면 LICENSE_NOT_FOUND 예외")
    void allocate_licenseNotFound() {
        given(licenseRepository.findByIdForUpdate(10L)).willReturn(Optional.empty());
        assertAllocateFails(toEmployee, ErrorCode.LICENSE_NOT_FOUND);
    }

    @Test
    @DisplayName("회수 성공 후 다시 회수하면 LICENSE_ALLOCATION_ALREADY_REVOKED 예외")
    void revoke() {
        LicenseAllocation allocation = LicenseAllocation.builder()
                .license(SoftwareLicense.builder().name("Office").licenseType(LicenseType.PER_USER).totalSeats(1).build())
                .employee(employee).allocatedAt(LocalDateTime.now()).build();
        given(allocationRepository.findByIdForUpdate(5L)).willReturn(Optional.of(allocation));

        assertThat(service.revoke(5L).revokedAt()).isNotNull();
        assertErrorCode(() -> service.revoke(5L), ErrorCode.LICENSE_ALLOCATION_ALREADY_REVOKED);
    }

    @Test
    @DisplayName("직원과 연결되지 않은 계정의 내 라이선스는 빈 목록")
    void listMyLicenses_withoutEmployee() {
        assertThat(service.listMyLicenses(null, PageRequest.of(0, 20)).content()).isEmpty();
    }
}
