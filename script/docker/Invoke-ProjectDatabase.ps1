[CmdletBinding()]
param(
    [ValidateSet('Clean', 'Fresh', 'Upgrade', 'Migration', 'Seed')]
    [string] $Mode = 'Upgrade',

    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string] $MySqlContainerName,

    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string] $MySqlRootPassword,

    [ValidateNotNullOrEmpty()]
    [string] $DatabaseName = 'ruoyi-vue-pro',

    [switch] $DeployBpm,

    [string] $BpmBaseUrl,

    [string] $BpmToken,

    [ValidateRange(1, [long]::MaxValue)]
    [long] $TenantId = 1,

    [switch] $AllowDestructiveClean
)

$ErrorActionPreference = 'Stop'
if (Test-Path -LiteralPath 'Variable:\PSNativeCommandUseErrorActionPreference') {
    $PSNativeCommandUseErrorActionPreference = $false
}

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$authoritativeDatabaseName = 'ruoyi-vue-pro'
$isolatedContainerNamePattern = '^zxjx-db-p2-002-'
$isolatedContainerLabelKey = 'com.zxjx.task'
$isolatedContainerLabelValue = 'DB-P2-002-R1'
$baseSchemaPath = Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql'
$projectSchemaPath = Join-Path $repoRoot 'db\schema.sql'
$seedPath = Join-Path $repoRoot 'db\seed.sql'
$compatMigrationPath = Join-Path $repoRoot 'db\project_form_group_compat_migration_20260811.sql'
$fieldCompatMigrationPath = Join-Path $repoRoot 'db\project_form_field_compat_migration_20260811.sql'
$listColumnCompatMigrationPath = Join-Path $repoRoot 'db\project_list_column_compat_migration_20260811.sql'
$materialItemCompatMigrationPath = Join-Path $repoRoot 'db\project_material_requisition_item_compat_migration_20260813.sql'
$nodeGateCompatMigrationPath = Join-Path $repoRoot 'db\project_plan_approval_node_gate_migration_20260813.sql'
$planApprovalContractMigrationPath = Join-Path $repoRoot 'db\project_plan_approval_contract_migration_20260824.sql'
$activeUsernameMigrationPath = Join-Path $repoRoot 'db\system_active_username_compat_migration_20260820.sql'
$technicalPrepareMigrationPath = Join-Path $repoRoot 'db\project_technical_prepare_fields_migration_20260820.sql'
$baseTypeCompatMigrationPath = Join-Path $repoRoot 'db\project_base_type_compat_migration_20260821.sql'
$workReportPermissionMigrationPath = Join-Path $repoRoot 'db\project_work_report_create_permission_migration_20260821.sql'
$qwenCredentialMigrationPath = Join-Path $repoRoot 'db\project_ai_qwen_credential_migration_20260821.sql'
$qwenCredentialPermissionMigrationPath = Join-Path $repoRoot 'db\project_ai_qwen_credential_permission_migration_20260821.sql'
$aiRuleMigrationPath = Join-Path $repoRoot 'db\project_ai_rule_migration_20260824.sql'
$acceptanceApplicationMigrationPath = Join-Path $repoRoot 'db\project_acceptance_application_migration_20260821.sql'
$attachmentPermissionMigrationPath = Join-Path $repoRoot 'db\project_attachment_permission_migration_20260822.sql'
$workReportCompletedQtyMigrationPath = Join-Path $repoRoot 'db\project_work_report_completed_qty_migration_20260822.sql'
$costLedgerWorkHoursMigrationPath = Join-Path $repoRoot 'db\project_cost_ledger_work_hours_migration_20260824.sql'
$aiAnalysisSnapshotMigrationPath = Join-Path $repoRoot 'db\project_ai_analysis_snapshot_migration_20260824.sql'
$dispatchHistoryAuditMigrationPath = Join-Path $repoRoot 'db\project_dispatch_history_audit_migration_20260825.sql'
$warrantyMigrationPath = Join-Path $repoRoot 'db\project_warranty_migration_20260825.sql'
$processTaskPlanDatesMigrationPath = Join-Path $repoRoot 'db\project_process_task_plan_dates_migration_20260824.sql'
$projectOpenedDefaultMigrationPath = Join-Path $repoRoot 'db\project_opened_default_migration_20260828.sql'
$deployBpmScriptPath = Join-Path $repoRoot 'script\bpmn\deploy-project-processes.ps1'
$migrationEntryPath = Join-Path $repoRoot 'db\project_database_migrations.sql'
$migrationPaths = @(
    $compatMigrationPath,
    $fieldCompatMigrationPath,
    $listColumnCompatMigrationPath,
    $materialItemCompatMigrationPath,
    $nodeGateCompatMigrationPath,
    $planApprovalContractMigrationPath,
    $activeUsernameMigrationPath,
    (Join-Path $repoRoot 'db\bpm_schema_migration_20260804.sql'),
    (Join-Path $repoRoot 'db\project_plan_reference_compat_migration_20260811.sql'),
    (Join-Path $repoRoot 'db\project_cost_ledger_compat_migration_20260804.sql'),
    (Join-Path $repoRoot 'db\project_custom_index_compat_migration_20260804.sql'),
    (Join-Path $repoRoot 'db\project_approval_lock_index_migration_20260717.sql'),
    (Join-Path $repoRoot 'db\project_work_report_idempotency_migration_20260730.sql'),
    $workReportCompletedQtyMigrationPath,
    $costLedgerWorkHoursMigrationPath,
    (Join-Path $repoRoot 'db\project_revised_flow_migration_20260713.sql'),
    (Join-Path $repoRoot 'db\project_outsourcing_migration_20260723.sql'),
    $technicalPrepareMigrationPath,
    $baseTypeCompatMigrationPath,
    $workReportPermissionMigrationPath,
    $acceptanceApplicationMigrationPath,
    $qwenCredentialMigrationPath,
    $qwenCredentialPermissionMigrationPath,
    $aiRuleMigrationPath,
    (Join-Path $repoRoot 'db\tenant_package_menu_policy_migration_20260810.sql'),
    $attachmentPermissionMigrationPath,
    $aiAnalysisSnapshotMigrationPath,
    $dispatchHistoryAuditMigrationPath,
    $warrantyMigrationPath,
    $processTaskPlanDatesMigrationPath,
    $projectOpenedDefaultMigrationPath
)
$compatibilityCleanupRequired = $false

