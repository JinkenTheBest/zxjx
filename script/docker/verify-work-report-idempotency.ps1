[CmdletBinding()]
param(
    [ValidateRange(60, 3600)]
    [int] $TimeoutSeconds = 1200
)

$ErrorActionPreference = 'Stop'
if (Test-Path -LiteralPath 'Variable:\PSNativeCommandUseErrorActionPreference') {
    $PSNativeCommandUseErrorActionPreference = $false
}

$scriptName = 'verify-work-report-idempotency'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$composePath = Join-Path $repoRoot 'script\docker\docker-compose.dev.yml'
$baselineSchemaPath = Join-Path $repoRoot 'db\schema.sql'
$migrationPath = Join-Path $repoRoot 'db\project_work_report_idempotency_migration_20260730.sql'
$projectModuleRoot = Join-Path $repoRoot 'yudao-module-project'
$testClass = 'ProjectWorkReportIdempotencyMySqlIT'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$mysqlContainerName = "zxjx-work-report-idempotency-mysql-$suffix"
$mavenContainerName = "zxjx-work-report-idempotency-maven-$suffix"
$volumeName = "zxjx-work-report-idempotency-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$invalidShapeDatabase = 'mc27_invalid_shape'
$duplicateDataDatabase = 'mc27_duplicate_data'
$rootPassword = "work-report-verify-$suffix"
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

    Write-Host "[$scriptName] step='$Step' exit=$ExitCode"
}

function Remove-ExactContainer {
    param(
        [Parameter(Mandatory = $true)]
        [string] $ContainerName,
        [Parameter(Mandatory = $true)]
        [string] $Label
    )

    $containerIds = @(& docker ps -aq --filter "name=^/$ContainerName$")
    $scanExitCode = $LASTEXITCODE
    Write-StepExitCode "scan exact $Label container" $scanExitCode
    if ($scanExitCode -ne 0) {
        return 1
    }
    if ($containerIds.Count -eq 0) {
        return 0
    }
    $null = & docker rm -f $ContainerName
    $removeExitCode = $LASTEXITCODE
    Write-StepExitCode "remove exact $Label container" $removeExitCode
    return $removeExitCode
}

function Assert-Equal {
    param(
        [AllowNull()]
        [object] $Expected,
        [AllowNull()]
        [object] $Actual,
        [Parameter(Mandatory = $true)]
        [string] $Message
    )

    if ($Expected -cne $Actual) {
        throw "$Message; expected='$Expected' actual='$Actual'"
    }
}

function Assert-NotEqual {
    param(
        [AllowNull()]
        [object] $Unexpected,
        [AllowNull()]
        [object] $Actual,
        [Parameter(Mandatory = $true)]
        [string] $Message
    )

    if ($Unexpected -ceq $Actual) {
        throw "$Message; both='$Actual'"
    }
}

function Invoke-MySqlScalar {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Database,
        [Parameter(Mandatory = $true)]
        [string] $Sql,
        [Parameter(Mandatory = $true)]
        [string] $Step
    )

    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
        mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names `
        "--database=$Database" "--execute=$Sql" 2>&1)
    $exitCode = $LASTEXITCODE
    Write-StepExitCode $Step $exitCode
    if ($exitCode -ne 0) {
        $output | ForEach-Object { Write-Host "[$scriptName] mysql: $_" }
        throw "MySQL command failed: $Step"
    }
    return (($output | ForEach-Object { [string] $_ }) -join "`n").Trim()
}

function Invoke-Migration {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Database,
        [Parameter(Mandatory = $true)]
        [string] $Step
    )

    $mysqlCommand = "mysql --default-character-set=utf8mb4 -uroot '$Database' < /verify/02-migration.sql"
    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
        sh -c $mysqlCommand 2>&1)
    $exitCode = $LASTEXITCODE
    Write-StepExitCode $Step $exitCode
    if ($exitCode -ne 0) {
        $output | ForEach-Object { Write-Host "[$scriptName] mysql: $_" }
        throw "Migration failed unexpectedly: $Step"
    }
}

function Assert-MigrationFails {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Database,
        [Parameter(Mandatory = $true)]
        [string] $ExpectedError,
        [Parameter(Mandatory = $true)]
        [string] $Step
    )

    $mysqlCommand = "mysql --default-character-set=utf8mb4 -uroot '$Database' < /verify/02-migration.sql"
    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
            sh -c $mysqlCommand 2>&1)
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    Write-StepExitCode $Step $exitCode
    if ($exitCode -eq 0) {
        throw "Migration unexpectedly accepted invalid database '$Database'"
    }
    $message = ($output | ForEach-Object { [string] $_ }) -join "`n"
    if (-not $message.Contains($ExpectedError)) {
        $output | ForEach-Object { Write-Host "[$scriptName] mysql: $_" }
        throw "Migration failed without expected error '$ExpectedError'"
    }
    Write-Host "[$scriptName] expected migration rejection database='$Database' error='$ExpectedError'"
}

