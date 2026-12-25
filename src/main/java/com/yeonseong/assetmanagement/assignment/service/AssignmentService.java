package com.yeonseong.assetmanagement.assignment.service;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.asset.domain.AssetStatus;
import com.yeonseong.assetmanagement.asset.repository.AssetRepository;
import com.yeonseong.assetmanagement.assignment.domain.Assignment;
import com.yeonseong.assetmanagement.assignment.dto.AssignmentCreateRequest;
import com.yeonseong.assetmanagement.assignment.dto.AssignmentResponse;
import com.yeonseong.assetmanagement.assignment.repository.AssignmentRepository;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final AssetRepository assetRepository;
    private final EmployeeRepository employeeRepository;

    // 이력 저장과 자산 상태 변경은 한 트랜잭션이다. 하나라도 실패하면 둘 다 취소된다.
    // 동시 지급은 2단계 세 번째 덩이에서 asset의 @Version으로 막는다.
    @Transactional
    public AssignmentResponse assign(Long assetId, AssignmentCreateRequest request) {
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> new BusinessException(ErrorCode.EMPLOYEE_NOT_FOUND));

        // 상태와 이력을 둘 다 본다. 상태만 믿으면 둘이 어긋났을 때 이중 지급이 된다.
        if (asset.getStatus() == AssetStatus.IN_USE
                || assignmentRepository.existsByAssetIdAndReturnedAtIsNull(assetId)) {
            throw new BusinessException(ErrorCode.ASSET_ALREADY_ASSIGNED);
        }
        if (asset.getStatus() != AssetStatus.IN_STOCK) {
            throw new BusinessException(ErrorCode.ASSET_NOT_AVAILABLE);
        }
        if (employee.isResigned()) {
            throw new BusinessException(ErrorCode.EMPLOYEE_RESIGNED);
        }

        Assignment assignment = assignmentRepository.save(Assignment.builder()
                .asset(asset)
                .employee(employee)
                .assignedAt(LocalDateTime.now())
                .note(request.normalizedNote())
                .build());
        asset.changeStatus(AssetStatus.IN_USE);
        return AssignmentResponse.from(assignment);
    }

    @Transactional
    public AssignmentResponse returnAsset(Long assignmentId, String note) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSIGNMENT_NOT_FOUND));
        if (assignment.isReturned()) {
            throw new BusinessException(ErrorCode.ASSIGNMENT_ALREADY_RETURNED);
        }

        assignment.returnAsset(LocalDateTime.now(), note);
        assignment.getAsset().changeStatus(AssetStatus.IN_STOCK);
        return AssignmentResponse.from(assignment);
    }

    public PageResponse<AssignmentResponse> listByAsset(Long assetId, boolean activeOnly, Pageable pageable) {
        if (!assetRepository.existsById(assetId)) {
            throw new BusinessException(ErrorCode.ASSET_NOT_FOUND);
        }
        Page<Assignment> page = activeOnly
                ? assignmentRepository.findByAssetIdAndReturnedAtIsNull(assetId, pageable)
                : assignmentRepository.findByAssetId(assetId, pageable);
        return PageResponse.from(page.map(AssignmentResponse::from));
    }

    public PageResponse<AssignmentResponse> listByEmployee(Long employeeId, boolean activeOnly, Pageable pageable) {
        if (!employeeRepository.existsById(employeeId)) {
            throw new BusinessException(ErrorCode.EMPLOYEE_NOT_FOUND);
        }
        Page<Assignment> page = activeOnly
                ? assignmentRepository.findByEmployeeIdAndReturnedAtIsNull(employeeId, pageable)
                : assignmentRepository.findByEmployeeId(employeeId, pageable);
        return PageResponse.from(page.map(AssignmentResponse::from));
    }
}
