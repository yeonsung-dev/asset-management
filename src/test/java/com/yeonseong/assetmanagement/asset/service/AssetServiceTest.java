package com.yeonseong.assetmanagement.asset.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.dto.*;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.assignment.domain.Assignment;
import com.yeonseong.assetmanagement.assignment.repository.AssignmentRepository;
import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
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
class AssetServiceTest {

    @InjectMocks
    private AssetService assetService;

    @Mock
    private AssetRepository assetRepository;

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private AssetExcelWriter assetExcelWriter;

    @Mock
    private LicenseAllocationRepository licenseAllocationRepository;

    private AssetCreateRequest createRequest(String assetTag, String serialNo) {
        return new AssetCreateRequest(
                assetTag, serialNo, AssetCategory.LAPTOP,
                "LG", "gram 16",
                LocalDate.of(2026, 1, 1), BigDecimal.valueOf(1_500_000),
                LocalDate.of(2028, 1, 1), "3층 창고", null
        );
    }

    @Test
    @DisplayName("자산 등록 성공")
    void create_success() {
        AssetCreateRequest request = createRequest("HW-001", "SN-001");
        given(assetRepository.existsByAssetTag("HW-001")).willReturn(false);
        given(assetRepository.existsBySerialNo("SN-001")).willReturn(false);
        given(assetRepository.save(any(Asset.class))).willAnswer(inv -> inv.getArgument(0));

        AssetResponse response = assetService.create(request);

        assertThat(response.assetTag()).isEqualTo("HW-001");
        assertThat(response.status()).isEqualTo(AssetStatus.IN_STOCK);
        verify(assetRepository).save(any(Asset.class));
    }

