$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$composePath = (Resolve-Path (Join-Path $repoRoot 'script\docker\docker-compose.dev.yml')).Path
$baseSchemaPath = (Resolve-Path (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql')).Path
$projectSchemaPath = (Resolve-Path (Join-Path $repoRoot 'db\schema.sql')).Path
$seedPath = (Resolve-Path (Join-Path $repoRoot 'db\seed.sql')).Path
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$mysqlContainerName = "zxjx-attachment-mysql-$suffix"
$mavenContainerName = "zxjx-attachment-maven-$suffix"
$volumeName = "zxjx-attachment-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "attachment-verify-$suffix"
$waitAttempts = 60
$waitIntervalSeconds = 2
$volumeCreated = $false
$resultCode = 1

function Write-StepExitCode {
    param(
        [Parameter(Mandatory = $true)] [string] $Step,
        [Parameter(Mandatory = $true)] [int] $ExitCode
    )
    Write-Host "[verify-attachment] $Step exit=$ExitCode"
}

function Assert-ExactStringSet {
    param(
        [Parameter(Mandatory = $true)] [string] $Step,
        [Parameter(Mandatory = $true)] [object[]] $Actual,
        [Parameter(Mandatory = $true)] [string[]] $Expected
    )
    $actualValues = @($Actual | ForEach-Object { ([string] $_).Trim() } |
        Where-Object { $_ -ne '' } | Sort-Object)
    $expectedValues = @($Expected | Sort-Object)
    if ($actualValues.Count -ne $expectedValues.Count -or
        ($actualValues -join "`n") -cne ($expectedValues -join "`n")) {
        throw "$Step mismatch. expected=[$($expectedValues -join ', ')] actual=[$($actualValues -join ', ')]"
    }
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
    if ($stepExitCode -ne 0) { throw "Failed to create Docker volume $volumeName" }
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
    if ($stepExitCode -ne 0) { throw "Failed to start Docker container $mysqlContainerName" }

    $ready = $false
    $waitExitCode = 1
    $waitOutput = @()
    $pidOneProcess = ''
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $previousErrorActionPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            $pidOneOutput = @(& docker exec $mysqlContainerName cat /proc/1/comm 2>&1)
            $pidOneExitCode = $LASTEXITCODE
            $pidOneProcess = ([string]($pidOneOutput | Select-Object -First 1)).Trim()
            if ($pidOneExitCode -eq 0 -and $pidOneProcess -ceq 'mysqld') {
                $waitOutput = & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
                    mysql -uroot --batch --skip-column-names -e 'SELECT 1;' 2>&1
                $waitExitCode = $LASTEXITCODE
            }
        } finally {
            $ErrorActionPreference = $previousErrorActionPreference
        }
        if ($waitExitCode -eq 0) {
            $ready = $true
            break
        }
        Start-Sleep -Seconds $waitIntervalSeconds
    }
    Write-StepExitCode "final mysqld and authenticated SELECT 1 (attempt $attempt/$waitAttempts)" $waitExitCode
    if (-not $ready) {
        Write-Host "[verify-attachment] last PID 1 process: $pidOneProcess"
        $waitOutput | ForEach-Object { Write-Host "[verify-attachment] mysql: $_" }
        throw "MySQL did not reach final ready state within $($waitAttempts * $waitIntervalSeconds) seconds"
    }

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/01-base.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import sql/mysql/ruoyi-vue-pro.sql' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Base schema import failed' }

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/02-project.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import db/schema.sql' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Project schema import failed' }

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/03-seed.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import db/seed.sql' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Project seed import failed' }

    $expectedMenuPermissions = @(
        'project:attachment:create', 'project:attachment:delete', 'project:attachment:query',
        'project:print-template:create', 'project:print-template:query', 'project:print-template:update'
    )
    $menuSql = @"
SELECT permission FROM system_menu
WHERE deleted = b'0'
  AND permission IN (
    'project:attachment:query', 'project:attachment:create', 'project:attachment:delete',
    'project:print-template:query', 'project:print-template:create', 'project:print-template:update'
  )
