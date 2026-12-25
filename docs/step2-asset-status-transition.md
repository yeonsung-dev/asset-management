# 2단계 설계: 자산 상태 전이 규칙

확정일: 2026-12-22

2단계 구현은 이 문서를 기준으로 한다. 규칙을 바꾸려면 이 문서를 먼저 고친다.

## 1. 전이 행렬

행은 현재 상태, 열은 목표 상태다. 칸은 그 전이가 가능한 **유일한 경로**다.

| 현재 ↓ / 목표 → | IN_STOCK | IN_USE | REPAIR | DISPOSED | LOST |
| --- | --- | --- | --- | --- | --- |
| **IN_STOCK** | ✕ 409 | **지급** | 직접 | 직접 | 직접 |
| **IN_USE** | **회수** | ✕ 409 | ✕ 409 | ✕ 409 | ✕ 409 |
| **REPAIR** | 직접 | ✕ 409 | ✕ 409 | 직접 | 직접 |
| **LOST** | 직접 | ✕ 409 | ✕ 409 | 직접 | ✕ 409 |
| **DISPOSED** | ✕ 409 | ✕ 409 | ✕ 409 | ✕ 409 | ✕ 409 |

| 경로 | API |
| --- | --- |
| 직접 | `PATCH /api/v1/assets/{id}/status` |
| 지급 | `POST /api/v1/assets/{id}/assignments` |
| 회수 | `PATCH /api/v1/assignments/{id}/return` |

- 직접 변경으로 목표를 IN_USE로 보내면 현재 상태와 관계없이 **400**이다 (3장).

## 2. 허용 전이와 현실 상황

| 전이 | 경로 | 현실 상황 |
| --- | --- | --- |
| IN_STOCK → IN_USE | 지급 | 직원에게 지급. assignment 생성 |
| IN_USE → IN_STOCK | 회수 | 반납. assignment.returned_at 기록 |
| IN_STOCK → REPAIR | 직접 | 수리 입고 |
| IN_STOCK → DISPOSED | 직접 | 노후 폐기 |
| IN_STOCK → LOST | 직접 | 재고 실사 중 분실 발견 |
| REPAIR → IN_STOCK | 직접 | 수리 완료 |
| REPAIR → DISPOSED | 직접 | 수리 불가 판정 |
| REPAIR → LOST | 직접 | 수리·배송 중 분실 |
| LOST → IN_STOCK | 직접 | 분실 장비를 다시 찾음 |
| LOST → DISPOSED | 직접 | 손망실 처리 |

## 3. 막는 전이와 이유

| 막는 전이 | 이유 |
| --- | --- |
| IN_USE → REPAIR·LOST·DISPOSED | 상태만 바꾸면 assignment가 "사용 중"으로 남아 이력과 어긋난다. 반드시 **회수 후** 변경한다. |
| DISPOSED → 모든 상태 | 폐기는 끝 상태다. 되살리면 자산 수량·회계 기록이 틀어진다. |
| LOST → REPAIR | 찾은 장비는 IN_STOCK을 거쳐 REPAIR로 간다. 경로를 하나로 줄여 이력을 읽기 쉽게 한다. |
| 같은 상태로 변경 | 바뀌는 것이 없는 요청이다. 실수를 드러내도록 거부한다(200 멱등 처리 안 함). |

**사용 중 분실 처리**: IN_USE → LOST는 허용하지 않는다. 회수(note에 "분실" 등 사유 기록) 후 LOST로 변경한다.

## 4. 400과 409 기준

- **400**: 자산의 현재 상태와 관계없이 요청 자체가 항상 틀린 경우
- **409**: 요청 형식은 맞지만 자산(또는 이력)의 현재 상태 때문에 처리할 수 없는 경우

| 상황 | 코드 | ErrorCode |
| --- | --- | --- |
| 직접 변경 목표가 IN_USE | 400 | `ASSET_STATUS_CHANGE_NOT_ALLOWED` (기존) |
| status 누락 또는 enum에 없는 값 | 400 | `INVALID_INPUT` (기존) |
| 직접 변경인데 표에서 ✕인 칸 | 409 | `INVALID_STATUS_TRANSITION` (신규) |
| IN_USE 자산에 지급 | 409 | `ASSET_ALREADY_ASSIGNED` (설계서) |
| REPAIR·LOST·DISPOSED 자산에 지급 | 409 | `ASSET_NOT_AVAILABLE` (신규) |
| 이미 회수한 assignment 재회수 | 409 | `ASSIGNMENT_ALREADY_RETURNED` (신규) |
| 퇴사(RESIGNED) 직원에게 지급 | 409 | `EMPLOYEE_RESIGNED` (신규) |
| 동시 지급 `@Version` 충돌 | 409 | `ASSET_ALREADY_ASSIGNED` (재사용) |

### 신규 ErrorCode (2026-12-22 승인)

| 코드 | 상태 | 메시지 |
| --- | --- | --- |
| `INVALID_STATUS_TRANSITION` | 409 | 현재 상태와 목표 상태를 함께 표시. 예: "IN_USE 상태에서 REPAIR 상태로 변경할 수 없습니다. 먼저 회수하세요." |
| `ASSET_NOT_AVAILABLE` | 409 | "재고(IN_STOCK) 상태인 자산만 지급할 수 있습니다." |
| `ASSIGNMENT_ALREADY_RETURNED` | 409 | "이미 회수된 지급 건입니다." |
| `EMPLOYEE_RESIGNED` | 409 | "퇴사한 직원에게는 지급할 수 없습니다." |

### 추가 ErrorCode (2026-12-25 승인)

| 코드 | 상태 | 언제 |
| --- | --- | --- |
| `ASSIGNMENT_NOT_FOUND` | 404 | 없는 지급 건 회수 |
| `EMPLOYEE_HAS_ACTIVE_ASSETS` | 409 | 사용 중 자산이 있는 직원의 퇴사 처리 |

### 2단계-3 구현 중 추가한 ErrorCode (2026-12-25)

| 코드 | 상태 | 언제 |
| --- | --- | --- |
| `CONCURRENT_MODIFICATION` | 409 | 지급 외의 동시 요청(수정·상태 변경·회수)에서 `@Version` 충돌 |

### 5단계에서 추가한 조건 (2026-12-25 승인)

- 라이선스가 배정된 자산은 DISPOSED·LOST로 바꿀 수 없다: 409 `ASSET_HAS_ACTIVE_LICENSES`. 라이선스를 먼저 회수한다.

## 5. 관련 결정

- 지급·회수 시각은 서버 현재 시각으로 기록한다. 요청으로 받지 않는다.
- 회수 메모는 선택이고, 지급 메모 뒤에 `/ 회수: ...`로 이어 붙인다.

- `assignment.assigned_by`: 참조할 `user_account`가 3단계에 생기므로, 컬럼도 3단계에서 FK와 함께 추가한다. 2단계에 만든 이력은 처리자를 알 수 없으므로 NULL을 허용한다. (2026-12-25 변경: 기존 결정은 2단계에 NULL 허용 컬럼을 미리 만드는 것이었다)
- 퇴사(RESIGNED) 직원에게 지급: `EMPLOYEE_RESIGNED` 409로 거부한다. 퇴사자에게 장비가 나가면 회수할 경로가 없어지기 때문이다.
