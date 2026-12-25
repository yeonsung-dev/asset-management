# 2단계-2 완료 보고 — 지급·회수 이력

날짜: 2026-12-25

2단계를 세 덩이로 나눈 것 중 두 번째다. (부서·직원 → **지급·회수** → @Version·상태 전이·delete() 보완)

## 바꾼·추가한 파일

| 파일 | 역할 |
|---|---|
| `assignment/domain/Assignment.java` | 이력 엔티티. `returnedAt`이 NULL이면 사용 중 |
| `assignment/repository/AssignmentRepository.java` | 사용 중 여부 검사, 자산별·직원별 이력 조회 |
| `assignment/dto/AssignmentCreateRequest.java` | 지급 요청 (직원, 메모) |
| `assignment/dto/AssignmentReturnRequest.java` | 회수 요청 (메모, 선택) |
| `assignment/dto/AssignmentResponse.java` | 이력 응답. 자산·직원·부서 이름 포함 |
| `assignment/service/AssignmentService.java` | 지급·회수 규칙과 이력 조회 |
| `assignment/controller/AssignmentController.java` | 엔드포인트 4개 |
| `asset/dto/AssetDetailResponse.java` | 자산 상세 응답. `currentUser` 추가 |
| `asset/service/AssetService.java`, `asset/controller/AssetController.java` | 상세 조회에 현재 사용자 포함 |
| `employee/service/EmployeeService.java` | 사용 중 자산이 있으면 퇴사 거부 |
| `global/error/ErrorCode.java` | 에러 코드 6개 추가 |
| `test/.../AssignmentServiceTest.java` | 지급·회수 성공과 규칙 위반 |
| `test/.../AssetServiceTest.java`, `EmployeeServiceTest.java` | 현재 사용자 2개, 퇴사 거부 1개 추가 |
| `http/assignment.http` | 준비 3개 + 확인 요청 20개 |
| `docs/step2-asset-status-transition.md` | 이번에 승인된 결정 반영 |
| `README.md` | API 요약, 진행 상태 갱신 |

## 대표 요청 처리 흐름

`POST /api/v1/assets/1/assignments` (지급)

```
AssignmentController.assign()
  → AssignmentService.assign()                  # 트랜잭션 시작
      → AssetRepository.findById()              # 없으면 404
      → EmployeeRepository.findById()           # 없으면 404
      → 상태·이력·퇴사 여부 검사                   # 위반이면 409
      → AssignmentRepository.save()             # INSERT INTO assignment
      → asset.changeStatus(IN_USE)              # 커밋할 때 UPDATE asset
  → 커밋 (INSERT와 UPDATE가 함께 확정)
← 201 Created
```

트랜잭션(여러 DB 작업을 모두 성공 또는 모두 취소로 묶는 단위) 하나로 묶었으므로, 이력만 생기고 상태가 안 바뀌는 일은 없다.

## DB에 생긴 테이블

`assignment`

| 컬럼 | 제약 |
|---|---|
| id | PK |
| asset_id | NOT NULL, FK → asset(id) |
| employee_id | NOT NULL, FK → employee(id) |
| assigned_at | NOT NULL |
| returned_at | NULL = 사용 중 |
| note | VARCHAR(500) |

`assigned_by`는 `user_account`가 생기는 3단계에서 추가한다.

## 직접 확인하는 방법

1. `docker compose ps`로 `asset-mysql`이 Up인지 보고 `./gradlew bootRun`
2. `http/assignment.http`를 0-1번부터 순서대로 보낸다. 기대 결과는 각 요청 제목에 있다.
   - 1번 201 → 2번 `currentUser`에 박지급 → 3번 409 → 12번 퇴사 409 → 13번 회수 200 → 17번 퇴사 200
3. DBeaver에서 볼 것
   - 회수해도 `assignment` 행이 지워지지 않고 `returned_at`만 채워지는지
   - 지금 사용 중인 자산 조회: `SELECT * FROM assignment WHERE returned_at IS NULL;`

## 검증 결과

- `./gradlew test`: 38개 통과
- 임시 MySQL 8.4와 임시 포트에서 앱을 띄워 지급·회수·이력·퇴사의 200·201·400·404·409 응답과 테이블 구조를 확인했다. 개발 DB는 건드리지 않았다.
- `http/assignment.http`는 IntelliJ에서 아직 실행해 보지 않았다. 같은 API를 curl로 확인했다.

