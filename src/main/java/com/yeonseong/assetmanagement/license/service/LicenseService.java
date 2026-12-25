package com.yeonseong.assetmanagement.license.service;

import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.global.error.ErrorResponse.FieldError;
import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;
import com.yeonseong.assetmanagement.license.dto.LicenseDetailResponse;
import com.yeonseong.assetmanagement.license.dto.LicenseRequest;
import com.yeonseong.assetmanagement.license.dto.LicenseResponse;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository.UsedSeats;
import com.yeonseong.assetmanagement.license.repository.SoftwareLicenseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LicenseService {

    private static final int MAX_EXPIRING_DAYS = 3650;

    private final SoftwareLicenseRepository licenseRepository;
    private final LicenseAllocationRepository allocationRepository;

    @Transactional
    public LicenseResponse create(LicenseRequest request) {
        SoftwareLicense license = licenseRepository.save(SoftwareLicense.builder()
                .name(request.name().trim())
                .vendor(request.normalizedVendor())
                .licenseType(request.licenseType())
                .totalSeats(request.totalSeats())
                .purchaseDate(request.purchaseDate())
                .expiresAt(request.expiresAt())
                .cost(request.cost())
                .licenseKey(request.normalizedLicenseKey())
                .build());
        return LicenseResponse.of(license, 0);
    }

    public LicenseDetailResponse get(Long id) {
        SoftwareLicense license = licenseRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.LICENSE_NOT_FOUND));
        return LicenseDetailResponse.of(license,
                allocationRepository.findByLicenseIdAndRevokedAtIsNullOrderByAllocatedAt(id));
    }

    public PageResponse<LicenseResponse> list(Pageable pageable) {
        return withUsedSeats(licenseRepository.findAll(pageable));
    }

    // 오늘부터 days일 안에 만료되는 라이선스. 이미 만료된 것과 영구 라이선스는 빠진다.
    public PageResponse<LicenseResponse> listExpiring(int days, Pageable pageable) {
        if (days < 0 || days > MAX_EXPIRING_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    List.of(new FieldError("days", "0~" + MAX_EXPIRING_DAYS + " 사이로 입력하세요.")));
        }
        LocalDate today = LocalDate.now();
        return withUsedSeats(licenseRepository.findByExpiresAtBetween(today, today.plusDays(days), pageable));
    }

    // 좌석 수를 줄이는 사이에 배정이 끼어들지 못하게 배정과 같은 잠금을 쓴다.
    @Transactional
    public LicenseResponse update(Long id, LicenseRequest request) {
        SoftwareLicense license = licenseRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.LICENSE_NOT_FOUND));
        long usedSeats = allocationRepository.countByLicenseIdAndRevokedAtIsNull(id);

        if (request.totalSeats() < usedSeats) {
            throw new BusinessException(ErrorCode.LICENSE_SEATS_BELOW_USED,
                    "사용 중인 좌석(" + usedSeats + "개)보다 적게 줄일 수 없습니다.");
        }
        if (usedSeats > 0 && request.licenseType() != license.getLicenseType()) {
            throw new BusinessException(ErrorCode.LICENSE_TYPE_IN_USE);
        }

        license.update(request.name().trim(), request.normalizedVendor(), request.licenseType(),
                request.totalSeats(), request.purchaseDate(), request.expiresAt(), request.cost());
        updateLicenseKey(license, request);
        return LicenseResponse.of(license, usedSeats);
    }

    // 조회 응답의 키는 가려져 있다. 그 값을 그대로 돌려보내거나 생략하면 원래 키를 지킨다. 빈 문자열이면 지운다.
    private void updateLicenseKey(SoftwareLicense license, LicenseRequest request) {
        String newKey = request.normalizedLicenseKey();
        if (request.licenseKey() == null || (newKey != null && newKey.equals(license.getMaskedLicenseKey()))) {
            return;
        }
        license.changeLicenseKey(newKey);
    }

    private PageResponse<LicenseResponse> withUsedSeats(Page<SoftwareLicense> page) {
        List<Long> ids = page.map(SoftwareLicense::getId).getContent();
        Map<Long, Long> usedSeats = ids.isEmpty() ? Map.of() : allocationRepository.countUsedSeats(ids).stream()
                .collect(Collectors.toMap(UsedSeats::getLicenseId, UsedSeats::getUsed));
        return PageResponse.from(page.map(
                license -> LicenseResponse.of(license, usedSeats.getOrDefault(license.getId(), 0L))));
    }
}
