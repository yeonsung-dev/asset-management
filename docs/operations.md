# 운영 문서

앱, DB, 자동 백업을 Docker Compose로 함께 띄운다. 모든 명령은 프로젝트 폴더에서 실행한다.
아래 `prod`는 반복되는 앞부분을 줄인 것이다. 터미널을 열 때마다 한 번 실행한다.

```bash
prod() { docker compose -f docker-compose.prod.yml --env-file .env.prod "$@"; }
```

## 1. 구성

| 서비스 | 역할 | 외부 접속 |
|---|---|---|
| `app` | Spring Boot 앱 (운영 프로필) | 기본은 이 컴퓨터에서만 (`127.0.0.1:8080`) |
| `mysql` | DB. 데이터는 `asset-management-prod_mysql-data` 볼륨 | 없음 |
| `backup` | 매일 03:00 백업, 7일 보관 | 없음 |

개발용(`docker-compose.yml`)과는 컨테이너도 데이터도 분리되어 있다.

## 2. 처음 배포

```bash
cp .env.prod.example .env.prod    # 값을 채운다. 개발용과 다른 비밀번호를 쓴다
chmod 600 .env.prod
prod up -d --build --wait         # 빌드하고 정상 상태가 될 때까지 기다린다
prod ps                           # 세 서비스가 모두 healthy인지 확인
```

- 개발용 앱이 8080을 쓰고 있으면 끄거나 `.env.prod`의 `APP_PORT`를 바꾼다.
- `MYSQL_*` 비밀번호는 DB를 처음 만들 때만 적용된다. 나중에 파일만 바꾸면 앱이 접속하지 못한다.

**외부에 열기 전에 반드시 할 것**: HTTPS를 붙이고 `COOKIE_SECURE=true`로 바꾼다. HTTPS 없이 `APP_BIND`를 바꿔 열면 로그인 비밀번호가 암호화되지 않은 채 오간다.

## 3. 새 버전 배포와 되돌리기

```bash
prod exec -T backup bash /scripts/backup.sh       # 1. 배포 직전 백업
APP_VERSION=$(git rev-parse --short HEAD) prod up -d --build --wait   # 2. 배포
APP_VERSION=이전_커밋 prod up -d --no-build --wait # 되돌리기 (이전 이미지가 남아 있을 때)
```

테이블을 바꾼 배포는 앱만 되돌리면 맞지 않을 수 있다. 이때는 배포 직전 백업으로 DB도 복구한다.

### 테이블 변경

운영에서는 앱이 테이블을 자동으로 바꾸지 않는다. 엔티티를 바꾸면 `src/main/resources/db/migration/`에 `V2__설명.sql`처럼 다음 번호로 파일을 추가한다. 빠뜨리면 앱이 `Schema validation: missing column ...`을 남기고 뜨지 않는다. 이미 적용된 파일은 고치지 않는다.

## 4. 로그 확인

```bash
prod logs app --tail 100          # 최근 100줄
prod logs app -f                  # 실시간
prod logs app --since 1h | grep -E "ERROR|WARN"
prod logs backup --tail 20        # 백업 결과
```

| 로그 | 뜻 |
|---|---|
| `로그인 실패: loginId=..., 이유=BadCredentialsException` | 아이디나 비밀번호가 틀림. 짧은 시간에 반복되면 침입 시도를 의심 |
| `로그인 실패: ... 이유=DisabledException` | 잠긴 계정 |
| `로그인 차단: ... 이유=시도 횟수 초과` | 같은 아이디로 5번 연속 실패해 10분간 막힘. 본인이 아니면 침입 시도를 의심 |
| `DB 제약 위반: ...` | 중복이나 연결된 데이터 문제. 응답은 409 |
| `동시 수정 충돌: ...` | 같은 자산을 동시에 바꿈. 응답은 409 |

로그는 서비스마다 최대 50MB까지 남고, 컨테이너를 지우면 함께 사라진다.

## 5. 백업과 복구

### 백업

- 위치: `backups/asset_db_날짜_시각.sql.gz`. 라이선스 키 원문이 들어 있어 소유자만 읽을 수 있다(600).
- 매일 03:00에 만들고 7일이 지나면 지운다. 그 시각에 꺼져 있었으면 켜진 뒤 만든다.
- 26시간 안에 만든 백업이 없으면 `prod ps`에서 `backup`이 unhealthy로 보인다. 알림은 가지 않으므로 직접 확인해야 한다.
- 수동 백업: `prod exec -T backup bash /scripts/backup.sh`

**백업이 서버와 같은 디스크에 있다.** 디스크가 고장 나면 함께 사라지므로 주기적으로 다른 곳에 복사한다.

### 복구

```bash
ls -l backups/
./scripts/restore.sh backups/asset_db_20261225_030000.sql.gz
```

