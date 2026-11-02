$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
Assert-RequiredEnvironment @('DB_ADMIN_USERNAME', 'DB_ADMIN_PASSWORD', 'DB_MIGRATION_USERNAME', 'DB_MIGRATION_PASSWORD', 'DB_USERNAME', 'DB_PASSWORD')
Ensure-SchoolDockerNetwork
Ensure-SchoolDockerVolume 'school-mgt-database-data'

$containerName = 'school-mgt-database'
$existing = docker container ls -aq --filter "name=^$containerName$"
if ($existing) {
    $running = docker container ls -q --filter "name=^$containerName$"
    if ($running) {
        Write-Host 'Database container is already running.'
    } else {
        docker start $containerName | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Could not start the existing database container.' }
        Write-Host 'Started the existing database container.'
    }
    exit 0
}

docker image inspect school-mgt-database:17 *> $null
if ($LASTEXITCODE -ne 0) { throw 'Database image missing. Run docker/build-images.ps1 first.' }

$databaseName = if ([string]::IsNullOrWhiteSpace($env:DB_NAME)) { 'school_db' } else { $env:DB_NAME }
$dockerArgs = @(
    'run', '--detach', '--name', $containerName,
    '--network', 'school-mgt-network', '--network-alias', 'school-mgt-database',
    '--restart', 'unless-stopped',
    '--env', "POSTGRES_DB=$databaseName",
    '--env', "POSTGRES_USER=$env:DB_ADMIN_USERNAME",
    '--env', "POSTGRES_PASSWORD=$env:DB_ADMIN_PASSWORD",
    '--env', 'DB_USERNAME', '--env', 'DB_PASSWORD',
    '--env', 'DB_MIGRATION_USERNAME', '--env', 'DB_MIGRATION_PASSWORD',
    '--mount', 'type=volume,source=school-mgt-database-data,target=/var/lib/postgresql/data'
)
if (-not [string]::IsNullOrWhiteSpace($env:POSTGRES_HOST_PORT)) {
    $dockerArgs += @('--publish', "127.0.0.1:$($env:POSTGRES_HOST_PORT):5432")
}
$dockerArgs += 'school-mgt-database:17'
docker @dockerArgs | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not start the database container.' }
Write-Host "Database container started. Persistent data volume: school-mgt-database-data."
