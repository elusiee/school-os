[CmdletBinding()]
param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$RemainingArgs
)

$ErrorActionPreference = 'Stop'
$scriptDir = $PSScriptRoot
Set-Location $scriptDir

function Resolve-Python {
    foreach ($candidate in @('python', 'py')) {
        $command = Get-Command $candidate -ErrorAction SilentlyContinue
        if ($command) {
            return $command.Source
        }
    }
    throw "Python 3 is required but was not found on PATH. Install it from https://www.python.org/downloads/ and re-run."
}

$python = Resolve-Python

if (-not $RemainingArgs -or $RemainingArgs.Count -eq 0) {
    $RemainingArgs = @('scan')
}

$command = $RemainingArgs[0]
if ($command -notin @('discover', 'doctor', 'scan', '--help', '-h')) {
    throw "First argument must be 'discover', 'doctor' or 'scan'. Example: .\run-scan.ps1 doctor"
}

$config = Join-Path $scriptDir 'zap-scan.config.json'
$example = Join-Path $scriptDir 'zap-scan.config.example.json'

if ($command -in @('scan', 'doctor') -and -not (Test-Path $config)) {
    Copy-Item $example $config
    Write-Host 'Created zap-scan.config.json from the example.' -ForegroundColor Yellow
    Write-Host 'Edit it and set tenant.password (plus admin.password if you enable admin scanning), then re-run.' -ForegroundColor Yellow
    if ($command -eq 'scan') {
        exit 1
    }
}

& $python (Join-Path $scriptDir 'zap_scan.py') @RemainingArgs
exit $LASTEXITCODE
