package com.yeonseong.assetmanagement.auth.controller;

import com.yeonseong.assetmanagement.auth.dto.UserAccountCreateRequest;
import com.yeonseong.assetmanagement.auth.dto.UserAccountResponse;
import com.yeonseong.assetmanagement.auth.service.UserAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/user-accounts")
@RequiredArgsConstructor
public class UserAccountController {

    private final UserAccountService userAccountService;

    // 단건 조회 API는 아직 없다. Location은 만들어진 계정의 식별 주소다.
    @PostMapping
    public ResponseEntity<UserAccountResponse> create(@Valid @RequestBody UserAccountCreateRequest request) {
        UserAccountResponse response = userAccountService.create(request);
        return ResponseEntity
                .created(URI.create("/api/v1/user-accounts/" + response.id()))
                .body(response);
    }
}
