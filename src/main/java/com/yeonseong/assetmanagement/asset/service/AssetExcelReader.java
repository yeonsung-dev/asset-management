package com.yeonseong.assetmanagement.asset.service;

import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.dto.AssetCreateRequest;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.global.error.ErrorResponse.FieldError;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

// 엑셀 파일을 읽어 행으로 바꾼다. 셀 값의 형식과 필드 규칙까지만 검사하고, DB와 비교하는 검사는 AssetImportService가 한다.
@Component
@RequiredArgsConstructor
public class AssetExcelReader {

    public static final int MAX_ROWS = 1000;

    static {
        // 작은 파일이 압축을 풀면 거대해지는 공격(zip bomb) 방지. 기본값 4GB는 서버 메모리에 비해 너무 크다.
        ZipSecureFile.setMaxEntrySize(100L * 1024 * 1024);
    }

    private final Validator validator;

    // 잘못된 칸은 errors에 모으고 계속 읽는다. 한 번에 모든 오류를 알려 주기 위해서다.
    public List<AssetExcelRow> read(InputStream input, List<FieldError> errors) {
        try (Workbook workbook = new XSSFWorkbook(input)) {
            return readSheet(workbook.getSheetAt(0), errors);
        } catch (BusinessException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // POI는 파일이 깨진 방식에 따라 여러 종류의 예외를 던진다.
            throw new BusinessException(ErrorCode.INVALID_EXCEL_FILE, "엑셀(.xlsx) 파일을 읽을 수 없습니다. 암호가 걸렸거나 다른 형식인지 확인하세요.");
        }
    }

