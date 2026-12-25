package com.yeonseong.assetmanagement.license.controller;

import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.license.dto.*;
import com.yeonseong.assetmanagement.license.service.LicenseAllocationService;
import com.yeonseong.assetmanagement.license.service.LicenseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LicenseController {

    private final LicenseService licenseService;
    private final LicenseAllocationService licenseAllocationService;

    @PostMapping("/licenses")
    public ResponseEntity<LicenseResponse> create(@Valid @RequestBody LicenseRequest request) {
        LicenseResponse response = licenseService.create(request);
        return ResponseEntity
                .created(URI.create("/api/v1/licenses/" + response.id()))
                .body(response);
    }

    @GetMapping("/licenses")
    public PageResponse<LicenseResponse> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return licenseService.list(pageable);
    }

    // 먼저 만료되는 것부터 보여 준다.
    @GetMapping("/licenses/expiring")
    public PageResponse<LicenseResponse> listExpiring(
            @RequestParam(defaultValue = "30") int days,
            @PageableDefault(size = 20, sort = "expiresAt") Pageable pageable) {
        return licenseService.listExpiring(days, pageable);
    }

    @GetMapping("/licenses/{id}")
    public LicenseDetailResponse get(@PathVariable Long id) {
        return licenseService.get(id);
    }

    @PutMapping("/licenses/{id}")
    public LicenseResponse update(@PathVariable Long id, @Valid @RequestBody LicenseRequest request) {
        return licenseService.update(id, request);
    }

    // 배정 단건 조회 API가 없으므로 Location은 배정 목록이 들어 있는 라이선스 상세를 가리킨다.
    @PostMapping("/licenses/{id}/allocations")
    public ResponseEntity<LicenseAllocationResponse> allocate(@PathVariable Long id,
                                                              @RequestBody LicenseAllocationRequest request) {
        LicenseAllocationResponse response = licenseAllocationService.allocate(id, request);
        return ResponseEntity
                .created(URI.create("/api/v1/licenses/" + id))
                .body(response);
    }

    @PatchMapping("/license-allocations/{id}/revoke")
    public LicenseAllocationResponse revoke(@PathVariable Long id) {
        return licenseAllocationService.revoke(id);
    }
}
