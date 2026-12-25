package com.yeonseong.assetmanagement.employee.controller;

import com.yeonseong.assetmanagement.employee.domain.EmployeeStatus;
import com.yeonseong.assetmanagement.employee.dto.EmployeeRequest;
import com.yeonseong.assetmanagement.employee.dto.EmployeeResponse;
import com.yeonseong.assetmanagement.employee.service.EmployeeService;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;

    @PostMapping
    public ResponseEntity<EmployeeResponse> create(@Valid @RequestBody EmployeeRequest request) {
        EmployeeResponse response = employeeService.create(request);
        return ResponseEntity
                .created(URI.create("/api/v1/employees/" + response.id()))
                .body(response);
    }

    @GetMapping("/{id}")
    public EmployeeResponse get(@PathVariable Long id) {
        return employeeService.get(id);
    }

    @GetMapping
    public PageResponse<EmployeeResponse> list(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return employeeService.list(departmentId, status, keyword, pageable);
    }

    @PutMapping("/{id}")
    public EmployeeResponse update(@PathVariable Long id,
                                   @Valid @RequestBody EmployeeRequest request) {
        return employeeService.update(id, request);
    }

    @PatchMapping("/{id}/resign")
    public EmployeeResponse resign(@PathVariable Long id) {
        return employeeService.resign(id);
    }
}
