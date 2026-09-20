$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$baseSchemaPath = (Resolve-Path (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql')).Path
$projectSchemaPath = (Resolve-Path (Join-Path $repoRoot 'db\schema.sql')).Path
$seedPath = (Resolve-Path (Join-Path $repoRoot 'db\seed.sql')).Path
$migrationPath = (Resolve-Path (Join-Path $repoRoot 'db\project_revised_flow_migration_20260713.sql')).Path
$validFixturePath = (Resolve-Path (Join-Path $PSScriptRoot 'fixtures\revised-flow-valid-upgrade.sql')).Path
$invalidFixturePath = (Resolve-Path (Join-Path $PSScriptRoot 'fixtures\revised-flow-invalid-upgrade.sql')).Path
$verificationPath = (Resolve-Path (Join-Path $PSScriptRoot 'fixtures\revised-flow-verification.sql')).Path
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-revised-flow-mysql-$suffix"
$volumeName = "zxjx-revised-flow-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "revised-flow-verify-$suffix"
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

    Write-Host "[verify-revised-flow-migration] $Step exit=$ExitCode"
}

function Invoke-MySqlFile {
    param(
        [Parameter(Mandatory = $true)]
        [string] $ContainerPath,
        [Parameter(Mandatory = $true)]
        [string] $Step
    )

    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName sh -c `
            "mysql --default-character-set=utf8mb4 -uroot '$databaseName' < '$ContainerPath'" 2>&1)
        $stepExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    $output | ForEach-Object { Write-Host "[verify-revised-flow-migration] mysql: $_" }
    Write-StepExitCode $Step $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "$Step failed"
    }
}

function Invoke-ExpectedMigrationFailure {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step
    )

    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName sh -c `
            "mysql --default-character-set=utf8mb4 -uroot '$databaseName' < '/verify/04-migration.sql'" 2>&1)
        $stepExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    $output | ForEach-Object { Write-Host "[verify-revised-flow-migration] mysql-expected-error: $_" }
    Write-StepExitCode $Step $stepExitCode
    if ($stepExitCode -eq 0) {
        throw "$Step unexpectedly succeeded"
    }
    if (($output -join "`n") -notmatch 'REVISED_FLOW_REINSPECTION_CLASSIFICATION_FAILED') {
        throw "$Step failed for an unexpected reason"
    }
}

function Invoke-MySqlCommand {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Sql,
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [bool] $UseDatabase = $true
    )

    $arguments = @('exec', '--env', "MYSQL_PWD=$rootPassword", $containerName,
        'mysql', '--default-character-set=utf8mb4', '-uroot', '--batch', '--skip-column-names')
    $arguments += @('--execute', $Sql)
    if ($UseDatabase) {
        $arguments += $databaseName
    }

    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& docker @arguments 2>&1)
        $stepExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    $output | ForEach-Object { Write-Host "[verify-revised-flow-migration] mysql: $_" }
    Write-StepExitCode $Step $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "$Step failed"
    }
}