파일이 온전한지 확인 → `asset_db` 입력 → 현재 상태 백업 → 앱 중지 → DB 교체 → 앱 시작 순서로 진행한다. **백업 이후에 입력한 데이터는 사라진다.** 매일 한 번 백업하므로 최대 하루치를 잃을 수 있다.

DB가 망가져 현재 상태를 백업할 수 없으면 `SKIP_SAFETY_BACKUP=yes ./scripts/restore.sh ...`로 실행한다.

### 복구 시험 기록

| 날짜 | 환경 | 상황 | 결과 |
|---|---|---|---|
| 2026-12-25 | 개발 Mac, 임시 운영 구성 | 지급 이력 전체 삭제, 자산 메모 덮어쓰기 | 6초 만에 복구. 8개 테이블 체크섬 일치 |
| 2026-12-25 | 같음 | DB 볼륨을 지우고 빈 DB에서 복구 | 스크립트 29초(앱 재시작 포함). 8개 테이블 체크섬 일치 |
| 2026-12-25 | 같음 | 10일 지난 백업으로 복구 | 체크섬 일치. 시험 전 검토에서 안전 백업이 복구할 파일을 지울 수 있는 결함을 찾아 고침 |

시험 데이터는 자산 8건 규모다. 실제 데이터가 쌓이면 시간을 다시 재고, 분기에 한 번 복구를 시험한다.

## 6. 계정 관리

DB에 접속한다.

```bash
prod exec mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" --default-character-set=utf8mb4 asset_db'
```

| 상황 | 방법 |
|---|---|
| 입사 | `POST /employees` → `POST /user-accounts`. 관리자 권한은 꼭 필요한 사람만 |
| 퇴사 | 자산·라이선스 회수 → `PATCH /employees/{id}/resign`. 로그인 계정은 자동으로 잠긴다 |
| 계정 잠금 | `UPDATE user_account SET enabled = 0 WHERE login_id = '아이디';` 로그인 중이어도 다음 요청부터 막힌다 |
| 잠금 해제 | `UPDATE user_account SET enabled = 1 WHERE login_id = '아이디';` |
| 권한 확인 | `SELECT login_id, role, enabled FROM user_account ORDER BY role;` 분기에 한 번 불필요한 관리자를 정리 |

### 로그인 시도 제한

같은 아이디로 5번 연속 틀리면 10분 동안 맞는 비밀번호로도 로그인할 수 없다. 이미 로그인한 사람은 영향이 없다.

- 본인이 실수했으면 10분 기다리게 한다. 급하면 `prod restart app`으로 풀 수 있지만 **모두 로그아웃된다.**
- 계정 잠금(`enabled = 0`)과는 다르다. DB에는 표시되지 않고 앱 로그에만 남는다.
- 아이디를 아는 사람이 일부러 틀려 막을 수 있다. 관리자 아이디를 `admin`처럼 짐작하기 쉬운 이름으로 짓지 않는다.

### 비밀번호 재설정

비밀번호는 해시로만 저장되어 알려 줄 수 없고, 새로 정해야 한다.

```bash
htpasswd -nBC 10 "" | tr -d ':\n'; echo    # 새 비밀번호를 두 번 입력하면 $2y$10$... 해시가 나온다
```

```sql
UPDATE user_account SET password_hash = '위에서 나온 해시' WHERE login_id = '아이디';
```

- `htpasswd`는 Mac에 기본으로 있고, Ubuntu는 `apache2-utils` 패키지에 있다.
- 비밀번호를 바꿔도 이미 로그인된 세션은 끊기지 않는다. 유출이 의심되면 계정을 먼저 잠그고 바꾼 뒤 푼다.

## 7. 장애 확인 순서

1. `prod ps`: 어떤 서비스가 unhealthy이거나 재시작 중인지
2. `prod logs app --tail 100`: 아래 표와 비교
3. `prod logs mysql --tail 50`
4. `df -h`, `docker system df`: 디스크가 찼는지

| 증상 | 원인과 조치 |
|---|---|
| `app`이 계속 재시작, `Schema validation` | 테이블과 코드가 다름. 마이그레이션 파일이 빠졌는지 확인 |
| `Migration checksum mismatch` | 이미 적용된 SQL 파일을 고침. 원래대로 되돌리고 새 파일로 추가 |
| `Access denied for user` | `.env.prod`의 DB 비밀번호가 처음 만들 때와 다름 |
| 로그인은 200인데 다음 요청이 401 | HTTPS 없이 `COOKIE_SECURE=true`로 실행 |
| 모두 갑자기 로그아웃됨 | 앱 재시작. 세션은 메모리에 있어 사라지는 것이 정상 |
| `backup`이 unhealthy | `prod logs backup`, 디스크 여유 공간 |
