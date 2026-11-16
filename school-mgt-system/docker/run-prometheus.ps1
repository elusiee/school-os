$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
Ensure-SchoolDockerNetwork
Ensure-SchoolDockerVolume 'school-mgt-prometheus-data'

$backend = docker container ls -q --filter 'name=^school-mgt-backend$'
if (-not $backend) { throw 'Backend is not running. Start it with docker/run-backend.ps1 first.' }

$containerName = 'school-mgt-prometheus'
$existing = docker container ls -aq --filter "name=^$containerName$"
if ($existing) {
    docker rm -f $containerName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not replace the previous Prometheus container.' }
}

$configPath = (Resolve-Path (Join-Path $PSScriptRoot 'prometheus/prometheus.yml')).Path
docker run --detach --name $containerName `
    --network school-mgt-network --restart unless-stopped `
    --mount "type=bind,source=$configPath,target=/etc/prometheus/prometheus.yml,readonly" `
    --mount 'type=volume,source=school-mgt-prometheus-data,target=/prometheus' `
    prom/prometheus:v3.14.0 --config.file=/etc/prometheus/prometheus.yml --storage.tsdb.path=/prometheus
if ($LASTEXITCODE -ne 0) { throw 'Could not start Prometheus.' }
Write-Host 'Prometheus started on the Docker network. Grafana will query it at http://school-mgt-prometheus:9090.'
