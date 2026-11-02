$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
Assert-RequiredEnvironment @('DB_USERNAME', 'DB_PASSWORD', 'DB_MIGRATION_USERNAME', 'DB_MIGRATION_PASSWORD')

$containerName = 'school-mgt-database'
$running = docker container ls -q --filter "name=^$containerName$"
if (-not $running) { throw 'Start the existing database container before provisioning roles.' }

$rolesSql = Join-Path $PSScriptRoot 'database/init/roles.sql'
docker cp $rolesSql "${containerName}:/tmp/school-mgt-roles.sql" | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not copy the database role script into the container.' }

$dockerArgs = @(
    'exec', '--user', 'postgres',
    '--env', "DB_USERNAME=$env:DB_USERNAME",
    '--env', "DB_PASSWORD=$env:DB_PASSWORD",
    '--env', "DB_MIGRATION_USERNAME=$env:DB_MIGRATION_USERNAME",
    '--env', "DB_MIGRATION_PASSWORD=$env:DB_MIGRATION_PASSWORD",
    $containerName, 'sh', '-c', 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" --set=ON_ERROR_STOP=1 --set=db_name="$POSTGRES_DB" --set=app_user="$DB_USERNAME" --set=app_password="$DB_PASSWORD" --set=migration_user="$DB_MIGRATION_USERNAME" --set=migration_password="$DB_MIGRATION_PASSWORD" --file=/tmp/school-mgt-roles.sql'
)
docker @dockerArgs | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Database role provisioning failed; check admin rights and database logs.' }
Write-Host 'Database migration/runtime roles and grants are provisioned.'
