$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$baseSchemaPath = (Resolve-Path (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql')).Path
$projectSchemaPath = (Resolve-Path (Join-Path $repoRoot 'db\schema.sql')).Path
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-schema-verify-$suffix"
$volumeName = "zxjx-schema-verify-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "schema-verify-$suffix"
$waitAttempts = 60
$waitIntervalSeconds = 2

$containerCreated = $false
$volumeCreated = $false
$resultCode = 1

function Write-StepExitCode {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [int] $ExitCode
    )

    Write-Host "[verify-project-schema] $Step exit=$ExitCode"
}

try {
    if (-not (Test-Path -LiteralPath $baseSchemaPath -PathType Leaf)) {
        throw "Base schema not found: $baseSchemaPath"
    }
    if (-not (Test-Path -LiteralPath $projectSchemaPath -PathType Leaf)) {
        throw "Project schema not found: $projectSchemaPath"
    }

    & docker volume create $volumeName
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'create volume' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to create Docker volume $volumeName"
    }
    $volumeCreated = $true

    $dataMount = "type=volume,source=$volumeName,target=/var/lib/mysql"
    $baseSchemaMount = "type=bind,source=$baseSchemaPath,target=/verify/01-base.sql,readonly"
    $projectSchemaMount = "type=bind,source=$projectSchemaPath,target=/verify/02-project.sql,readonly"

    & docker run -d `
        --name $containerName `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --mount $dataMount `
        --mount $baseSchemaMount `
        --mount $projectSchemaMount `
        mysql:8.4 `
        --character-set-server=utf8mb4 `
        --collation-server=utf8mb4_unicode_ci
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start MySQL 8.4 container' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $containerName"
    }
    $containerCreated = $true

    $ready = $false
    $waitExitCode = 1
    $waitOutput = @()
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $waitOutput = & docker exec `
            --env "MYSQL_PWD=$rootPassword" `
            $containerName `
            mysql -uroot --batch --skip-column-names -e 'SELECT 1;' 2>&1
        $waitExitCode = $LASTEXITCODE
        if ($waitExitCode -eq 0) {
            $ready = $true
            break
        }
        Start-Sleep -Seconds $waitIntervalSeconds
    }
    Write-StepExitCode "authenticated SELECT 1 (attempt $attempt/$waitAttempts)" $waitExitCode
    if (-not $ready) {
        $waitOutput | ForEach-Object { Write-Host "[verify-project-schema] mysql: $_" }
        throw "MySQL did not become ready within $($waitAttempts * $waitIntervalSeconds) seconds"
    }

    & docker exec `
        --env "MYSQL_PWD=$rootPassword" `
        $containerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/01-base.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import sql/mysql/ruoyi-vue-pro.sql' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Base schema import failed'
    }

    & docker exec `
        --env "MYSQL_PWD=$rootPassword" `
        $containerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/02-project.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import db/schema.sql' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Project schema import failed'
    }

    $resultCode = 0
    Write-Host '[verify-project-schema] isolated schema verification passed'
} catch {
    Write-Host "[verify-project-schema] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($containerCreated) {
        & docker rm -f $containerName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove container' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }
    if ($volumeCreated) {
        & docker volume rm -f $volumeName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove volume' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }
}

exit $resultCode