ORDER BY permission;
"@
    $actualMenuPermissions = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $menuSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'query exact attachment/print permission menus' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Failed to query attachment/print permission menus' }
    Assert-ExactStringSet 'attachment/print permission menus' $actualMenuPermissions $expectedMenuPermissions

    $expectedRoleBindings = @(
        'project_dispatcher|project:attachment:create',
        'project_dispatcher|project:attachment:delete',
        'project_dispatcher|project:attachment:query',
        'project_dispatcher|project:print-template:query',
        'project_finance|project:attachment:query',
        'project_finance|project:print-template:query',
        'project_leader|project:attachment:create',
        'project_leader|project:attachment:delete',
        'project_leader|project:attachment:query',
        'project_leader|project:print-template:create',
        'project_leader|project:print-template:query',
        'project_leader|project:print-template:update',
        'project_prod_admin|project:attachment:create',
        'project_prod_admin|project:attachment:delete',
        'project_prod_admin|project:attachment:query',
        'project_prod_admin|project:print-template:create',
        'project_prod_admin|project:print-template:query',
        'project_prod_admin|project:print-template:update',
        'project_purchase|project:attachment:query',
        'project_purchase|project:attachment:create',
        'project_purchase|project:attachment:delete',
        'project_purchase|project:print-template:query',
        'project_worker|project:attachment:query',
        'project_workshop_manager|project:attachment:query',
        'project_workshop_manager|project:print-template:query',
        'project_workshop_stat|project:attachment:query'
    )
    $activeRoleBindingSql = @"
SELECT CONCAT(r.code, '|', m.permission)
FROM system_role_menu rm
JOIN system_menu m ON m.id = rm.menu_id
JOIN system_role r ON r.id = rm.role_id
WHERE rm.tenant_id = 1 AND rm.deleted = b'0'
  AND r.tenant_id = 1 AND r.deleted = b'0' AND m.deleted = b'0'
  AND m.permission IN (
    'project:attachment:query', 'project:attachment:create', 'project:attachment:delete',
    'project:print-template:query', 'project:print-template:create', 'project:print-template:update'
  )
ORDER BY r.code, m.permission;
"@
    $totalRoleBindingSql = @"
SELECT CONCAT(r.code, '|', m.permission)
FROM system_role_menu rm
JOIN system_menu m ON m.id = rm.menu_id
JOIN system_role r ON r.id = rm.role_id
WHERE rm.tenant_id = 1
  AND r.tenant_id = 1 AND r.deleted = b'0' AND m.deleted = b'0'
  AND m.permission IN (
    'project:attachment:query', 'project:attachment:create', 'project:attachment:delete',
    'project:print-template:query', 'project:print-template:create', 'project:print-template:update'
  )
ORDER BY r.code, m.permission;
"@
    $activeRoleBindings = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $activeRoleBindingSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'query exact active attachment/print role bindings' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Failed to query active attachment/print role bindings' }
    Assert-ExactStringSet 'active attachment/print role bindings' $activeRoleBindings $expectedRoleBindings

    $totalRoleBindings = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $totalRoleBindingSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'query exact total attachment/print role bindings' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Failed to query total attachment/print role bindings' }
    Assert-ExactStringSet 'total attachment/print role bindings' $totalRoleBindings $expectedRoleBindings

    $softDeleteBindingSql = @"
UPDATE system_role_menu rm
JOIN system_menu m ON m.id = rm.menu_id
JOIN system_role r ON r.id = rm.role_id
SET rm.deleted = b'1', rm.updater = 'attachment-verify'
WHERE rm.tenant_id = 1 AND rm.deleted = b'0'
  AND r.tenant_id = 1 AND r.deleted = b'0' AND m.deleted = b'0'
  AND r.code = 'project_leader'
  AND m.permission IN ('project:attachment:create', 'project:print-template:create');
