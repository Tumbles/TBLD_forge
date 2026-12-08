# Supervisor for the TBLD playtest game server on this PC (port 8091), so a reboot brings it back.
# Run it once:  powershell -ExecutionPolicy Bypass -File tbld-e2e\supervisor.ps1
# That registers a per-user scheduled task that starts the supervisor at every logon, and starts it now.
#
# What it does
#  - Keeps the server running (restarts a crashed one), hidden, from the jar C:\Users\Tumbles\tools\tbld-online\tbld-server.jar.
#  - Deploy = copy a new jar to C:\Users\Tumbles\tools\tbld-online\drop\tbld-server.new.jar. When nobody is connected to 8091,
#    the old jar becomes tbld-server.previous.jar, the new one takes its place and the server restarts.
#    (The live site runs its own game server on the VPS; this one is only the playtest table.)
# Log: C:\Users\Tumbles\tools\tbld-online\supervisor.log
param([switch]$Run)
$ErrorActionPreference = 'Stop'
trap { try { Add-Content -LiteralPath 'C:\Users\Tumbles\tools\tbld-online\supervisor.log' -Value (('{0:s} supervisor error: {1} at line {2}' -f (Get-Date), $_, $_.InvocationInfo.ScriptLineNumber)) } catch {}; continue }
$repo = Split-Path -Parent $PSScriptRoot
$dir = 'C:\Users\Tumbles\tools\tbld-online'
$drop = Join-Path $dir 'drop'
$jar = Join-Path $dir 'tbld-server.jar'
$java = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot\bin\java.exe'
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

$servers = @(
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

function Test-PlaytestBusy {
  [bool](Get-NetTCPConnection -LocalPort 8091 -State Established -ErrorAction SilentlyContinue)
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
  if (Test-Path -LiteralPath $newJar) {
    # Wait until the jar has been copied completely
    try { $f = [IO.File]::Open($newJar, 'Open', 'Read', 'None'); $f.Close() } catch { continue }
    if (Test-PlaytestBusy) { continue }
    Write-Log 'new jar in the drop folder and nobody on the playtest table; swapping'
    foreach ($s in $servers) { Stop-Port $s.Port; if (-not $s.Proc.HasExited) { Stop-Process -Id $s.Proc.Id -Force -ErrorAction SilentlyContinue } }
    Start-Sleep -Seconds 3
    Copy-Item -LiteralPath $jar -Destination (Join-Path $dir 'tbld-server.previous.jar') -Force
    Move-Item -LiteralPath $newJar -Destination $jar -Force
    foreach ($s in $servers) { Start-Server $s }
  }
}

