#!/usr/bin/env sh
# Chạy db + server bằng Docker Compose và tự đưa IP LAN của máy chủ vào banner khởi động
# (bản cho Linux / macOS của chay-server.ps1).
#
#   sh scripts/chay-server.sh                  # tự tra IP
#   sh scripts/chay-server.sh 192.168.1.237    # nhập tay
set -e
cd "$(dirname "$0")/.."

ip="$1"
if [ -z "$ip" ] && command -v ip >/dev/null 2>&1; then          # Linux
    ip=$(ip -4 route get 8.8.8.8 2>/dev/null | awk '{for (i = 1; i < NF; i++) if ($i == "src") print $(i + 1)}')
fi
if [ -z "$ip" ] && command -v route >/dev/null 2>&1; then       # macOS
    card=$(route -n get default 2>/dev/null | awk '/interface:/ {print $2}')
    [ -n "$card" ] && ip=$(ipconfig getifaddr "$card" 2>/dev/null || true)
fi

if [ -n "$ip" ]; then
    export SERVER_PUBLIC_HOST="$ip"
    echo "IP LAN của máy chủ: $ip"
else
    echo "Không tìm thấy IP LAN. Server vẫn chạy, banner sẽ nhắc tự xem IP."
fi

[ -f .env ] || { echo "Chưa có tệp .env. Chép .env.example thành .env trước."; exit 1; }
docker compose up -d --build
echo "Đang xem log server (Ctrl+C để thoát, server vẫn chạy nền)..."
docker compose logs -f server
