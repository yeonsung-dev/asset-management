package com.yeonseong.assetmanagement.license.dto;

// PER_USER면 employeeId만, PER_DEVICE면 assetId만 채운다. 유형에 따라 달라서 서비스에서 검사한다.
public record LicenseAllocationRequest(
        Long employeeId,
        Long assetId
) {
}
