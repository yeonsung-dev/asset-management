#!/usr/bin/env bash
# 백업 파일로 운영 DB를 되돌린다. 프로젝트 폴더에서 실행한다.
#   ./scripts/restore.sh backups/asset_db_20261225_030000.sql.gz
# 백업 이후에 입력된 데이터는 사라진다. 그래서 현재 상태를 먼저 백업하고 시작한다.
set -euo pipefail
cd "$(dirname "$0")/.."

file="${1:-}"
if [[ ! -f "$file" ]]; then
    echo "사용법: ./scripts/restore.sh <백업 파일>" >&2
    exit 1
fi
if ! gunzip -c "$file" 2>/dev/null | tail -n 1 | grep -q "Dump completed"; then
    echo "깨졌거나 완전하지 않은 백업 파일입니다. 아무것도 바꾸지 않았습니다." >&2
    exit 1
fi

compose() { docker compose -f docker-compose.prod.yml --env-file "${ENV_FILE:-.env.prod}" "$@"; }

echo "운영 DB를 지우고 $file 내용으로 바꿉니다."
read -r -p "계속하려면 asset_db 를 입력하세요: " answer
if [[ "$answer" != "asset_db" ]]; then
    echo "취소했습니다. 아무것도 바꾸지 않았습니다."
    exit 1
fi

if [[ "${SKIP_SAFETY_BACKUP:-}" != "yes" ]]; then
    echo "1/4 현재 상태 백업"
    # DB가 이미 망가져 백업할 수 없을 때만 SKIP_SAFETY_BACKUP=yes를 붙여 실행한다.
    # 보관 기간을 길게 줘서, 지금 복구하려는 오래된 파일이 정리 대상으로 지워지지 않게 한다.
    compose run --rm --no-deps -T -e BACKUP_KEEP_DAYS=36500 --entrypoint bash backup /scripts/backup.sh < /dev/null
fi

echo "2/4 앱 중지"
compose stop app
trap 'echo "복구가 끝나지 않아 앱을 멈춰 두었습니다. 원인을 확인하고 다시 실행하세요." >&2' ERR

echo "3/4 DB 복구"
# 백업에 없는 테이블이 남지 않게 DB를 통째로 다시 만든다.
compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" -e "drop database if exists asset_db; create database asset_db"' < /dev/null
gunzip -c "$file" | compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" --default-character-set=utf8mb4 asset_db'

echo "4/4 앱 시작"
compose up -d --wait app
echo "복구 완료. 로그인해서 데이터를 확인하세요."
