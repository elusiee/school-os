$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
Ensure-SchoolDockerNetwork

$containerName = 'school-mgt-node-exporter'
$existing = docker container ls -aq --filter "name=^$containerName$"
if ($existing) {
    docker rm -f $containerName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not replace the previous Node Exporter container.' }
}

docker run --detach --name $containerName `
    --network school-mgt-network --pid host --restart unless-stopped `
    --mount 'type=bind,source=/,target=/host,readonly,bind-propagation=rslave' `
    prom/node-exporter:v1.12.1 --path.rootfs=/host
if ($LASTEXITCODE -ne 0) { throw 'Could not start Node Exporter. This collector requires a Linux Docker host.' }
Write-Host 'Node Exporter started; Prometheus can scrape Linux host metrics over the Docker network.'
