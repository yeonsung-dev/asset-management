package com.yeonseong.assetmanagement.license.dto;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.license.domain.LicenseAllocation;

import java.time.LocalDateTime;

// 직원 배정이면 직원 정보만, 장비 배정이면 자산 정보만 채워진다.
public record LicenseAllocationResponse(
        Long id,
        Long licenseId,
        Long employeeId,
        String empNo,
        String employeeName,
        Long assetId,
        String assetTag,
        LocalDateTime allocatedAt,
        LocalDateTime revokedAt
) {
    public static LicenseAllocationResponse from(LicenseAllocation allocation) {
        Employee employee = allocation.getEmployee();
        Asset asset = allocation.getAsset();
        return new LicenseAllocationResponse(
                allocation.getId(),
                allocation.getLicense().getId(),
                employee == null ? null : employee.getId(),
                employee == null ? null : employee.getEmpNo(),
                employee == null ? null : employee.getName(),
                asset == null ? null : asset.getId(),
                asset == null ? null : asset.getAssetTag(),
                allocation.getAllocatedAt(),
                allocation.getRevokedAt()
        );
    }
}
