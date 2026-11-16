$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Ensure-SchoolDockerNetwork
Write-Host 'Docker network school-mgt-network is ready.'
