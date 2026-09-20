$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$composePath = (Resolve-Path (Join-Path $repoRoot 'script\docker\docker-compose.dev.yml')).Path
$baseSchemaPath = (Resolve-Path (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql')).Path
$projectSchemaPath = (Resolve-Path (Join-Path $repoRoot 'db\schema.sql')).Path
$seedPath = (Resolve-Path (Join-Path $repoRoot 'db\seed.sql')).Path
$reportPath = Join-Path $repoRoot 'yudao-module-project\yudao-module-project-biz\target\surefire-reports\TEST-cn.iocoder.yudao.module.project.service.trace.ProjectQualityTraceDatabaseTest.xml'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$mysqlContainerName = "zxjx-trace-mysql-$suffix"
$mavenContainerName = "zxjx-trace-maven-$suffix"
$volumeName = "zxjx-trace-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "trace-verify-$suffix"
$waitAttempts = 60
$waitIntervalSeconds = 2

$volumeCreated = $false
$resultCode = 1

function Write-StepExitCode {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [int] $ExitCode
    )
    Write-Host "[verify-quality-trace] $Step exit=$ExitCode"
}

try {
    foreach ($requiredPath in @($composePath, $baseSchemaPath, $projectSchemaPath, $seedPath)) {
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
    $seedMount = "type=bind,source=$seedPath,target=/verify/03-seed.sql,readonly"
    & docker run -d --name $mysqlContainerName --publish '127.0.0.1::3306' `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" --env "MYSQL_DATABASE=$databaseName" `
        --mount $dataMount --mount $baseSchemaMount --mount $projectSchemaMount --mount $seedMount `
        mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated MySQL 8.4 container' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $mysqlContainerName"
    }
    $ready = $false
    $waitExitCode = 1
    $consecutiveReady = 0
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $previousErrorActionPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
                mysql -uroot --batch --skip-column-names -e 'SELECT 1;' *> $null
            $waitExitCode = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $previousErrorActionPreference
        }
        if ($waitExitCode -eq 0) {
            $consecutiveReady++
            if ($consecutiveReady -ge 2) {
                $ready = $true
                break
            }
        } else {
            $consecutiveReady = 0
        }
        Start-Sleep -Seconds $waitIntervalSeconds
    }
    Write-StepExitCode "authenticated SELECT 1 (attempt $attempt/$waitAttempts)" $waitExitCode
    if (-not $ready) {
        throw "MySQL did not become ready within $($waitAttempts * $waitIntervalSeconds) seconds"
    }
    Start-Sleep -Seconds 5

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c `
        'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/01-base.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import base schema' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Base schema import failed'
    }

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c `
        'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/02-project.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import project schema' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Project schema import failed'
    }

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c `
        'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/03-seed.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import project seed' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Project seed import failed'
    }

    $permissionCount = (& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
        mysql -uroot --batch --skip-column-names $databaseName -e `
        "SELECT COUNT(*) FROM system_menu WHERE permission = 'project:quality-trace:query' AND deleted = b'0';").Trim()
    if ($LASTEXITCODE -ne 0 -or $permissionCount -ne '1') {
        throw "Quality trace permission seed mismatch: menu count=$permissionCount"
    }
    $roleCount = (& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
        mysql -uroot --batch --skip-column-names $databaseName -e `
        "SELECT COUNT(DISTINCT r.code) FROM system_role r JOIN system_role_menu rm ON rm.role_id = r.id AND rm.deleted = b'0' JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0' WHERE m.permission = 'project:quality-trace:query' AND r.code IN ('project_leader','project_prod_admin','project_dispatcher','project_workshop_manager','project_workshop_stat');").Trim()
    if ($LASTEXITCODE -ne 0 -or $roleCount -ne '5') {
        throw "Quality trace permission seed mismatch: role count=$roleCount"
    }

    $portOutput = @(& docker port $mysqlContainerName '3306/tcp')
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'resolve isolated MySQL host port' $stepExitCode
    if ($stepExitCode -ne 0 -or $portOutput.Count -eq 0) {
        throw 'Failed to resolve isolated MySQL host port'
    }
    $hostPort = ($portOutput | Select-Object -First 1) -replace '^.*:', ''
    if ($hostPort -notmatch '^[0-9]+$') {
        throw "Unexpected Docker port output: $($portOutput -join ', ')"
    }

    $jdbcUrl = "jdbc:mysql://host.docker.internal:$hostPort/$($databaseName)?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true"
    if (Test-Path -LiteralPath $reportPath -PathType Leaf) {
        Remove-Item -LiteralPath $reportPath -Force
    }
    $testStartedAt = [DateTime]::UtcNow
    & docker compose -f $composePath --profile tools run --rm -T --name $mavenContainerName `
        --env "HANDOVER_JDBC_URL=$jdbcUrl" --env 'HANDOVER_DB_USERNAME=root' `
        --env "HANDOVER_DB_PASSWORD=$rootPassword" --env 'QUALITY_TRACE_ISOLATED_DB=true' `
        --env 'MAVEN_OPTS=' maven mvn -q -o `
        -pl 'yudao-module-project/yudao-module-project-biz' `
        '-DskipTests=false' '-Dmaven.test.skip=false' '-Dtest=ProjectQualityTraceDatabaseTest' test
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'run quality trace real MySQL test' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Quality trace real MySQL test failed'
    }

    if (-not (Test-Path -LiteralPath $reportPath -PathType Leaf)) {
        throw "Surefire report not found: $reportPath"
    }
    if ((Get-Item -LiteralPath $reportPath).LastWriteTimeUtc -lt $testStartedAt) {
        throw 'Surefire report is older than the current verification run'
    }
    [xml] $report = Get-Content -LiteralPath $reportPath
    $suite = $report.testsuite
    Write-Host "[verify-quality-trace] report tests=$($suite.tests) failures=$($suite.failures) errors=$($suite.errors) skipped=$($suite.skipped)"
    if ($suite.tests -ne '1' -or $suite.failures -ne '0' -or $suite.errors -ne '0' -or $suite.skipped -ne '0') {
        throw 'Unexpected Surefire result for ProjectQualityTraceDatabaseTest'
    }

    $resultCode = 0
    Write-Host '[verify-quality-trace] isolated real MySQL verification passed'
} catch {
    Write-Host "[verify-quality-trace] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    $mavenContainerIds = @(& docker ps -aq --filter "name=^/$mavenContainerName$")
    if ($mavenContainerIds.Count -gt 0) {
        & docker rm -f $mavenContainerName
        if ($LASTEXITCODE -ne 0) {
            $resultCode = 1
        }
    }
    $mysqlContainerIds = @(& docker ps -aq --filter "name=^/$mysqlContainerName$")
    if ($mysqlContainerIds.Count -gt 0) {
        & docker rm -f $mysqlContainerName
        if ($LASTEXITCODE -ne 0) {
            $resultCode = 1
        }
    }
    if ($volumeCreated) {
        & docker volume rm -f $volumeName
        if ($LASTEXITCODE -ne 0) {
            $resultCode = 1
        }
    }
}

exit $resultCode
