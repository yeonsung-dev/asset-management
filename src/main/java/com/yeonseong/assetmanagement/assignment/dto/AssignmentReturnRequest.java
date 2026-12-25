package com.yeonseong.assetmanagement.assignment.dto;

import jakarta.validation.constraints.Size;

public record AssignmentReturnRequest(
        @Size(max = 200, message = "메모는 200자 이하입니다.")
        String note
) {
    public String normalizedNote() {
        return (note == null || note.isBlank()) ? null : note.trim();
    }
}
