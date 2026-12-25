#!/usr/bin/env bash
# 가장 최근 백업이 26시간 안에 만들어졌으면 정상(0), 아니면 비정상(1)
newest=0
for file in /backups/asset_db_*.sql.gz; do
    [[ -e "$file" ]] || continue
    modified=$(stat -c %Y "$file")
    (( modified > newest )) && newest=$modified
done
(( $(date +%s) - newest < 26 * 3600 ))
