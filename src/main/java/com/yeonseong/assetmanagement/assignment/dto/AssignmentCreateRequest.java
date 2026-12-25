package com.yeonseong.assetmanagement.assignment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 지급 시각은 서버가 기록하므로 받지 않는다.
public record AssignmentCreateRequest(
        @NotNull(message = "지급할 직원은 필수입니다.")
        Long employeeId,

        @Size(max = 200, message = "메모는 200자 이하입니다.")
        String note
) {
    public String normalizedNote() {
        return (note == null || note.isBlank()) ? null : note.trim();
    }
}
