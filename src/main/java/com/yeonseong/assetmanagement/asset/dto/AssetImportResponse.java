package com.yeonseong.assetmanagement.asset.dto;

// dryRun이 true면 저장하지 않고 검사만 한 결과다. updated는 이미 있는 자산번호의 행 수
public record AssetImportResponse(
        boolean dryRun,
        int totalRows,
        int created,
        int updated
) {
}
