param(
    [switch] $VerifyFlows
)

$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$baseSchemaPath = (Resolve-Path (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql')).Path
$projectSchemaPath = (Resolve-Path (Join-Path $repoRoot 'db\schema.sql')).Path
$seedPath = (Resolve-Path (Join-Path $repoRoot 'db\seed.sql')).Path
$serverJarPath = (Resolve-Path (Join-Path $repoRoot 'yudao-server\target\yudao-server.jar')).Path
$deployScriptPath = (Resolve-Path (Join-Path $repoRoot 'script\bpmn\deploy-project-processes.ps1')).Path
$flowFixturePath = Join-Path $repoRoot 'script\bpmn\project-process-flow-fixture.sql'
$flowVerifyScriptPath = Join-Path $repoRoot 'script\bpmn\verify-project-process-flows.ps1'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$networkName = "zxjx-bpm-network-$suffix"
$volumeName = "zxjx-bpm-mysql-$suffix"
$mysqlContainerName = "zxjx-bpm-mysql-$suffix"
$redisContainerName = "zxjx-bpm-redis-$suffix"
$serverContainerName = "zxjx-bpm-server-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "bpm-verify-$suffix"
$resultCode = 1
$serverStarted = $false

function Write-StepExitCode {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [int] $ExitCode
    )

    Write-Host "[verify-project-processes] $Step exit=$ExitCode"
}

function Remove-UniqueContainer {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Name
    )

    $containerIds = @(& docker ps -aq --filter "name=^/$Name$")
    $scanExitCode = $LASTEXITCODE
    Write-StepExitCode "scan container $Name" $scanExitCode
    if ($scanExitCode -ne 0) {
        return $false
    }
    if ($containerIds.Count -eq 0) {
        return $true
    }
    & docker rm -f $Name
    $removeExitCode = $LASTEXITCODE
    Write-StepExitCode "remove container $Name" $removeExitCode
    return $removeExitCode -eq 0
}

