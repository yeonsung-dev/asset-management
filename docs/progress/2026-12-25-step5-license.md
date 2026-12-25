# 5단계 완료 보고 — 소프트웨어 라이선스

날짜: 2026-12-25

## 바꾼·추가한 파일

| 파일 | 역할 |
|---|---|
| `license/domain/*` (3개) | 라이선스, 배정 이력, 유형(PER_USER·PER_DEVICE) |
| `license/repository/*` (2개) | 행 잠금 조회, 좌석 수 집계, 배정 조회 |
| `license/dto/*` (6개) | 요청·응답. 키는 가려서 응답 |
| `license/service/LicenseService.java` | 등록·수정·조회·만료 임박 |
| `license/service/LicenseAllocationService.java` | 배정·회수 규칙, 내 라이선스 |
| `license/controller/*` (2개) | 관리자용, 내 라이선스 |
| `asset/service/AssetService.java` | 라이선스가 배정된 자산의 폐기·분실 거부, 배정 이력 있으면 삭제 거부 |
| `employee/service/EmployeeService.java` | 사용 중 라이선스가 있으면 퇴사 거부 |
| `global/error/ErrorCode.java` | 에러 코드 11개 추가 |
| 테스트 4개 | 라이선스 신규 2개, 자산·직원 보강 |
| `http/license.http` | 준비 4개 + 확인 요청 37개 |
| `README.md`, `CLAUDE.md`, 상태 전이 설계서 | API, 승인된 규칙 반영 |

## 대표 요청 처리 흐름

`POST /api/v1/licenses/1/allocations`

```
LicenseController.allocate()
  → LicenseAllocationService.allocate()                 # 트랜잭션 시작
      → SoftwareLicenseRepository.findByIdForUpdate()   # SELECT ... FOR UPDATE (행 잠금)
      → 유형·대상 확인 (400), 만료 확인 (409)
      → 직원 또는 자산 조회, 퇴사·폐기·중복 확인
      → 사용 좌석 수 세기 → 다 찼으면 409
      → LicenseAllocationRepository.save()              # INSERT license_allocation
  → 커밋, 잠금 해제
← 201 Created
```

자산 지급은 낙관적 락(`@Version`), 라이선스 배정은 비관적 락(행 잠금)을 쓴다. 자산은 한 명만 가질 수 있어 충돌하면 한쪽이 실패하는 게 맞다. 라이선스는 좌석이 남아 있으면 동시에 온 요청이 모두 성공해야 하므로, 실패시키지 않고 차례로 처리한다.

## DB에 생긴 테이블

| 테이블 | 주요 제약 |
|---|---|
| `software_license` | total_seats > 0 (CHECK), expires_at NULL = 영구 |
| `license_allocation` | license_id FK, asset_id·employee_id 중 정확히 하나만 채움(CHECK), revoked_at NULL = 사용 중 |

## 구현하면서 정한 규칙

- 만료일 당일까지는 배정할 수 있다.
- 사용 중인 좌석이 있으면 라이선스 유형을 바꿀 수 없다.
- 수정할 때 `licenseKey`를 생략하거나 가려진 값(`****7890`)을 그대로 보내면 기존 키를 유지한다. 빈 문자열이면 지운다. 화면에서 조회한 값을 그대로 저장해도 진짜 키가 지워지지 않게 하기 위해서다.
- 8자 이하의 키는 전부 가린다.
- 상세 조회에 사용 중인 배정 목록을 넣었다. 회수할 때 배정 id가 필요하기 때문이다.
- 만료 임박 조회는 이미 만료된 것과 영구 라이선스를 뺀다.
- 내 라이선스는 직원에게 직접 배정된 것만 보여 준다. 쓰는 장비에 배정된 것은 빠진다.

## 직접 확인하는 방법

1. `./gradlew bootRun` → `http/auth.http` 0·3번 → `http/department.http` 1번(이미 보냈으면 생략)
2. `http/license.http`를 0-1번부터 순서대로 보낸다. 5번 201 → 7번 좌석 초과 409 → 8번 유형 불일치 400
3. DBeaver
   - `software_license.license_key`에는 원문이 있고 API 응답은 `****7890`인지
   - 회수해도 `license_allocation` 행이 남고 `revoked_at`만 채워지는지
   - 라이선스별 사용 좌석:

```sql
SELECT l.id, l.name, l.total_seats, COUNT(a.id) AS used
FROM software_license l
LEFT JOIN license_allocation a ON a.license_id = l.id AND a.revoked_at IS NULL
GROUP BY l.id, l.name, l.total_seats;
```

## 검증 결과

- `./gradlew test`: 121개 통과
- 임시 MySQL 8.4에서 `.http` 요청 167개를 JetBrains HTTP Client로 실행해 모두 기대 결과와 일치
- 좌석 3개에 12명 동시 배정 8회: 매번 정확히 3명 성공, 9명 409
- 같은 직원에게 동시 4건 배정 8회: 매번 1건만 성공
- 같은 배정을 동시 3건 회수 8회: 매번 1건만 성공
- CHECK 제약: 대상이 없거나 둘 다 있는 행, 좌석 0개를 SQL로 직접 넣으면 DB가 거부
- 만료 임박 30일: 오늘과 30일 뒤는 포함, 어제·31일 뒤·영구는 제외

## 에러가 나면 확인할 곳

| 증상 | 확인할 곳 |
|---|---|
| 409 `LICENSE_SEATS_EXCEEDED` | `GET /licenses/{id}`의 `activeAllocations`. 안 쓰는 배정을 회수하거나 좌석을 늘린다 |
| 퇴사·폐기가 409 | 응답 code가 자산 문제인지 라이선스 문제인지 구분한다 |
| 배정 요청이 오래 걸림 | 다른 트랜잭션이 행을 잠근 상태. `SHOW ENGINE INNODB STATUS` |
| 테이블이 안 생김 | 앱 시작 로그의 `create table software_license` |

## 남은 한계

- 회수된 배정 이력을 보는 API가 없다. DB에서 조회해야 한다.
- 배정을 처리한 관리자는 기록하지 않는다(설계서에 없음).
- 같은 직원의 퇴사(또는 같은 자산의 폐기)와 라이선스 배정이 동시에 들어오면 둘 다 성공할 수 있다.
- 라이선스 키가 DB에 원문으로 저장된다. 6단계에서 DB 백업 파일의 접근 권한을 함께 관리해야 한다.

## 이해 확인 질문

1. 자산 지급에는 낙관적 락, 라이선스 배정에는 비관적 락을 쓴 이유는?
2. 서비스에서 대상이 하나인지 검사하는데 DB에 CHECK 제약을 또 둔 이유는?
3. 사용 좌석 수를 컬럼으로 저장하지 않고 매번 세는 이유는?
4. 유형 불일치는 400인데 좌석 초과는 409인 이유는?
5. 라이선스 키를 응답에서 가리는 이유는? 그래도 남는 위험은?

## 질문 답안

**1. 자산은 낙관적 락, 라이선스는 비관적 락인 이유**
자산은 한 명만 쓸 수 있어 동시에 지급하면 한쪽은 실패해야 맞다. 그래서 잠그지 않고 저장할 때만 충돌을 확인한다. 라이선스는 좌석이 남아 있으면 둘 다 성공해야 한다. version으로 막으면 좌석이 있는데도 거부되므로, 행을 잠가 차례로 처리한다.

**2. CHECK 제약을 또 둔 이유**
서비스 검사는 API로 들어온 요청만 막는다. DBeaver로 직접 고치거나 코드에 버그가 있으면 통과한다. DB 제약은 어떤 경로로 들어와도 막는 마지막 방어선이다.

**3. 사용 좌석 수를 저장하지 않고 세는 이유**
컬럼으로 두면 배정·회수 때마다 같이 고쳐야 하고, 한 번 어긋나면 어느 쪽이 맞는지 알 수 없다. 배정 이력을 세면 항상 실제와 같다. 사내 규모에서는 세는 비용도 작다.

**4. 유형 불일치는 400, 좌석 초과는 409인 이유**
사용자용 라이선스를 장비에 배정하는 요청은 언제 보내도 틀리므로 400이다. 좌석 초과는 요청은 맞지만 지금 자리가 없는 것이라, 누군가 회수하면 같은 요청이 성공한다. 그래서 409다.

**5. 키를 가려도 남는 위험**
응답과 화면으로 키가 퍼지는 것은 막지만 DB에는 원문이 있다. DB 계정이나 백업 파일이 유출되면 그대로 드러난다. 그래서 백업 파일 권한을 제한하고 DB 접속 계정을 관리해야 한다.
