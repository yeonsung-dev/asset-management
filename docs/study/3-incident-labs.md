# 3. 장애 대응 실습

일부러 고장 내고 **증상 → 확인 → 원인 → 조치** 순서로 찾는다. 다섯 가지 모두 2026-12-25에 임시 환경에서 재현해 봤다.

연습 환경은 개발 DB, 운영 구성과 분리된다. **아래 `lab` 명령만 쓰면 다른 데이터는 건드리지 않는다.**

## 준비

```bash
cp .env.prod.example .env.practice
```

`.env.practice`의 빈 값을 채우고 `APP_PORT=8090`으로 바꾼 뒤 맨 아래에 `BACKUP_DIR=./backups/lab`을 추가한다. 비밀번호는 연습용으로 새로 정한다.

터미널을 열 때마다 프로젝트 폴더에서 실행한다.

```bash
lab() { docker compose -p asset-lab -f docker-compose.prod.yml --env-file .env.practice "$@"; }
labsql() { lab exec mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 asset_db'; }
```

```bash
lab up -d --build --wait
```

`http://localhost:8090`에서 로그인하고 부서, 직원, 자산을 두세 개 등록한다. `labsql`은 DB 접속이고 `exit`로 나온다.

실습마다 **먼저 스스로 원인을 찾아 본 뒤** 아래 풀이를 편다.

## 실습 1. "비밀번호가 맞는데 로그인이 안 돼요"

고장 내기: `labsql`에서 `UPDATE user_account SET enabled = 0 WHERE login_id = '관리자아이디';`

로그인을 시도하고 원인을 찾는다.

<details><summary>풀이</summary>

- **증상**: "아이디 또는 비밀번호가 올바르지 않습니다." 화면만 보면 비밀번호 문제로 보인다.
- **확인**: `lab logs app --tail 20` → `로그인 실패: loginId=..., 이유=DisabledException`
- **원인**: 계정 잠금. 비밀번호가 틀렸다면 `BadCredentialsException`이다.
- **조치**: 잠긴 이유(퇴사 등)를 먼저 확인하고, 문제가 없을 때만 `enabled = 1`로 되돌린다.
- **배울 점**: 보안 때문에 화면은 이유를 숨긴다. 그래서 로그를 볼 수 있어야 한다.
</details>

## 실습 2. "화면이 한참 돌다가 오류가 나요"

고장 내기: `lab stop mysql`

자산 메뉴를 누르고 기다린다.

<details><summary>풀이</summary>

- **증상**: 약 30초 뒤 서버 오류(500). 오래 기다리다 실패하면 어딘가에 연결하지 못하는 경우가 많다.
- **확인**: `lab ps -a` → `mysql`이 Exited. `lab logs app --tail 30` → `Connection is not available, request timed out after 30001ms`
- **원인**: DB 중지. 앱은 30초 동안 연결을 기다렸다.
- **조치**: `lab start mysql`. 앱은 재시작하지 않아도 다시 연결된다.
- **주의**: 이때도 `app`은 healthy로 보인다. 상태 확인이 "포트가 열렸나"만 보기 때문이다. healthy가 정상 동작을 보장하지 않는다.
</details>

## 실습 3. "비밀번호 파일을 바꿨더니 앱이 안 떠요"

고장 내기: `.env.practice`의 `MYSQL_PASSWORD`만 다른 값으로 바꾸고 `lab up -d app`

<details><summary>풀이</summary>

- **증상**: 접속이 안 되고 `lab ps`에서 `app`이 재시작을 반복한다.
- **확인**: `lab logs app --tail 200 | grep "Access denied"` → `Access denied for user 'asset_user'`
- **원인**: `.env`의 비밀번호는 **DB를 처음 만들 때만** 적용된다. 파일만 바꾸면 앱은 새 비밀번호, DB는 옛 비밀번호를 쓴다.
- **조치**: 원래 값으로 되돌리고 `lab up -d --wait`. 정말 바꾸려면 DB에서 `ALTER USER 'asset_user'@'%' IDENTIFIED BY '새 비밀번호';`를 먼저 실행한 뒤 파일을 맞춘다.
</details>

## 실습 4. "재시작했더니 앱이 안 떠요"

고장 내기: `labsql`에서 `ALTER TABLE asset DROP COLUMN memo;` 후 `lab restart app`

<details><summary>풀이</summary>

- **증상**: 재시작 전에는 화면이 떠 있었는데 재시작 후 `app`이 뜨지 않는다.
- **확인**: `lab logs app --tail 300 | grep "Schema validation"` → `missing column [memo] in table [asset]`
- **원인**: 누군가 운영 테이블을 손으로 바꿨다. 앱은 시작할 때 테이블을 검사한다.
- **조치**: 구조는 `ALTER TABLE asset ADD COLUMN memo varchar(500);`로 되돌릴 수 있지만 **메모 내용은 사라졌다.** 내용까지 필요하면 백업에서 복구한다.
- **배울 점**: 테이블 변경은 마이그레이션 파일로만 한다.
</details>

## 실습 5. "지급 이력이 다 사라졌어요"

1. 자산을 지급한 뒤 백업: `lab exec -T backup bash /scripts/backup.sh`
2. 고장 내기: `labsql`에서 `DELETE FROM assignment;`
3. 화면에서 자산 상태와 현재 사용자를 확인한다.

<details><summary>풀이</summary>

- **증상**: 상태는 "사용 중"인데 현재 사용자가 비어 있고 회수 버튼도 없다.
- **확인**: `SELECT COUNT(*) FROM assignment;` → 0
- **조치**: 1번에서 만든 파일 이름을 확인해 복구한다.

  ```bash
  ls -l backups/lab/
  COMPOSE_PROJECT_NAME=asset-lab ENV_FILE=.env.practice ./scripts/restore.sh backups/lab/파일이름.sql.gz
  ```

- **복구 후 확인**: 지급 이력 건수, 현재 사용자, 로그인. **백업 이후에 입력한 내용은 없어졌다는 것을 사용자에게 알린다.**
- **배울 점**: 앞의 두 변수를 빼면 운영 DB를 복구하려고 한다. 복구 전에는 대상이 맞는지 두 번 확인한다.
</details>

## 정리

```bash
lab down -v    # 연습 환경과 연습 데이터만 지운다
```

`-v`는 데이터까지 지운다. 운영에서는 쓰지 않는다.

## 장애 기록 남기는 연습

실습마다 네 줄로 적어 본다. 면접에서 장애 경험을 물으면 이 형식으로 답한다.

> **증상** / **확인한 것** / **원인** / **조치와 재발 방지**
