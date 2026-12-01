# Restarts the online game server on port 8095, using tbld-server.new.jar when it exists.
# GAME_SERVER_SECRET is read from the site's .env here, at run time, and set only in the child process's environment.
# Usage: powershell -ExecutionPolicy Bypass -File tbld-e2e\start-8095.ps1
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$dir = 'C:\Users\Tumbles\tools\tbld-online'
$envFile = Join-Path $repo '..\tumbledmtg\apps\web\.env'
$java = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot\bin\java.exe'

$line = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^\s*GAME_SERVER_SECRET\s*=' } | Select-Object -First 1
if (-not $line) { throw 'GAME_SERVER_SECRET not found in the site .env' }
$secret = ($line -replace '^\s*GAME_SERVER_SECRET\s*=\s*', '').Trim().Trim('"').Trim("'")

$old = Get-NetTCPConnection -LocalPort 8095 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($old) { Stop-Process -Id $old.OwningProcess -Force; Start-Sleep -Seconds 2 }

$new = Join-Path $dir 'tbld-server.new.jar'
$jar = Join-Path $dir 'tbld-server.jar'
if (Test-Path $new) {
  Copy-Item $jar (Join-Path $dir 'tbld-server.previous.jar') -Force
  Move-Item $new $jar -Force
}

$env:GAME_SERVER_SECRET = $secret
Start-Process -WindowStyle Hidden -WorkingDirectory (Join-Path $repo 'forge-gui') -FilePath $java `
  -ArgumentList '-Xmx4096m', '-Dio.netty.tryReflectionSetAccessible=true', '-Dfile.encoding=UTF-8', '-Dtbld.playtest=false', '-jar', "`"$jar`"", 'tbld', '8095' `
  -RedirectStandardOutput (Join-Path $dir 'server.out.log') -RedirectStandardError (Join-Path $dir 'server.err.log')
Remove-Item Env:GAME_SERVER_SECRET
Write-Output 'started 8095'
