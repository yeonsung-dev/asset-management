package com.yeonseong.assetmanagement.asset.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.dto.AssetImportResponse;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.global.error.ErrorResponse.FieldError;
import jakarta.validation.Validation;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

// 실제 엑셀 파일을 메모리에서 만들어 읽기·검증·저장 여부를 확인한다. DB만 가짜로 둔다.
@ExtendWith(MockitoExtension.class)
class AssetImportServiceTest {

    @Mock
    private AssetRepository assetRepository;

    private final AssetExcelWriter writer = new AssetExcelWriter();
    private AssetImportService service;

    @BeforeEach
    void setUp() {
        service = new AssetImportService(
                new AssetExcelReader(Validation.buildDefaultValidatorFactory().getValidator()), assetRepository);
    }

    // 양식을 받아 채워 넣는 실제 사용 순서와 같게, 만들어진 파일을 열어 고친다.
    private byte[] edit(byte[] file, Consumer<Sheet> editor) {
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            editor.accept(workbook.getSheetAt(0));
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void fill(Sheet sheet, int rowIndex, String... values) {
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < values.length; i++) {
            if (values[i] != null) {
                row.createCell(i).setCellValue(values[i]);
            }
        }
    }

    private byte[] templateWith(Consumer<Sheet> editor) {
        return edit(writer.writeTemplate(), editor);
    }

    private AssetImportResponse run(byte[] file, boolean dryRun) {
        return service.importAssets(new ByteArrayInputStream(file), dryRun);
    }