    private List<AssetExcelRow> readSheet(Sheet sheet, List<FieldError> errors) {
        DataFormatter formatter = new DataFormatter(Locale.KOREA);
        Map<String, Integer> headers = readHeaders(sheet.getRow(0), formatter);

        List<AssetExcelRow> rows = new ArrayList<>();
        for (Row row : sheet) {
            if (row.getRowNum() == 0 || isBlank(row, headers.values(), formatter)) {
                continue;
            }
            if (rows.size() == MAX_ROWS) {
                throw new BusinessException(ErrorCode.INVALID_EXCEL_FILE, "한 번에 " + MAX_ROWS + "행까지 올릴 수 있습니다.");
            }
            rows.add(new RowReader(row, headers, formatter, errors).read());
        }
        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_EXCEL_FILE, "자산 행이 없습니다. 첫 번째 시트의 2행부터 입력하세요.");
        }
        return rows;
    }

    // 열 순서는 바뀌어도 된다. 대신 열이 빠지면 거부한다. 빈 값으로 처리하면 기존 자산의 값이 전부 지워지기 때문이다.
    private Map<String, Integer> readHeaders(Row row, DataFormatter formatter) {
        Map<String, Integer> headers = new HashMap<>();
        if (row != null) {
            for (Cell cell : row) {
                String name = formatter.formatCellValue(cell).trim();
                if (!name.isEmpty() && headers.put(name, cell.getColumnIndex()) != null) {
                    throw new BusinessException(ErrorCode.INVALID_EXCEL_FILE, "머리글이 중복됩니다: " + name);
                }
            }
        }
        List<String> missing = Arrays.stream(AssetExcelColumn.values())
                .map(AssetExcelColumn::getHeader)
                .filter(header -> !headers.containsKey(header))
                .toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_EXCEL_FILE, "첫 행에 필요한 머리글이 없습니다: " + String.join(", ", missing));
        }
        return headers;
    }

    private boolean isBlank(Row row, Collection<Integer> columns, DataFormatter formatter) {
        return columns.stream().allMatch(index -> formatter.formatCellValue(row.getCell(index)).isBlank());
    }

    @RequiredArgsConstructor
    private class RowReader {

        private final Row row;
        private final Map<String, Integer> headers;
        private final DataFormatter formatter;
        private final List<FieldError> errors;
        private final Set<String> invalidHeaders = new HashSet<>();

        AssetExcelRow read() {
            AssetCreateRequest asset = new AssetCreateRequest(
                    text(AssetExcelColumn.ASSET_TAG),
                    text(AssetExcelColumn.SERIAL_NO),
                    category(),
                    text(AssetExcelColumn.MANUFACTURER),
                    text(AssetExcelColumn.MODEL_NAME),
                    date(AssetExcelColumn.PURCHASE_DATE),
                    price(),
                    date(AssetExcelColumn.WARRANTY_END_DATE),
                    text(AssetExcelColumn.LOCATION),
                    text(AssetExcelColumn.MEMO));

            // 등록 API와 같은 규칙(필수, 길이)을 그대로 쓴다. 이미 형식 오류를 낸 칸은 중복해서 알리지 않는다.
            validator.validate(asset).stream()
                    .map(v -> Map.entry(AssetExcelColumn.headerOf(v.getPropertyPath().toString()), v.getMessage()))
                    .filter(v -> !invalidHeaders.contains(v.getKey()))
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(v -> reject(v.getKey(), v.getValue()));

            return new AssetExcelRow(row.getRowNum() + 1, asset, text(AssetExcelColumn.STATUS_HEADER));
        }

        private AssetCategory category() {
            String value = text(AssetExcelColumn.CATEGORY);
            if (value == null) {
                return null;
            }
            try {
                return AssetCategory.valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                reject(AssetExcelColumn.CATEGORY.getHeader(), "허용되지 않는 값입니다: " + value);
                return null;
            }
        }

        private LocalDate date(AssetExcelColumn column) {
            Cell cell = cell(column.getHeader());
            if (cell == null) {
                return null;
            }
            try {
                if (cell.getCellType() != CellType.NUMERIC) {
                    return LocalDate.parse(cell.getStringCellValue().trim());
                }
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate();
                }
            } catch (DateTimeParseException | IllegalStateException e) {
                // 아래에서 같은 메시지로 알린다.
            }
            reject(column.getHeader(), "날짜 형식이 아닙니다. 예: 2026-03-02");
            return null;
        }

        private BigDecimal price() {
            String header = AssetExcelColumn.PURCHASE_PRICE.getHeader();
            Cell cell = cell(header);
            if (cell == null) {
                return null;
            }
            try {
                BigDecimal value = cell.getCellType() == CellType.NUMERIC
                        ? BigDecimal.valueOf(cell.getNumericCellValue())
                        : new BigDecimal(cell.getStringCellValue().trim().replace(",", ""));
                // 소수가 있으면 ArithmeticException. DB 컬럼은 DECIMAL(12,0)이다.
                BigDecimal price = value.setScale(0);
                if (price.precision() <= 12) {
                    return price;
                }
            } catch (NumberFormatException | ArithmeticException | IllegalStateException e) {
                // 아래에서 같은 메시지로 알린다.
            }
            reject(header, "12자리 이하의 정수로 입력하세요.");
            return null;
        }

        private String text(AssetExcelColumn column) {
            return text(column.getHeader());
        }

        private String text(String header) {
            Cell cell = cell(header);
            if (cell == null) {
                return null;
            }
            String value = formatter.formatCellValue(cell).trim();
            // 엑셀은 긴 숫자를 1.23E+11로 줄이고 15자리 뒤는 0으로 바꾼다. 틀린 번호를 저장하느니 거부한다.
            if (cell.getCellType() == CellType.NUMERIC && (value.contains("E+") || value.length() > 15)) {
                reject(header, "긴 숫자는 셀 서식을 '텍스트'로 바꾼 뒤 다시 입력하세요.");
                return null;
            }
            return value;
        }

        // 빈 칸이면 null. 수식과 오류 셀은 계산 결과를 믿을 수 없어 거부한다.
        private Cell cell(String header) {
            Integer index = headers.get(header);
            Cell cell = index == null ? null : row.getCell(index);
            if (cell == null) {
                return null;
            }
            if (cell.getCellType() == CellType.FORMULA || cell.getCellType() == CellType.ERROR) {
                reject(header, "수식이나 오류 값은 쓸 수 없습니다. 값으로 붙여 넣으세요.");
                return null;
            }
            return formatter.formatCellValue(cell).isBlank() ? null : cell;
        }

        private void reject(String header, String reason) {
            invalidHeaders.add(header);
            errors.add(new FieldError((row.getRowNum() + 1) + "행 " + header, reason));
        }
    }
}
