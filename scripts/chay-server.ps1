# Chạy db + server bằng Docker Compose và tự đưa IP LAN của máy chủ vào banner khởi động.
#
# Server trong container chỉ thấy IP nội bộ Docker (172.x) và không tự chạy được ipconfig của máy
# chủ. Script này chạy trên máy chủ: tra IP LAN (card mạng có gateway, bỏ qua card ảo Docker / WSL /
# Hyper-V / VMware), đặt SERVER_PUBLIC_HOST rồi gọi docker compose. Biến trong phiên PowerShell
# được ưu tiên hơn giá trị trong .env, nên IP luôn là IP hiện tại của máy.
#
#   powershell -ExecutionPolicy Bypass -File scripts\chay-server.ps1            # tự tra IP
#   powershell -ExecutionPolicy Bypass -File scripts\chay-server.ps1 -Ip 192.168.1.237
#   powershell -ExecutionPolicy Bypass -File scripts\chay-server.ps1 -KhongXemLog
param(
    [string]$Ip,
    [switch]$KhongXemLog
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$repo = Resolve-Path "$PSScriptRoot\.."
$ao = 'vEthernet|WSL|Hyper-V|Docker|VMware|VirtualBox|Loopback|Bluetooth|Tailscale|ZeroTier'

function Find-LanIp {
    # 1. Card mà Windows dùng để ra ngoài mạng (giống cách server chọn khi chạy ngoài Docker)
    try {
        $route = Find-NetRoute -RemoteIPAddress 8.8.8.8 -ErrorAction Stop |
            Where-Object { $_.IPAddress } | Select-Object -First 1
        if ($route -and $route.InterfaceAlias -notmatch $ao -and $route.IPAddress -notmatch '^(127\.|169\.254\.)') {
            return [pscustomobject]@{ Ip = $route.IPAddress; Card = $route.InterfaceAlias }
        }
    } catch { }
    # 2. Mạng LAN không có Internet: card thật đang bật, ưu tiên card có gateway
    $cands = Get-NetIPConfiguration |
        Where-Object { $_.NetAdapter.Status -eq 'Up' -and $_.InterfaceAlias -notmatch $ao -and
                       $_.InterfaceDescription -notmatch $ao -and $_.IPv4Address } |
        Sort-Object { -not $_.IPv4DefaultGateway }
    foreach ($c in $cands) {
        $addr = $c.IPv4Address | Where-Object { $_.IPAddress -notmatch '^(127\.|169\.254\.)' } | Select-Object -First 1
        if ($addr) { return [pscustomobject]@{ Ip = $addr.IPAddress; Card = $c.InterfaceAlias } }
    }
    return $null
}

if ($Ip) {
    $lan = [pscustomobject]@{ Ip = $Ip; Card = 'nhập tay (-Ip)' }
} else {
    $lan = Find-LanIp
}
if ($lan) {
    $env:SERVER_PUBLIC_HOST = $lan.Ip
    Write-Host "IP LAN của máy chủ: $($lan.Ip)  ($($lan.Card))" -ForegroundColor Green
} else {
    Write-Host 'Không tìm thấy IP LAN (máy chưa nối mạng?). Server vẫn chạy, banner sẽ nhắc xem bằng ipconfig.' -ForegroundColor Yellow
}

Push-Location $repo
try {
    if (-not (Test-Path .env)) { throw 'Chưa có tệp .env. Chép .env.example thành .env và điền DB_PASSWORD, JWT_SECRET trước.' }
    docker compose up -d --build
    if ($LASTEXITCODE -ne 0) { throw 'docker compose up lỗi. Docker Desktop đã mở chưa?' }
    if (-not $KhongXemLog) {
        Write-Host 'Đang xem log server (Ctrl+C để thoát, server vẫn chạy nền)...' -ForegroundColor Cyan
        docker compose logs -f server
    }
} finally {
    Pop-Location
}
