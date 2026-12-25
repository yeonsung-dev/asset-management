package com.yeonseong.assetmanagement.asset.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.dto.AssetCreateRequest;
import com.yeonseong.assetmanagement.asset.dto.AssetImportResponse;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.global.error.ErrorResponse.FieldError;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

// 엑셀 업로드. 자산번호가 있으면 수정, 없으면 등록한다(upsert).
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetImportService {

    private final AssetExcelReader assetExcelReader;
    private final AssetRepository assetRepository;

    // 모든 행을 먼저 검사하고, 오류가 하나라도 있으면 아무것도 저장하지 않는다.
    // 저장 중에 DB 오류(동시 등록 등)가 나도 한 트랜잭션이라 전부 취소된다.
    @Transactional
    public AssetImportResponse importAssets(InputStream file, boolean dryRun) {
        List<FieldError> errors = new ArrayList<>();
        List<AssetExcelRow> rows = assetExcelReader.read(file, errors);

        // 행마다 조회하면 1000행에 SELECT 2000번이라 한 번에 가져온다.
        Map<String, Asset> byTag = findExisting(rows, AssetCreateRequest::assetTag,
                assetRepository::findByAssetTagIn, Asset::getAssetTag);
        Map<String, Asset> bySerial = findExisting(rows, AssetCreateRequest::serialNo,
                assetRepository::findBySerialNoIn, Asset::getSerialNo);

        rejectDuplicatesInFile(rows, AssetExcelColumn.ASSET_TAG, AssetCreateRequest::assetTag, errors);
        rejectDuplicatesInFile(rows, AssetExcelColumn.SERIAL_NO, AssetCreateRequest::serialNo, errors);
        for (AssetExcelRow row : rows) {
            Asset existing = byTag.get(key(row.asset().assetTag()));
            rejectSerialOfOtherAsset(row, existing, bySerial.get(key(row.asset().serialNo())), errors);
            rejectStatusChange(row, existing, errors);
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(ErrorCode.EXCEL_ROW_INVALID, sortByRow(errors));
        }

        int updated = (int) rows.stream().filter(row -> byTag.containsKey(key(row.asset().assetTag()))).count();
        AssetImportResponse result = new AssetImportResponse(dryRun, rows.size(), rows.size() - updated, updated);
        if (!dryRun) {
            save(rows, byTag);
            log.info("엑셀 업로드: 등록 {}건, 수정 {}건", result.created(), result.updated());
        }
        return result;
    }

    private void save(List<AssetExcelRow> rows, Map<String, Asset> byTag) {
        List<Asset> newAssets = new ArrayList<>();
        for (AssetExcelRow row : rows) {
            AssetCreateRequest request = row.asset();
            Asset existing = byTag.get(key(request.assetTag()));
            if (existing == null) {
                newAssets.add(request.toEntity());
            } else {
                // 상태는 건드리지 않는다. 빈 칸은 수정 API(PUT)와 같이 빈 값으로 덮어쓴다.
                existing.update(request.assetTag(), request.serialNo(), request.category(),
                        request.manufacturer(), request.modelName(), request.purchaseDate(),
                        request.purchasePrice(), request.warrantyEndDate(),
                        request.location(), request.memo());
            }
        }
        assetRepository.saveAll(newAssets);
        // 수정 건은 원래 커밋할 때 전송된다. 실패했는데 성공 로그가 남지 않게 먼저 보낸다.
        assetRepository.flush();
    }

    private Map<String, Asset> findExisting(List<AssetExcelRow> rows, Function<AssetCreateRequest, String> value,
                                            Function<Collection<String>, List<Asset>> finder,
                                            Function<Asset, String> assetValue) {
        Set<String> values = rows.stream().map(row -> value.apply(row.asset()))
                .filter(Objects::nonNull).collect(Collectors.toSet());
        if (values.isEmpty()) {
            return Map.of();
        }
        return finder.apply(values).stream()
                .collect(Collectors.toMap(asset -> key(assetValue.apply(asset)), Function.identity()));
    }

    private void rejectDuplicatesInFile(List<AssetExcelRow> rows, AssetExcelColumn column,
                                        Function<AssetCreateRequest, String> value, List<FieldError> errors) {
        Map<String, Integer> firstRows = new HashMap<>();
        for (AssetExcelRow row : rows) {
            String key = key(value.apply(row.asset()));
            Integer firstRow = key.isEmpty() ? null : firstRows.putIfAbsent(key, row.rowNumber());
            if (firstRow != null) {
                reject(errors, row, column.getHeader(), firstRow + "행과 중복됩니다.");
            }
        }
    }

    // 같은 파일 안에서 두 자산의 시리얼을 맞바꾸는 것도 거부된다. 한쪽을 비워 올린 뒤 다시 올리면 된다.
    private void rejectSerialOfOtherAsset(AssetExcelRow row, Asset existing, Asset serialOwner, List<FieldError> errors) {
        if (serialOwner != null && serialOwner != existing) {
            reject(errors, row, AssetExcelColumn.SERIAL_NO.getHeader(),
                    "다른 자산(" + serialOwner.getAssetTag() + ")이 쓰는 시리얼 번호입니다.");
        }
    }

    // 상태를 엑셀로 바꾸면 전이 규칙과 지급 이력을 우회한다. 조용히 무시하지 않고 알려 준다.
    private void rejectStatusChange(AssetExcelRow row, Asset existing, List<FieldError> errors) {
        AssetStatus current = existing == null ? AssetStatus.IN_STOCK : existing.getStatus();
        if (row.status() != null && !row.status().equalsIgnoreCase(current.name())) {
            reject(errors, row, AssetExcelColumn.STATUS_HEADER,
                    "상태는 엑셀로 바꿀 수 없습니다. 현재 값(" + current + ")으로 두거나 비워 두세요.");
        }
    }

    private void reject(List<FieldError> errors, AssetExcelRow row, String header, String reason) {
        errors.add(new FieldError(row.rowNumber() + "행 " + header, reason));
    }

    private List<FieldError> sortByRow(List<FieldError> errors) {
        return errors.stream()
                .sorted(Comparator.comparingInt(e -> Integer.parseInt(e.field().substring(0, e.field().indexOf('행')))))
                .toList();
    }

    // DB의 UNIQUE 비교(대소문자 무시)와 같은 기준으로 맞춘다.
    private static String key(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
