package com.yeonseong.assetmanagement.auth.dto;

import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;

import java.time.LocalDateTime;

// 비밀번호 해시는 응답에 넣지 않는다.
public record UserAccountResponse(
        Long id,
        String loginId,
        Role role,
        Long employeeId,
        boolean enabled,
        LocalDateTime createdAt
) {
    public static UserAccountResponse from(UserAccount account) {
        return new UserAccountResponse(
                account.getId(),
                account.getLoginId(),
                account.getRole(),
                account.getEmployee() == null ? null : account.getEmployee().getId(),
                account.isEnabled(),
                account.getCreatedAt()
        );
    }
}
