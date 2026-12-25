package com.yeonseong.assetmanagement.asset.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

// 업로드 양식과 내보내기 파일을 만든다.
@Component
public class AssetExcelWriter {

    public byte[] writeTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = createAssetSheet(workbook, false);
            addCategoryDropdown(sheet);

            Sheet guide = workbook.createSheet("작성안내");
            guide.setColumnWidth(0, 16 * 256);
            guide.setColumnWidth(1, 80 * 256);
            int rowIndex = 0;
            for (AssetExcelColumn column : AssetExcelColumn.values()) {
                addGuide(guide, rowIndex++, column.getHeader(), column.getGuide());
            }
            addGuide(guide, rowIndex++, "빈 칸", "이미 있는 자산의 칸을 비워 두면 기존 값이 지워집니다.");
            addGuide(guide, rowIndex, "업로드 제한", "한 번에 " + AssetExcelReader.MAX_ROWS
                    + "행, 5MB까지. 한 행이라도 오류가 있으면 전체가 저장되지 않습니다.");
            return toBytes(workbook);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public byte[] writeAssets(List<Asset> assets) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = createAssetSheet(workbook, true);
            CellStyle textStyle = createStyle(workbook, "@");
            CellStyle dateStyle = createStyle(workbook, "yyyy-mm-dd");
            CellStyle priceStyle = createStyle(workbook, "#,##0");

            int rowIndex = 1;
            for (Asset asset : assets) {
                Row row = sheet.createRow(rowIndex++);
                setText(row, AssetExcelColumn.ASSET_TAG.ordinal(), asset.getAssetTag(), textStyle);
                setText(row, AssetExcelColumn.SERIAL_NO.ordinal(), asset.getSerialNo(), textStyle);
                setText(row, AssetExcelColumn.CATEGORY.ordinal(), asset.getCategory().name(), textStyle);
                setText(row, AssetExcelColumn.MANUFACTURER.ordinal(), asset.getManufacturer(), textStyle);
                setText(row, AssetExcelColumn.MODEL_NAME.ordinal(), asset.getModelName(), textStyle);
                setDate(row, AssetExcelColumn.PURCHASE_DATE.ordinal(), asset.getPurchaseDate(), dateStyle);
                if (asset.getPurchasePrice() != null) {
                    Cell cell = row.createCell(AssetExcelColumn.PURCHASE_PRICE.ordinal());
                    cell.setCellValue(asset.getPurchasePrice().doubleValue());
                    cell.setCellStyle(priceStyle);
                }
                setDate(row, AssetExcelColumn.WARRANTY_END_DATE.ordinal(), asset.getWarrantyEndDate(), dateStyle);
                setText(row, AssetExcelColumn.LOCATION.ordinal(), asset.getLocation(), textStyle);
                setText(row, AssetExcelColumn.MEMO.ordinal(), asset.getMemo(), textStyle);
                setText(row, AssetExcelColumn.values().length, asset.getStatus().name(), textStyle);
            }
            return toBytes(workbook);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Sheet createAssetSheet(Workbook workbook, boolean withStatus) {
        Sheet sheet = workbook.createSheet("자산");
        sheet.createFreezePane(0, 1);

        CellStyle headerStyle = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        headerStyle.setFont(font);
        // 자산번호·시리얼처럼 숫자로만 된 값의 앞자리 0이 사라지지 않게 텍스트 서식을 기본으로 둔다.
        CellStyle textStyle = createStyle(workbook, "@");
        CellStyle dateStyle = createStyle(workbook, "yyyy-mm-dd");
        CellStyle priceStyle = createStyle(workbook, "#,##0");

        Row header = sheet.createRow(0);
        for (AssetExcelColumn column : AssetExcelColumn.values()) {
            int index = column.ordinal();
            sheet.setColumnWidth(index, column.getWidth() * 256);
            sheet.setDefaultColumnStyle(index, switch (column) {
                case PURCHASE_DATE, WARRANTY_END_DATE -> dateStyle;
                case PURCHASE_PRICE -> priceStyle;
                default -> textStyle;
            });
            setText(header, index, column.getHeader(), headerStyle);
        }
        if (withStatus) {
            int index = AssetExcelColumn.values().length;
            sheet.setColumnWidth(index, 14 * 256);
            setText(header, index, AssetExcelColumn.STATUS_HEADER, headerStyle);
        }
        return sheet;
    }

    private void addCategoryDropdown(Sheet sheet) {
        int column = AssetExcelColumn.CATEGORY.ordinal();
        String[] names = Arrays.stream(AssetCategory.values()).map(Enum::name).toArray(String[]::new);
        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidation validation = helper.createValidation(
                helper.createExplicitListConstraint(names),
                new CellRangeAddressList(1, AssetExcelReader.MAX_ROWS, column, column));
        validation.setShowErrorBox(true);
        sheet.addValidationData(validation);
    }

    private void addGuide(Sheet sheet, int rowIndex, String title, String text) {
        Row row = sheet.createRow(rowIndex);
        row.createCell(0).setCellValue(title);
        row.createCell(1).setCellValue(text);
    }

    private CellStyle createStyle(Workbook workbook, String format) {
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(format));
        return style;
    }

    private void setText(Row row, int index, String value, CellStyle style) {
        if (value != null) {
            Cell cell = row.createCell(index);
            cell.setCellValue(value);
            cell.setCellStyle(style);
        }
    }

    private void setDate(Row row, int index, LocalDate value, CellStyle style) {
        if (value != null) {
            Cell cell = row.createCell(index);
            cell.setCellValue(value);
            cell.setCellStyle(style);
        }
    }

    private byte[] toBytes(Workbook workbook) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        return out.toByteArray();
    }
}
