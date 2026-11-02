function Import-ProjectEnvironment {
    $projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
    $envPath = Join-Path $projectRoot '.env'
    if (-not (Test-Path -LiteralPath $envPath)) {
        throw 'Missing .env. Copy .env.docker.example to .env and set the required values.'
    }

    foreach ($line in Get-Content -LiteralPath $envPath) {
        $trimmed = $line.Trim()
        if (-not $trimmed -or $trimmed.StartsWith('#')) { continue }
        $separator = $trimmed.IndexOf('=')
        if ($separator -lt 1) { continue }
        $name = $trimmed.Substring(0, $separator).Trim()
        $value = $trimmed.Substring($separator + 1).Trim()
        if ($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'")))) {
            $value = $value.Substring(1, $value.Length - 2)
        }
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
    }
}

function Assert-RequiredEnvironment([string[]] $names) {
    foreach ($name in $names) {
        if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
            throw "Required environment variable '$name' is missing from .env."
        }
    }
}

function Ensure-SchoolDockerNetwork {
    $networkName = 'school-mgt-network'
    docker network inspect $networkName *> $null
    if ($LASTEXITCODE -ne 0) {
        docker network create $networkName | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Could not create the Docker application network.' }
    }
}

function Ensure-SchoolDockerVolume([string] $volumeName) {
    docker volume inspect $volumeName *> $null
    if ($LASTEXITCODE -ne 0) {
        docker volume create $volumeName | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "Could not create Docker volume '$volumeName'." }
    }
}
