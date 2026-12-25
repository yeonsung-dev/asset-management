package com.yeonseong.assetmanagement.assignment.controller;

import com.yeonseong.assetmanagement.assignment.dto.AssignmentCreateRequest;
import com.yeonseong.assetmanagement.assignment.dto.AssignmentResponse;
import com.yeonseong.assetmanagement.assignment.dto.AssignmentReturnRequest;
import com.yeonseong.assetmanagement.assignment.service.AssignmentService;
import com.yeonseong.assetmanagement.auth.service.LoginUser;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AssignmentController {

    private final AssignmentService assignmentService;

    // 지급 건 단건 조회 API가 없으므로 Location은 해당 자산의 이력 목록을 가리킨다.
    @PostMapping("/assets/{assetId}/assignments")
    public ResponseEntity<AssignmentResponse> assign(@PathVariable Long assetId,
                                                     @Valid @RequestBody AssignmentCreateRequest request,
                                                     @AuthenticationPrincipal LoginUser user) {
        AssignmentResponse response = assignmentService.assign(assetId, request, user.getId());
        return ResponseEntity
                .created(URI.create("/api/v1/assets/" + assetId + "/assignments"))
                .body(response);
    }

    // 회수 메모는 선택이라 본문 없이 보내도 된다.
    @PatchMapping("/assignments/{id}/return")
    public AssignmentResponse returnAsset(@PathVariable Long id,
                                          @Valid @RequestBody(required = false) AssignmentReturnRequest request) {
        return assignmentService.returnAsset(id, request == null ? null : request.normalizedNote());
    }

    // active=true면 사용 중인 건만, 생략하면 전체 이력
    @GetMapping("/assets/{assetId}/assignments")
    public PageResponse<AssignmentResponse> listByAsset(
            @PathVariable Long assetId,
            @RequestParam(defaultValue = "false") boolean active,
            @PageableDefault(size = 20, sort = "assignedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return assignmentService.listByAsset(assetId, active, pageable);
    }

    @GetMapping("/employees/{employeeId}/assignments")
    public PageResponse<AssignmentResponse> listByEmployee(
            @PathVariable Long employeeId,
            @RequestParam(defaultValue = "false") boolean active,
            @PageableDefault(size = 20, sort = "assignedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return assignmentService.listByEmployee(employeeId, active, pageable);
    }
}
