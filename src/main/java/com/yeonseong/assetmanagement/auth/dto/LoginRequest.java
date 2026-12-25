package com.yeonseong.assetmanagement.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginRequest(
        @NotBlank(message = "아이디는 필수입니다.")
        @Pattern(regexp = "[A-Za-z0-9._-]{0,50}", message = "아이디 형식이 올바르지 않습니다.")
        String loginId,

        @NotBlank(message = "비밀번호는 필수입니다.")
        String password
) {
    // record의 기본 toString은 비밀번호까지 출력하므로 로그에 남지 않게 가린다.
    @Override
    public String toString() {
        return "LoginRequest[loginId=" + loginId + "]";
    }
}
