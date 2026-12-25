#!/usr/bin/env bash
# 매일 BACKUP_TIME(기본 0300)이 지나면 한 번 백업한다. 처음 시작했을 때는 바로 한 번 백업한다.
# 1분마다 확인하는 방식이라, 그 시각에 서버가 꺼져 있었어도 다시 켜지면 그날 백업을 한다.
set -u
trap 'exit 0' TERM INT
last_file=/backups/.last_scheduled

while true; do
    today=$(date +%Y%m%d)
    last=$(cat "$last_file" 2>/dev/null || true)
    if [[ -z "$last" ]] || { [[ "$last" != "$today" ]] && (( 10#$(date +%H%M) >= 10#$BACKUP_TIME )); }; then
        if bash /scripts/backup.sh; then
            echo "$today" > "$last_file"
        else
            echo "$(date '+%F %T') 백업 실패. 10분 뒤 다시 시도합니다." >&2
            sleep 540 & wait $!
        fi
    fi
    sleep 60 & wait $!
done
