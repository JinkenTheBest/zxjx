$ErrorActionPreference = 'Stop'
if (Test-Path -LiteralPath 'Variable:\PSNativeCommandUseErrorActionPreference') {
    $PSNativeCommandUseErrorActionPreference = $false
}

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$composePath = Join-Path $repoRoot 'script\docker\docker-compose.dev.yml'
$baseSchemaPath = Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql'
$projectSchemaPath = Join-Path $repoRoot 'db\schema.sql'
$testPath = Join-Path $repoRoot 'yudao-module-project\yudao-module-project-biz\src\test\java\cn\iocoder\yudao\module\project\service\material\ProjectMaterialRequisitionMySqlIT.java'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$mysqlContainerName = "zxjx-material-requisition-mysql-$suffix"
$mavenContainerName = "zxjx-material-requisition-maven-$suffix"
$volumeName = "zxjx-material-requisition-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "material-requisition-verify-$suffix"
$waitAttempts = 60
$waitIntervalSeconds = 2

$requestedCount = 0
$successCount = 0
$failureCount = 0
$dockerCommandsStarted = $false
$volumeCreated = $false
$resultCode = 1

function Write-StepResult {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [int] $ExitCode
    )

    $script:requestedCount++
    if ($ExitCode -eq 0) {
        $script:successCount++
    } else {
        $script:failureCount++
    }
    Write-Host "[verify-material-requisition-flow] step='$Step' exit=$ExitCode requested=$script:requestedCount success=$script:successCount failure=$script:failureCount"
}

try {
    $requiredPaths = @($composePath, $baseSchemaPath, $projectSchemaPath, $testPath)
    $missingPaths = @($requiredPaths | Where-Object {
        -not (Test-Path -LiteralPath $_ -PathType Leaf)
    })
    $requiredPathExitCode = if ($missingPaths.Count -eq 0) { 0 } else { 1 }
    Write-StepResult 'validate required files' $requiredPathExitCode
    if ($requiredPathExitCode -ne 0) {
        throw "Required file not found: $($missingPaths -join ', ')"
    }

    $dockerCommandsStarted = $true
    & docker volume create $volumeName
    $stepExitCode = $LASTEXITCODE
    Write-StepResult 'create isolated MySQL volume' $stepExitCode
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
    Write-StepResult 'start isolated MySQL 8.4 container' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $mysqlContainerName"
    }

    $ready = $false
    $waitExitCode = 1
    $waitOutput = @()
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $previousErrorActionPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            $waitOutput = @(& docker exec `
                --env "MYSQL_PWD=$rootPassword" `
                $mysqlContainerName `
                mysql -uroot --batch --skip-column-names -e 'SELECT 1;' 2>&1)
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
    Write-StepResult "authenticated SELECT 1 (attempt $attempt/$waitAttempts)" $waitExitCode
    if (-not $ready) {
        $waitOutput | ForEach-Object {
            Write-Host "[verify-material-requisition-flow] mysql: $_"
        }
        throw "MySQL did not become ready within $($waitAttempts * $waitIntervalSeconds) seconds"
    }

    & docker exec `
        --env "MYSQL_PWD=$rootPassword" `
        $mysqlContainerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/01-base.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepResult 'import sql/mysql/ruoyi-vue-pro.sql' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Base schema import failed'
    }

    & docker exec `
        --env "MYSQL_PWD=$rootPassword" `
        $mysqlContainerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/02-project.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepResult 'import db/schema.sql' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Project schema import failed'
    }

    $portOutput = @(& docker port $mysqlContainerName '3306/tcp')
    $stepExitCode = $LASTEXITCODE
    Write-StepResult 'resolve isolated MySQL host port' $stepExitCode
    if ($stepExitCode -ne 0 -or $portOutput.Count -eq 0) {
        throw 'Failed to resolve the isolated MySQL host port'
    }
    $hostPort = ([string]($portOutput | Select-Object -First 1)) -replace '^.*:', ''
    $portValidationExitCode = if ($hostPort -match '^[0-9]+$') { 0 } else { 1 }
    Write-StepResult 'validate isolated MySQL host port' $portValidationExitCode
    if ($portValidationExitCode -ne 0) {
        throw "Unexpected Docker port output: $($portOutput -join ', ')"
    }

    $jdbcUrl = "jdbc:mysql://host.docker.internal:${hostPort}/${databaseName}?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true"
    & docker compose `
        -f $composePath `
        --profile tools `
        run --rm --no-deps -T `
        --name $mavenContainerName `
        --env "HANDOVER_JDBC_URL=$jdbcUrl" `
        --env 'HANDOVER_DB_USERNAME=root' `
        --env "HANDOVER_DB_PASSWORD=$rootPassword" `
        maven `
        mvn -q -o `
        -pl 'yudao-module-project/yudao-module-project-api,yudao-module-project/yudao-module-project-biz' `
        '-Dtest=ProjectMaterialRequisitionMySqlIT' `
        '-Dsurefire.failIfNoSpecifiedTests=false' `
        test
    $stepExitCode = $LASTEXITCODE
    Write-StepResult 'run material requisition real MySQL integration test' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Real MySQL material requisition integration test failed'
    }

    $resultCode = 0
    Write-Host '[verify-material-requisition-flow] isolated real MySQL verification passed'
} catch {
    Write-Host "[verify-material-requisition-flow] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($dockerCommandsStarted) {
        $mavenContainerIds = @(& docker ps -aq --filter "name=^/$mavenContainerName$")
        $scanExitCode = $LASTEXITCODE
        Write-StepResult 'scan unique Maven container' $scanExitCode
        if ($scanExitCode -ne 0) {
            $resultCode = 1
        } elseif ($mavenContainerIds.Count -gt 0) {
            & docker rm -f $mavenContainerName
            $cleanupExitCode = $LASTEXITCODE
            Write-StepResult 'remove unique Maven container' $cleanupExitCode
            if ($cleanupExitCode -ne 0) {
                $resultCode = 1
            }
        }

        $mysqlContainerIds = @(& docker ps -aq --filter "name=^/$mysqlContainerName$")
        $scanExitCode = $LASTEXITCODE
        Write-StepResult 'scan unique MySQL container' $scanExitCode
        if ($scanExitCode -ne 0) {
            $resultCode = 1
        } elseif ($mysqlContainerIds.Count -gt 0) {
            & docker rm -f $mysqlContainerName
            $cleanupExitCode = $LASTEXITCODE
            Write-StepResult 'remove isolated MySQL container' $cleanupExitCode
            if ($cleanupExitCode -ne 0) {
                $resultCode = 1
            }
        }

        if ($volumeCreated) {
            & docker volume rm -f $volumeName
            $cleanupExitCode = $LASTEXITCODE
            Write-StepResult 'remove isolated MySQL volume' $cleanupExitCode
            if ($cleanupExitCode -ne 0) {
                $resultCode = 1
            }
        }
    }
    Write-Host "[verify-material-requisition-flow] summary exit=$resultCode requested=$requestedCount success=$successCount failure=$failureCount"
}

exit $resultCode