    @Test
    @DisplayName("자산번호 중복 시 DUPLICATE_ASSET_TAG 예외")
    void create_duplicateAssetTag() {
        given(assetRepository.existsByAssetTag("HW-001")).willReturn(true);

        assertThatThrownBy(() -> assetService.create(createRequest("HW-001", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_ASSET_TAG);
    }

    @Test
    @DisplayName("시리얼 중복 시 DUPLICATE_SERIAL_NO 예외")
    void create_duplicateSerialNo() {
        given(assetRepository.existsByAssetTag("HW-001")).willReturn(false);
        given(assetRepository.existsBySerialNo("SN-001")).willReturn(true);

        assertThatThrownBy(() -> assetService.create(createRequest("HW-001", "SN-001")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_SERIAL_NO);
    }

    @Test
    @DisplayName("없는 자산 조회 시 ASSET_NOT_FOUND 예외")
    void get_notFound() {
        given(assetRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> assetService.get(999L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ASSET_NOT_FOUND);
    }

    @Test
    @DisplayName("사용 중인 자산 상세 조회 시 현재 사용자 포함")
    void get_withCurrentUser() {
        Asset asset = createRequest("HW-001", null).toEntity();
        Employee employee = Employee.builder().empNo("E2026001").name("홍길동").email("hong@example.com")
                .department(Department.builder().code("IT01").name("IT운영팀").build()).build();
        given(assetRepository.findById(1L)).willReturn(Optional.of(asset));
        given(assignmentRepository.findFirstByAssetIdAndReturnedAtIsNullOrderByAssignedAtDesc(1L))
                .willReturn(Optional.of(Assignment.builder()
                        .asset(asset).employee(employee).assignedAt(LocalDateTime.now()).build()));

        AssetDetailResponse response = assetService.get(1L);

        assertThat(response.currentUser().empNo()).isEqualTo("E2026001");
        assertThat(response.currentUser().departmentName()).isEqualTo("IT운영팀");
    }

    @Test
    @DisplayName("사용 중이 아닌 자산 상세 조회 시 currentUser는 null")
    void get_withoutCurrentUser() {
        given(assetRepository.findById(1L)).willReturn(Optional.of(createRequest("HW-001", null).toEntity()));
        given(assignmentRepository.findFirstByAssetIdAndReturnedAtIsNullOrderByAssignedAtDesc(1L))
                .willReturn(Optional.empty());

        assertThat(assetService.get(1L).currentUser()).isNull();
    }

    @Test
    @DisplayName("IN_USE로 상태 직접 변경 시 400 ASSET_STATUS_CHANGE_NOT_ALLOWED 예외")
    void changeStatus_inUseNotAllowed() {
        AssetStatusChangeRequest request = new AssetStatusChangeRequest(AssetStatus.IN_USE);

        assertThatThrownBy(() -> assetService.changeStatus(1L, request))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ASSET_STATUS_CHANGE_NOT_ALLOWED);
        assertThat(ErrorCode.ASSET_STATUS_CHANGE_NOT_ALLOWED.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(assetRepository, never()).findById(any());
    }

    @Test
    @DisplayName("허용된 상태 변경 성공 - IN_STOCK에서 REPAIR")
    void changeStatus_success() {
        given(assetRepository.findById(1L)).willReturn(Optional.of(createRequest("HW-001", null).toEntity()));

        AssetResponse response = assetService.changeStatus(1L, new AssetStatusChangeRequest(AssetStatus.REPAIR));

        assertThat(response.status()).isEqualTo(AssetStatus.REPAIR);
    }

    @Test
    @DisplayName("사용 중인 자산의 상태를 직접 변경하면 INVALID_STATUS_TRANSITION 예외, 회수 안내 포함")
    void changeStatus_inUseMustBeReturnedFirst() {
        Asset asset = createRequest("HW-001", null).toEntity();
        asset.changeStatus(AssetStatus.IN_USE);
        given(assetRepository.findById(1L)).willReturn(Optional.of(asset));

        assertThatThrownBy(() -> assetService.changeStatus(1L, new AssetStatusChangeRequest(AssetStatus.REPAIR)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("IN_USE").hasMessageContaining("REPAIR").hasMessageContaining("먼저 회수")
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION);
        assertThat(asset.getStatus()).isEqualTo(AssetStatus.IN_USE);
    }

    @Test
    @DisplayName("라이선스가 배정된 자산은 폐기·분실 불가, 수리는 가능")
    void changeStatus_hasActiveLicenses() {
        Asset asset = createRequest("HW-001", null).toEntity();
        given(assetRepository.findById(1L)).willReturn(Optional.of(asset));
        given(licenseAllocationRepository.existsByAssetIdAndRevokedAtIsNull(1L)).willReturn(true);

        for (AssetStatus target : new AssetStatus[]{AssetStatus.DISPOSED, AssetStatus.LOST}) {
            assertThatThrownBy(() -> assetService.changeStatus(1L, new AssetStatusChangeRequest(target)))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.ASSET_HAS_ACTIVE_LICENSES);
        }
        assertThat(assetService.changeStatus(1L, new AssetStatusChangeRequest(AssetStatus.REPAIR)).status())
                .isEqualTo(AssetStatus.REPAIR);
    }

    @Test
    @DisplayName("라이선스 배정 이력만 있어도 삭제 시 ASSET_HAS_HISTORY 예외")
    void delete_hasLicenseHistory() {
        given(assetRepository.findById(1L)).willReturn(Optional.of(createRequest("HW-001", null).toEntity()));
        given(licenseAllocationRepository.existsByAssetId(1L)).willReturn(true);

        assertThatThrownBy(() -> assetService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ASSET_HAS_HISTORY);
    }

    @Test
    @DisplayName("이력이 없는 IN_STOCK 자산은 삭제 성공")
    void delete_success() {
        Asset asset = createRequest("HW-001", null).toEntity();
        given(assetRepository.findById(1L)).willReturn(Optional.of(asset));
        given(assignmentRepository.existsByAssetId(1L)).willReturn(false);

        assetService.delete(1L);

        verify(assetRepository).delete(asset);
    }

    @Test
    @DisplayName("회수가 끝난 이력만 있어도 삭제 시 ASSET_HAS_HISTORY 예외")
    void delete_hasHistory() {
        given(assetRepository.findById(1L)).willReturn(Optional.of(createRequest("HW-001", null).toEntity()));
        given(assignmentRepository.existsByAssetId(1L)).willReturn(true);

        assertThatThrownBy(() -> assetService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ASSET_HAS_HISTORY);
        verify(assetRepository, never()).delete(any(Asset.class));
    }

    @Test
    @DisplayName("IN_STOCK이 아닌 자산 삭제 시 ASSET_HAS_HISTORY 예외")
    void delete_notInStock() {
        Asset asset = createRequest("HW-001", null).toEntity();
        asset.changeStatus(AssetStatus.REPAIR);
        given(assetRepository.findById(1L)).willReturn(Optional.of(asset));

        assertThatThrownBy(() -> assetService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ASSET_HAS_HISTORY);
    }
}
