# 2단계-3 완료 보고 — 동시 지급 방지·상태 전이·삭제 검사

날짜: 2026-12-25

2단계의 마지막 덩이다. 이것으로 2단계의 완료 기준(지급·회수·이력 조회, 동시 지급 시 한쪽 409, 전이 표대로 허용·거부)을 채웠다.

## 바꾼·추가한 파일

| 파일 | 역할 |
|---|---|
| `asset/domain/Asset.java` | `@Version` 컬럼 추가 |
| `asset/domain/AssetStatus.java` | 상태 전이 표 `canChangeDirectlyTo()` |
| `asset/service/AssetService.java` | 상태 변경 전 전이 검사, 삭제 전 이력 검사 |
| `assignment/service/AssignmentService.java` | 자산 UPDATE를 먼저 보내고, 충돌하면 `ASSET_ALREADY_ASSIGNED` |
| `assignment/repository/AssignmentRepository.java` | 이력 존재 여부 검사 |
| `global/error/ErrorCode.java` | `INVALID_STATUS_TRANSITION`, `CONCURRENT_MODIFICATION` 추가 |
| `global/error/BusinessException.java`, `ErrorResponse.java` | 현재·목표 상태를 담은 메시지 지원 |
| `global/error/GlobalExceptionHandler.java` | 지급 외의 동시 수정 충돌을 409로 응답 |
| `test/.../AssetStatusTest.java` | 전이 표 25칸 전부 검사 |
| `test/.../AssetServiceTest.java`, `AssignmentServiceTest.java`, `GlobalExceptionHandlerTest.java` | 전이·삭제·충돌 케이스 추가 |
| `http/asset-status.http` | 전이 규칙 확인 (준비 2개 + 요청 11개) |
| `http/asset.http` | 18번이 2번 자산을 폐기해 19번 삭제가 204가 될 수 없던 순서 오류 수정 |
| `README.md`, `docs/step2-asset-status-transition.md` | 진행 상태, 트러블슈팅, 에러 코드 반영 |

`CONCURRENT_MODIFICATION`은 기존 설계에 없던 코드다. 없으면 동시 수정·회수 충돌이 500으로 나가기 때문에 추가했다.

## 대표 요청 처리 흐름

같은 자산에 지급 요청 A, B가 동시에 온 경우

```
A, B: AssignmentController → AssignmentService.assign()
A, B: AssetRepository.findById()     # 둘 다 IN_STOCK, version=0을 읽고 검사 통과
A: UPDATE asset SET status='IN_USE', version=1 WHERE id=? AND version=0   → 1건
B: 같은 UPDATE                        # A가 커밋할 때까지 대기
A: INSERT assignment → 커밋           ← 201
B: version이 이미 1이라 UPDATE 0건 → 롤백  ← 409 ASSET_ALREADY_ASSIGNED
```

낙관적 락: 미리 잠그지 않고, 저장할 때 "내가 읽은 뒤 바뀌었는지"를 version으로 확인하는 방식이다.

## DB 변경

`asset.version BIGINT NOT NULL` 추가. 임시 DB에서 기존 행이 모두 0으로 채워지고, 그 자산의 지급도 정상인 것을 확인했다.

## 직접 확인하는 방법

1. `./gradlew bootRun` (이때 개발 DB에 `version` 컬럼이 추가된다)
2. `http/asset-status.http`를 0-1번부터 순서대로 보낸다. 기대 결과는 각 요청 제목에 있다.
3. 동시 지급: IN_STOCK 자산 id와 재직 직원 id로 바꿔 터미널에서 실행한다. 201 하나, 409 하나가 나와야 한다.

```bash
for i in 1 2; do
  curl -s -w ' [%{http_code}]\n' -X POST http://localhost:8080/api/v1/assets/자산id/assignments \
    -H 'Content-Type: application/json' -d '{"employeeId": 직원id}' &
done; wait
```

4. DBeaver: 지급·회수·수정할 때마다 `asset.version`이 1씩 오르는지 본다.

## 검증 결과

- `./gradlew test`: 70개 통과
- 임시 MySQL 8.4에서 동시 요청 2개씩 반복

| 시험 | 이전 버전 | 이번 버전 |
|---|---|---|
| 동시 지급 40회 | 매번 201 + **500**(데드락) | 매번 201 + 409 `ASSET_ALREADY_ASSIGNED` |
| 동시 회수 20회 | 시험 안 함 | 매번 200 + 409 `CONCURRENT_MODIFICATION` |
| 동시 상태 변경 20회 | 시험 안 함 | 매번 200 + 409 `CONCURRENT_MODIFICATION` |

- 이전 버전에서 이중 지급은 관찰되지 않았다. 다만 version 검사가 없어 타이밍에 따라 가능한 구조였다.
- `http/asset-status.http`는 IntelliJ에서 실행해 보지 않았다. 주요 전이는 스크립트로 확인했다.

## 에러가 나면 확인할 곳

| 증상 | 확인할 곳 |
|---|---|
| 409 `CONCURRENT_MODIFICATION` | 콘솔의 `동시 수정 충돌:` 로그. 다시 조회한 뒤 재시도한다 |
| 409 `INVALID_STATUS_TRANSITION` | 응답 메시지의 현재·목표 상태와 전이 표 |
| `Unknown column 'version'` | 앱 시작 로그에 `alter table asset add column version`이 있는지 |
| 데드락 의심 | 콘솔의 `Deadlock found`, MySQL에서 `SHOW ENGINE INNODB STATUS` |

## 남은 한계

- 같은 직원의 **퇴사와 지급이 동시에** 들어오면 둘 다 성공할 수 있다. `@Version`은 자산에만 있기 때문이다. 현재 설계 범위 밖이라 그대로 두었다.
- 지급과 동시에 자산 정보 수정이 먼저 끝나면, 지급은 `ASSET_ALREADY_ASSIGNED`로 거부된다. 다시 시도하면 지급된다.

## 이해 확인 질문

1. 서비스에서 이미 "사용 중인가"를 검사하는데 `@Version`이 왜 또 필요한가?
2. 자산을 미리 잠그는 방식(비관적 락) 대신 낙관적 락을 고른 이유는?
3. 데드락은 왜 생겼고, UPDATE를 먼저 하면 왜 사라지나?
4. 사용 중인 노트북이 고장 나면 어떤 순서로 처리해야 하나? 바로 REPAIR로 바꾸지 못하게 한 이유는?
5. 회수가 끝난 자산도 삭제를 막는 이유는?