try {
    foreach ($requiredPath in @($baseSchemaPath, $projectSchemaPath, $seedPath, $migrationPath,
            $validFixturePath, $invalidFixturePath, $verificationPath)) {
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
    $migrationMount = "type=bind,source=$migrationPath,target=/verify/04-migration.sql,readonly"
    $validFixtureMount = "type=bind,source=$validFixturePath,target=/verify/10-valid-fixture.sql,readonly"
    $invalidFixtureMount = "type=bind,source=$invalidFixturePath,target=/verify/11-invalid-fixture.sql,readonly"
    $verificationMount = "type=bind,source=$verificationPath,target=/verify/20-verification.sql,readonly"

    & docker run -d --name $containerName `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --mount $dataMount `
        --mount $baseSchemaMount `
        --mount $projectSchemaMount `
        --mount $seedMount `
        --mount $migrationMount `
        --mount $validFixtureMount `
        --mount $invalidFixtureMount `
        --mount $verificationMount `
        mysql:8.4 `
        --character-set-server=utf8mb4 `
        --collation-server=utf8mb4_unicode_ci `
        --default-time-zone=+08:00
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated MySQL 8.4 container' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $containerName"
    }
    $containerCreated = $true

    $ready = $false
    $waitExitCode = 1
    $waitOutput = @()
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $previousErrorActionPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            $waitOutput = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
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
    Write-StepExitCode "authenticated SELECT 1 (attempt $attempt/$waitAttempts)" $waitExitCode
    if (-not $ready) {
        $waitOutput | ForEach-Object { Write-Host "[verify-revised-flow-migration] mysql: $_" }
        throw "MySQL did not become ready within $($waitAttempts * $waitIntervalSeconds) seconds"
    }

    Invoke-MySqlFile '/verify/01-base.sql' 'fresh import base schema'
    Invoke-MySqlFile '/verify/02-project.sql' 'fresh import project schema'
    Invoke-MySqlFile '/verify/03-seed.sql' 'fresh seed first run'
    Invoke-MySqlFile '/verify/03-seed.sql' 'fresh seed idempotent rerun'
    Invoke-MySqlFile '/verify/04-migration.sql' 'fresh migration first run'
    Invoke-MySqlFile '/verify/04-migration.sql' 'fresh migration idempotent rerun'
    Invoke-MySqlFile '/verify/20-verification.sql' 'load fresh verification procedures'
    Invoke-MySqlCommand 'CALL verify_revised_flow_fresh();' 'assert fresh schema and seed state'

    Invoke-MySqlCommand 'DROP DATABASE IF EXISTS `ruoyi-vue-pro`; CREATE DATABASE `ruoyi-vue-pro` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;' `
        'reset isolated database for upgrade path' $false
    Invoke-MySqlFile '/verify/01-base.sql' 'upgrade import base schema'
    Invoke-MySqlFile '/verify/02-project.sql' 'upgrade import current schema baseline'
    Invoke-MySqlFile '/verify/10-valid-fixture.sql' 'downgrade shape and insert valid legacy fixtures'
    Invoke-MySqlFile '/verify/03-seed.sql' 'upgrade seed first run'
    Invoke-MySqlFile '/verify/03-seed.sql' 'upgrade seed idempotent rerun'
    Invoke-MySqlFile '/verify/04-migration.sql' 'valid upgrade migration first run'
    Invoke-MySqlFile '/verify/20-verification.sql' 'load upgrade verification procedures'
    Invoke-MySqlCommand 'CALL verify_revised_flow_valid_first();' 'assert valid upgrade first run'
    Invoke-MySqlFile '/verify/04-migration.sql' 'valid upgrade migration idempotent rerun'
    Invoke-MySqlCommand 'CALL verify_revised_flow_valid_rerun();' 'assert valid upgrade rerun stability'

    Invoke-MySqlCommand 'DROP DATABASE IF EXISTS `ruoyi-vue-pro`; CREATE DATABASE `ruoyi-vue-pro` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;' `
        'reset isolated database for invalid upgrade path' $false
    Invoke-MySqlFile '/verify/01-base.sql' 'invalid upgrade import base schema'
    Invoke-MySqlFile '/verify/02-project.sql' 'invalid upgrade import current schema baseline'
    Invoke-MySqlFile '/verify/11-invalid-fixture.sql' 'downgrade shape and insert invalid legacy fixtures'
    Invoke-ExpectedMigrationFailure 'invalid classification first run fails loudly'
    Invoke-MySqlFile '/verify/20-verification.sql' 'load invalid verification procedures'
    Invoke-MySqlCommand 'CALL verify_revised_flow_invalid_first();' 'assert durable invalid diagnostics'
    Invoke-ExpectedMigrationFailure 'invalid classification rerun fails loudly'
    Invoke-MySqlCommand 'CALL verify_revised_flow_invalid_rerun();' 'assert invalid rerun stability'

    $resultCode = 0
    Write-Host '[verify-revised-flow-migration] fresh, valid-upgrade, and invalid-upgrade verification passed'
} catch {
    Write-Host "[verify-revised-flow-migration] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($containerCreated) {
        & docker rm -f $containerName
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