function Get-WorkReportStructureFingerprint {
    param([Parameter(Mandatory = $true)][string] $Database)

    $sql = "SELECT SHA2(CONCAT(" +
        "COALESCE((SELECT GROUP_CONCAT(CONCAT_WS(':', COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, " +
        "COALESCE(COLUMN_DEFAULT, '<NULL>'), EXTRA) ORDER BY ORDINAL_POSITION SEPARATOR '|') " +
        "FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() " +
        "AND TABLE_NAME='project_work_report'), ''), '#', " +
        "COALESCE((SELECT GROUP_CONCAT(CONCAT_WS(':', INDEX_NAME, NON_UNIQUE, SEQ_IN_INDEX, " +
        "COLUMN_NAME) ORDER BY INDEX_NAME, SEQ_IN_INDEX SEPARATOR '|') " +
        "FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() " +
        "AND TABLE_NAME='project_work_report'), '')), 256)"
    return Invoke-MySqlScalar $Database $sql "fingerprint structure database=$Database"
}

function Get-WorkReportFingerprint {
    param([Parameter(Mandatory = $true)][string] $Database)

    $structure = Get-WorkReportStructureFingerprint $Database
    $rows = Invoke-MySqlScalar $Database `
        "SELECT SHA2(COALESCE(GROUP_CONCAT(CONCAT_WS(':', id, tenant_id, COALESCE(request_id, '<NULL>')) ORDER BY id SEPARATOR '|'), ''), 256) FROM project_work_report" `
        "fingerprint rows database=$Database"
    return "$structure|$rows"
}

function Assert-MigrationShape {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Database,
        [Parameter(Mandatory = $true)]
        [string] $Stage
    )

    $columnShape = Invoke-MySqlScalar $Database `
        "SELECT CONCAT_WS('|', DATA_TYPE, COLUMN_TYPE, IS_NULLABLE, CHARACTER_MAXIMUM_LENGTH) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_work_report' AND COLUMN_NAME='request_id'" `
        "$Stage inspect request_id column"
    Assert-Equal 'varchar|varchar(100)|YES|100' $columnShape "$Stage request_id shape mismatch"

    $indexShape = Invoke-MySqlScalar $Database `
        "SELECT CONCAT_WS('|', COUNT(*), GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR ','), MIN(NON_UNIQUE)) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_work_report' AND INDEX_NAME='uk_work_report_request_id'" `
        "$Stage inspect unique index"
    Assert-Equal '2|tenant_id,request_id|0' $indexShape "$Stage unique index shape mismatch"

    $procedureCount = Invoke-MySqlScalar $Database `
        "SELECT COUNT(*) FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA=DATABASE() AND ROUTINE_TYPE='PROCEDURE' AND ROUTINE_NAME='project_work_report_idempotency_20260730'" `
        "$Stage inspect migration procedure cleanup"
    Assert-Equal '0' $procedureCount "$Stage migration procedure was not removed"
}

