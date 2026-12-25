package com.yeonseong.assetmanagement.license.controller;

import com.yeonseong.assetmanagement.auth.service.LoginUser;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.license.dto.MyLicenseResponse;
import com.yeonseong.assetmanagement.license.service.LicenseAllocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MyLicenseController {

    private final LicenseAllocationService licenseAllocationService;

    @GetMapping("/licenses")
    public PageResponse<MyLicenseResponse> myLicenses(
            @AuthenticationPrincipal LoginUser user,
            @PageableDefault(size = 20, sort = "allocatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return licenseAllocationService.listMyLicenses(user.getEmployeeId(), pageable);
    }
}
