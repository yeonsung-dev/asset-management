package com.yeonseong.assetmanagement.auth.repository;

import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByLoginId(String loginId);

    Optional<UserAccount> findByEmployeeId(Long employeeId);

    boolean existsByLoginId(String loginId);

    boolean existsByEmployeeId(Long employeeId);

    boolean existsByRole(Role role);

    boolean existsByIdAndRoleAndEnabledTrue(Long id, Role role);
}
