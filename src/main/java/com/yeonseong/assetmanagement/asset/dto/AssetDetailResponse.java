package com.yeonseong.assetmanagement.asset.dto;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.assignment.domain.Assignment;
import com.yeonseong.assetmanagement.employee.domain.Employee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

// 단건 조회 전용. AssetResponse의 필드에 현재 사용자를 더한 것이다. 사용 중이 아니면 currentUser는 null.
public record AssetDetailResponse(
        Long id,
        String assetTag,
        String serialNo,
        AssetCategory category,
        String manufacturer,
        String modelName,
        LocalDate purchaseDate,
        BigDecimal purchasePrice,
        LocalDate warrantyEndDate,
        AssetStatus status,
        String location,
        String memo,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        CurrentUser currentUser
) {
    // assignmentId는 회수 API(PATCH /assignments/{id}/return)를 부를 때 쓴다.
    public record CurrentUser(
            Long assignmentId,
            Long employeeId,
            String empNo,
            String name,
            String departmentName,
            LocalDateTime assignedAt
    ) {
        static CurrentUser from(Assignment assignment) {
            Employee employee = assignment.getEmployee();
            return new CurrentUser(
                    assignment.getId(),
                    employee.getId(),
                    employee.getEmpNo(),
                    employee.getName(),
                    employee.getDepartment().getName(),
                    assignment.getAssignedAt()
            );
        }
    }

    public static AssetDetailResponse of(Asset asset, Assignment active) {
        return new AssetDetailResponse(
                asset.getId(),
                asset.getAssetTag(),
                asset.getSerialNo(),
                asset.getCategory(),
                asset.getManufacturer(),
                asset.getModelName(),
                asset.getPurchaseDate(),
                asset.getPurchasePrice(),
                asset.getWarrantyEndDate(),
                asset.getStatus(),
                asset.getLocation(),
                asset.getMemo(),
                asset.getCreatedAt(),
                asset.getUpdatedAt(),
                active == null ? null : CurrentUser.from(active)
        );
    }
}
