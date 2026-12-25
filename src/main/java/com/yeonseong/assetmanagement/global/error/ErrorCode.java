package com.yeonseong.assetmanagement.global.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    DATA_INTEGRITY_VIOLATION(HttpStatus.CONFLICT, "이미 등록된 값과 중복되었거나 연관된 데이터가 있어 처리할 수 없습니다."),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "다른 요청이 먼저 변경했습니다. 다시 조회한 뒤 시도하세요."),

    LOGIN_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
    LOGIN_BLOCKED(HttpStatus.TOO_MANY_REQUESTS, "로그인 시도가 너무 많습니다. 10분 뒤에 다시 시도하세요."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    CSRF_TOKEN_INVALID(HttpStatus.FORBIDDEN, "보안 토큰이 없거나 올바르지 않습니다. 새로고침한 뒤 다시 시도하세요."),
    DUPLICATE_LOGIN_ID(HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다."),
    EMPLOYEE_ACCOUNT_EXISTS(HttpStatus.CONFLICT, "이미 계정이 있는 직원입니다."),

    ASSET_NOT_FOUND(HttpStatus.NOT_FOUND, "자산을 찾을 수 없습니다."),
    DUPLICATE_ASSET_TAG(HttpStatus.CONFLICT, "이미 등록된 자산번호입니다."),
    DUPLICATE_SERIAL_NO(HttpStatus.CONFLICT, "이미 등록된 시리얼 번호입니다."),
    ASSET_HAS_HISTORY(HttpStatus.CONFLICT, "이력이 있는 자산은 삭제할 수 없습니다. 폐기 처리(DISPOSED)를 사용하세요."),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "현재 상태에서 변경할 수 없는 상태입니다."),
    // IN_USE는 지급으로만 바뀌므로 현재 상태와 무관하게 항상 잘못된 요청 → 400
    ASSET_STATUS_CHANGE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "해당 상태로는 직접 변경할 수 없습니다. IN_USE는 지급을 통해서만 설정됩니다."),

    INVALID_EXCEL_FILE(HttpStatus.BAD_REQUEST, "엑셀 파일이 올바르지 않습니다."),
    EXCEL_ROW_INVALID(HttpStatus.BAD_REQUEST, "오류가 있는 행이 있어 저장하지 않았습니다."),

    DEPARTMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "부서를 찾을 수 없습니다."),
    DUPLICATE_DEPARTMENT_CODE(HttpStatus.CONFLICT, "이미 등록된 부서 코드입니다."),
    // 퇴사자를 포함해 소속 직원이 한 명이라도 있으면 FK가 깨지므로 삭제 불가
    DEPARTMENT_HAS_EMPLOYEES(HttpStatus.CONFLICT, "소속 직원이 있는 부서는 삭제할 수 없습니다."),

    EMPLOYEE_NOT_FOUND(HttpStatus.NOT_FOUND, "직원을 찾을 수 없습니다."),
    DUPLICATE_EMP_NO(HttpStatus.CONFLICT, "이미 등록된 사번입니다."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 등록된 이메일입니다."),
    EMPLOYEE_ALREADY_RESIGNED(HttpStatus.CONFLICT, "이미 퇴사 처리된 직원입니다."),
    EMPLOYEE_HAS_ACTIVE_ASSETS(HttpStatus.CONFLICT, "사용 중인 자산이 있는 직원은 퇴사 처리할 수 없습니다. 먼저 회수하세요."),

    ASSIGNMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "지급 이력을 찾을 수 없습니다."),
    ASSET_ALREADY_ASSIGNED(HttpStatus.CONFLICT, "이미 사용 중인 자산입니다."),
    ASSET_NOT_AVAILABLE(HttpStatus.CONFLICT, "재고(IN_STOCK) 상태인 자산만 지급할 수 있습니다."),
    ASSIGNMENT_ALREADY_RETURNED(HttpStatus.CONFLICT, "이미 회수된 지급 건입니다."),
    EMPLOYEE_RESIGNED(HttpStatus.CONFLICT, "퇴사한 직원에게는 지급할 수 없습니다."),

    LICENSE_NOT_FOUND(HttpStatus.NOT_FOUND, "라이선스를 찾을 수 없습니다."),
    LICENSE_ALLOCATION_NOT_FOUND(HttpStatus.NOT_FOUND, "라이선스 배정 이력을 찾을 수 없습니다."),
    // 라이선스 유형은 바뀌지 않는 조건이라 현재 상태와 무관하게 잘못된 요청 → 400
    LICENSE_TARGET_MISMATCH(HttpStatus.BAD_REQUEST, "라이선스 유형과 배정 대상이 맞지 않습니다."),
    LICENSE_SEATS_EXCEEDED(HttpStatus.CONFLICT, "남은 좌석이 없습니다."),
    LICENSE_SEATS_BELOW_USED(HttpStatus.CONFLICT, "사용 중인 좌석보다 적게 줄일 수 없습니다."),
    LICENSE_TYPE_IN_USE(HttpStatus.CONFLICT, "사용 중인 좌석이 있으면 라이선스 유형을 바꿀 수 없습니다."),
    LICENSE_EXPIRED(HttpStatus.CONFLICT, "만료된 라이선스는 배정할 수 없습니다."),
    LICENSE_ALREADY_ALLOCATED(HttpStatus.CONFLICT, "이미 이 라이선스가 배정되어 있습니다."),
    LICENSE_ALLOCATION_ALREADY_REVOKED(HttpStatus.CONFLICT, "이미 회수된 라이선스 배정입니다."),
    ASSET_HAS_ACTIVE_LICENSES(HttpStatus.CONFLICT, "라이선스가 배정된 자산은 폐기·분실 처리할 수 없습니다. 먼저 라이선스를 회수하세요."),
    EMPLOYEE_HAS_ACTIVE_LICENSES(HttpStatus.CONFLICT, "사용 중인 라이선스가 있는 직원은 퇴사 처리할 수 없습니다. 먼저 회수하세요.");

    private final HttpStatus status;
    private final String message;
}
