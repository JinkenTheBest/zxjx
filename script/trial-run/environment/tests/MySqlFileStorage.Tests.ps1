[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$environmentRoot = Split-Path -Parent $PSScriptRoot
$composePath = Join-Path $environmentRoot 'compose.yaml'
$initializerPath = Join-Path $environmentRoot 'sql/04-o13-file-storage.sql'
$runId = 'mysql-storage-' + [guid]::NewGuid().ToString('N').Substring(0, 12)
$projectName = "zxjx-o13-$runId"
$webRoot = Join-Path ([System.IO.Path]::GetTempPath()) "zxjx-o13-web-$runId"

if (-not (Test-Path -LiteralPath $initializerPath -PathType Leaf)) {
    throw 'Missing isolated file-storage initializer.'
}

$saved = @{}
foreach ($name in @('O13_RUN_ID', 'COMPOSE_PROJECT_NAME', 'O13_MYSQL_ROOT_PASSWORD', 'O13_PGVECTOR_PASSWORD', 'O13_WEB_ROOT')) {
    $saved[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

try {
    $env:O13_RUN_ID = $runId
    $env:COMPOSE_PROJECT_NAME = $projectName
    $env:O13_MYSQL_ROOT_PASSWORD = 'o13-mysql-storage-test'
    $env:O13_PGVECTOR_PASSWORD = 'o13-pgvector-unused-test'
    $env:O13_WEB_ROOT = $webRoot
    New-Item -ItemType Directory -Path (Join-Path $webRoot 'admin'), (Join-Path $webRoot 'm') -Force | Out-Null
    $composeArgs = @('compose', '--project-name', $projectName, '-f', $composePath)

    & docker @composeArgs up -d --pull never mysql
    if ($LASTEXITCODE -ne 0) { throw 'Failed to start isolated MySQL.' }

    $deadline = [DateTime]::UtcNow.AddMinutes(4)
    do {
        Start-Sleep -Seconds 2
        $health = (& docker @composeArgs ps mysql --format json | ConvertFrom-Json).Health
    } until ($health -eq 'healthy' -or [DateTime]::UtcNow -ge $deadline)
    if ($health -ne 'healthy') { throw "Isolated MySQL did not become healthy; health=$health" }

    $query = @'
SELECT CONCAT(
  SUM(CASE WHEN deleted = b'0' AND master = b'1' THEN 1 ELSE 0 END), '|',
  SUM(CASE WHEN id = 4 AND deleted = b'0' AND master = b'1' AND storage = 1 THEN 1 ELSE 0 END), '|',
  MAX(CASE WHEN id = 4 THEN JSON_UNQUOTE(JSON_EXTRACT(config, '$.domain')) ELSE NULL END)
)
FROM infra_file_config;
'@
    $actual = (& docker @composeArgs exec -T mysql mysql --batch --skip-column-names `
        --user=root --password=$env:O13_MYSQL_ROOT_PASSWORD --database=ruoyi-vue-pro `
        --execute=$query 2>$null).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Failed to query isolated file-storage configuration.' }
    if ($actual -ne '1|1|http://127.0.0.1:49080') {
        throw "Unexpected isolated file-storage configuration: $actual"
    }

    & docker @composeArgs run --rm --no-deps mysql-schema-verifier
    if ($LASTEXITCODE -ne 0) { throw 'MySQL schema verifier rejected isolated file storage.' }
    Write-Host 'MySQL isolated file-storage test passed: uniqueMaster=1 databaseMaster=1 domain=http://127.0.0.1:49080'
}
finally {
    & docker compose --project-name $projectName -f $composePath down --volumes *> $null
    Remove-Item -LiteralPath $webRoot -Recurse -Force -ErrorAction SilentlyContinue
    foreach ($name in $saved.Keys) {
        [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process')
    }
}