function Invoke-MySql {
    param(
        [Parameter(Mandatory = $true)] [string] $Sql,
        [string] $Database = $DatabaseName
    )

    $output = @(& docker exec --env "MYSQL_PWD=$MySqlRootPassword" $MySqlContainerName `
        mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names `
        "--database=$Database" "--execute=$Sql" 2>&1)
    $exitCode = $LASTEXITCODE
    if ($exitCode -ne 0) {
        $output | ForEach-Object { Write-Host "[Invoke-ProjectDatabase] mysql: $_" }
        throw "MySQL command failed exit=$exitCode database=$Database"
    }
    return $output
}

function Invoke-MySqlFile {
    param(
        [Parameter(Mandatory = $true)] [string] $Path,
        [switch] $ContinueOnError
    )

    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw "SQL file not found: $Path"
    }
    $containerPath = '/tmp/project-database-entry.sql'
    & docker cp $Path "${MySqlContainerName}:$containerPath" | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to copy SQL file: $Path"
    }
    $mysqlCommand = 'mysql --default-character-set=utf8mb4 -uroot --database="$1" < /tmp/project-database-entry.sql'
    $output = @(& docker exec --env "MYSQL_PWD=$MySqlRootPassword" $MySqlContainerName `
        sh -c $mysqlCommand sh $DatabaseName 2>&1)
    $exitCode = $LASTEXITCODE
    if ($exitCode -ne 0) {
        if ($ContinueOnError) {
            $script:compatibilityCleanupRequired = $true
        }
        $output | ForEach-Object { Write-Host "[Invoke-ProjectDatabase] mysql file: $_" }
        throw "SQL file failed exit=$exitCode path=$Path"
    }
    Write-Host "[Invoke-ProjectDatabase] applied file=$([System.IO.Path]::GetFileName($Path))"
}

function Invoke-MigrationEntry {
    if (-not (Test-Path -LiteralPath $migrationEntryPath -PathType Leaf)) {
        throw "Migration entry not found: $migrationEntryPath"
    }
    $migrationContainerDirectory = '/migration'
    & docker exec $MySqlContainerName mkdir -p $migrationContainerDirectory
    if ($LASTEXITCODE -ne 0) { throw 'Failed to prepare migration directory' }
    foreach ($migrationPath in $migrationPaths) {
        $containerPath = "$migrationContainerDirectory/$([System.IO.Path]::GetFileName($migrationPath))"
        & docker cp $migrationPath "${MySqlContainerName}:$containerPath" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "Failed to copy migration: $migrationPath" }
    }
    & docker cp $migrationEntryPath "${MySqlContainerName}:$migrationContainerDirectory/project_database_migrations.sql" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to copy migration entry' }
    $output = @(& docker exec --env "MYSQL_PWD=$MySqlRootPassword" $MySqlContainerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot --database="$1" < /migration/project_database_migrations.sql' sh $DatabaseName 2>&1)
    $exitCode = $LASTEXITCODE
    if ($exitCode -ne 0) {
        try {
            Remove-CompatibilityProcedures
        } catch {
            Write-Host "[Invoke-ProjectDatabase] compatibility cleanup error: $($_.Exception.Message)"
        }
        $output | ForEach-Object { Write-Host "[Invoke-ProjectDatabase] migration: $_" }
        throw "Migration entry failed exit=$exitCode"
    }
    Write-Host '[Invoke-ProjectDatabase] applied file=project_database_migrations.sql'
}

function Remove-CompatibilityProcedures {
    Write-Host '[Invoke-ProjectDatabase] compatibility cleanup started'
    for ($cleanupAttempt = 1; $cleanupAttempt -le 10; $cleanupAttempt++) {
        & docker exec --env "MYSQL_PWD=$MySqlRootPassword" $MySqlContainerName `
            mysql --default-character-set=utf8mb4 -uroot --database=$DatabaseName `
            --execute='DROP PROCEDURE IF EXISTS project_form_group_compat_migration_20260811; DROP PROCEDURE IF EXISTS project_form_field_compat_migration_20260811; DROP PROCEDURE IF EXISTS project_list_column_compat_migration_20260811; DROP PROCEDURE IF EXISTS project_material_requisition_item_compat_migration_20260813; DROP PROCEDURE IF EXISTS project_plan_approval_node_gate_migration_20260813; DROP PROCEDURE IF EXISTS project_plan_approval_contract_migration_20260824; DROP PROCEDURE IF EXISTS system_active_username_compat_migration_20260820; DROP PROCEDURE IF EXISTS project_technical_prepare_fields_migration_20260820; DROP PROCEDURE IF EXISTS project_base_type_compat_migration_20260821; DROP PROCEDURE IF EXISTS project_ai_qwen_credential_permission_migration_20260821; DROP PROCEDURE IF EXISTS project_dispatch_history_audit_migration_20260825; DROP PROCEDURE IF EXISTS project_work_report_completed_qty_20260822; DROP PROCEDURE IF EXISTS project_cost_ledger_work_hours_20260824; DROP PROCEDURE IF EXISTS project_process_task_plan_dates_migration_20260824;' `
            2>$null | Out-Null
        $cleanupExitCode = $LASTEXITCODE
        $remainingOutput = @(& docker exec --env "MYSQL_PWD=$MySqlRootPassword" $MySqlContainerName `
            mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names --database=$DatabaseName `
            --execute="SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = DATABASE() AND routine_name IN ('project_form_group_compat_migration_20260811', 'project_form_field_compat_migration_20260811', 'project_list_column_compat_migration_20260811', 'project_material_requisition_item_compat_migration_20260813', 'project_plan_approval_node_gate_migration_20260813', 'project_plan_approval_contract_migration_20260824', 'system_active_username_compat_migration_20260820', 'project_technical_prepare_fields_migration_20260820', 'project_base_type_compat_migration_20260821', 'project_ai_qwen_credential_permission_migration_20260821', 'project_dispatch_history_audit_migration_20260825', 'project_work_report_completed_qty_20260822', 'project_cost_ledger_work_hours_20260824', 'project_process_task_plan_dates_migration_20260824');" `
            2>$null)
        $remainingExitCode = $LASTEXITCODE
        if ($cleanupExitCode -eq 0 -and $remainingExitCode -eq 0 -and [string]($remainingOutput | Select-Object -Last 1) -eq '0') {
            Write-Host '[Invoke-ProjectDatabase] compatibility cleanup passed'
            return
        }
        Start-Sleep -Milliseconds 100
    }
    throw 'Compatibility routine cleanup failed or left a temporary routine behind'
}

function Invoke-PreSeedCompatibilityMigration {
    Invoke-MySqlFile -Path $compatMigrationPath -ContinueOnError
    Invoke-MySqlFile -Path $fieldCompatMigrationPath -ContinueOnError
    Invoke-MySqlFile -Path $listColumnCompatMigrationPath -ContinueOnError
    Invoke-MySqlFile -Path $materialItemCompatMigrationPath -ContinueOnError
    Invoke-MySqlFile -Path $nodeGateCompatMigrationPath -ContinueOnError
}

function Invoke-DatabaseClean {
    if (-not $AllowDestructiveClean) {
        throw 'Clean requires -AllowDestructiveClean and is intended only for isolated verification databases'
    }
    if ($MySqlContainerName -notmatch $isolatedContainerNamePattern) {
        throw "Refusing destructive clean for shared container or non-isolated target: $MySqlContainerName"
    }
    $inspectFormat = "{{ index .Config.Labels `"$isolatedContainerLabelKey`" }}"
    $labelOutput = @(& docker inspect --format $inspectFormat $MySqlContainerName 2>&1)
    if ($LASTEXITCODE -ne 0) {
        throw "Refusing destructive clean: cannot inspect isolated container identity: $MySqlContainerName"
    }
    $actualLabel = ([string]($labelOutput | Select-Object -Last 1)).Trim()
    if ($actualLabel -ne $isolatedContainerLabelValue) {
        throw "Refusing destructive clean: required Docker label is missing or invalid: $isolatedContainerLabelKey"
    }
    Invoke-MySql -Database 'mysql' -Sql (
        "DROP DATABASE IF EXISTS ``$DatabaseName``; " +
        "CREATE DATABASE ``$DatabaseName`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
    ) | Out-Null
    Write-Host "[Invoke-ProjectDatabase] clean database=$DatabaseName"
}

