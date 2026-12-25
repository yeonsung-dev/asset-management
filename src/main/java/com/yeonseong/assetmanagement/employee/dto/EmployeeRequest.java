package com.yeonseong.assetmanagement.employee.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 등록·수정 모두 같은 필드를 받는다. status는 퇴사 API로만 바뀌므로 받지 않는다.
public record EmployeeRequest(
        @NotBlank(message = "사번은 필수입니다.")
        @Size(max = 20, message = "사번은 20자 이하입니다.")
        String empNo,

        @NotBlank(message = "이름은 필수입니다.")
        @Size(max = 50, message = "이름은 50자 이하입니다.")
        String name,

        @NotBlank(message = "이메일은 필수입니다.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 100, message = "이메일은 100자 이하입니다.")
        String email,

        @NotNull(message = "부서는 필수입니다.")
        Long departmentId
) {
    public String normalizedEmpNo() {
        return empNo.trim();
    }

    public String normalizedName() {
        return name.trim();
    }

    public String normalizedEmail() {
        return email.trim();
    }
}
