# Запуск PostgreSQL, backend и frontend одной командой. Остановка — Ctrl+C.
# Пароль БД: переменная окружения DB_PASSWORD (если не задана — "tasktracker" для локальной разработки).
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not $env:DB_PASSWORD) { $env:DB_PASSWORD = 'tasktracker' }

Write-Host '[1/3] PostgreSQL...'
docker compose up -d postgres --wait
if ($LASTEXITCODE -ne 0) { throw 'Не удалось запустить PostgreSQL (проверьте Docker)' }

if (-not (Test-Path 'frontend/node_modules')) {
    Write-Host 'Установка зависимостей frontend...'
    Push-Location frontend; npm ci; Pop-Location
}

Write-Host '[2/3] Backend: http://localhost:8080'
$backend = Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', 'gradlew.bat bootRun' -NoNewWindow -PassThru

Write-Host '[3/3] Frontend: http://localhost:5173'
$frontend = Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', 'npm run dev' -WorkingDirectory "$PSScriptRoot\frontend" -NoNewWindow -PassThru

try {
    while (-not $backend.HasExited -and -not $frontend.HasExited) { Start-Sleep -Seconds 1 }
} finally {
    foreach ($p in $backend, $frontend) {
        if ($p -and -not $p.HasExited) { taskkill /PID $p.Id /T /F | Out-Null }
    }
    Write-Host 'Остановлено (PostgreSQL остаётся запущенным: docker compose stop postgres).'
}
