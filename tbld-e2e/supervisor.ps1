# Supervisor for the TBLD game servers: 8095 (site matches, with the secret) and 8091 (playtest table),\n# plus the site's Postgres (5432) and the site itself (3000), so a reboot brings the whole stack back.
# Run it once:  powershell -ExecutionPolicy Bypass -File tbld-e2e\supervisor.ps1
# That registers a per-user scheduled task that starts the supervisor at every logon, and starts it now.
#
# What it does
#  - Keeps both servers running (restarts a crashed one), hidden, from the jar C:\Users\Tumbles\tools\tbld-online\tbld-server.jar.
#  - Deploy = copy a new jar to C:\Users\Tumbles\tools\tbld-online\drop\tbld-server.new.jar. When the site server has no
#    match in progress (/internal/health) and nobody is connected to 8091, the old jar becomes tbld-server.previous.jar,
#    the new one takes its place and both servers restart.
#  - GAME_SERVER_SECRET is read from the site's apps\web\.env here, at run time, held in memory and in the 8095
#    process's environment only. It is never written to a file or a log.
# Log: C:\Users\Tumbles\tools\tbld-online\supervisor.log
param([switch]$Run)
$ErrorActionPreference = 'Stop'
trap { try { Add-Content -LiteralPath 'C:\Users\Tumbles\tools\tbld-online\supervisor.log' -Value (('{0:s} supervisor error: {1} at line {2}' -f (Get-Date), $_, $_.InvocationInfo.ScriptLineNumber)) } catch {}; continue }
$repo = Split-Path -Parent $PSScriptRoot
$dir = 'C:\Users\Tumbles\tools\tbld-online'
$drop = Join-Path $dir 'drop'
$jar = Join-Path $dir 'tbld-server.jar'
$java = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot\bin\java.exe'
$envFile = Join-Path $repo '..\tumbledmtg\apps\web\.env'
$taskName = 'TBLD game server supervisor'
$log = Join-Path $dir 'supervisor.log'

function Write-Log($m) { Add-Content -LiteralPath $log -Value ("{0:s} {1}" -f (Get-Date), $m) }

if (-not $Run) {
  New-Item -ItemType Directory -Force $drop | Out-Null
  $script = Join-Path $PSScriptRoot 'supervisor.ps1'
  $action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$script`" -Run"
  $trigger = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
  $settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -ExecutionTimeLimit ([TimeSpan]::Zero) `
    -RestartCount 99 -RestartInterval (New-TimeSpan -Minutes 1) -MultipleInstances IgnoreNew
  Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Settings $settings -Force | Out-Null
  Start-ScheduledTask -TaskName $taskName
  Write-Output "Supervisor installed (starts at logon) and started. Deploy by copying a jar to $drop\tbld-server.new.jar"
  return
}

$mutex = New-Object System.Threading.Mutex($false, 'Global\TbldGameServerSupervisor')
if (-not $mutex.WaitOne(0)) { return }

$line = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^\s*GAME_SERVER_SECRET\s*=' } | Select-Object -First 1
if (-not $line) { Write-Log 'GAME_SERVER_SECRET not found in the site .env; stopping'; throw 'no secret' }
$secret = ($line -replace '^\s*GAME_SERVER_SECRET\s*=\s*', '').Trim().Trim('"').Trim("'")

$servers = @(
  @{ Name = 'site 8095'; Port = 8095; Secret = $true; Proc = $null },
  @{ Name = 'playtest 8091'; Port = 8091; Secret = $false; Proc = $null }
)

function Start-Server($s) {
  if ($s.Secret) { $env:GAME_SERVER_SECRET = $secret } else { Remove-Item Env:GAME_SERVER_SECRET -ErrorAction SilentlyContinue }
  $flags = if ($s.Secret) { '-Dtbld.playtest=false' } else { '-Dtbld.playtest=true' }
  $out = Join-Path $dir ("server{0}.out.log" -f $s.Port)
  $err = Join-Path $dir ("server{0}.err.log" -f $s.Port)
  $s.Proc = Start-Process -WindowStyle Hidden -PassThru -WorkingDirectory (Join-Path $repo 'forge-gui') -FilePath $java `
    -ArgumentList '-Xmx4096m', '-Dio.netty.tryReflectionSetAccessible=true', '-Dfile.encoding=UTF-8', $flags, '-jar', "`"$jar`"", 'tbld', "$($s.Port)" `
    -RedirectStandardOutput $out -RedirectStandardError $err
  Remove-Item Env:GAME_SERVER_SECRET -ErrorAction SilentlyContinue
  $s.Started = Get-Date; $s.Fails = 0; $s.WasUp = $false
  Write-Log "started $($s.Name), pid $($s.Proc.Id)"
}

