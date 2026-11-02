[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Container })]
    [string] $PatchRoot,

    [string] $RepositoryRoot = (Split-Path -Parent $PSScriptRoot),
    [string] $BackupRoot = (Join-Path (Split-Path -Parent $PSScriptRoot) '.ci-cd-patch-backups')
)

$ErrorActionPreference = 'Stop'
$files = @(
    '.github\workflows\security.yml',
    '.github\workflows\deploy.yml',
    '.github\workflows\deploy-production.yml',
    'CI-CD-DEPLOYMENT.md',
    'DEPLOYMENT-HELP.md'
)

$resolvedRepository = (Resolve-Path -LiteralPath $RepositoryRoot).Path
$resolvedPatch = (Resolve-Path -LiteralPath $PatchRoot).Path
$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backup = Join-Path $BackupRoot $timestamp
New-Item -ItemType Directory -Path $backup -Force | Out-Null

foreach ($relative in $files) {
    $source = Join-Path $resolvedPatch $relative
    $destination = Join-Path $resolvedRepository $relative
    if (-not (Test-Path -LiteralPath $source -PathType Leaf)) {
        throw "Patch file is missing: $source"
    }
    if (-not (Test-Path -LiteralPath $destination -PathType Leaf)) {
        throw "Expected original file is missing: $destination"
    }
}

foreach ($relative in $files) {
    $source = Join-Path $resolvedPatch $relative
    $destination = Join-Path $resolvedRepository $relative
    $backupFile = Join-Path $backup $relative
    New-Item -ItemType Directory -Path (Split-Path -Parent $backupFile) -Force | Out-Null
    Copy-Item -LiteralPath $destination -Destination $backupFile
    if ($PSCmdlet.ShouldProcess($destination, 'Install CI/CD patch')) {
        Copy-Item -LiteralPath $source -Destination $destination -Force
    }
    Write-Output "Changed: $relative"
}

Write-Output "Backup: $backup"
Write-Output 'No network connection or deployment was performed.'
Write-Output "Rollback: copy the backed-up files from '$backup' over the installed files."
