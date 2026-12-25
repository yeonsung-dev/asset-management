package com.yeonseong.assetmanagement.asset.controller;

import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.dto.AssetImportResponse;
import com.yeonseong.assetmanagement.asset.service.AssetExcelWriter;
import com.yeonseong.assetmanagement.asset.service.AssetImportService;
import com.yeonseong.assetmanagement.asset.service.AssetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
public class AssetExcelController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AssetExcelWriter assetExcelWriter;
    private final AssetImportService assetImportService;
    private final AssetService assetService;

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> template() {
        return download("asset-import-template.xlsx", assetExcelWriter.writeTemplate());
    }

    // dryRun=true면 저장하지 않고 검사만 한다.
    @PostMapping("/import")
    public AssetImportResponse importAssets(@RequestParam MultipartFile file,
                                            @RequestParam(defaultValue = "false") boolean dryRun) throws IOException {
        try (InputStream input = file.getInputStream()) {
            return assetImportService.importAssets(input, dryRun);
        }
    }

    // 목록 API와 같은 필터를 쓰되 페이지로 나누지 않고 전부 내보낸다.
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) AssetStatus status,
                                         @RequestParam(required = false) AssetCategory category,
                                         @RequestParam(required = false) String keyword) {
        return download("assets-" + LocalDate.now() + ".xlsx", assetService.export(status, category, keyword));
    }

    private ResponseEntity<byte[]> download(String filename, byte[] content) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(content);
    }
}
