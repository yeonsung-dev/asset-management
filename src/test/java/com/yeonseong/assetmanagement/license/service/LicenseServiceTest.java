package com.yeonseong.assetmanagement.license.service;

import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.license.domain.LicenseType;
import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;
import com.yeonseong.assetmanagement.license.dto.LicenseRequest;
import com.yeonseong.assetmanagement.license.dto.LicenseResponse;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import com.yeonseong.assetmanagement.license.repository.SoftwareLicenseRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class LicenseServiceTest {

    private static final String KEY = "ABCD-EFGH-1234";

    @InjectMocks
    private LicenseService licenseService;

    @Mock
    private SoftwareLicenseRepository licenseRepository;

    @Mock
    private LicenseAllocationRepository allocationRepository;

    private LicenseRequest request(LicenseType type, int seats, String key) {
        return new LicenseRequest("Office", " ", type, seats, null, null, null, key);
    }

    private SoftwareLicense givenLicense(long usedSeats) {
        SoftwareLicense license = SoftwareLicense.builder()
                .name("Office").licenseType(LicenseType.PER_USER).totalSeats(5).licenseKey(KEY).build();
        given(licenseRepository.findByIdForUpdate(1L)).willReturn(Optional.of(license));
        given(allocationRepository.countByLicenseIdAndRevokedAtIsNull(1L)).willReturn(usedSeats);
        return license;
    }

    private void assertUpdateFails(LicenseRequest request, ErrorCode expected) {
        assertThatThrownBy(() -> licenseService.update(1L, request))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("등록 성공 - 응답의 라이선스 키는 마지막 4자리만 표시")
    void create_masksKey() {
        given(licenseRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        LicenseResponse response = licenseService.create(request(LicenseType.PER_USER, 5, KEY));

        assertThat(response.licenseKey()).isEqualTo("****1234");
        assertThat(response.availableSeats()).isEqualTo(5);
        assertThat(response.vendor()).isNull();
        assertThat(licenseService.create(request(LicenseType.PER_USER, 5, "ABCD1234")).licenseKey()).isEqualTo("****");
    }

    @Test
    @DisplayName("사용 중인 좌석 수까지는 줄일 수 있고, 더 줄이면 LICENSE_SEATS_BELOW_USED 예외")
    void update_seats() {
        givenLicense(3);
        assertUpdateFails(request(LicenseType.PER_USER, 2, null), ErrorCode.LICENSE_SEATS_BELOW_USED);
        assertThat(licenseService.update(1L, request(LicenseType.PER_USER, 3, null)).availableSeats()).isZero();
    }

    @Test
    @DisplayName("사용 중인 좌석이 있으면 유형 변경 불가")
    void update_typeInUse() {
        givenLicense(1);
        assertUpdateFails(request(LicenseType.PER_DEVICE, 5, null), ErrorCode.LICENSE_TYPE_IN_USE);
    }

    @Test
    @DisplayName("키를 생략하거나 가려진 값을 돌려보내면 유지, 새 값이면 변경, 빈 문자열이면 삭제")
    void update_licenseKey() {
        SoftwareLicense license = givenLicense(0);

        licenseService.update(1L, request(LicenseType.PER_USER, 5, null));
        assertThat(license.getLicenseKey()).isEqualTo(KEY);
        licenseService.update(1L, request(LicenseType.PER_USER, 5, "****1234"));
        assertThat(license.getLicenseKey()).isEqualTo(KEY);
        licenseService.update(1L, request(LicenseType.PER_USER, 5, "NEW-KEY-9999"));
        assertThat(license.getLicenseKey()).isEqualTo("NEW-KEY-9999");
        licenseService.update(1L, request(LicenseType.PER_USER, 5, ""));
        assertThat(license.getLicenseKey()).isNull();
    }

    @Test
    @DisplayName("만료 임박 조회의 days가 범위를 벗어나면 INVALID_INPUT 예외")
    void listExpiring_invalidDays() {
        assertThatThrownBy(() -> licenseService.listExpiring(-1, PageRequest.of(0, 20)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_INPUT);
    }
}
