package com.yeonseong.assetmanagement.department.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 등록·수정 모두 같은 필드를 받으므로 요청 DTO 하나를 같이 쓴다.
public record DepartmentRequest(
        @NotBlank(message = "부서 코드는 필수입니다.")
        @Size(max = 20, message = "부서 코드는 20자 이하입니다.")
        String code,

        @NotBlank(message = "부서명은 필수입니다.")
        @Size(max = 50, message = "부서명은 50자 이하입니다.")
        String name
) {
    public String normalizedCode() {
        return code.trim();
    }

    public String normalizedName() {
        return name.trim();
    }
}
