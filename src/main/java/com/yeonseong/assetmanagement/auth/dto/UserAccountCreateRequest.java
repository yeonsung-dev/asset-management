package com.yeonseong.assetmanagement.auth.dto;

import com.yeonseong.assetmanagement.auth.domain.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record UserAccountCreateRequest(
        @NotBlank(message = "아이디는 필수입니다.")
        @Pattern(regexp = "[A-Za-z0-9._-]{4,50}", message = "아이디는 영문·숫자·._- 4~50자입니다.")
        String loginId,

        // BCrypt는 72바이트까지만 처리하므로 한 글자가 1바이트인 문자로 64자까지만 받는다.
        @NotBlank(message = "비밀번호는 필수입니다.")
        @Pattern(regexp = PASSWORD_PATTERN, message = "비밀번호는 영문·숫자·기호 8~64자입니다(공백 불가).")
        String password,

        @NotNull(message = "권한은 필수입니다.")
        Role role,

        // 선택. 직원과 연결해야 내 자산 조회가 된다.
        Long employeeId
) {
    public static final String PASSWORD_PATTERN = "[\\x21-\\x7E]{8,64}";

    @Override
    public String toString() {
        return "UserAccountCreateRequest[loginId=" + loginId + ", role=" + role + ", employeeId=" + employeeId + "]";
    }
}
