$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

docker build -f (Join-Path $PSScriptRoot 'backend/Dockerfile') -t school-mgt-backend:latest $projectRoot
if ($LASTEXITCODE -ne 0) { throw 'Backend image build failed.' }

docker build --build-arg POSTGRES_VERSION=17-alpine -f (Join-Path $PSScriptRoot 'database/Dockerfile') -t school-mgt-database:17 $PSScriptRoot
if ($LASTEXITCODE -ne 0) { throw 'Database image build failed.' }

Write-Host 'Built school-mgt-backend:latest and school-mgt-database:17.'
