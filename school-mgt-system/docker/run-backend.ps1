$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
Assert-RequiredEnvironment @('DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET_KEY', 'PAYSTACK_SECRET_KEY', 'PAYSTACK_PUBLIC_KEY')
if ($env:JWT_SECRET_KEY.Length -lt 32) { throw 'JWT_SECRET_KEY must contain at least 32 characters.' }

Ensure-SchoolDockerNetwork
Ensure-SchoolDockerVolume 'school-mgt-backend-data'
$databaseContainer = docker container ls -q --filter 'name=^school-mgt-database$'
if (-not $databaseContainer) { throw 'Database is not running. Start it with docker/run-database.ps1 first.' }

$health = ''
for ($attempt = 0; $attempt -lt 60; $attempt++) {
    $health = docker inspect --format '{{.State.Health.Status}}' school-mgt-database 2>$null
    if ($health -eq 'healthy') { break }
    Start-Sleep -Seconds 2
}
if ($health -ne 'healthy') { throw 'Database did not become healthy within 120 seconds.' }

docker image inspect school-mgt-backend:latest *> $null
if ($LASTEXITCODE -ne 0) { throw 'Backend image missing. Run docker/build-images.ps1 first.' }

$databaseName = if ([string]::IsNullOrWhiteSpace($env:DB_NAME)) { 'school_db' } else { $env:DB_NAME }
$migrationArgs = @(
    'run', '--rm', '--network', 'school-mgt-network',
    '--env', 'SPRING_PROFILES_ACTIVE=migrate',
    '--env', 'SPRING_MAIN_WEB_APPLICATION_TYPE=none',
    '--env', "DB_URL=jdbc:postgresql://school-mgt-database:5432/$databaseName",
    '--env', 'DB_MIGRATION_USERNAME', '--env', 'DB_MIGRATION_PASSWORD',
    'school-mgt-backend:latest'
)
docker @migrationArgs | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Flyway migration failed. Backend was not started.' }

$hostPort = if ([string]::IsNullOrWhiteSpace($env:BACKEND_HOST_PORT)) { '8080' } else { $env:BACKEND_HOST_PORT }
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$containerName = 'school-mgt-backend'
$existing = docker container ls -aq --filter "name=^$containerName$"
if ($existing) {
    docker rm -f $containerName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not replace the previous backend container.' }
}

$dockerArgs = @(
    'run', '--detach', '--name', $containerName,
    '--network', 'school-mgt-network', '--restart', 'unless-stopped',
    '--publish', "127.0.0.1:${hostPort}:8080",
    '--env', 'SPRING_PROFILES_ACTIVE=prod',
    '--env', 'MANAGEMENT_PORT=9090',
    '--env', "DB_URL=jdbc:postgresql://school-mgt-database:5432/$databaseName",
    '--env', 'DB_USERNAME', '--env', 'DB_PASSWORD', '--env', 'JWT_SECRET_KEY',
    '--env', 'LOG_PATH=/app/storage/logs',
    '--mount', 'type=volume,source=school-mgt-backend-data,target=/app/storage',
    'school-mgt-backend:latest'
)
$forwardedEnvironment = @(
    'JWT_EXPIRATION_MINUTES', 'PAYSTACK_SECRET_KEY', 'PAYSTACK_PUBLIC_KEY',
    'SUBSCRIPTION_PAYMENT_PROVIDER', 'SUBSCRIPTION_PAYMENT_CURRENCY',
    'SUBSCRIPTION_ENFORCE_PLAN_RESOURCES', 'SUBSCRIPTION_EXPIRY_ENABLED',
    'SUBSCRIPTION_EXPIRY_CRON', 'SUBSCRIPTION_PAYSTACK_SECRET_KEY',
    'SUBSCRIPTION_PAYSTACK_WEBHOOK_SECRET', 'SUBSCRIPTION_PAYSTACK_INITIALIZE_URL',
    'SUBSCRIPTION_PAYSTACK_VERIFY_URL', 'SUBSCRIPTION_PAYMENT_CALLBACK_URL',
    'SUBSCRIPTION_PAYMENT_RETURN_URL',
    'PORTAL_BASE_URL', 'API_BASE_URL', 'EMAIL_ADDRESS', 'EMAIL_REPLY_TO_ADDRESS', 'API_VERSION',
    'RATELIMITER_ENABLED', 'RATELIMITER_LIMIT', 'RATELIMITER_DURATION',
    'SMTP_HOST', 'SMTP_PORT', 'SMTP_USERNAME', 'SMTP_PASSWORD', 'SMTP_AUTH',
    'SMTP_STARTTLS_ENABLE', 'SMTP_SSL_ENABLE', 'NOTIFICATION_ACTIVE_PROVIDER',
    'TERMII_API_BASE_URL', 'TERMII_API_KEY', 'TERMII_API_SENDER_ID', 'TERMII_API_WHATSAPP_CHANNEL',
    'SENDCHAMP_API_BASE_URL', 'SENDCHAMP_API_KEY', 'SENDCHAMP_API_SENDER_ID',
    'TWILIO_API_BASE_URL', 'TWILIO_API_ACCOUNT_SID', 'TWILIO_API_AUTH_TOKEN',
    'TWILIO_API_SMS_SENDER_ID', 'TWILIO_API_WHATSAPP_SENDER_ID',
    'AFRICASTALKING_API_BASE_URL', 'AFRICASTALKING_API_USERNAME',
    'AFRICASTALKING_API_KEY', 'AFRICASTALKING_API_SMS_SENDER_ID'
)
foreach ($name in $forwardedEnvironment) {
    if (-not [string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
        $dockerArgs += @('--env', $name)
    }
}
docker @dockerArgs | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not start the backend container.' }
Write-Host "Backend container started on host port $hostPort. Persistent log volume: school-mgt-backend-data."
