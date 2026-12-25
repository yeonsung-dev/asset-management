package com.yeonseong.assetmanagement.employee.dto;

import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.domain.EmployeeStatus;

import java.time.LocalDateTime;

public record EmployeeResponse(
        Long id,
        String empNo,
        String name,
        String email,
        Long departmentId,
        String departmentCode,
        String departmentName,
        EmployeeStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static EmployeeResponse from(Employee employee) {
        Department department = employee.getDepartment();
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmpNo(),
                employee.getName(),
                employee.getEmail(),
                department.getId(),
                department.getCode(),
                department.getName(),
                employee.getStatus(),
                employee.getCreatedAt(),
                employee.getUpdatedAt()
        );
    }
}
