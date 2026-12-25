package com.yeonseong.assetmanagement.employee.service;

import com.yeonseong.assetmanagement.assignment.repository.AssignmentRepository;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.department.repository.DepartmentRepository;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.domain.EmployeeStatus;
import com.yeonseong.assetmanagement.employee.dto.EmployeeRequest;
import com.yeonseong.assetmanagement.employee.dto.EmployeeResponse;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.dto.PageResponse;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import jakarta.persistence.criteria.Predicate;
import com.yeonseong.assetmanagement.license.repository.LicenseAllocationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final AssignmentRepository assignmentRepository;
    private final UserAccountRepository userAccountRepository;
    private final LicenseAllocationRepository licenseAllocationRepository;

    @Transactional
    public EmployeeResponse create(EmployeeRequest request) {
        String empNo = request.normalizedEmpNo();
        String email = request.normalizedEmail();

        if (employeeRepository.existsByEmpNo(empNo)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMP_NO);
        }
        if (employeeRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
        Department department = findDepartment(request.departmentId());

        Employee employee = Employee.builder()
                .empNo(empNo)
                .name(request.normalizedName())
                .email(email)
                .department(department)
                .build();
        return EmployeeResponse.from(employeeRepository.save(employee));
    }

    public EmployeeResponse get(Long id) {
        return EmployeeResponse.from(findById(id));
    }

    public PageResponse<EmployeeResponse> list(Long departmentId, EmployeeStatus status,
                                               String keyword, Pageable pageable) {
        Specification<Employee> spec = buildSpec(departmentId, status, keyword);
        return PageResponse.from(employeeRepository.findAll(spec, pageable).map(EmployeeResponse::from));
    }

    @Transactional
    public EmployeeResponse update(Long id, EmployeeRequest request) {
        Employee employee = findById(id);

        String empNo = request.normalizedEmpNo();
        String email = request.normalizedEmail();

        if (employeeRepository.existsByEmpNoAndIdNot(empNo, id)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMP_NO);
        }
        if (employeeRepository.existsByEmailAndIdNot(email, id)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
        Department department = findDepartment(request.departmentId());

        employee.update(empNo, request.normalizedName(), email, department);
        return EmployeeResponse.from(employee);
    }

    @Transactional
    public EmployeeResponse resign(Long id) {
        Employee employee = findById(id);
        if (employee.isResigned()) {
            throw new BusinessException(ErrorCode.EMPLOYEE_ALREADY_RESIGNED);
        }
        // 퇴사 처리 후엔 장비를 돌려받기 어려우므로 회수를 먼저 하게 한다.
        if (assignmentRepository.existsByEmployeeIdAndReturnedAtIsNull(id)) {
            throw new BusinessException(ErrorCode.EMPLOYEE_HAS_ACTIVE_ASSETS);
        }
        if (licenseAllocationRepository.existsByEmployeeIdAndRevokedAtIsNull(id)) {
            throw new BusinessException(ErrorCode.EMPLOYEE_HAS_ACTIVE_LICENSES);
        }
        employee.resign();
        // 퇴사자가 계속 로그인하지 못하게 계정도 함께 잠근다. 로그인 중이었다면 다음 요청부터 401이다.
        userAccountRepository.findByEmployeeId(id).ifPresent(UserAccount::disable);
        return EmployeeResponse.from(employee);
    }

    private Employee findById(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.EMPLOYEE_NOT_FOUND));
    }

    private Department findDepartment(Long departmentId) {
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DEPARTMENT_NOT_FOUND));
    }

    private Specification<Employee> buildSpec(Long departmentId, EmployeeStatus status, String keyword) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (departmentId != null) {
                predicates.add(cb.equal(root.get("department").get("id"), departmentId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim() + "%";
                predicates.add(cb.or(
                        cb.like(root.get("empNo"), pattern),
                        cb.like(root.get("name"), pattern),
                        cb.like(root.get("email"), pattern)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