## 에러가 나면 확인할 곳

| 증상 | 확인할 곳 |
|---|---|
| `{{assetId}}`가 치환되지 않음 | 0번 준비 요청이 201이었는지. 409면 자산번호·사번·이메일을 새 값으로 바꾼다 |
| 지급이 409 | 응답의 `code`, 그다음 asset.status와 `returned_at IS NULL`인 이력 |
| 409 DATA_INTEGRITY_VIOLATION | 콘솔의 `DB 제약 위반:` 로그 |
| 앱 시작 실패 | 콘솔 로그, `docker compose logs mysql` |

## 남겨 둔 것 (2단계-3)

- **동시 지급**: 두 요청이 동시에 검사를 통과하면 이중 지급이 될 수 있다. asset에 `@Version`을 추가해 막는다.
- **상태 직접 변경**: 사용 중인 자산도 `PATCH /assets/{id}/status`로 REPAIR 등으로 바꿀 수 있어 이력과 어긋난다. 전이 표를 적용해 막는다.
- **이력 있는 자산 삭제**: FK가 막아 409가 나오지만 코드가 `DATA_INTEGRITY_VIOLATION`이다. 이력 검사를 추가해 `ASSET_HAS_HISTORY`로 바꾼다.

## 이해 확인 질문

1. asset 테이블에 "현재 사용자" 컬럼 하나를 두지 않고 이력 테이블을 따로 만든 이유는?
2. 지급할 때 asset.status와 `returned_at IS NULL` 이력을 둘 다 검사하는 이유는? 하나만 보면 언제 문제가 되나?
3. 이력 INSERT와 상태 UPDATE가 한 트랜잭션이 아니라면 어떤 장애가 생기고, DB에서 어떻게 찾아낼까?
4. 지급 시각을 요청으로 받지 않고 서버가 기록하면 무엇이 좋고, 어떤 점이 불편할까? (힌트: 어제 지급한 것을 오늘 등록)
5. 퇴사 처리에서 자동으로 회수하지 않고 409로 거부하는 이유는?

## 질문 답안

**1. "현재 사용자" 컬럼 대신 이력 테이블을 만든 이유**
컬럼 하나면 새 사람에게 지급할 때 이전 사용자가 덮어써져 "과거엔 누가 썼는가"에 답할 수 없다. 이력 테이블은 지급마다 한 행이 쌓여 현재(`returned_at IS NULL`)와 과거를 한 곳에서 조회할 수 있다.

**2. 상태와 회수 안 된 이력을 둘 다 검사하는 이유**
둘은 다른 테이블에 있어 DB를 직접 고치거나 버그가 있으면 어긋날 수 있다. 상태만 보면 "IN_STOCK인데 회수 안 된 이력이 있는" 자산이 이중 지급된다. 이력만 보면 수리·분실·폐기 자산을 지급하게 된다.

**3. 한 트랜잭션이 아니라면**
이력 INSERT 후 상태 UPDATE 전에 앱이 죽으면 "사용자는 있는데 상태는 재고"인 자산이 남는다. 아래 쿼리로 찾으며, 정상이면 0건이다.

```sql
SELECT a.id, a.asset_tag, a.status, s.id AS assignment_id
FROM asset a
LEFT JOIN assignment s ON s.asset_id = a.id AND s.returned_at IS NULL
WHERE (a.status = 'IN_USE') <> (s.id IS NOT NULL);
```

**4. 지급 시각을 서버가 기록할 때의 장단점**
장점: 입력 실수나 임의의 날짜 조작이 없어 이력을 믿을 수 있다. 단점: 어제 지급한 것을 오늘 등록하면 오늘로 남는다. 지금은 실제 날짜를 메모에 적어 보완한다.

**5. 퇴사할 때 자동 회수하지 않는 이유**
시스템에서 회수로 바꿔도 장비가 실제로 돌아온 것은 아니다. 자동 처리하면 못 돌려받은 장비가 재고로 보인다. 409로 막아 담당자가 실물을 확인하고 회수하게 한다.
