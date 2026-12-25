package com.yeonseong.assetmanagement.license.repository;

import com.yeonseong.assetmanagement.license.domain.SoftwareLicense;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Optional;

public interface SoftwareLicenseRepository extends JpaRepository<SoftwareLicense, Long> {

    // SELECT ... FOR UPDATE. 이 라이선스를 잠가서 좌석 수를 세고 배정하는 동안 다른 배정이 끼어들지 못하게 한다.
    // 트랜잭션의 첫 조회로 써야 한다. 다른 조회를 먼저 하면 잠금을 기다리기 전의 옛 데이터로 좌석을 세게 된다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from SoftwareLicense l where l.id = :id")
    Optional<SoftwareLicense> findByIdForUpdate(Long id);

    Page<SoftwareLicense> findByExpiresAtBetween(LocalDate from, LocalDate to, Pageable pageable);
}
