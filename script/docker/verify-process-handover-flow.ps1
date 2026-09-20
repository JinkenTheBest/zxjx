$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$composePath = (Resolve-Path (Join-Path $repoRoot 'script\docker\docker-compose.dev.yml')).Path
$baseSchemaPath = (Resolve-Path (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql')).Path
$projectSchemaPath = (Resolve-Path (Join-Path $repoRoot 'db\schema.sql')).Path
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$mysqlContainerName = "zxjx-handover-mysql-$suffix"
$mavenContainerName = "zxjx-handover-maven-$suffix"
$volumeName = "zxjx-handover-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "handover-verify-$suffix"
$waitAttempts = 60
$waitIntervalSeconds = 2

$mysqlContainerCreated = $false
$volumeCreated = $false
$resultCode = 1

function Write-StepExitCode {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [int] $ExitCode
    )

    Write-Host "[verify-process-handover-flow] $Step exit=$ExitCode"
}

try {
    foreach ($requiredPath in @($composePath, $baseSchemaPath, $projectSchemaPath)) {
        if (-not (Test-Path -LiteralPath $requiredPath -PathType Leaf)) {
            throw "Required file not found: $requiredPath"
        }
    }

    & docker volume create $volumeName
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'create isolated MySQL volume' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to create Docker volume $volumeName"
    }
    $volumeCreated = $true

    $dataMount = "type=volume,source=$volumeName,target=/var/lib/mysql"
    $baseSchemaMount = "type=bind,source=$baseSchemaPath,target=/verify/01-base.sql,readonly"
    $projectSchemaMount = "type=bind,source=$projectSchemaPath,target=/verify/02-project.sql,readonly"

    & docker run -d `
        --name $mysqlContainerName `
        --publish '127.0.0.1::3306' `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --mount $dataMount `
        --mount $baseSchemaMount `
        --mount $projectSchemaMount `
        mysql:8.4 `
        --character-set-server=utf8mb4 `
        --collation-server=utf8mb4_unicode_ci
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated MySQL 8.4 container' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $mysqlContainerName"
    }
    $mysqlContainerCreated = $true

    $ready = $false
    $waitExitCode = 1
    $waitOutput = @()
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $previousErrorActionPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            $waitOutput = & docker exec `
                --env "MYSQL_PWD=$rootPassword" `
                $mysqlContainerName `
                mysql -uroot --batch --skip-column-names -e 'SELECT 1;' 2>&1
            $waitExitCode = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $previousErrorActionPreference
        }
        if ($waitExitCode -eq 0) {
            $ready = $true
            break
        }
        Start-Sleep -Seconds $waitIntervalSeconds
    }
    Write-StepExitCode "authenticated SELECT 1 (attempt $attempt/$waitAttempts)" $waitExitCode
    if (-not $ready) {
        $waitOutput | ForEach-Object { Write-Host "[verify-process-handover-flow] mysql: $_" }
        throw "MySQL did not become ready within $($waitAttempts * $waitIntervalSeconds) seconds"
    }

    & docker exec `
        --env "MYSQL_PWD=$rootPassword" `
        $mysqlContainerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/01-base.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import sql/mysql/ruoyi-vue-pro.sql' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Base schema import failed'
    }

    & docker exec `
        --env "MYSQL_PWD=$rootPassword" `
        $mysqlContainerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/02-project.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import db/schema.sql' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Project schema import failed'
    }

    $portOutput = @(& docker port $mysqlContainerName '3306/tcp')
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'resolve isolated MySQL host port' $stepExitCode
    if ($stepExitCode -ne 0 -or $portOutput.Count -eq 0) {
        throw 'Failed to resolve the isolated MySQL host port'
    }
    $hostPort = ($portOutput | Select-Object -First 1) -replace '^.*:', ''
    if ($hostPort -notmatch '^[0-9]+$') {
        throw "Unexpected Docker port output: $($portOutput -join ', ')"
    }

    $jdbcUrl = "jdbc:mysql://host.docker.internal:${hostPort}/${databaseName}?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true"
    & docker compose `
        -f $composePath `
        --profile tools `
        run --rm -T `
        --name $mavenContainerName `
        --env "HANDOVER_JDBC_URL=$jdbcUrl" `
        --env 'HANDOVER_DB_USERNAME=root' `
        --env "HANDOVER_DB_PASSWORD=$rootPassword" `
        maven `
        mvn -q -o `
        -pl 'yudao-module-project/yudao-module-project-api,yudao-module-project/yudao-module-project-biz' `
        '-Dtest=ProjectProcessHandoverMySqlIT,ProjectProcessTopologyMySqlIT' `
        '-Dsurefire.failIfNoSpecifiedTests=false' `
        test
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'run process handover and topology MySQL integration tests' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Real MySQL process-handover/topology integration tests failed'
    }

    $resultCode = 0
    Write-Host '[verify-process-handover-flow] isolated real MySQL verification passed'
} catch {
    Write-Host "[verify-process-handover-flow] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    $mavenContainerIds = @(& docker ps -aq --filter "name=^/$mavenContainerName$")
    $scanExitCode = $LASTEXITCODE
    Write-StepExitCode 'scan unique Maven container' $scanExitCode
    if ($scanExitCode -ne 0) {
        $resultCode = 1
    } elseif ($mavenContainerIds.Count -gt 0) {
        & docker rm -f $mavenContainerName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove unique Maven container' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }

    if ($mysqlContainerCreated) {
        & docker rm -f $mysqlContainerName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated MySQL container' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }
    if ($volumeCreated) {
        & docker volume rm -f $volumeName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated MySQL volume' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }
}

exit $resultCode
