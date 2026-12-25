package com.yeonseong.assetmanagement.department.service;

import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.department.dto.DepartmentRequest;
import com.yeonseong.assetmanagement.department.dto.DepartmentResponse;
import com.yeonseong.assetmanagement.department.repository.DepartmentRepository;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;

    @Transactional
    public DepartmentResponse create(DepartmentRequest request) {
        String code = request.normalizedCode();
        if (departmentRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.DUPLICATE_DEPARTMENT_CODE);
        }

        Department department = Department.builder()
                .code(code)
                .name(request.normalizedName())
                .build();
        return DepartmentResponse.from(departmentRepository.save(department));
    }

    public PageResponse<DepartmentResponse> list(Pageable pageable) {
        return PageResponse.from(departmentRepository.findAll(pageable).map(DepartmentResponse::from));
    }

    @Transactional
    public DepartmentResponse update(Long id, DepartmentRequest request) {
        Department department = findById(id);

        String code = request.normalizedCode();
        if (departmentRepository.existsByCodeAndIdNot(code, id)) {
            throw new BusinessException(ErrorCode.DUPLICATE_DEPARTMENT_CODE);
        }

        department.update(code, request.normalizedName());
        return DepartmentResponse.from(department);
    }

    @Transactional
    public void delete(Long id) {
        Department department = findById(id);
        // 퇴사자도 department_id를 갖고 있으므로 상태와 무관하게 한 명이라도 있으면 막는다
        if (employeeRepository.existsByDepartmentId(id)) {
            throw new BusinessException(ErrorCode.DEPARTMENT_HAS_EMPLOYEES);
        }
        departmentRepository.delete(department);
    }

    private Department findById(Long id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.DEPARTMENT_NOT_FOUND));
    }
}
