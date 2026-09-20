[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$environmentRoot = Split-Path -Parent $PSScriptRoot
$composePath = Join-Path $environmentRoot 'compose.yaml'
$runner = Join-Path $environmentRoot 'Invoke-O13Environment.ps1'
$runId = 'cleanup-real-' + [guid]::NewGuid().ToString('N').Substring(0, 12)
$projectName = "zxjx-o13-$runId"
$webRoot = Join-Path ([System.IO.Path]::GetTempPath()) "zxjx-o13-web-$runId"
$evidenceRoot = Join-Path ([System.IO.Path]::GetTempPath()) (
    'zxjx-o13-cleanup-real-' + [guid]::NewGuid().ToString('N'))
$saved = @{}
foreach ($name in @('O13_RUN_ID', 'COMPOSE_PROJECT_NAME', 'O13_MYSQL_ROOT_PASSWORD', 'O13_PGVECTOR_PASSWORD', 'O13_WEB_ROOT')) {
    $saved[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

function Assert-EmptyDockerList {
    param([Parameter(Mandatory)] [string] $ResourceType, [Parameter(Mandatory)] [string[]] $Arguments)
    $values = @(& docker @Arguments)
    if ($LASTEXITCODE -ne 0) { throw "Post-cleanup $ResourceType query failed." }
    $values = @($values | Where-Object { -not [string]::IsNullOrWhiteSpace("$_") })
    if ($values.Count -ne 0) { throw "Post-cleanup $ResourceType resources remain: $($values -join ',')" }
}

try {
    $env:O13_RUN_ID = $runId
    $env:COMPOSE_PROJECT_NAME = $projectName
    $env:O13_MYSQL_ROOT_PASSWORD = 'o13-cleanup-integration-mysql'
    $env:O13_PGVECTOR_PASSWORD = 'o13-cleanup-integration-pgvector'
    $env:O13_WEB_ROOT = $webRoot
    New-Item -ItemType Directory -Path (Join-Path $webRoot 'admin'), (Join-Path $webRoot 'm') -Force | Out-Null
    $composeArgs = @('compose', '--project-name', $projectName, '-f', $composePath)
    & docker @composeArgs up -d --pull never mysql redis pgvector
    if ($LASTEXITCODE -ne 0) { throw 'Failed to start real cleanup simulation resources.' }

    & $runner -Action Down -RunId $runId -EvidenceRoot $evidenceRoot
    $directory = Join-Path $evidenceRoot $runId
    $absence = Get-Content -LiteralPath (Join-Path $directory 'cleanup-absence.json') -Raw | ConvertFrom-Json
    if ($absence.containerCount -ne 0 -or $absence.volumeCount -ne 0 -or $absence.networkCount -ne 0) {
        throw 'Runner cleanup absence evidence is not zero.'
    }
    foreach ($required in @('cleanup-down.txt', 'cleanup-absence.json', 'SHA256SUMS')) {
        if (-not (Test-Path -LiteralPath (Join-Path $directory $required) -PathType Leaf)) {
            throw "Missing real cleanup evidence file: $required"
        }
    }

    Assert-EmptyDockerList container @('ps', '-a', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.ID}}')
    Assert-EmptyDockerList volume @('volume', 'ls', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.Name}}')
    Assert-EmptyDockerList network @('network', 'ls', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.Name}}')
    Write-Host "Real cleanup integration passed: project=$projectName containers=0 volumes=0 networks=0"
}
finally {
    & docker compose --project-name $projectName -f $composePath down --volumes *> $null
    Remove-Item -LiteralPath $evidenceRoot -Recurse -Force -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $webRoot -Recurse -Force -ErrorAction SilentlyContinue
    foreach ($name in $saved.Keys) {
        [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process')
    }
}
