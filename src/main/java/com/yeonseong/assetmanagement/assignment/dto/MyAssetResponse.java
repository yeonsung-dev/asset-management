package com.yeonseong.assetmanagement.assignment.dto;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.assignment.domain.Assignment;

import java.time.LocalDateTime;

// 일반 사용자에게 보이는 응답. 구매가·관리 메모·지급 메모는 넣지 않는다.
public record MyAssetResponse(
        Long assetId,
        String assetTag,
        String serialNo,
        AssetCategory category,
        String manufacturer,
        String modelName,
        LocalDateTime assignedAt
) {
    public static MyAssetResponse from(Assignment assignment) {
        Asset asset = assignment.getAsset();
        return new MyAssetResponse(
                asset.getId(),
                asset.getAssetTag(),
                asset.getSerialNo(),
                asset.getCategory(),
                asset.getManufacturer(),
                asset.getModelName(),
                assignment.getAssignedAt()
        );
    }
}
