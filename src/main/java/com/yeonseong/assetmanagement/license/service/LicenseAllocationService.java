package com.yeonseong.assetmanagement.license.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.license.domain.LicenseAllocation;
import com.yeonseong.assetmanagement.license.domain.LicenseType;
import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;
import com.yeonseong.assetmanagement.license.dto.LicenseAllocationRequest;
import com.yeonseong.assetmanagement.license.dto.LicenseAllocationResponse;
import com.yeonseong.assetmanagement.license.dto.MyLicenseResponse;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import com.yeonseong.assetmanagement.license.repository.SoftwareLicenseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LicenseAllocationService {

    private final SoftwareLicenseRepository licenseRepository;
    private final LicenseAllocationRepository allocationRepository;
    private final EmployeeRepository employeeRepository;
    private final AssetRepository assetRepository;

    // 라이선스 행을 먼저 잠근다. 같은 라이선스의 배정은 한 번에 하나씩 처리되어
    // 마지막 좌석에 동시에 배정하거나 같은 사람에게 두 번 배정하는 일이 없다.
    @Transactional
    public LicenseAllocationResponse allocate(Long licenseId, LicenseAllocationRequest request) {
        SoftwareLicense license = licenseRepository.findByIdForUpdate(licenseId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LICENSE_NOT_FOUND));
        validateTargetType(license.getLicenseType(), request);
        if (license.isExpired(LocalDate.now())) {
            throw new BusinessException(ErrorCode.LICENSE_EXPIRED);
        }

        boolean perUser = license.getLicenseType() == LicenseType.PER_USER;
        Employee employee = perUser ? findAllocatableEmployee(licenseId, request.employeeId()) : null;
        Asset asset = perUser ? null : findAllocatableAsset(licenseId, request.assetId());

        if (allocationRepository.countByLicenseIdAndRevokedAtIsNull(licenseId) >= license.getTotalSeats()) {
            throw new BusinessException(ErrorCode.LICENSE_SEATS_EXCEEDED);
        }

        return LicenseAllocationResponse.from(allocationRepository.save(LicenseAllocation.builder()
                .license(license)
                .employee(employee)
                .asset(asset)
                .allocatedAt(LocalDateTime.now())
                .build()));
    }

    @Transactional
    public LicenseAllocationResponse revoke(Long allocationId) {
        LicenseAllocation allocation = allocationRepository.findByIdForUpdate(allocationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LICENSE_ALLOCATION_NOT_FOUND));
        if (allocation.isRevoked()) {
            throw new BusinessException(ErrorCode.LICENSE_ALLOCATION_ALREADY_REVOKED);
        }
        allocation.revoke(LocalDateTime.now());
        return LicenseAllocationResponse.from(allocation);
    }

    // 직원에게 직접 배정된 것만 보여 준다. 쓰는 장비에 배정된 라이선스(PER_DEVICE)는 빠진다.
    public PageResponse<MyLicenseResponse> listMyLicenses(Long employeeId, Pageable pageable) {
        Page<LicenseAllocation> page = employeeId == null
                ? Page.empty(pageable)
                : allocationRepository.findByEmployeeIdAndRevokedAtIsNull(employeeId, pageable);
        return PageResponse.from(page.map(MyLicenseResponse::from));
    }

    private void validateTargetType(LicenseType type, LicenseAllocationRequest request) {
        boolean valid = type == LicenseType.PER_USER
                ? request.employeeId() != null && request.assetId() == null
                : request.assetId() != null && request.employeeId() == null;
        if (!valid) {
            throw new BusinessException(ErrorCode.LICENSE_TARGET_MISMATCH, type == LicenseType.PER_USER
                    ? "사용자 단위 라이선스입니다. employeeId만 보내세요."
                    : "장비 단위 라이선스입니다. assetId만 보내세요.");
        }
    }

    private Employee findAllocatableEmployee(Long licenseId, Long employeeId) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (employee.isResigned()) {
            throw new BusinessException(ErrorCode.EMPLOYEE_RESIGNED, "퇴사한 직원에게는 배정할 수 없습니다.");
        }
        if (allocationRepository.existsByLicenseIdAndEmployeeIdAndRevokedAtIsNull(licenseId, employeeId)) {
            throw new BusinessException(ErrorCode.LICENSE_ALREADY_ALLOCATED);
        }
        return employee;
    }

    private Asset findAllocatableAsset(Long licenseId, Long assetId) {
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
        if (asset.getStatus() == AssetStatus.DISPOSED || asset.getStatus() == AssetStatus.LOST) {
            throw new BusinessException(ErrorCode.ASSET_NOT_AVAILABLE, "폐기·분실된 자산에는 배정할 수 없습니다.");
        }
        if (allocationRepository.existsByLicenseIdAndAssetIdAndRevokedAtIsNull(licenseId, assetId)) {
            throw new BusinessException(ErrorCode.LICENSE_ALREADY_ALLOCATED);
        }
        return asset;
    }
}
