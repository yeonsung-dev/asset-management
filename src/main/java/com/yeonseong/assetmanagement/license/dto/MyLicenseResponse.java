package com.yeonseong.assetmanagement.license.dto;

import com.yeonseong.assetmanagement.license.domain.LicenseAllocation;
import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;

import java.time.LocalDate;
import java.time.LocalDateTime;

// 일반 사용자에게 보이는 응답. 비용과 라이선스 키는 넣지 않는다.
public record MyLicenseResponse(
        Long licenseId,
        String name,
        String vendor,
        LocalDate expiresAt,
        LocalDateTime allocatedAt
) {
    public static MyLicenseResponse from(LicenseAllocation allocation) {
        SoftwareLicense license = allocation.getLicense();
        return new MyLicenseResponse(license.getId(), license.getName(), license.getVendor(),
                license.getExpiresAt(), allocation.getAllocatedAt());
    }
}
