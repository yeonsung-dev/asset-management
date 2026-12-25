package com.yeonseong.assetmanagement.license.dto;

import com.yeonseong.assetmanagement.license.domain.LicenseType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

// 등록·수정 공용
public record LicenseRequest(
        @NotBlank(message = "라이선스 이름은 필수입니다.")
        @Size(max = 100, message = "라이선스 이름은 100자 이하입니다.")
        String name,

        @Size(max = 100, message = "공급사는 100자 이하입니다.")
        String vendor,

        @NotNull(message = "라이선스 유형은 필수입니다.")
        LicenseType licenseType,

        @NotNull(message = "좌석 수는 필수입니다.")
        @Positive(message = "좌석 수는 1 이상입니다.")
        Integer totalSeats,

        LocalDate purchaseDate,

        // 생략하면 영구
        LocalDate expiresAt,

        @PositiveOrZero(message = "비용은 0 이상입니다.")
        @Digits(integer = 12, fraction = 0, message = "비용은 12자리 이하의 정수입니다.")
        BigDecimal cost,

        @Size(max = 200, message = "라이선스 키는 200자 이하입니다.")
        String licenseKey
) {
    public String normalizedVendor() {
        return blankToNull(vendor);
    }

    public String normalizedLicenseKey() {
        return blankToNull(licenseKey);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    // 라이선스 키가 로그에 남지 않게 뺀다.
    @Override
    public String toString() {
        return "LicenseRequest[name=" + name + ", licenseType=" + licenseType + ", totalSeats=" + totalSeats + "]";
    }
}
