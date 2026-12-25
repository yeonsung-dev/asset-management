# PC 자산관리 웹앱

회사 IT 자산(PC·노트북·모니터 등 하드웨어, 소프트웨어 라이선스)의 등록, 지급·회수 이력, 라이선스 배정을 관리하는 사내 웹앱입니다.

## 왜 만들었나

헬프데스크에서 일하면서 가장 자주 막혔던 질문은 **"이 노트북, 지금 누가 쓰고 있고 전에는 누가 썼지?"** 였습니다.

- 자산 현황이 엑셀 파일 여러 개에 흩어져 있고, 지급·회수를 할 때마다 사람이 직접 고쳐야 해서 실제와 자주 어긋났습니다.
- 퇴사자 장비 회수나 수리 입고 이력을 찾으려면 메일과 메신저를 거슬러 올라가야 했습니다.
- 시리얼 번호나 자산번호가 중복으로 적혀도 막아 주는 장치가 없었습니다.

이 프로젝트의 핵심 가치는 **"지금 누가 무엇을 쓰고 있고, 과거엔 누가 썼는가"를 언제든 추적하는 것**입니다. 그래서 다음 원칙으로 설계했습니다.

- 지급·회수는 덮어쓰지 않고 **이력 테이블(assignment)에 한 줄씩 쌓는다.**
- 폐기·퇴사는 삭제하지 않고 **상태 변경**으로 처리해서 과거 이력이 끊기지 않게 한다.
- 자산번호·시리얼 중복은 서비스 검사와 **DB UNIQUE 제약**으로 이중으로 막는다.

## 기술 스택

| 구분 | 사용 기술 | 버전 |
| --- | --- | --- |
| 언어 | Java | 25 |
| 프레임워크 | Spring Boot (Web MVC, Data JPA, Validation, Security) | 4.1.1 |
| 빌드 | Gradle (Groovy DSL) | 9.7.1 |
| DB | MySQL (Docker Compose로 실행) | 8.4 |
| 엑셀 | Apache POI | 6.0.1 |
| 화면 | HTML·CSS·JavaScript (프레임워크 없음, Spring Boot가 제공) | - |
| DB 변경 관리 | Flyway (운영 프로필) | Spring Boot 관리 버전 |
| 기타 | Lombok | Spring Boot 관리 버전 |
| 개발 도구 | IntelliJ, DBeaver, Apple Silicon Mac | - |

## 실행 방법

### 1. `.env` 작성

프로젝트 최상위에 `.env` 파일을 만들고 DB 계정 정보를 적습니다. 이 파일은 `.gitignore`에 들어 있어서 커밋되지 않습니다.

```properties
MYSQL_ROOT_PASSWORD=루트_비밀번호
MYSQL_USER=asset_user
MYSQL_PASSWORD=앱_계정_비밀번호
ADMIN_LOGIN_ID=첫_관리자_아이디
ADMIN_PASSWORD=첫_관리자_비밀번호
```

- `docker-compose.yml`은 이 값으로 MySQL 계정을 만들고, `application.yml`은 `spring.config.import`로 같은 파일을 읽어 DB에 접속합니다.
- `ADMIN_*`은 관리자 계정이 하나도 없을 때 첫 관리자를 만드는 데만 쓰입니다. 비밀번호는 영문·숫자·기호 8~64자입니다.
- 그래서 비밀번호가 코드나 설정 파일에 직접 적히지 않습니다.

### 2. DB 실행

```bash
docker compose up -d     # MySQL 8.4 컨테이너(asset-mysql) 실행, DB asset_db 생성
docker compose ps        # STATUS가 Up인지 확인
```

데이터는 `mysql-data` 볼륨에 저장되므로 `docker compose down` 후 다시 올려도 유지됩니다.

### 3. 앱 실행

```bash
./gradlew bootRun        # 또는 IntelliJ에서 AssetManagementApplication 실행
```

- 개발 환경은 `ddl-auto: update`라서 첫 실행 때 테이블이 자동으로 생성됩니다.
- 앱은 `http://localhost:8080`에서 뜹니다. `http/` 폴더의 `.http` 파일로 API를 직접 호출해 볼 수 있습니다. 로그인이 필요하므로 `http/auth.http`를 먼저 보냅니다.

실행한 뒤 브라우저에서 `http://localhost:8080`에 접속해 `.env`의 `ADMIN_LOGIN_ID`, `ADMIN_PASSWORD`로 로그인합니다.

### 4. 테스트

```bash
./gradlew test
```

## 운영

앱, DB, 자동 백업을 `docker-compose.prod.yml`로 함께 띄웁니다. 배포, 로그 확인, 백업·복구, 계정 관리, 장애 확인 순서는 [운영 문서](docs/operations.md)에 있습니다.

