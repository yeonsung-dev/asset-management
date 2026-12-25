package com.yeonseong.assetmanagement.global.error;

import com.yeonseong.assetmanagement.employee.domain.EmployeeStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("DB 제약 위반은 원인과 관계없이 409 DATA_INTEGRITY_VIOLATION")
    void handleDataIntegrity() {
        DataIntegrityViolationException e = new DataIntegrityViolationException(
                "Duplicate entry 'SN-001' for key 'asset.serial_no'");

        ResponseEntity<ErrorResponse> response = handler.handleDataIntegrity(e);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("DATA_INTEGRITY_VIOLATION");
    }

    @Test
    @DisplayName("동시 수정 충돌은 409 CONCURRENT_MODIFICATION")
    void handleOptimisticLock() {
        ResponseEntity<ErrorResponse> response =
                handler.handleOptimisticLock(new OptimisticLockingFailureException("version 불일치"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("CONCURRENT_MODIFICATION");
    }

    @Test
    @DisplayName("예외에 담긴 메시지가 응답에 그대로 나감")
    void handleBusiness_customMessage() {
        ResponseEntity<ErrorResponse> response = handler.handleBusiness(
                new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "상세 메시지"));

        assertThat(response.getBody().message()).isEqualTo("상세 메시지");
    }

    @Test
    @DisplayName("쿼리 파라미터 enum 변환 실패는 400 INVALID_INPUT + 파라미터 이름")
    void handleTypeMismatch() {
        MethodArgumentTypeMismatchException e = new MethodArgumentTypeMismatchException(
                "RETIRED", EmployeeStatus.class, "status", null, null);

        ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(e);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().code()).isEqualTo("INVALID_INPUT");
        assertThat(response.getBody().errors().getFirst().field()).isEqualTo("status");
    }
}
