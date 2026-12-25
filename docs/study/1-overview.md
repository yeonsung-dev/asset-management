# 1. 전체 그림

## 무엇을 해결하나

엑셀로 자산을 관리하면 "지금 누가 쓰는가"만 남고 "전에 누가 썼는가"는 덮어써서 사라진다. 여러 명이 고치면 어느 파일이 맞는지도 모른다. 이 시스템은 지급과 회수를 **지우지 않는 기록**으로 남긴다.

## 테이블 7개

| 테이블 | 한 줄 설명 | 업무로 치면 |
|---|---|---|
| `asset` | 장비 한 대 | 자산 대장 |
| `department`, `employee` | 부서와 직원 | 인사 정보 |
| `assignment` | 누가 언제 받아 언제 돌려줬나 | 지급·반납 대장 |
| `user_account` | 로그인 계정 | 시스템 계정 |
| `software_license` | 구매한 라이선스와 좌석 수 | 라이선스 대장 |
| `license_allocation` | 좌석을 누가·어느 장비가 쓰나 | 라이선스 배정 대장 |

```
department ─< employee ─< assignment >─ asset
                 │                        │
                 ├── user_account         │
                 └──< license_allocation >┘
                            │
                     software_license
```

`─<`는 1:N이다. 직원 한 명은 지급 기록을 여러 개 가질 수 있다.

**꼭 기억할 것**: `returned_at`이 비어 있으면 지금 쓰는 중이다. 값이 있으면 과거 기록이다. 라이선스의 `revoked_at`도 같다.

```sql
-- 지금 누가 무엇을 쓰나
SELECT a.asset_tag, e.name, s.assigned_at
FROM assignment s JOIN asset a ON a.id = s.asset_id JOIN employee e ON e.id = s.employee_id
WHERE s.returned_at IS NULL;

-- 이 노트북을 거쳐 간 사람
SELECT e.name, s.assigned_at, s.returned_at
FROM assignment s JOIN asset a ON a.id = s.asset_id JOIN employee e ON e.id = s.employee_id
WHERE a.asset_tag = 'NB-001' ORDER BY s.assigned_at;
```

## 요청 하나가 처리되는 과정

화면에서 [지급]을 누르면:

```
브라우저
  │  POST /api/v1/assets/1/assignments  (세션 쿠키 + CSRF 토큰)
  ▼
Spring Security      로그인했나? 관리자인가? 계정이 잠기지 않았나?
  ▼
Controller           주소와 입력값을 받아 검사한다. 업무 판단은 하지 않는다
  ▼
Service              업무 규칙을 판단한다. 재고인가? 퇴사자는 아닌가?
  ▼
Repository           DB에 읽고 쓴다
  ▼
MySQL                제약(중복 금지, 연결된 데이터)으로 마지막에 한 번 더 막는다
```

식당으로 치면 Controller는 주문을 받는 직원, Service는 요리하는 주방, Repository는 창고 담당이다. 나눠 두면 문제가 났을 때 볼 곳이 좁혀진다.

## 상태 코드로 원인 좁히기

| 코드 | 뜻 | 어디를 보나 |
|---|---|---|
| 400 | 입력이 잘못됨 | 응답의 `errors` |
| 401 | 로그인이 안 됨 | 세션 만료, 계정 잠금 |
| 403 | 권한이 없거나 보안 토큰이 없음 | 계정의 `role`, 응답의 `code` |
| 404 | 대상이 없음 | 번호가 맞는지 |
| 409 | 요청은 맞지만 지금 상태에서는 안 됨 | 자산 상태, 중복, 남은 좌석 |
| 500 | 서버 문제 | **앱 로그** |

400번대는 요청한 쪽, 500번대는 서버 쪽에서 원인을 찾기 시작한다.

## 운영 구성

```
브라우저 → [app 컨테이너] → 도커 내부 네트워크 → [mysql 컨테이너] → 볼륨(데이터)
                                                      ▲
                                     [backup 컨테이너] 매일 03:00 → backups/ 파일
```

## 스스로 확인

1. 엑셀 대장과 비교해 `assignment` 테이블이 해결하는 문제는?
2. 자산이 지금 사용 중인지 DB에서 확인하는 방법 두 가지는?
3. 사용자가 "지급이 안 돼요"라고 한다. 상태 코드가 409일 때와 500일 때 각각 무엇을 보나?
