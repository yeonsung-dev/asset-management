package com.yeonseong.assetmanagement.asset.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class AssetStatusTest {

    // docs/step2-asset-status-transition.md 1장 전이 행렬의 25칸. "직접"인 칸만 true다.
    @ParameterizedTest(name = "{0} → {1}: {2}")
    @DisplayName("상태 전이 표대로 직접 변경 허용·거부")
    @CsvSource({
            "IN_STOCK,IN_STOCK,false", "IN_STOCK,IN_USE,false", "IN_STOCK,REPAIR,true", "IN_STOCK,DISPOSED,true", "IN_STOCK,LOST,true",
            "IN_USE,IN_STOCK,false", "IN_USE,IN_USE,false", "IN_USE,REPAIR,false", "IN_USE,DISPOSED,false", "IN_USE,LOST,false",
            "REPAIR,IN_STOCK,true", "REPAIR,IN_USE,false", "REPAIR,REPAIR,false", "REPAIR,DISPOSED,true", "REPAIR,LOST,true",
            "LOST,IN_STOCK,true", "LOST,IN_USE,false", "LOST,REPAIR,false", "LOST,DISPOSED,true", "LOST,LOST,false",
            "DISPOSED,IN_STOCK,false", "DISPOSED,IN_USE,false", "DISPOSED,REPAIR,false", "DISPOSED,DISPOSED,false", "DISPOSED,LOST,false"
    })
    void canChangeDirectlyTo(AssetStatus current, AssetStatus target, boolean allowed) {
        assertThat(current.canChangeDirectlyTo(target)).isEqualTo(allowed);
    }
}
