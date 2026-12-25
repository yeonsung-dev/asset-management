package com.yeonseong.assetmanagement.license.dto;

import com.yeonseong.assetmanagement.license.domain.LicenseType;
import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record LicenseResponse(
        Long id,
        String name,
        String vendor,
        LicenseType licenseType,
        int totalSeats,
        long usedSeats,
        long availableSeats,
        LocalDate purchaseDate,
        LocalDate expiresAt,
        BigDecimal cost,
        String licenseKey,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static LicenseResponse of(SoftwareLicense license, long usedSeats) {
        return new LicenseResponse(
                license.getId(),
                license.getName(),
                license.getVendor(),
                license.getLicenseType(),
                license.getTotalSeats(),
                usedSeats,
                license.getTotalSeats() - usedSeats,
                license.getPurchaseDate(),
                license.getExpiresAt(),
                license.getCost(),
                license.getMaskedLicenseKey(),
                license.getCreatedAt(),
                license.getUpdatedAt()
        );
    }
}
