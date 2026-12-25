package com.yeonseong.assetmanagement.license.domain;

import com.yeonseong.assetmanagement.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "software_license",
        check = @CheckConstraint(name = "ck_software_license_total_seats", constraint = "total_seats > 0"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SoftwareLicense extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 100)
    private String vendor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LicenseType licenseType;

    @Column(nullable = false)
    private int totalSeats;

    private LocalDate purchaseDate;

    // 사용할 수 있는 마지막 날. NULL이면 영구
    private LocalDate expiresAt;

    @Column(precision = 12, scale = 0)
    private BigDecimal cost;

    // 원문은 DB에만 있고, 응답에는 getMaskedLicenseKey()만 내보낸다.
    @Column(length = 200)
    private String licenseKey;

    @Builder
    private SoftwareLicense(String name, String vendor, LicenseType licenseType, int totalSeats,
                            LocalDate purchaseDate, LocalDate expiresAt, BigDecimal cost, String licenseKey) {
        this.name = name;
        this.vendor = vendor;
        this.licenseType = licenseType;
        this.totalSeats = totalSeats;
        this.purchaseDate = purchaseDate;
        this.expiresAt = expiresAt;
        this.cost = cost;
        this.licenseKey = licenseKey;
    }

    public void update(String name, String vendor, LicenseType licenseType, int totalSeats,
                       LocalDate purchaseDate, LocalDate expiresAt, BigDecimal cost) {
        this.name = name;
        this.vendor = vendor;
        this.licenseType = licenseType;
        this.totalSeats = totalSeats;
        this.purchaseDate = purchaseDate;
        this.expiresAt = expiresAt;
        this.cost = cost;
    }

    public void changeLicenseKey(String licenseKey) {
        this.licenseKey = licenseKey;
    }

    public boolean isExpired(LocalDate today) {
        return expiresAt != null && expiresAt.isBefore(today);
    }

    // 마지막 4자리만 보여 준다. 짧은 키는 4자리만으로도 대부분이 드러나므로 전부 가린다.
    public String getMaskedLicenseKey() {
        if (licenseKey == null) {
            return null;
        }
        return licenseKey.length() <= 8 ? "****" : "****" + licenseKey.substring(licenseKey.length() - 4);
    }
}
