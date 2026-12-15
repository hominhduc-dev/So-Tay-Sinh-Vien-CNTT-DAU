#!/usr/bin/env sh
# Theo dõi riêng các lỗi của server ở một terminal (bản cho Linux / macOS của server-check-error.ps1).
# Server chạy bằng Docker Compose thì đọc tệp trong container, không thì đọc server/logs/system-errors.log.
#
#   sh scripts/server-check-error.sh            # 50 dòng gần nhất rồi theo dõi
#   sh scripts/server-check-error.sh 200        # 200 dòng gần nhất
#   sh scripts/server-check-error.sh 50 -s      # chỉ các lỗi của tab Giám sát lỗi ([LỖI HT ])
cd "$(dirname "$0")/.."
tail_lines="${1:-50}"
only_system="$2"

filter() {
    if [ "$only_system" = "-s" ]; then grep --line-buffered -F '[LỖI HT ]'; else cat; fi
}

if command -v docker >/dev/null 2>&1 \
    && docker compose ps --status running --services 2>/dev/null | grep -qx server; then
    echo "Theo dõi lỗi server - nguồn: container Docker \"server\" (Ctrl+C để thoát)"
    docker compose exec -T server tail -n "$tail_lines" -F /data/logs/system-errors.log | filter
else
    file=server/logs/system-errors.log
    [ -f "$file" ] || echo "Chưa thấy $file - đang chờ server khởi động (thư mục làm việc server/)..."
    echo "Theo dõi lỗi server - nguồn: $file (Ctrl+C để thoát)"
    tail -n "$tail_lines" -F "$file" | filter
fi