function Invoke-BpmDeployment {
    if (-not $DeployBpm) { return }
    if ([string]::IsNullOrWhiteSpace($BpmBaseUrl) -or [string]::IsNullOrWhiteSpace($BpmToken)) {
        throw '-DeployBpm requires -BpmBaseUrl and -BpmToken'
    }
    if (-not (Test-Path -LiteralPath $deployBpmScriptPath -PathType Leaf)) {
        throw "BPM deployment script not found: $deployBpmScriptPath"
    }
    & pwsh -NoProfile -File $deployBpmScriptPath `
        -BaseUrl $BpmBaseUrl `
        -Token $BpmToken `
        -TenantId $TenantId
    $exitCode = $LASTEXITCODE
    if ($exitCode -ne 0) {
        throw "Formal BPM deployment failed exit=$exitCode"
    }
    Write-Host '[Invoke-ProjectDatabase] formal BPM deployment passed'
}

try {
    if ($DatabaseName -ne $authoritativeDatabaseName) {
        throw "Only the authoritative database name is supported: $authoritativeDatabaseName"
    }
    if ($Mode -eq 'Clean') {
        Invoke-DatabaseClean
        Invoke-MySqlFile -Path $baseSchemaPath
        Invoke-MySqlFile -Path $projectSchemaPath
        Invoke-PreSeedCompatibilityMigration
        Invoke-MySqlFile -Path $seedPath
        Invoke-MigrationEntry
        Write-Host '[Invoke-ProjectDatabase] clean database, schema, seed, and migrations passed'
        Invoke-BpmDeployment
        Write-Host "[Invoke-ProjectDatabase] mode=$Mode database=$DatabaseName passed"
        exit 0
    }

    if ($Mode -in @('Fresh', 'Upgrade')) {
        if ($Mode -eq 'Fresh') {
            Invoke-MySqlFile -Path $baseSchemaPath
        }
        Invoke-MySqlFile -Path $projectSchemaPath
        Invoke-PreSeedCompatibilityMigration
        Invoke-MigrationEntry
    }

    if ($Mode -in @('Fresh', 'Upgrade', 'Seed')) {
        if ($Mode -eq 'Seed') {
            Invoke-PreSeedCompatibilityMigration
        }
        Invoke-MySqlFile -Path $seedPath
    }

    if ($Mode -in @('Fresh', 'Upgrade', 'Migration')) {
        Invoke-MigrationEntry
    }

    if ($Mode -eq 'Fresh') {
        Write-Host '[Invoke-ProjectDatabase] fresh schema, seed, and migrations passed'
    }
    Invoke-BpmDeployment
    Write-Host "[Invoke-ProjectDatabase] mode=$Mode database=$DatabaseName passed"
    exit 0
} catch {
    if ($script:compatibilityCleanupRequired) {
        try {
            Remove-CompatibilityProcedures
        } catch {
            Write-Host "[Invoke-ProjectDatabase] compatibility cleanup error: $($_.Exception.Message)"
        }
    }
    Write-Host "[Invoke-ProjectDatabase] ERROR: $($_.Exception.Message)"
    exit 1
}
