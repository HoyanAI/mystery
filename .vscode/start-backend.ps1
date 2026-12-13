$ErrorActionPreference = 'Stop'

$workspace = Split-Path -Parent $PSScriptRoot
& (Join-Path $PSScriptRoot 'prepare-backend.ps1')
& 'E:\Java21\bin\java.exe' -jar (Join-Path $workspace 'sparkone-admin\target\sparkone-admin-vscode-mps-run.jar')
exit $LASTEXITCODE