try {
    foreach ($requiredPath in @($composePath, $baselineSchemaPath, $migrationPath, $projectModuleRoot)) {
        if (-not (Test-Path -LiteralPath $requiredPath)) {
            throw "Required path not found: $requiredPath"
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
    $baselineMount = "type=bind,source=$baselineSchemaPath,target=/verify/01-baseline.sql,readonly"
    $migrationMount = "type=bind,source=$migrationPath,target=/verify/02-migration.sql,readonly"
    & docker run -d --name $mysqlContainerName --publish '127.0.0.1::3306' `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" --env "MYSQL_DATABASE=$databaseName" `
        --mount $dataMount --mount $baselineMount --mount $migrationMount `
        mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated MySQL 8.4 container' $stepExitCode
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
            $waitOutput = & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName `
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
    Write-StepExitCode "authenticated SELECT 1 attempt=$attempt/$waitAttempts" $waitExitCode
    if (-not $ready) {
        $waitOutput | ForEach-Object { Write-Host "[$scriptName] mysql: $_" }
        throw "MySQL did not become ready within $($waitAttempts * $waitIntervalSeconds) seconds"
    }

    & docker exec --env "MYSQL_PWD=$rootPassword" $mysqlContainerName sh -c `
        'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/01-baseline.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import pre-MC27 project schema' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Pre-MC27 project schema import failed'
    }

    $null = Invoke-MySqlScalar $databaseName `
        'ALTER TABLE project_work_report DROP INDEX uk_work_report_request_id, DROP COLUMN request_id' `
        'prepare pre-MC27 project schema fixture from authoritative schema'

    $preColumnCount = Invoke-MySqlScalar $databaseName `
        "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_work_report' AND COLUMN_NAME='request_id'" `
        'verify pre-MC27 request_id absence'
    Assert-Equal '0' $preColumnCount 'Pre-MC27 baseline unexpectedly contains request_id'
    $preIndexCount = Invoke-MySqlScalar $databaseName `
        "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_work_report' AND INDEX_NAME='uk_work_report_request_id'" `
        'verify pre-MC27 unique index absence'
    Assert-Equal '0' $preIndexCount 'Pre-MC27 baseline unexpectedly contains work-report unique index'
    $preProcedureCount = Invoke-MySqlScalar $databaseName `
        "SELECT COUNT(*) FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA=DATABASE() AND ROUTINE_NAME='project_work_report_idempotency_20260730'" `
        'verify pre-MC27 migration procedure absence'
    Assert-Equal '0' $preProcedureCount 'Pre-MC27 baseline unexpectedly contains migration procedure'
    $preMigrationFingerprint = Get-WorkReportStructureFingerprint $databaseName

    $null = Invoke-MySqlScalar $databaseName `
        'CREATE DATABASE mc27_invalid_shape CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; CREATE TABLE mc27_invalid_shape.project_work_report LIKE `ruoyi-vue-pro`.project_work_report; CREATE DATABASE mc27_duplicate_data CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; CREATE TABLE mc27_duplicate_data.project_work_report LIKE `ruoyi-vue-pro`.project_work_report' `
        'create isolated negative migration fixtures'
    $null = Invoke-MySqlScalar $invalidShapeDatabase `
        "ALTER TABLE project_work_report ADD COLUMN request_id VARCHAR(100) NULL AFTER id; ALTER TABLE project_work_report ADD UNIQUE KEY uk_work_report_request_id (request_id, tenant_id)" `
        'create invalid index-shape fixture'
    $null = Invoke-MySqlScalar $duplicateDataDatabase `
        "ALTER TABLE project_work_report ADD COLUMN request_id VARCHAR(100) NULL AFTER id; INSERT INTO project_work_report (request_id, project_id, process_task_id, report_user_id, report_dept_id, report_date, work_hours, progress_percent, report_content, tenant_id) VALUES ('mc27-duplicate-history', 1, 1, 1, 1, '2026-08-03', 1.0000, 10.0000, 'first', 927099), ('mc27-duplicate-history', 2, 2, 2, 2, '2026-08-03', 1.0000, 20.0000, 'second', 927099)" `
        'create duplicate historical-data fixture'

    Invoke-Migration $databaseName 'execute work-report migration first time'
    Assert-MigrationShape $databaseName 'first migration'
    $firstMigrationFingerprint = Get-WorkReportFingerprint $databaseName
    Assert-NotEqual $preMigrationFingerprint ($firstMigrationFingerprint.Split('|')[0]) `
        'First migration did not change the pre-MC27 table structure'

    Invoke-Migration $databaseName 'execute work-report migration second time'
    Assert-MigrationShape $databaseName 'second migration'
    $secondMigrationFingerprint = Get-WorkReportFingerprint $databaseName
    Assert-Equal $firstMigrationFingerprint $secondMigrationFingerprint `
        'Repeated migration changed work-report structure or data'

    $invalidShapeBefore = Get-WorkReportFingerprint $invalidShapeDatabase
    Assert-MigrationFails $invalidShapeDatabase `
        'WORK_REPORT_IDEMPOTENCY_INDEX_SHAPE_INVALID: uk_work_report_request_id' `
        'reject invalid unique-index shape'
    $invalidShapeAfter = Get-WorkReportFingerprint $invalidShapeDatabase
    Assert-Equal $invalidShapeBefore $invalidShapeAfter `
        'Rejected invalid index-shape migration changed structure or data'
    $invalidProcedureCount = Invoke-MySqlScalar $invalidShapeDatabase `
        "DROP PROCEDURE IF EXISTS project_work_report_idempotency_20260730; SELECT COUNT(*) FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA=DATABASE() AND ROUTINE_NAME='project_work_report_idempotency_20260730'" `
        'clean invalid-shape migration procedure'
    Assert-Equal '0' $invalidProcedureCount 'Invalid-shape migration procedure cleanup failed'

    $duplicateDataBefore = Get-WorkReportFingerprint $duplicateDataDatabase
    Assert-MigrationFails $duplicateDataDatabase `
        'WORK_REPORT_IDEMPOTENCY_DUPLICATE_DATA: tenant_id/request_id' `
        'reject duplicate historical request IDs'
    $duplicateDataAfter = Get-WorkReportFingerprint $duplicateDataDatabase
    Assert-Equal $duplicateDataBefore $duplicateDataAfter `
        'Rejected duplicate-data migration changed structure or data'
    $duplicateProcedureCount = Invoke-MySqlScalar $duplicateDataDatabase `
        "DROP PROCEDURE IF EXISTS project_work_report_idempotency_20260730; SELECT COUNT(*) FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA=DATABASE() AND ROUTINE_NAME='project_work_report_idempotency_20260730'" `
        'clean duplicate-data migration procedure'
    Assert-Equal '0' $duplicateProcedureCount 'Duplicate-data migration procedure cleanup failed'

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

    $oldReports = @(Get-ChildItem -LiteralPath $projectModuleRoot -Recurse -File `
        -Filter "TEST-*$testClass.xml" -ErrorAction SilentlyContinue)
    foreach ($oldReport in $oldReports) {
        Remove-Item -LiteralPath $oldReport.FullName -Force
    }

    $jdbcUrl = "jdbc:mysql://host.docker.internal:$hostPort/$databaseName" +
        '?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai'
    & docker compose -f $composePath --profile tools run --rm --no-deps -T `
        --name $mavenContainerName `
        --env "HANDOVER_JDBC_URL=$jdbcUrl" `
        --env 'HANDOVER_DB_USERNAME=root' `
        --env "HANDOVER_DB_PASSWORD=$rootPassword" `
        --env 'WORK_REPORT_IDEMPOTENCY_ISOLATED_DB=true' `
        maven timeout --signal=TERM --kill-after=30s "${TimeoutSeconds}s" `
        mvn -q -o `
        -pl 'yudao-module-project/yudao-module-project-api,yudao-module-project/yudao-module-project-biz' `
        "-Dtest=$testClass" `
        '-Dsurefire.failIfNoSpecifiedTests=false' `
        test
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'run work-report idempotency MySQL integration test' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'Work-report idempotency MySQL integration test failed'
    }

    $reports = @(Get-ChildItem -LiteralPath $projectModuleRoot -Recurse -File `
        -Filter "TEST-*$testClass.xml" -ErrorAction SilentlyContinue)
    Assert-Equal 1 $reports.Count 'Expected exactly one fresh Surefire report for the MC27 MySQL IT'
    [xml] $report = Get-Content -LiteralPath $reports[0].FullName -Raw
    $suite = $report.testsuite
    if ($null -eq $suite) {
        throw "Surefire report has no testsuite root: $($reports[0].FullName)"
    }
    Assert-Equal '2' $suite.tests 'MC27 MySQL IT must execute exactly two tests'
    Assert-Equal '0' $suite.skipped 'MC27 MySQL IT must not skip tests'
    Assert-Equal '0' $suite.failures 'MC27 MySQL IT reported failures'
    Assert-Equal '0' $suite.errors 'MC27 MySQL IT reported errors'
    $methodNames = @($suite.testcase | ForEach-Object { [string] $_.name })
    foreach ($requiredMethod in @(
        'repeatableReadDuplicateThenCurrentReadSeesCommittedWinner',
        'uniqueRequestIdIsTenantScoped'
    )) {
        if ($methodNames -cnotcontains $requiredMethod) {
            throw "Surefire report is missing MC27 test method '$requiredMethod'"
        }
    }
    Write-Host ("[$scriptName] report tests=$($suite.tests) skipped=$($suite.skipped) " +
        "failures=$($suite.failures) errors=$($suite.errors) path='$($reports[0].FullName)'")

    $resultCode = 0
} catch {
    Write-Host "[$scriptName] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    $cleanupExitCode = Remove-ExactContainer $mavenContainerName 'Maven'
    if ($cleanupExitCode -ne 0) {
        $resultCode = 1
    }

    $cleanupExitCode = Remove-ExactContainer $mysqlContainerName 'MySQL'
    if ($cleanupExitCode -ne 0) {
        $resultCode = 1
    }
    if ($volumeCreated) {
        $null = & docker volume rm -f $volumeName
        $cleanupExitCode = $LASTEXITCODE
        Write-StepExitCode 'remove exact isolated MySQL volume' $cleanupExitCode
        if ($cleanupExitCode -ne 0) {
            $resultCode = 1
        }
    }
}

if ($resultCode -eq 0) {
    Write-Host "[$scriptName] SELF-CHECK PASS migrationRuns=2 negativeCases=2 tests=2 cleanup=passed"
} else {
    Write-Host "[$scriptName] SELF-CHECK FAIL exit=$resultCode"
}

exit $resultCode
