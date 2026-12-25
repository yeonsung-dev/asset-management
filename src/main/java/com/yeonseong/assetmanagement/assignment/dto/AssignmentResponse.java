package com.yeonseong.assetmanagement.assignment.dto;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.assignment.domain.Assignment;
import com.yeonseong.assetmanagement.employee.domain.Employee;

import java.time.LocalDateTime;

public record AssignmentResponse(
        Long id,
        Long assetId,
        String assetTag,
        String modelName,
        Long employeeId,
        String empNo,
        String employeeName,
        String departmentName,
        LocalDateTime assignedAt,
        LocalDateTime returnedAt,
        String note,
        String assignedBy
) {
    public static AssignmentResponse from(Assignment assignment) {
        Asset asset = assignment.getAsset();
        Employee employee = assignment.getEmployee();
        return new AssignmentResponse(
                assignment.getId(),
                asset.getId(),
                asset.getAssetTag(),
                asset.getModelName(),
                employee.getId(),
                employee.getEmpNo(),
                employee.getName(),
                employee.getDepartment().getName(),
                assignment.getAssignedAt(),
                assignment.getReturnedAt(),
                assignment.getNote(),
                assignment.getAssignedBy() == null ? null : assignment.getAssignedBy().getLoginId()
        );
    }
}
