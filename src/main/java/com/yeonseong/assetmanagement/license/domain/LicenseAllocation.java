package com.yeonseong.assetmanagement.license.domain;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 좌석 배정 이력. asset과 employee 중 정확히 하나만 채운다. 서비스가 검사하고 DB의 CHECK 제약이 한 번 더 막는다.
@Entity
@Table(name = "license_allocation",
        check = @CheckConstraint(name = "ck_license_allocation_target",
                constraint = "(asset_id is null) <> (employee_id is null)"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LicenseAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "license_id", nullable = false)
    private SoftwareLicense license;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id")
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @Column(nullable = false)
    private LocalDateTime allocatedAt;

    // NULL이면 좌석을 쓰는 중
    private LocalDateTime revokedAt;

    @Builder
    private LicenseAllocation(SoftwareLicense license, Asset asset, Employee employee, LocalDateTime allocatedAt) {
        this.license = license;
        this.asset = asset;
        this.employee = employee;
        this.allocatedAt = allocatedAt;
    }

    public void revoke(LocalDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }
}