    private List<FieldError> rowErrors(byte[] file) {
        BusinessException e = catchThrowableOfType(BusinessException.class, () -> run(file, false));
        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXCEL_ROW_INVALID);
        verify(assetRepository, never()).saveAll(any());
        return e.getErrors();
    }

    private void assertInvalidFile(byte[] file, String message) {
        assertThatThrownBy(() -> run(file, false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(message)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_EXCEL_FILE);
    }

    private Asset asset(String tag, String serial) {
        return Asset.builder().assetTag(tag).serialNo(serial).category(AssetCategory.LAPTOP).modelName("gram 16")
                .purchaseDate(LocalDate.of(2026, 3, 2)).purchasePrice(BigDecimal.valueOf(1_890_000))
                .memo("기존 메모").build();
    }

    @Test
    @DisplayName("없는 자산번호는 등록, 있는 자산번호는 수정하고 상태는 유지")
    @SuppressWarnings("unchecked")
    void import_upsert() {
        Asset existing = asset("HW-001", "SN-1");
        existing.changeStatus(AssetStatus.IN_USE);
        given(assetRepository.findByAssetTagIn(anyCollection())).willReturn(List.of(existing));

        AssetImportResponse result = run(templateWith(sheet -> {
            fill(sheet, 1, "HW-001", "SN-1", "LAPTOP", null, "gram 17");
            fill(sheet, 3, " HW-002 ", null, "monitor", "LG", "27UP850", "2026-03-02", "1,200,000");
        }), false);

        assertThat(result).isEqualTo(new AssetImportResponse(false, 2, 1, 1));
        assertThat(existing.getModelName()).isEqualTo("gram 17");
        assertThat(existing.getMemo()).isNull();
        assertThat(existing.getStatus()).isEqualTo(AssetStatus.IN_USE);

        ArgumentCaptor<List<Asset>> saved = ArgumentCaptor.forClass(List.class);
        verify(assetRepository).saveAll(saved.capture());
        Asset created = saved.getValue().getFirst();
        assertThat(created.getAssetTag()).isEqualTo("HW-002");
        assertThat(created.getCategory()).isEqualTo(AssetCategory.MONITOR);
        assertThat(created.getPurchaseDate()).isEqualTo("2026-03-02");
        assertThat(created.getPurchasePrice()).isEqualByComparingTo("1200000");
        assertThat(created.getStatus()).isEqualTo(AssetStatus.IN_STOCK);
    }

    @Test
    @DisplayName("dryRun이면 결과만 알려 주고 아무것도 바꾸지 않음")
    void import_dryRun() {
        Asset existing = asset("HW-001", null);
        given(assetRepository.findByAssetTagIn(anyCollection())).willReturn(List.of(existing));

        AssetImportResponse result = run(templateWith(sheet -> {
            fill(sheet, 1, "HW-001", null, "LAPTOP", null, "gram 17");
            fill(sheet, 2, "HW-002", null, "LAPTOP", null, "gram 17");
        }), true);

        assertThat(result).isEqualTo(new AssetImportResponse(true, 2, 1, 1));
        assertThat(existing.getModelName()).isEqualTo("gram 16");
        verify(assetRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("한 행이라도 틀리면 전체를 저장하지 않고 모든 오류를 행 번호와 함께 반환")
    void import_rowErrors() {
        List<FieldError> errors = rowErrors(templateWith(sheet -> {
            fill(sheet, 1, "HW-001", null, "LAPTOP", null, "정상 행");
            fill(sheet, 2, null, null, "TABLET", null, "모델", "어제", "12.5");
            fill(sheet, 3, "HW-003", null, null, null, null);
        }));

        assertThat(errors).extracting(FieldError::field).containsExactlyInAnyOrder(
                "3행 자산번호", "3행 분류", "3행 구매일", "3행 구매가", "4행 분류", "4행 모델명");
    }

    @Test
    @DisplayName("파일 안 중복(대소문자 무시)과 다른 자산의 시리얼을 거부")
    void import_duplicates() {
        given(assetRepository.findByAssetTagIn(anyCollection())).willReturn(List.of());
        given(assetRepository.findBySerialNoIn(anyCollection())).willReturn(List.of(asset("HW-999", "SN-9")));

        List<FieldError> errors = rowErrors(templateWith(sheet -> {
            fill(sheet, 1, "HW-001", "SN-1", "LAPTOP", null, "a");
            fill(sheet, 2, "hw-001", "sn-1", "LAPTOP", null, "b");
            fill(sheet, 3, "HW-003", "SN-9", "LAPTOP", null, "c");
        }));

        assertThat(errors).containsExactly(
                new FieldError("3행 자산번호", "2행과 중복됩니다."),
                new FieldError("3행 시리얼번호", "2행과 중복됩니다."),
                new FieldError("4행 시리얼번호", "다른 자산(HW-999)이 쓰는 시리얼 번호입니다."));
    }

    @Test
    @DisplayName("수식과 줄어든 긴 숫자는 거부, 짧은 숫자는 소수점 없이 읽음")
    void import_unsafeCells() {
        List<FieldError> errors = rowErrors(templateWith(sheet -> {
            Row row = sheet.createRow(1);
            row.createCell(0).setCellFormula("\"HW-\"&1");
            row.createCell(1).setCellValue(123456789012345678d);
            row.createCell(2).setCellValue("LAPTOP");
            row.createCell(4).setCellValue(1001);
        }));

        assertThat(errors).extracting(FieldError::field).containsExactlyInAnyOrder("2행 자산번호", "2행 시리얼번호");
    }

    @Test
    @DisplayName("내보낸 파일을 그대로 다시 올릴 수 있고, 상태 열을 고치면 거부")
    void import_exportedFile() {
        Asset existing = asset("HW-001", "00123");
        existing.changeStatus(AssetStatus.REPAIR);
        given(assetRepository.findByAssetTagIn(anyCollection())).willReturn(List.of(existing));
        given(assetRepository.findBySerialNoIn(anyCollection())).willReturn(List.of(existing));
        byte[] exported = writer.writeAssets(List.of(existing));

        List<FieldError> errors = rowErrors(edit(exported, sheet ->
                sheet.getRow(1).getCell(AssetExcelColumn.values().length).setCellValue("DISPOSED")));
        assertThat(errors).singleElement().extracting(FieldError::field).isEqualTo("2행 상태");

        assertThat(run(exported, false)).isEqualTo(new AssetImportResponse(false, 1, 0, 1));
        assertThat(existing.getSerialNo()).isEqualTo("00123");
        assertThat(existing.getPurchaseDate()).isEqualTo("2026-03-02");
        assertThat(existing.getPurchasePrice()).isEqualByComparingTo("1890000");
        assertThat(existing.getMemo()).isEqualTo("기존 메모");
    }

    @Test
    @DisplayName("엑셀이 아닌 파일, 머리글 누락, 빈 양식, 1000행 초과는 INVALID_EXCEL_FILE")
    void import_invalidFile() {
        assertInvalidFile("엑셀 아님".getBytes(), "읽을 수 없습니다");
        assertInvalidFile(templateWith(sheet -> sheet.getRow(0).getCell(9).setCellValue("비고")), "메모");
        assertInvalidFile(writer.writeTemplate(), "자산 행이 없습니다");
        assertInvalidFile(templateWith(sheet -> {
            for (int i = 1; i <= AssetExcelReader.MAX_ROWS + 1; i++) {
                fill(sheet, i, "HW-" + i, null, "LAPTOP", null, "gram");
            }
        }), "1000행까지");
        verifyNoInteractions(assetRepository);
    }
}
