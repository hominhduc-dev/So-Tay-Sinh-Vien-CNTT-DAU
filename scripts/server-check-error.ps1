# Theo dõi riêng các lỗi của server ở một terminal, song song với terminal log chính
# (giống tab "Giám sát lỗi" của quản trị viên, nhưng xem trực tiếp trên máy chủ).
#
# Server ghi mọi dòng WARN / ERROR vào system-errors.log (xem server/src/main/resources/logback-spring.xml):
#   [LỖI HT ] ...   lỗi mà tab Giám sát lỗi hiển thị: Loại | IP client | Thao tác | Mã lỗi | Nội dung
#   các dòng khác   cảnh báo / lỗi khác của server, lỗi máy chủ kèm stack trace
#
# Server chạy bằng Docker Compose thì đọc tệp trong container; không thì đọc server\logs\system-errors.log
# (server chạy bằng IntelliJ hoặc mvn, thư mục làm việc là server\).
#
#   powershell -ExecutionPolicy Bypass -File scripts\server-check-error.ps1                  # 50 dòng gần nhất rồi theo dõi
#   powershell -ExecutionPolicy Bypass -File scripts\server-check-error.ps1 -Tail 200
#   powershell -ExecutionPolicy Bypass -File scripts\server-check-error.ps1 -ChiLoiHeThong   # chỉ các lỗi của tab Giám sát lỗi
#   powershell -ExecutionPolicy Bypass -File scripts\server-check-error.ps1 -Local           # bỏ qua Docker
param(
    [int]$Tail = 50,
    [switch]$ChiLoiHeThong,
    [switch]$Local
)
# Không dùng 'Stop': trên Windows PowerShell 5.1, stderr của docker sẽ thành lỗi dừng script.
$ErrorActionPreference = 'Continue'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$OutputEncoding = [Text.Encoding]::UTF8
$repo = Resolve-Path "$PSScriptRoot\.."
$tag = '[LỖI HT ]'
$script:color = 'Gray'

function Write-ErrorLine([string]$line) {
    # Dòng mới bắt đầu bằng thời gian; dòng stack trace giữ màu của dòng lỗi phía trên.
    if ($line -match '^\d{2}:\d{2}:\d{2} \d{2}/\d{2}/\d{4} ') {
        if ($ChiLoiHeThong -and -not $line.Contains($tag)) { $script:color = $null; return }
        $script:color =
            if ($line -match '^\S+ \S+ ERROR') { 'Red' }
            elseif ($line.Contains("$tag Mạng")) { 'Magenta' }
            elseif ($line.Contains($tag)) { 'Yellow' }
            else { 'DarkYellow' }
    } elseif ($null -eq $script:color) {
        return
    }
    Write-Host $line -ForegroundColor $script:color
}

function Test-DockerServer {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { return $false }
    Push-Location $repo
    try {
        $running = docker compose ps --status running --services 2>$null
        return [bool]($running -contains 'server')
    } catch {
        return $false
    } finally {
        Pop-Location
    }
}

function Write-Header([string]$source) {
    Write-Host "Theo dõi lỗi server - nguồn: $source" -ForegroundColor Cyan
    Write-Host "Màu: vàng = lỗi chức năng / client / CSDL, tím = lỗi mạng, đỏ = lỗi máy chủ (kèm stack trace), vàng sẫm = cảnh báo khác" -ForegroundColor DarkGray
    Write-Host "Cột của [LỖI HT ]: Loại | IP client | Thao tác | Mã lỗi | Nội dung.   Ctrl+C để thoát." -ForegroundColor DarkGray
    Write-Host ('-' * 100) -ForegroundColor DarkGray
}

if (-not $Local -and (Test-DockerServer)) {
    Write-Header 'container Docker "server", /data/logs/system-errors.log'
    Push-Location $repo
    try {
        docker compose exec -T server tail -n $Tail -F /data/logs/system-errors.log |
            ForEach-Object { Write-ErrorLine $_ }
    } finally {
        Pop-Location
    }
    return
}

$candidates = @("$repo\server\logs\system-errors.log", "$repo\logs\system-errors.log")
$file = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $file) {
    $file = $candidates[0]
    Write-Host "Chưa thấy $file và không có container server đang chạy." -ForegroundColor Yellow
    Write-Host 'Đang chờ server khởi động (Docker: scripts\chay-server.ps1; IntelliJ / mvn: thư mục làm việc server\)...' -ForegroundColor Yellow
    while (-not (Test-Path $file)) {
        Start-Sleep -Seconds 2
        if (-not $Local -and (Test-DockerServer)) {
            # Server vừa được bật bằng Docker: chạy lại để đọc trong container.
            & $PSCommandPath -Tail $Tail -ChiLoiHeThong:$ChiLoiHeThong
            return
        }
    }
}
Write-Header $file
Get-Content -Path $file -Tail $Tail -Wait -Encoding UTF8 | ForEach-Object { Write-ErrorLine $_ }
