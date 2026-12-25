package com.yeonseong.assetmanagement.license.repository;

import com.yeonseong.assetmanagement.license.domain.LicenseAllocation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

// RevokedAtIsNull = 좌석을 쓰는 중인 배정
public interface LicenseAllocationRepository extends JpaRepository<LicenseAllocation, Long> {

    interface UsedSeats {
        Long getLicenseId();

        long getUsed();
    }

    long countByLicenseIdAndRevokedAtIsNull(Long licenseId);

    // 목록 화면용. 라이선스마다 세지 않고 한 번에 센다(N+1 방지). 배정이 없는 라이선스는 결과에 없다.
    @Query("""
            select a.license.id as licenseId, count(a) as used
            from LicenseAllocation a
            where a.license.id in :licenseIds and a.revokedAt is null
            group by a.license.id
            """)
    List<UsedSeats> countUsedSeats(Collection<Long> licenseIds);

    boolean existsByLicenseIdAndEmployeeIdAndRevokedAtIsNull(Long licenseId, Long employeeId);

    boolean existsByLicenseIdAndAssetIdAndRevokedAtIsNull(Long licenseId, Long assetId);

    boolean existsByEmployeeIdAndRevokedAtIsNull(Long employeeId);

    boolean existsByAssetIdAndRevokedAtIsNull(Long assetId);

    boolean existsByAssetId(Long assetId);

    @EntityGraph(attributePaths = {"asset", "employee"})
    List<LicenseAllocation> findByLicenseIdAndRevokedAtIsNullOrderByAllocatedAt(Long licenseId);

    @EntityGraph(attributePaths = "license")
    Page<LicenseAllocation> findByEmployeeIdAndRevokedAtIsNull(Long employeeId, Pageable pageable);

    // 같은 배정을 동시에 두 번 회수하면 늦은 쪽이 기다렸다가 409를 받는다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LicenseAllocation a where a.id = :id")
    Optional<LicenseAllocation> findByIdForUpdate(Long id);
}
