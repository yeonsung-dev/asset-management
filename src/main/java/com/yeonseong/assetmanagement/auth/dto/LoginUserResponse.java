package com.yeonseong.assetmanagement.auth.dto;

import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.service.LoginUser;

public record LoginUserResponse(
        Long id,
        String loginId,
        Role role,
        Long employeeId
) {
    public static LoginUserResponse from(LoginUser user) {
        return new LoginUserResponse(user.getId(), user.getUsername(), user.getRole(), user.getEmployeeId());
    }
}