```bash
cp .env.prod.example .env.prod    # 값을 채운다
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build --wait
```

- 운영에서는 앱이 테이블을 바꾸지 않습니다(`ddl-auto: validate`). 테이블 변경은 `db/migration`의 SQL 파일로만 하고 Flyway가 적용 기록을 남깁니다.
- 매일 03:00에 백업하고 7일 보관합니다. 데이터 삭제와 DB 볼륨 손실을 가정해 실제로 복구해 봤고, 복구 전후 테이블 체크섬이 일치했습니다([기록](docs/operations.md#복구-시험-기록)).

## ERD

전체 설계 기준입니다. 현재 DB에는 `asset`, `department`, `employee`, `assignment`, `user_account`, `software_license`, `license_allocation` 테이블이 있고, ERD의 모든 테이블이 만들어져 있습니다.

```mermaid
erDiagram
    DEPARTMENT ||--o{ EMPLOYEE : "소속"
    EMPLOYEE ||--o| USER_ACCOUNT : "로그인 계정"
    ASSET ||--o{ ASSIGNMENT : "지급 이력"
    EMPLOYEE ||--o{ ASSIGNMENT : "사용 이력"
    USER_ACCOUNT ||--o{ ASSIGNMENT : "지급 처리자"
    SOFTWARE_LICENSE ||--o{ LICENSE_ALLOCATION : "좌석 배정"
    ASSET |o--o{ LICENSE_ALLOCATION : "PER_DEVICE"
    EMPLOYEE |o--o{ LICENSE_ALLOCATION : "PER_USER"

    ASSET {
        bigint id PK
        varchar asset_tag UK "NOT NULL"
        varchar serial_no UK "NULL 허용"
        varchar category "DESKTOP·LAPTOP·MONITOR·PERIPHERAL·ETC"
        varchar manufacturer
        varchar model_name
        date purchase_date
        decimal purchase_price "DECIMAL(12,0)"
        date warranty_end_date
        varchar status "IN_STOCK·IN_USE·REPAIR·DISPOSED·LOST"
        varchar location
        varchar memo
        bigint version "낙관적 락"
        datetime created_at
        datetime updated_at
    }
    DEPARTMENT {
        bigint id PK
        varchar code UK
        varchar name
    }
    EMPLOYEE {
        bigint id PK
        varchar emp_no UK
        varchar name
        varchar email UK
        bigint department_id FK "NOT NULL"
        varchar status "ACTIVE·RESIGNED"
    }
    USER_ACCOUNT {
        bigint id PK
        varchar login_id UK
        varchar password_hash "BCrypt"
        varchar role "ADMIN·USER"
        bigint employee_id FK "UK, NULL 허용"
        boolean enabled
    }
    ASSIGNMENT {
        bigint id PK
        bigint asset_id FK
        bigint employee_id FK
        datetime assigned_at
        datetime returned_at "NULL = 사용 중"
        bigint assigned_by FK
        varchar note
    }
    SOFTWARE_LICENSE {
        bigint id PK
        varchar name
        varchar vendor
        varchar license_type "PER_USER·PER_DEVICE"
        int total_seats "> 0"
        date purchase_date
        date expires_at "NULL = 영구"
        decimal cost
        varchar license_key "응답에서 마스킹"
    }
    LICENSE_ALLOCATION {
        bigint id PK
        bigint license_id FK
        bigint asset_id FK "둘 중 하나만"
        bigint employee_id FK "둘 중 하나만"
        datetime allocated_at
        datetime revoked_at "NULL = 사용 중"
    }
```

## API 요약

모든 경로는 `/api/v1` 아래에 있습니다. `/auth`와 `/me`를 뺀 모든 API는 관리자(ADMIN) 전용입니다. 미로그인은 401, 권한 없음은 403입니다.

인증은 세션 방식(`JSESSIONID` 쿠키)입니다. 변경 요청(POST·PUT·PATCH·DELETE)은 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 함께 보내야 합니다.

### 구현 완료 (1~5단계)

| 메서드 · 경로 | 설명 | 주요 응답 |
| --- | --- | --- |
| GET /assets | 목록. 필터 `status`, `category`, `keyword`(자산번호·모델명·시리얼), 페이징 | 200 |
| GET /assets/{id} | 상세. 사용 중이면 `currentUser` 포함 | 200, 없으면 404 |
| POST /assets | 등록 | 201 + `Location`, 검증 실패 400, 자산번호·시리얼 중복 409 |
| PUT /assets/{id} | 수정(status 제외) | 200, 400, 404, 409 |
| PATCH /assets/{id}/status | REPAIR·DISPOSED·LOST·IN_STOCK으로 변경 | 200, IN_USE 직접 변경은 400, [전이 규칙](docs/step2-asset-status-transition.md) 위반 409 |
| DELETE /assets/{id} | 이력 없는 IN_STOCK 자산만 삭제 | 204, 아니면 409 |
| GET·POST /departments, PUT·DELETE /departments/{id} | 부서 관리 | 코드 중복 409, 소속 직원 있으면 삭제 409 |
| GET·POST /employees, GET·PUT /employees/{id} | 직원 관리. 필터 `departmentId`, `status`, `keyword` | 사번·이메일 중복 409 |
| PATCH /employees/{id}/resign | 퇴사 처리. 로그인 계정도 함께 잠금 | 200, 사용 중 자산·라이선스 있으면 409 |
| POST /assets/{id}/assignments | 지급 | 201, 사용 중·재고 아님·퇴사 직원 409 |
| PATCH /assignments/{id}/return | 회수 | 200, 이미 회수했으면 409 |
| GET /assets/{id}/assignments, GET /employees/{id}/assignments | 지급 이력. `?active=true`면 사용 중만 | 200, 없으면 404 |
| POST /auth/login, POST /auth/logout, GET /auth/me | 로그인, 로그아웃, 내 정보 | 200·204, 로그인 실패 401, 5번 연속 실패 시 10분간 429 |
| POST /user-accounts | 계정 등록 | 201, 아이디 중복·이미 계정 있는 직원 409 |
| GET /assets/import/template | 엑셀 업로드 양식 | 200 xlsx |
| POST /assets/import | 엑셀 업로드. 자산번호 기준 등록·수정, `?dryRun=true`면 검사만 | 200, 한 행이라도 틀리면 전체 취소 후 400 + 행별 사유 |
| GET /assets/export | 목록 필터 그대로 엑셀 내보내기 | 200 xlsx |
| GET·POST /licenses, GET·PUT /licenses/{id} | 라이선스 관리. 좌석 사용 현황 포함, 키는 마지막 4자리만 표시 | 사용 중보다 좌석 축소 409 |
| GET /licenses/expiring?days=30 | 만료 임박 라이선스 | 200 |
| POST /licenses/{id}/allocations | 좌석 배정 | 201, 유형·대상 불일치 400, 좌석 초과·만료·중복 409 |
| PATCH /license-allocations/{id}/revoke | 좌석 회수 | 200, 이미 회수했으면 409 |
| GET /me/licenses | 내게 배정된 라이선스 (로그인한 누구나) | 200 |
| GET /me/assets | 내가 사용 중인 자산 (로그인한 누구나) | 200 |

목록 요청은 `?page=0&size=20&sort=createdAt,desc` 형식이고, 응답에는 `content`, `page`, `size`, `totalElements`, `totalPages`가 들어갑니다.

에러 응답은 모두 같은 형식입니다.

```json
{ "code": "DUPLICATE_ASSET_TAG", "message": "이미 등록된 자산번호입니다.", "errors": [] }
```


## 진행 로드맵

| 단계 | 범위 | 상태 |
| --- | --- | --- |
| 1 | 자산 CRUD, 목록 검색·페이징, 공통 에러 처리 | ✅ 완료 |
| 2 | 부서·직원, 지급·회수 이력, 동시 지급 방지(`@Version`), 자산 상태 전이 규칙 | ✅ 완료 |
| 3 | Spring Security 세션 로그인, ADMIN·USER 권한, 초기 관리자 계정 | ✅ 완료 |
| 4 | 엑셀 양식·업로드·내보내기 (dryRun, 전체 롤백, 행별 실패 사유) | ✅ 완료 |
| 5 | 소프트웨어 라이선스, 좌석 배정, 만료 임박 조회 | ✅ 완료 |
| 6 | 운영: 서버 배포, 운영 프로필(`ddl-auto: validate`), DB 자동 백업·복구 테스트, 로그 확인, 계정 관리 절차 | 🔧 진행 중 (로컬 운영 구성·백업·복구 완료, 서버 배포·HTTPS 남음) |
| 화면 | 관리자용 CRUD 화면, 일반 사용자용 내 정보 화면 | ✅ 완료 |

단계별 상세 기록은 `docs/progress/`에 있습니다. 전체를 공부용으로 정리한 자료는 [`docs/study/`](docs/study/README.md)에 있습니다.

## 트러블슈팅

### 시리얼 번호가 중복됐는데 "이미 등록된 자산번호입니다"라고 응답함 (`17ca33f`)

- **문제**: DB 제약 위반이 나면 원인과 관계없이 항상 `DUPLICATE_ASSET_TAG`(자산번호 중복)로 응답했다. 시리얼이 중복돼도 자산번호 중복 메시지가 나갔다.
- **원인**: `GlobalExceptionHandler`가 `DataIntegrityViolationException`을 받으면 어떤 제약이 위반됐는지 구분하지 않고 응답 코드를 `DUPLICATE_ASSET_TAG`로 고정해 두었다.
- **해결**: 일반 코드 `DATA_INTEGRITY_VIOLATION`(409)으로 응답하고, 실제 원인은 `log.warn("DB 제약 위반: ...")`으로 콘솔에 남기도록 바꿨다. 이 예외는 동시 요청이 서비스 중복 체크를 통과했을 때만 생기는 최후 방어선이고 2단계부터는 FK 위반도 들어오기 때문에, 응답에서 원인을 단정하지 않았다. DB 내부 정보(인덱스 이름)가 응답에 노출되지 않는 효과도 있다.

### IN_USE로 직접 상태 변경 시 409가 나감 (`2d7fe72`)

- **문제**: `PATCH /assets/{id}/status`로 IN_USE를 보내면 409(Conflict)로 응답했다.
- **원인**: 409는 "현재 데이터 상태 때문에 처리할 수 없음"을 뜻한다. 그런데 IN_USE는 지급 API로만 설정되는 상태라서, 자산이 지금 어떤 상태든 이 요청은 항상 잘못된 요청이다. 응답 코드의 의미와 실제 상황이 맞지 않았다.
- **해결**: `ASSET_STATUS_CHANGE_NOT_ALLOWED`의 상태 코드를 400(Bad Request)으로 바꾸고, 서비스 테스트와 `http/asset.http`의 기대 결과도 400으로 맞췄다.

### 같은 자산을 동시에 지급하면 한쪽이 500 오류를 받음

- **문제**: 같은 자산에 지급 요청 2개를 동시에 보내면 한쪽은 201, 다른 쪽은 409가 아니라 500으로 응답했다(임시 DB에서 40회 중 40회 재현).
- **원인**: 두 요청이 이력을 INSERT할 때 FK 검사가 자산 행에 공유 잠금을 걸고, 이어서 둘 다 그 행을 UPDATE하려다 서로를 기다리는 데드락이 났다. 또 `version` 검사가 없어서, 타이밍에 따라서는 이중 지급도 가능한 구조였다.
- **해결**: asset에 `@Version`을 추가하고, 자산 UPDATE를 이력 INSERT보다 먼저 보내도록 순서를 바꿨다. 늦은 쪽은 version이 달라 UPDATE가 0건이 되고 409 `ASSET_ALREADY_ASSIGNED`를 받는다. 같은 시험에서 40회 모두 201 하나, 409 하나였고 데드락은 0건이었다.

### 로그인 직후 변경 요청이 403 CSRF_TOKEN_INVALID로 실패함

- **문제**: IntelliJ HTTP Client로 로그인한 뒤 보낸 등록·수정 요청이 모두 403으로 거부됐다.
- **원인**: 로그인할 때 Spring Security 기본 전략이 `XSRF-TOKEN` 쿠키를 삭제용과 새 값으로 한 응답에 두 번 보냈고, HTTP Client가 새 토큰까지 지웠다.
- **해결**: 로그인할 때 새 토큰 쿠키만 한 번 보내도록 바꾸고, 쿠키가 한 번만 내려가는지 테스트를 추가했다.

### 오래된 백업으로 복구하면 복구할 파일이 지워질 수 있었음

- **문제**: 7일이 지난 백업 파일로 복구를 시작하면, DB를 비운 뒤 넣을 파일이 없어질 수 있었다(복구 시험 중 스크립트를 검토하다 발견).
- **원인**: 복구 스크립트는 먼저 현재 상태를 백업하는데, 이 백업이 끝나면서 7일 지난 파일을 정리했다. 복구하려던 파일도 정리 대상이었다.
- **해결**: 복구 직전 백업은 오래된 파일을 정리하지 않게 하고, 10일 지난 백업으로 실제 복구해 데이터가 일치하는 것을 확인했다.

### DB가 멈췄는데 로그인하면 "로그인이 필요합니다"(401)가 나옴

- **문제**: DB 장애 중에 로그인하면 서버 오류가 아니라 401이 나와, 계정 문제로 오해하기 쉬웠다(장애 실습을 재현하다 발견).
- **원인**: Spring Security는 계정을 조회하지 못한 것도 "인증 오류"로 분류한다. 이 오류를 따로 처리하지 않아 미로그인 응답으로 나갔다. 다른 예외로 감싸도 원인 목록에 인증 예외가 있으면 다시 401로 바꾼다.
- **해결**: 확인 자체를 못 한 경우는 실제 원인(DB 오류)만 담은 예외로 바꿔 500으로 응답하게 했다. 단위 테스트만으로는 드러나지 않아, 보안 필터를 통과하는 테스트를 추가하고 DB를 실제로 멈춰 확인했다.
