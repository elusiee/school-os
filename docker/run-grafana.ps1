$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
Assert-RequiredEnvironment @('GRAFANA_ADMIN_USER', 'GRAFANA_ADMIN_PASSWORD')
Ensure-SchoolDockerNetwork
Ensure-SchoolDockerVolume 'school-mgt-grafana-data'

$prometheus = docker container ls -q --filter 'name=^school-mgt-prometheus$'
if (-not $prometheus) { throw 'Prometheus is not running. Start it with docker/run-prometheus.ps1 first.' }

$containerName = 'school-mgt-grafana'
$existing = docker container ls -aq --filter "name=^$containerName$"
if ($existing) {
    docker rm -f $containerName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not replace the previous Grafana container.' }
}

$hostPort = if ([string]::IsNullOrWhiteSpace($env:GRAFANA_HOST_PORT)) { '3000' } else { $env:GRAFANA_HOST_PORT }
$provisioningPath = (Resolve-Path (Join-Path $PSScriptRoot 'grafana/provisioning')).Path
$dashboardsPath = (Resolve-Path (Join-Path $PSScriptRoot 'grafana/dashboards')).Path
docker run --detach --name $containerName `
    --network school-mgt-network --restart unless-stopped `
    --publish "127.0.0.1:${hostPort}:3000" `
    --env "GF_SECURITY_ADMIN_USER=$env:GRAFANA_ADMIN_USER" `
    --env "GF_SECURITY_ADMIN_PASSWORD=$env:GRAFANA_ADMIN_PASSWORD" `
    --mount 'type=volume,source=school-mgt-grafana-data,target=/var/lib/grafana' `
    --mount "type=bind,source=$provisioningPath,target=/etc/grafana/provisioning,readonly" `
    --mount "type=bind,source=$dashboardsPath,target=/var/lib/grafana/dashboards,readonly" `
    grafana/grafana:13.2.3
if ($LASTEXITCODE -ne 0) { throw 'Could not start Grafana.' }
Write-Host "Grafana started at http://localhost:$hostPort. Sign in with GRAFANA_ADMIN_USER from .env."
