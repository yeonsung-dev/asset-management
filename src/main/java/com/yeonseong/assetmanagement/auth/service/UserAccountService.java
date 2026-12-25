package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.auth.dto.UserAccountCreateRequest;
import com.yeonseong.assetmanagement.auth.dto.UserAccountResponse;
import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.employee.repository.EmployeeRepository;
import com.yeonseong.assetmanagement.global.error.BusinessException;
import com.yeonseong.assetmanagement.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserAccountService {

    private final UserAccountRepository userAccountRepository;
    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserAccountResponse create(UserAccountCreateRequest request) {
        if (userAccountRepository.existsByLoginId(request.loginId())) {
            throw new BusinessException(ErrorCode.DUPLICATE_LOGIN_ID);
        }
        Employee employee = request.employeeId() == null ? null : findLinkableEmployee(request.employeeId());

        UserAccount account = UserAccount.builder()
                .loginId(request.loginId())
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(request.role())
                .employee(employee)
                .build();
        return UserAccountResponse.from(userAccountRepository.save(account));
    }

    private Employee findLinkableEmployee(Long employeeId) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (employee.isResigned()) {
            throw new BusinessException(ErrorCode.EMPLOYEE_RESIGNED, "퇴사한 직원의 계정은 만들 수 없습니다.");
        }
        if (userAccountRepository.existsByEmployeeId(employeeId)) {
            throw new BusinessException(ErrorCode.EMPLOYEE_ACCOUNT_EXISTS);
        }
        return employee;
    }
}
