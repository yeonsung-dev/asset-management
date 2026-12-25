package com.yeonseong.assetmanagement.asset.service;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

// 업로드 양식·업로드·내보내기가 함께 쓰는 열 정의. property는 AssetCreateRequest의 필드 이름이다.
@Getter
@RequiredArgsConstructor
public enum AssetExcelColumn {
    ASSET_TAG("자산번호", "assetTag", 18, "필수. 30자 이하. 이미 있는 번호면 그 자산을 수정하고, 없으면 새로 등록합니다."),
    SERIAL_NO("시리얼번호", "serialNo", 22, "선택. 100자 이하. 다른 자산과 중복될 수 없습니다."),
    CATEGORY("분류", "category", 14, "필수. DESKTOP, LAPTOP, MONITOR, PERIPHERAL, ETC 중 하나"),
    MANUFACTURER("제조사", "manufacturer", 14, "선택. 50자 이하"),
    MODEL_NAME("모델명", "modelName", 24, "필수. 100자 이하"),
    PURCHASE_DATE("구매일", "purchaseDate", 14, "선택. 날짜 또는 2026-03-02 형식"),
    PURCHASE_PRICE("구매가", "purchasePrice", 14, "선택. 0 이상의 정수, 12자리 이하"),
    WARRANTY_END_DATE("보증만료일", "warrantyEndDate", 14, "선택. 날짜 또는 2028-03-02 형식"),
    LOCATION("위치", "location", 18, "선택. 100자 이하"),
    MEMO("메모", "memo", 36, "선택. 500자 이하");

    // 내보내기에만 있는 열. 업로드로는 바꿀 수 없다.
    public static final String STATUS_HEADER = "상태";

    private final String header;
    private final String property;
    private final int width;
    private final String guide;

    public static String headerOf(String property) {
        return Arrays.stream(values())
                .filter(column -> column.property.equals(property))
                .map(AssetExcelColumn::getHeader)
                .findFirst()
                .orElse(property);
    }
}
