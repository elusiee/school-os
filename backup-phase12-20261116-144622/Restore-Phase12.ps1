# Puts the project back the way it was before Install-Phase12.ps1 ran.
param([string]$ProjectPath = 'D:\Projects\IntelliJ\school-os\school-os-frontend')
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$m = Get-Content (Join-Path $here 'manifest.json') -Raw | ConvertFrom-Json
foreach ($f in $m.created) { $p = Join-Path $ProjectPath $f; if (Test-Path -LiteralPath $p) { Remove-Item -LiteralPath $p -Force } }
Copy-Item -Path (Join-Path $here 'fe\*') -Destination $ProjectPath -Recurse -Force
Write-Host "Restored $ProjectPath from $here" -ForegroundColor Green
