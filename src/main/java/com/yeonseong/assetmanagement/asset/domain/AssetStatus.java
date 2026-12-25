package com.yeonseong.assetmanagement.asset.domain;

// 상태 전이 규칙의 기준은 docs/step2-asset-status-transition.md
public enum AssetStatus {
    IN_STOCK, IN_USE, REPAIR, DISPOSED, LOST;

    // 상태 변경 API로 직접 바꿀 수 있는 전이만 true. 지급(→ IN_USE)과 회수(IN_USE →)는 전용 API로만 한다.
    public boolean canChangeDirectlyTo(AssetStatus target) {
        return switch (this) {
            case IN_STOCK -> target == REPAIR || target == DISPOSED || target == LOST;
            case REPAIR -> target == IN_STOCK || target == DISPOSED || target == LOST;
            case LOST -> target == IN_STOCK || target == DISPOSED;
            case IN_USE, DISPOSED -> false;
        };
    }
}
