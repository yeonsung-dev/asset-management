package com.yeonseong.assetmanagement.asset.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetCategory;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.dto.*;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.assignment.repository.AssignmentRepository;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssetService {

    private final AssetRepository assetRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssetExcelWriter assetExcelWriter;
    private final LicenseAllocationRepository licenseAllocationRepository;

    @Transactional
    public AssetResponse create(AssetCreateRequest request) {
        Asset asset = request.toEntity();

        if (assetRepository.existsByAssetTag(asset.getAssetTag())) {
            throw new BusinessException(ErrorCode.DUPLICATE_ASSET_TAG);
        }
        if (asset.getSerialNo() != null && assetRepository.existsBySerialNo(asset.getSerialNo())) {
            throw new BusinessException(ErrorCode.DUPLICATE_SERIAL_NO);
        }

        return AssetResponse.from(assetRepository.save(asset));
    }

    public AssetDetailResponse get(Long id) {
        Asset asset = findById(id);
        return AssetDetailResponse.of(asset, assignmentRepository
                .findFirstByAssetIdAndReturnedAtIsNullOrderByAssignedAtDesc(id)
                .orElse(null));
    }

    public PageResponse<AssetResponse> list(AssetStatus status, AssetCategory category,
                                            String keyword, Pageable pageable) {
        Specification<Asset> spec = buildSpec(status, category, keyword);
        Page<AssetResponse> page = assetRepository.findAll(spec, pageable)
                .map(AssetResponse::from);
        return PageResponse.from(page);
    }

    public byte[] export(AssetStatus status, AssetCategory category, String keyword) {
        return assetExcelWriter.writeAssets(
                assetRepository.findAll(buildSpec(status, category, keyword), Sort.by("assetTag")));
    }

    @Transactional
    public AssetResponse update(Long id, AssetUpdateRequest request) {
        Asset asset = findById(id);

        String normalizedTag = request.assetTag().trim();
        String normalizedSerial = request.normalizedSerialNo();

        if (assetRepository.existsByAssetTagAndIdNot(normalizedTag, id)) {
            throw new BusinessException(ErrorCode.DUPLICATE_ASSET_TAG);
        }
        if (normalizedSerial != null && assetRepository.existsBySerialNoAndIdNot(normalizedSerial, id)) {
            throw new BusinessException(ErrorCode.DUPLICATE_SERIAL_NO);
        }

        asset.update(normalizedTag, normalizedSerial, request.category(),
                request.manufacturer(), request.modelName(), request.purchaseDate(),
                request.purchasePrice(), request.warrantyEndDate(),
                request.location(), request.memo());

        return AssetResponse.from(asset);
    }

    @Transactional
    public AssetResponse changeStatus(Long id, AssetStatusChangeRequest request) {
        if (request.status() == AssetStatus.IN_USE) {
            throw new BusinessException(ErrorCode.ASSET_STATUS_CHANGE_NOT_ALLOWED);
        }
        Asset asset = findById(id);
        validateTransition(asset.getStatus(), request.status());
        // 없는 장비가 좌석을 계속 차지하지 않게, 폐기·분실 전에 라이선스를 회수하게 한다.
        if ((request.status() == AssetStatus.DISPOSED || request.status() == AssetStatus.LOST)
                && licenseAllocationRepository.existsByAssetIdAndRevokedAtIsNull(id)) {
            throw new BusinessException(ErrorCode.ASSET_HAS_ACTIVE_LICENSES);
        }
        asset.changeStatus(request.status());
        return AssetResponse.from(asset);
    }

    @Transactional
    public void delete(Long id) {
        Asset asset = findById(id);
        // 회수가 끝난 이력도 "과거에 누가 썼는가"의 기록이므로 한 건이라도 있으면 삭제하지 않는다.
        if (asset.getStatus() != AssetStatus.IN_STOCK || assignmentRepository.existsByAssetId(id)
                || licenseAllocationRepository.existsByAssetId(id)) {
            throw new BusinessException(ErrorCode.ASSET_HAS_HISTORY);
        }
        assetRepository.delete(asset);
    }

    private void validateTransition(AssetStatus current, AssetStatus target) {
        if (current.canChangeDirectlyTo(target)) {
            return;
        }
        String message = current + " 상태에서 " + target + " 상태로 변경할 수 없습니다.";
        if (current == AssetStatus.IN_USE) {
            message += " 먼저 회수하세요.";
        }
        throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, message);
    }

    private Asset findById(Long id) {
        return assetRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
    }

    private Specification<Asset> buildSpec(AssetStatus status, AssetCategory category, String keyword) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim() + "%";
                predicates.add(cb.or(
                        cb.like(root.get("assetTag"), pattern),
                        cb.like(root.get("modelName"), pattern),
                        cb.like(root.get("serialNo"), pattern)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