# True when something accepts connections on the port
function Test-PortOpen($port) {
  try { $c = New-Object Net.Sockets.TcpClient; $ok = $c.ConnectAsync('127.0.0.1', $port).Wait(3000); $c.Close(); return $ok } catch { return $false }
}

function Stop-Port($port) {
  Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | ForEach-Object {
    Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue
  }
}

# Matches in progress on the site server, or -1 when it doesn't answer
function Get-ActiveMatches {
  try {
    $r = Invoke-RestMethod -Uri 'http://localhost:8095/internal/health' -Headers @{ Authorization = "Bearer $secret" } -TimeoutSec 5
    return [int]$r.matches
  } catch { return -1 }
}

function Test-PlaytestBusy {
  [bool](Get-NetTCPConnection -LocalPort 8091 -State Established -ErrorAction SilentlyContinue)
}


# Postgres and the site (dev server). Started when their port is closed, restarted when they stop answering.
$webDir = Join-Path $repo '..\tumbledmtg\apps\web'
$aux = @(
  @{ Name = 'postgres 5432'; Port = 5432; Limit = 12; Proc = $null; Fails = 0; Needs = $null },
  @{ Name = 'site 3000'; Port = 3000; Limit = 36; Proc = $null; Fails = 0; Needs = 5432 }
)
function Start-Aux($a) {
  if ($a.Port -eq 5432) {
    $a.Proc = Start-Process -WindowStyle Hidden -PassThru -WorkingDirectory 'C:\Users\Tumbles\tools\pg' -FilePath 'node' -ArgumentList 'run.mjs'
  } else {
    $a.Proc = Start-Process -WindowStyle Hidden -PassThru -WorkingDirectory $webDir -FilePath 'cmd.exe' `
      -ArgumentList '/c', 'corepack pnpm dev > dev.out.log 2> dev.err.log'
  }
  $a.Fails = 0
  Write-Log "started $($a.Name), pid $($a.Proc.Id)"
}
function Test-Aux($a) {
  if ($a.Needs -and -not (Test-PortOpen $a.Needs)) { return }
  if (Test-PortOpen $a.Port) { $a.Fails = 0; return }
  $a.Fails++
  if ($null -eq $a.Proc -or $a.Proc.HasExited) {
    if ($a.Fails -ge 2) { Start-Aux $a }
  } elseif ($a.Fails -ge $a.Limit) {
    Write-Log "$($a.Name) not answering; killing and restarting"
    & taskkill /T /F /PID $a.Proc.Id | Out-Null
    Stop-Port $a.Port
    Start-Sleep -Seconds 3
    Start-Aux $a
  }
}
Write-Log 'supervisor started'
# Servers started by hand are replaced: only children of the supervisor are watched
foreach ($s in $servers) { Stop-Port $s.Port }
Start-Sleep -Seconds 2
foreach ($s in $servers) { Start-Server $s }

$newJar = Join-Path $drop 'tbld-server.new.jar'
while ($true) {
  Start-Sleep -Seconds 5
  foreach ($s in $servers) {
    if ($s.Proc.HasExited) {
      Write-Log "$($s.Name) exited with $($s.Proc.ExitCode); restarting"
      Start-Sleep -Seconds 3
      Start-Server $s
      continue
    }
    # Hung server: alive but not answering. Up to 5 minutes to start; once it has answered, 3 misses in a row (~15 s) means hung.
    if (Test-PortOpen $s.Port) { $s.WasUp = $true; $s.Fails = 0 }
    else {
      $s.Fails++
      $limit = if ($s.WasUp) { 3 } else { 60 }
      if ($s.Fails -ge $limit) {
        Write-Log "$($s.Name) not answering; killing and restarting"
        Stop-Port $s.Port; Stop-Process -Id $s.Proc.Id -Force -ErrorAction SilentlyContinue
        Start-Sleep -Seconds 3
        Start-Server $s
      }
    }
  }
  foreach ($a in $aux) { try { Test-Aux $a } catch { Write-Log "$($a.Name) check failed: $_" } }
  if (Test-Path -LiteralPath $newJar) {
    # Wait until the jar has been copied completely
    try { $f = [IO.File]::Open($newJar, 'Open', 'Read', 'None'); $f.Close() } catch { continue }
    if ((Get-ActiveMatches) -ne 0 -or (Test-PlaytestBusy)) { continue }
    Write-Log 'new jar in the drop folder and no match in progress; swapping'
    foreach ($s in $servers) { Stop-Port $s.Port; if (-not $s.Proc.HasExited) { Stop-Process -Id $s.Proc.Id -Force -ErrorAction SilentlyContinue } }
    Start-Sleep -Seconds 3
    Copy-Item -LiteralPath $jar -Destination (Join-Path $dir 'tbld-server.previous.jar') -Force
    Move-Item -LiteralPath $newJar -Destination $jar -Force
    foreach ($s in $servers) { Start-Server $s }
  }
}

