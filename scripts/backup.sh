#!/usr/bin/env bash
# DB를 압축 파일 하나로 백업한다. backup 컨테이너 안에서 실행된다.
set -euo pipefail
umask 077   # 만든 파일을 소유자만 읽을 수 있게 한다. 라이선스 키 원문이 들어 있다.

name="asset_db_$(date +%Y%m%d_%H%M%S).sql.gz"
tmp="/backups/.$name.$$.tmp"
trap 'rm -f "$tmp"' EXIT

# --single-transaction: 서비스를 멈추지 않고 한 시점의 데이터로 백업한다.
MYSQL_PWD="$MYSQL_PASSWORD" mysqldump -h mysql -u "$MYSQL_USER" \
    --single-transaction --no-tablespaces --default-character-set=utf8mb4 asset_db | gzip > "$tmp"

# 끝까지 만들어진 파일인지 확인한 뒤에만 정식 이름을 붙인다.
if ! gunzip -c "$tmp" | tail -n 1 | grep -q "Dump completed"; then
    echo "$(date '+%F %T') 백업 실패: 파일이 끝까지 만들어지지 않았습니다." >&2
    exit 1
fi
# 같은 초에 다른 백업이 끝나도 덮어쓰지 않게 이름을 먼저 차지한다(noclobber: 파일이 있으면 실패).
until (set -o noclobber; : > "/backups/$name") 2>/dev/null; do
    sleep 1
    name="asset_db_$(date +%Y%m%d_%H%M%S).sql.gz"
done
mv "$tmp" "/backups/$name"

# 새 백업이 성공했을 때만 오래된 것을 지운다. 실패가 이어져도 마지막 백업은 남는다.
now=$(date +%s)
for file in /backups/asset_db_*.sql.gz; do
    if (( now - $(stat -c %Y "$file") > ${BACKUP_KEEP_DAYS:-7} * 86400 )); then
        rm -f "$file"
        echo "$(date '+%F %T') 오래된 백업 삭제: $(basename "$file")"
    fi
done
echo "$(date '+%F %T') 백업 완료: $name ($(stat -c %s "/backups/$name") bytes)"
