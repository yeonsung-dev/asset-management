package com.yeonseong.assetmanagement.asset.service;

import com.yeonseong.assetmanagement.asset.dto.AssetCreateRequest;

// 엑셀 한 행. rowNumber는 엑셀 화면에 보이는 행 번호, status는 내보내기 파일의 상태 열 값(없으면 null)
public record AssetExcelRow(int rowNumber, AssetCreateRequest asset, String status) {
}
