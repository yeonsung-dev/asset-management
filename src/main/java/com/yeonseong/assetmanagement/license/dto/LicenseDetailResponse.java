package com.yeonseong.assetmanagement.license.dto;

import com.yeonseong.assetmanagement.license.domain.LicenseAllocation;
import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;

import java.util.List;

// 상세 조회. 지금 좌석을 쓰는 배정 목록을 함께 준다. 배정 id는 회수할 때 쓴다.
public record LicenseDetailResponse(
        LicenseResponse license,
        List<LicenseAllocationResponse> activeAllocations
) {
    public static LicenseDetailResponse of(SoftwareLicense license, List<LicenseAllocation> active) {
        return new LicenseDetailResponse(
                LicenseResponse.of(license, active.size()),
                active.stream().map(LicenseAllocationResponse::from).toList());
    }
}
