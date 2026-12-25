package com.yeonseong.assetmanagement.assignment.controller;

import com.yeonseong.assetmanagement.assignment.dto.MyAssetResponse;
import com.yeonseong.assetmanagement.assignment.service.AssignmentService;
import com.yeonseong.assetmanagement.auth.service.LoginUser;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MyAssetController {

    private final AssignmentService assignmentService;

    // 직원 id를 요청으로 받지 않고 세션에서 꺼내므로 남의 자산은 조회할 수 없다.
    @GetMapping("/assets")
    public PageResponse<MyAssetResponse> myAssets(
            @AuthenticationPrincipal LoginUser user,
            @PageableDefault(size = 20, sort = "assignedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return assignmentService.listMyAssets(user.getEmployeeId(), pageable);
    }
}