SELECT ROW_COUNT();
"@
    $softDeleteResult = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $softDeleteBindingSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'soft-delete attachment/print role bindings' $stepExitCode
    $softDeleteCount = [string]($softDeleteResult | Select-Object -Last 1)
    if ($stepExitCode -ne 0 -or $softDeleteCount.Trim() -ne '2') {
        throw "Expected to soft-delete 2 role bindings, actual output: $($softDeleteResult -join ', ')"
    }

    $expectedAfterSoftDelete = @($expectedRoleBindings | Where-Object {
        $_ -ne 'project_leader|project:attachment:create' -and
        $_ -ne 'project_leader|project:print-template:create'
    })
    $activeAfterSoftDelete = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $activeRoleBindingSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'query active role bindings after soft-delete' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Failed to query role bindings after soft-delete' }
    Assert-ExactStringSet 'active role bindings after soft-delete' $activeAfterSoftDelete $expectedAfterSoftDelete

    $totalAfterSoftDelete = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $totalRoleBindingSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'query total role bindings after soft-delete' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Failed to query total role bindings after soft-delete' }
    Assert-ExactStringSet 'total role bindings after soft-delete' $totalAfterSoftDelete $expectedRoleBindings

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/03-seed.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 're-import db/seed.sql for restore/idempotency' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Project seed re-import failed' }

    $restoredRoleBindings = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $activeRoleBindingSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'query restored active attachment/print role bindings' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Failed to query restored role bindings' }
    Assert-ExactStringSet 'restored active attachment/print role bindings' $restoredRoleBindings $expectedRoleBindings

    $totalAfterRestore = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName mysql -uroot `
        --batch --skip-column-names $databaseName -e $totalRoleBindingSql)
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'query total attachment/print role bindings after re-import' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Failed to query total role bindings after re-import' }
    Assert-ExactStringSet 'total attachment/print role bindings after re-import' $totalAfterRestore $expectedRoleBindings

    $portOutput = @(& docker port $mysqlContainerName '3306/tcp')
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'resolve isolated MySQL host port' $stepExitCode
    if ($stepExitCode -ne 0 -or $portOutput.Count -eq 0) { throw 'Failed to resolve MySQL port' }
    $hostPort = ($portOutput | Select-Object -First 1) -replace '^.*:', ''
    if ($hostPort -notmatch '^[0-9]+$') { throw "Unexpected Docker port output: $($portOutput -join ', ')" }

    $jdbcUrl = "jdbc:mysql://host.docker.internal:$hostPort/$($databaseName)?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true"
    & docker compose -f $composePath --profile tools run --rm --no-deps -T `
        --name $mavenContainerName `
        --env "HANDOVER_JDBC_URL=$jdbcUrl" `
        --env 'HANDOVER_DB_USERNAME=root' `
        --env "HANDOVER_DB_PASSWORD=$rootPassword" `
        maven mvn -q -o -pl 'yudao-module-infra,yudao-module-project/yudao-module-project-api,yudao-module-project/yudao-module-project-biz' `
        '-Dtest=ProjectAttachmentRecordMySqlIT' '-Dsurefire.failIfNoSpecifiedTests=false' test
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'run attachment real upload/MySQL integration test' $stepExitCode
    if ($stepExitCode -ne 0) { throw 'Real attachment integration test failed' }

    $resultCode = 0
    Write-Host '[verify-attachment] isolated real attachment verification passed'
} catch {
    Write-Host "[verify-attachment] ERROR: $($_.Exception.Message)"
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
        if ($cleanupExitCode -ne 0) { $resultCode = 1 }
    }

    $mysqlContainerIds = @(& docker ps -aq --filter "name=^/$mysqlContainerName$")
    $scanExitCode = $LASTEXITCODE
    Write-StepExitCode 'scan unique MySQL container' $scanExitCode
    if ($scanExitCode -ne 0) {
        $resultCode = 1
    } elseif ($mysqlContainerIds.Count -gt 0) {
        & docker rm -f $mysqlContainerName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated MySQL container' $cleanupExitCode
        if ($cleanupExitCode -ne 0) { $resultCode = 1 }
    }
    if ($volumeCreated) {
        & docker volume rm -f $volumeName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated MySQL volume' $cleanupExitCode
        if ($cleanupExitCode -ne 0) { $resultCode = 1 }
    }
}

exit $resultCode
