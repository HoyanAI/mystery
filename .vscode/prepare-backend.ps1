param([switch]$InspectOnly)

$ErrorActionPreference = 'Stop'

function Get-ArchiveSha256([string]$LiteralPath) {
    $stream = [System.IO.File]::OpenRead($LiteralPath)
    $algorithm = [System.Security.Cryptography.SHA256]::Create()
    try {
        return [System.BitConverter]::ToString($algorithm.ComputeHash($stream)).Replace('-', '')
    } finally {
        $algorithm.Dispose()
        $stream.Dispose()
    }
}

$workspace = Split-Path -Parent $PSScriptRoot
$source = Join-Path $workspace 'sparkone-admin\target\sparkone-admin-vscode.jar'
$runtime = Join-Path $workspace 'sparkone-admin\target\sparkone-admin-vscode-mps-run.jar'

# Restart only a Java process that this workspace's startup log identifies as SparkOne.
$listenerLines = @(netstat -ano -p tcp | Select-String '^\s*TCP\s+\S+:8084\s+\S+\s+LISTENING\s+(\d+)\s*$')
$listenerIds = @($listenerLines | ForEach-Object { [int]$_.Matches[0].Groups[1].Value } | Sort-Object -Unique)
if ($listenerIds.Count -gt 1) {
    throw 'Port 8084 has multiple listeners; cannot identify the backend safely.'
}
if ($listenerIds.Count -eq 1) {
    $backendProcessId = $listenerIds[0]
    $backendProcess = Get-Process -Id $backendProcessId -ErrorAction Stop
    if ($backendProcess.ProcessName -notin @('java', 'javaw')) {
        throw 'Port 8084 is occupied by a non-Java process.'
    }
    $logFile = Join-Path $workspace 'logs\sys-console.log'
    if (-not (Test-Path -LiteralPath $logFile)) {
        throw 'Port 8084 is occupied, but the SparkOne startup log is missing.'
    }
    $startupPattern = '^([0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}).*Starting DromaraApplication.*PID ' + $backendProcessId + ' \((.+?) started by '
    $startup = Get-Content -LiteralPath $logFile | Select-String -Pattern $startupPattern | Select-Object -Last 1
    if ($null -eq $startup) {
        throw 'Port 8084 is occupied by a Java process not identified in this workspace log.'
    }
    $startedAt = [datetime]::ParseExact($startup.Matches[0].Groups[1].Value, 'yyyy-MM-dd HH:mm:ss', $null)
    $launchedFrom = [System.IO.Path]::GetFullPath($startup.Matches[0].Groups[2].Value)
    $targetDir = [System.IO.Path]::GetFullPath((Join-Path $workspace 'sparkone-admin\target'))
    if (-not $launchedFrom.StartsWith($targetDir + [System.IO.Path]::DirectorySeparatorChar, [System.StringComparison]::OrdinalIgnoreCase) -or
        [Math]::Abs(($backendProcess.StartTime - $startedAt).TotalSeconds) -gt 180) {
        throw 'Port 8084 belongs to a Java process that cannot be verified as this SparkOne backend.'
    }
    if ($InspectOnly) {
        Write-Output "Verified SparkOne backend on port 8084: process $backendProcessId"
        exit 0
    }
} elseif ($InspectOnly) {
    Write-Output 'Port 8084 is available'
    exit 0
}

Push-Location $workspace
try {
    & mvn -q -pl sparkone-admin -am -P vscode '-Dmaven.test.skip=true' install
    if ($LASTEXITCODE -ne 0) {
        throw 'Maven backend build and local dependency install failed'
    }
} finally {
    Pop-Location
}

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::OpenRead($source)
try {
    if ($null -eq $archive.GetEntry('org/springframework/boot/loader/launch/JarLauncher.class')) {
        throw 'Incomplete backend JAR: Spring Boot launcher is missing'
    }
    $required = @(
        @{ Jar = '^BOOT-INF/lib/logback-classic-[^/]+\.jar$'; Class = 'ch/qos/logback/classic/spi/ThrowableProxy.class' },
        @{ Jar = '^BOOT-INF/lib/logback-core-[^/]+\.jar$'; Class = 'ch/qos/logback/core/util/InterruptUtil.class' }
    )
    foreach ($item in $required) {
        $entry = $archive.Entries | Where-Object FullName -Match $item.Jar | Select-Object -First 1
        if ($null -eq $entry) {
            throw "Incomplete backend JAR: dependency $($item.Jar) is missing"
        }
        $stream = $entry.Open()
        $memory = New-Object System.IO.MemoryStream
        try {
            $stream.CopyTo($memory)
            $memory.Position = 0
            $dependency = New-Object System.IO.Compression.ZipArchive($memory, [System.IO.Compression.ZipArchiveMode]::Read, $true)
            try {
                if ($null -eq $dependency.GetEntry($item.Class)) {
                    throw "Incomplete backend JAR: $($item.Class) is missing"
                }
            } finally {
                $dependency.Dispose()
            }
        } finally {
            $stream.Dispose()
            $memory.Dispose()
        }
    }
} finally {
    $archive.Dispose()
}

$currentListener = @(netstat -ano -p tcp | Select-String '^\s*TCP\s+\S+:8084\s+\S+\s+LISTENING\s+(\d+)\s*$' |
    ForEach-Object { [int]$_.Matches[0].Groups[1].Value } | Sort-Object -Unique)
if ($currentListener.Count -ne $listenerIds.Count -or
    ($currentListener.Count -eq 1 -and $currentListener[0] -ne $backendProcessId)) {
    throw 'Port 8084 listener changed during the build; restart was cancelled.'
}
if ($listenerIds.Count -eq 1) {
    # Build and verify the replacement before stopping the currently running backend.
    if ((Get-Process -Id $backendProcessId -ErrorAction Stop).StartTime -ne $backendProcess.StartTime) {
        throw 'Backend process changed during the build; restart was cancelled.'
    }
    Write-Output "Restarting SparkOne backend process $backendProcessId"
    Stop-Process -Id $backendProcessId -Force
    for ($attempt = 0; $attempt -lt 40; $attempt++) {
        if (-not (netstat -ano -p tcp | Select-String '^\s*TCP\s+\S+:8084\s+\S+\s+LISTENING\s+')) {
            break
        }
        Start-Sleep -Milliseconds 500
    }
    if (netstat -ano -p tcp | Select-String '^\s*TCP\s+\S+:8084\s+\S+\s+LISTENING\s+') {
        throw 'Port 8084 remained occupied after stopping the previous SparkOne backend.'
    }
}

foreach ($jar in @($source, $runtime)) {
    try {
        $handle = [System.IO.File]::Open($jar, 'Open', 'ReadWrite', 'None')
        $handle.Dispose()
    } catch {
        throw 'A backend JAR is in use. Stop the current backend in VS Code before launching it again.'
    }
}

Copy-Item -LiteralPath $source -Destination $runtime -Force
if ((Get-ArchiveSha256 -LiteralPath $source) -ne (Get-ArchiveSha256 -LiteralPath $runtime)) {
    throw 'Backend runtime JAR copy failed integrity check'
}
Write-Output 'Backend runtime JAR prepared'