try {
    $requiredPaths = @($baseSchemaPath, $projectSchemaPath, $seedPath, $serverJarPath, $deployScriptPath)
    if ($VerifyFlows) {
        $requiredPaths += @($flowFixturePath, $flowVerifyScriptPath)
    }
    foreach ($requiredPath in $requiredPaths) {
        if (-not (Test-Path -LiteralPath $requiredPath -PathType Leaf)) {
            throw "Required file not found: $requiredPath"
        }
    }

    & docker network create $networkName
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'create isolated network' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to create Docker network $networkName"
    }

    & docker volume create $volumeName
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'create isolated MySQL volume' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to create Docker volume $volumeName"
    }

    $dataMount = "type=volume,source=$volumeName,target=/var/lib/mysql"
    $baseSchemaMount = "type=bind,source=$baseSchemaPath,target=/docker-entrypoint-initdb.d/01-base.sql,readonly"
    $projectSchemaMount = "type=bind,source=$projectSchemaPath,target=/docker-entrypoint-initdb.d/02-project.sql,readonly"
    $seedMount = "type=bind,source=$seedPath,target=/docker-entrypoint-initdb.d/03-seed.sql,readonly"
    $mysqlMounts = @('--mount', $dataMount, '--mount', $baseSchemaMount, '--mount', $projectSchemaMount,
        '--mount', $seedMount)
    if ($VerifyFlows) {
        $flowFixtureMount = "type=bind,source=$flowFixturePath,target=/docker-entrypoint-initdb.d/04-bpm-flow-fixture.sql,readonly"
        $mysqlMounts += @('--mount', $flowFixtureMount)
    }
    & docker run -d --name $mysqlContainerName --network $networkName --network-alias mysql `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" --env "MYSQL_DATABASE=$databaseName" `
        @mysqlMounts `
        mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci `
        --default-time-zone=+08:00
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated MySQL 8.4' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $mysqlContainerName"
    }

    & docker run -d --name $redisContainerName --network $networkName --network-alias redis redis:7-alpine
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated Redis' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $redisContainerName"
    }

    $databaseReady = $false
    $databaseOutput = @()
    for ($attempt = 1; $attempt -le 90; $attempt++) {
        $previousErrorActionPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            $databaseOutput = & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
                mysql -uroot --batch --skip-column-names $databaseName `
                -e 'SELECT COUNT(*) FROM system_users; SELECT COUNT(*) FROM project_object_def;' 2>&1
            $databaseExitCode = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $previousErrorActionPreference
        }
        if ($databaseExitCode -eq 0 -and $databaseOutput.Count -ge 2) {
            $databaseReady = $true
            break
        }
        Start-Sleep -Seconds 2
    }
    Write-StepExitCode "wait for imported database (attempt $attempt/90)" $databaseExitCode
    if (-not $databaseReady) {
        $databaseOutput | ForEach-Object { Write-Host "[verify-project-processes] mysql: $_" }
        throw 'MySQL schema and seed did not become ready'
    }

    $jarMount = "type=bind,source=$serverJarPath,target=/verify/yudao-server.jar,readonly"
    $jdbcUrl = "jdbc:mysql://mysql:3306/$($databaseName)?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&nullCatalogMeansCurrent=true&rewriteBatchedStatements=true"
    & docker run -d --name $serverContainerName --network $networkName --network-alias server `
        --publish '127.0.0.1::48080' --env 'TZ=Asia/Shanghai' `
        --env 'SPRING_PROFILES_ACTIVE=local' --env "SPRING_DATASOURCE_DYNAMIC_DATASOURCE_MASTER_URL=$jdbcUrl" `
        --env 'SPRING_DATASOURCE_DYNAMIC_DATASOURCE_MASTER_USERNAME=root' `
        --env "SPRING_DATASOURCE_DYNAMIC_DATASOURCE_MASTER_PASSWORD=$rootPassword" `
        --env 'SPRING_REDIS_HOST=redis' --env 'SPRING_REDIS_PORT=6379' `
        --env 'SPRING_QUARTZ_AUTO_STARTUP=false' --mount $jarMount `
        maven:3.9.9-eclipse-temurin-8 java -jar /verify/yudao-server.jar
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated Yudao server' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $serverContainerName"
    }
    $serverStarted = $true

    $portOutput = @(& docker port $serverContainerName '48080/tcp')
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'resolve isolated server host port' $stepExitCode
    if ($stepExitCode -ne 0 -or $portOutput.Count -eq 0) {
        throw 'Failed to resolve isolated server host port'
    }
    $hostPort = ($portOutput | Select-Object -First 1) -replace '^.*:', ''
    if ($hostPort -notmatch '^[0-9]+$') {
        throw "Unexpected Docker port output: $($portOutput -join ', ')"
    }
    $adminApiBaseUrl = "http://127.0.0.1:$hostPort/admin-api"

    $loginBody = @{ username = 'admin'; password = 'admin123' } | ConvertTo-Json -Compress
    $loginResponse = $null
    $loginError = $null
    for ($attempt = 1; $attempt -le 120; $attempt++) {
        try {
            $loginResponse = Invoke-RestMethod -Method POST -Uri "$adminApiBaseUrl/system/auth/login" `
                -Headers @{ 'tenant-id' = '1' } -ContentType 'application/json; charset=utf-8' `
                -Body $loginBody
            if ([int] $loginResponse.code -eq 0 -and -not [string]::IsNullOrWhiteSpace($loginResponse.data.accessToken)) {
                break
            }
            $loginError = "code=$($loginResponse.code) msg=$($loginResponse.msg)"
        } catch {
            $loginError = $_.Exception.Message
        }
        Start-Sleep -Seconds 2
    }
    if ($null -eq $loginResponse -or [int] $loginResponse.code -ne 0 `
            -or [string]::IsNullOrWhiteSpace($loginResponse.data.accessToken)) {
        throw "Yudao server login did not become ready after $attempt attempts: $loginError"
    }
    Write-Host "[verify-project-processes] authenticated admin userId=$($loginResponse.data.userId) attempt=$attempt"

    if ($VerifyFlows) {
        & pwsh -NoProfile -File $flowVerifyScriptPath -BaseUrl $adminApiBaseUrl -TenantId 1 `
            -MySqlContainerName $mysqlContainerName -MySqlRootPassword $rootPassword `
            -MySqlDatabaseName $databaseName -VerifyMissingDefinitions
        $missingDefinitionExitCode = $LASTEXITCODE
        Write-StepExitCode 'verify submission fails before project BPM deployment' $missingDefinitionExitCode
        if ($missingDefinitionExitCode -ne 0) {
            throw 'Missing project BPM definition verification failed'
        }
    }

    & pwsh -NoProfile -File $deployScriptPath -BaseUrl $adminApiBaseUrl `
        -Token $loginResponse.data.accessToken -TenantId 1
    $deployExitCode = $LASTEXITCODE
    Write-StepExitCode 'deploy project BPM models through Yudao API' $deployExitCode
    if ($deployExitCode -ne 0) {
        throw 'Project BPM model deployment failed'
    }

    $authHeaders = @{
        Authorization = "Bearer $($loginResponse.data.accessToken)"
        'tenant-id' = '1'
    }
    $verified = 0
    foreach ($key in @('project_cost_apply', 'project_material_requisition', 'project_plan_approval')) {
        $definitionResponse = Invoke-RestMethod -Method GET `
            -Uri "$adminApiBaseUrl/bpm/process-definition/get?key=$key" -Headers $authHeaders
        if ([int] $definitionResponse.code -ne 0 -or $null -eq $definitionResponse.data) {
            throw "Definition verification failed for $key`: code=$($definitionResponse.code) msg=$($definitionResponse.msg)"
        }
        if ($definitionResponse.data.key -ne $key -or [int] $definitionResponse.data.version -lt 1) {
            throw "Definition verification returned invalid key/version for $key"
        }
        $verified++
        Write-Host "[verify-project-processes] verified key=$key version=$($definitionResponse.data.version)"
    }
    if ($verified -ne 3) {
        throw "Expected 3 verified definitions, got $verified"
    }

    if ($VerifyFlows) {
        & pwsh -NoProfile -File $flowVerifyScriptPath -BaseUrl $adminApiBaseUrl -TenantId 1 `
            -MySqlContainerName $mysqlContainerName -MySqlRootPassword $rootPassword `
            -MySqlDatabaseName $databaseName
        $flowExitCode = $LASTEXITCODE
        Write-StepExitCode 'run project business documents through real Flowable paths' $flowExitCode
        if ($flowExitCode -ne 0) {
            throw 'Project Flowable business path verification failed'
        }
    }

    $resultCode = 0
    Write-Host '[verify-project-processes] isolated Yudao BPM deployment verification passed'
} catch {
    Write-Host "[verify-project-processes] ERROR: $($_.Exception.Message)"
    if ($serverStarted) {
        & docker logs --tail 200 $serverContainerName
        Write-StepExitCode 'capture isolated server logs' $LASTEXITCODE
    }
    $resultCode = 1
} finally {
    foreach ($containerName in @($serverContainerName, $redisContainerName, $mysqlContainerName)) {
        if (-not (Remove-UniqueContainer -Name $containerName)) {
            $resultCode = 1
        }
    }

    $networkIds = @(& docker network ls -q --filter "name=^$networkName$")
    $scanExitCode = $LASTEXITCODE
    Write-StepExitCode 'scan isolated network' $scanExitCode
    if ($scanExitCode -ne 0) {
        $resultCode = 1
    } elseif ($networkIds.Count -gt 0) {
        & docker network rm $networkName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated network' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }

    $volumeIds = @(& docker volume ls -q --filter "name=^$volumeName$")
    $scanExitCode = $LASTEXITCODE
    Write-StepExitCode 'scan isolated MySQL volume' $scanExitCode
    if ($scanExitCode -ne 0) {
        $resultCode = 1
    } elseif ($volumeIds.Count -gt 0) {
        & docker volume rm -f $volumeName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated MySQL volume' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }
}

exit $resultCode
