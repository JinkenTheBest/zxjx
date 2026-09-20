[CmdletBinding()]
param(
    [ValidateSet('Upgrade', 'Fresh', 'Clean', 'OrderedMigrationCleanup', 'NodeGateRed', 'NodeGateMissingTable', 'NodeGateNonInnoDb', 'IncompatibleNodeGate', 'NodeGateLockContention', 'MaterialItemRed', 'MaterialItemMissingTable', 'MaterialItemNonInnoDb', 'IncompatibleMaterialItem', 'MaterialItemLockContention', 'ListColumnRed', 'ListColumnMissingTable', 'ListColumnNonInnoDb', 'Incompatible', 'IncompatibleField', 'IncompatibleListColumn', 'ListColumnLockContention', 'LockContention', 'SeedMigration', 'ConcurrentCompat', 'ConcurrentEntry')]
    [string] $Scenario = 'Upgrade'
)

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-db-p2-002-upgrade-$suffix"
$volumeName = "zxjx-db-p2-002-upgrade-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "db-p2-002-$suffix"
$entryPath = Join-Path $repoRoot 'script\docker\Invoke-ProjectDatabase.ps1'
$baseSchemaPath = Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql'
$projectSchemaPath = Join-Path $repoRoot 'db\schema.sql'
$seedPath = Join-Path $repoRoot 'db\seed.sql'
$compatMigrationPath = Join-Path $repoRoot 'db\project_form_group_compat_migration_20260811.sql'
$fieldCompatMigrationPath = Join-Path $repoRoot 'db\project_form_field_compat_migration_20260811.sql'
$listColumnCompatMigrationPath = Join-Path $repoRoot 'db\project_list_column_compat_migration_20260811.sql'
$materialItemCompatMigrationPath = Join-Path $repoRoot 'db\project_material_requisition_item_compat_migration_20260813.sql'
$nodeGateCompatMigrationPath = Join-Path $repoRoot 'db\project_plan_approval_node_gate_migration_20260813.sql'
$activeUsernameMigrationPath = Join-Path $repoRoot 'db\system_active_username_compat_migration_20260820.sql'
$technicalPrepareMigrationPath = Join-Path $repoRoot 'db\project_technical_prepare_fields_migration_20260820.sql'
$workReportPermissionMigrationPath = Join-Path $repoRoot 'db\project_work_report_create_permission_migration_20260821.sql'
$qwenCredentialPermissionMigrationPath = Join-Path $repoRoot 'db\project_ai_qwen_credential_permission_migration_20260821.sql'
$attachmentPermissionMigrationPath = Join-Path $repoRoot 'db\project_attachment_permission_migration_20260822.sql'

$containerCreated = $false
$volumeCreated = $false
$resultCode = 1

function Invoke-MySqlQuery {
    param(
        [Parameter(Mandatory = $true)] [string] $Sql,
        [switch] $AllowFailure
    )

    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
        mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names `
        "--database=$databaseName" "--execute=$Sql" 2>&1)
    $exitCode = $LASTEXITCODE
    if (-not $AllowFailure -and $exitCode -ne 0) {
        $output | ForEach-Object { Write-Host "[db-upgrade-test] mysql: $_" }
        throw "MySQL query failed with exit=$exitCode"
    }
    return [pscustomobject]@{ ExitCode = $exitCode; Output = $output }
}

function Invoke-MySqlFile {
    param(
        [Parameter(Mandatory = $true)] [string] $LocalPath,
        [Parameter(Mandatory = $true)] [string] $ContainerPath
    )

    & docker cp $LocalPath "${containerName}:$ContainerPath"
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to copy SQL file: $LocalPath"
    }
    $result = Invoke-MySqlQuery `
        -Sql "SOURCE $ContainerPath" `
        -AllowFailure
    if ($result.ExitCode -ne 0) {
        $result.Output | ForEach-Object { Write-Host "[db-upgrade-test] mysql: $_" }
        throw "SQL file failed: $LocalPath"
    }
}

function Get-Scalar {
    param([Parameter(Mandatory = $true)] [string] $Sql)

    return ((Invoke-MySqlQuery -Sql $Sql).Output | ForEach-Object { [string] $_ } | Select-Object -Last 1).Trim()
}

function Get-State {
    $tableCount = Get-Scalar "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order';"
    $costPlanColumn = Get-Scalar "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_cost_apply' AND column_name='plan_approval_id';"
    $materialPlanColumn = Get-Scalar "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_material_requisition' AND column_name='plan_approval_id';"
    $attachmentMenuState = Get-Scalar @"
SELECT CONCAT(
    COUNT(*), '|',
    COUNT(DISTINCT id), '|',
    COUNT(DISTINCT permission), '|',
    COALESCE(SUM(status = 0 AND deleted = b'0'), 0)
)
FROM system_menu
WHERE id IN (7936, 7937, 7938)
  AND permission IN ('project:attachment:query','project:attachment:create','project:attachment:delete');
"@
    $attachmentMenuParts = $attachmentMenuState -split '\|'
    $attachmentRoleMenus = Get-Scalar "SELECT COUNT(*) FROM system_role_menu rm INNER JOIN system_menu m ON m.id=rm.menu_id WHERE rm.deleted=b'0' AND m.permission LIKE 'project:attachment:%';"
    $attachmentRoleMenusOutsidePackage = Get-Scalar @"
SELECT COUNT(*)
FROM system_role_menu rm
INNER JOIN system_menu m ON m.id = rm.menu_id
WHERE rm.deleted = b'0'
  AND m.deleted = b'0'
  AND m.permission LIKE 'project:attachment:%'
  AND NOT EXISTS (
      SELECT 1
      FROM system_tenant_package p
      WHERE p.deleted = b'0'
        AND p.id <> 0
        AND JSON_CONTAINS(p.menu_ids, CAST(rm.menu_id AS JSON), '$')
  );
"@
    $flowableTable = Get-Scalar "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='ACT_RE_PROCDEF';"
    $flowableDefinitions = if ($flowableTable -eq '1') { Get-Scalar "SELECT COUNT(*) FROM ACT_RE_PROCDEF WHERE KEY_ IN ('project_cost_apply','project_material_requisition','project_plan_approval');" } else { '0' }
    $packageProjectMissing = Get-Scalar @"
WITH RECURSIVE project_tree AS (
    SELECT id AS menu_id
    FROM system_menu
    WHERE id = 7800 AND status = 0 AND deleted = b'0'
    UNION ALL
    SELECT child.id
    FROM system_menu child
    INNER JOIN project_tree parent ON parent.menu_id = child.parent_id
    WHERE child.status = 0 AND child.deleted = b'0'
)
SELECT COUNT(*)
FROM system_tenant_package p
INNER JOIN project_tree project_menu
WHERE p.deleted = b'0'
  AND p.id <> 0
  AND NOT JSON_CONTAINS(p.menu_ids, CAST(project_menu.menu_id AS JSON), '$');
"@
    $packagePlatformContained = Get-Scalar @"
WITH RECURSIVE platform_tree AS (
    SELECT id
    FROM system_menu
    WHERE id IN (1138, 1225) AND status = 0 AND deleted = b'0'
    UNION ALL
    SELECT child.id
    FROM system_menu child
    INNER JOIN platform_tree parent ON parent.id = child.parent_id
    WHERE child.status = 0 AND child.deleted = b'0'
)
SELECT COUNT(*)
FROM system_tenant_package p
INNER JOIN platform_tree platform
WHERE p.deleted = b'0'
  AND p.id <> 0
  AND JSON_CONTAINS(p.menu_ids, CAST(platform.id AS JSON), '$');
"@
    $listColumnDeleted = Get-Scalar "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'project_list_column_def' AND column_name = 'deleted';"
    $materialItemDeleted = Get-Scalar "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'project_material_requisition_item' AND column_name = 'deleted';"
    return "$tableCount|$costPlanColumn|$materialPlanColumn|$($attachmentMenuParts[0])|$($attachmentMenuParts[1])|$($attachmentMenuParts[2])|$($attachmentMenuParts[3])|$attachmentRoleMenus|$attachmentRoleMenusOutsidePackage|$flowableDefinitions|$packageProjectMissing|$packagePlatformContained|$listColumnDeleted|$materialItemDeleted"
}

function Get-ActiveUsernameState {
    return Get-Scalar @"
SELECT CONCAT(
    (SELECT COUNT(*)
     FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'system_users' AND column_name = 'active_username'), '|',
    COALESCE((SELECT MAX(data_type)
              FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'system_users' AND column_name = 'active_username'), ''), '|',
    COALESCE((SELECT MAX(column_type)
              FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'system_users' AND column_name = 'active_username'), ''), '|',
    COALESCE((SELECT MAX(is_nullable)
              FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'system_users' AND column_name = 'active_username'), ''), '|',
    COALESCE((SELECT MAX(column_default)
              FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'system_users' AND column_name = 'active_username'), '<null>'), '|',
    COALESCE((SELECT MAX(extra)
              FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'system_users' AND column_name = 'active_username'), ''), '|',
    (SELECT COUNT(*)
     FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'system_users' AND index_name = 'uk_system_users_active_username'), '|',
    COALESCE((SELECT MAX(non_unique)
              FROM information_schema.statistics
              WHERE table_schema = DATABASE() AND table_name = 'system_users' AND index_name = 'uk_system_users_active_username'), '9'), '|',
    COALESCE((SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',')
              FROM information_schema.statistics
              WHERE table_schema = DATABASE() AND table_name = 'system_users' AND index_name = 'uk_system_users_active_username'), '<null>')
)
"@
}

function Get-FormGroupColumnState {
    return Get-Scalar @"
SELECT CONCAT(
    COUNT(*), '|',
    COALESCE(MAX(DATA_TYPE), ''), '|',
    COALESCE(MAX(COLUMN_TYPE), ''), '|',
    COALESCE(MAX(IS_NULLABLE), ''), '|',
    COALESCE(MAX(COLUMN_DEFAULT), '')
)
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_form_group_def'
  AND column_name = 'deleted';
"@
}

function Get-FormGroupMarkerState {
    return Get-Scalar "SELECT COUNT(*) FROM project_form_group_def WHERE group_code = 'r4-marker' AND group_name = 'R4 compatibility marker' AND tenant_id = 1;"
}

function Get-FormGroupMarkerDeletedState {
    return Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MIN(CAST(deleted AS UNSIGNED)), 9)) FROM project_form_group_def WHERE group_code = 'r4-marker' AND group_name = 'R4 compatibility marker' AND tenant_id = 1;"
}

function Get-FormFieldColumnState {
    return Get-Scalar @"
SELECT CONCAT(
    COUNT(*), '|',
    COALESCE(MAX(DATA_TYPE), ''), '|',
    COALESCE(MAX(COLUMN_TYPE), ''), '|',
    COALESCE(MAX(IS_NULLABLE), ''), '|',
    COALESCE(MAX(COLUMN_DEFAULT), '')
)
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_form_field_def'
  AND column_name = 'deleted';
"@
}

function Get-FormFieldMarkerState {
    return Get-Scalar "SELECT COUNT(*) FROM project_form_field_def WHERE field_code = 'r5-field-marker' AND tenant_id = 1;"
}

function Get-FormFieldMarkerDeletedState {
    return Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MIN(CAST(deleted AS UNSIGNED)), 9)) FROM project_form_field_def WHERE field_code = 'r5-field-marker' AND tenant_id = 1;"
}

function Get-ListColumnColumnState {
    return Get-Scalar @"
SELECT CONCAT(
    COUNT(*), '|',
    COALESCE(MAX(DATA_TYPE), ''), '|',
    COALESCE(MAX(COLUMN_TYPE), ''), '|',
    COALESCE(MAX(IS_NULLABLE), ''), '|',
    COALESCE(MAX(COLUMN_DEFAULT), '')
)
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_list_column_def'
  AND column_name = 'deleted';
"@
}

function Get-ListColumnMarkerState {
    return Get-Scalar "SELECT COUNT(*) FROM project_list_column_def WHERE field_code = 'r6-list-column-marker' AND tenant_id = 1;"
}

function Get-ListColumnMarkerDeletedState {
    return Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MIN(CAST(deleted AS UNSIGNED)), 9)) FROM project_list_column_def WHERE field_code = 'r6-list-column-marker' AND tenant_id = 1;"
}

function Get-ListColumnLockState {
    return Get-Scalar "SELECT IF(IS_USED_LOCK('project_list_column_compat_migration_20260811') IS NULL, '0', '1');"
}

function Get-MaterialItemColumnState {
    return Get-Scalar @"
SELECT CONCAT(
    COUNT(*), '|',
    COALESCE(MAX(DATA_TYPE), ''), '|',
    COALESCE(MAX(COLUMN_TYPE), ''), '|',
    COALESCE(MAX(IS_NULLABLE), ''), '|',
    COALESCE(MAX(COLUMN_DEFAULT), '')
)
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_material_requisition_item'
  AND column_name = 'deleted';
"@
}

function Get-MaterialItemMarkerState {
    return Get-Scalar "SELECT COUNT(*) FROM project_material_requisition_item WHERE id = 900000001 AND tenant_id = 1;"
}

function Get-MaterialItemMarkerDeletedState {
    return Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MIN(CAST(deleted AS UNSIGNED)), 9)) FROM project_material_requisition_item WHERE id = 900000001 AND tenant_id = 1;"
}

function Get-MaterialItemLockState {
    return Get-Scalar "SELECT IF(IS_USED_LOCK('project_material_requisition_item_compat_migration_20260813') IS NULL, '0', '1');"
}

function Get-MaterialItemTargetState {
    $tableState = Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MAX(engine), 'missing')) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'project_material_requisition_item';"
    $columnState = Get-MaterialItemColumnState
    $markerState = if ($tableState -like '0|*') { 'missing' } elseif ($columnState -like '0|*') { Get-MaterialItemMarkerState } else { Get-MaterialItemMarkerDeletedState }
    return "$tableState|$columnState|$markerState"
}

function Get-NodeGateColumnState {
    param([Parameter(Mandatory = $true)] [string] $ColumnName)
    return Get-Scalar @"
SELECT CONCAT(
    COUNT(*), '|',
    COALESCE(MAX(DATA_TYPE), ''), '|',
    COALESCE(MAX(COLUMN_TYPE), ''), '|',
    COALESCE(MAX(IS_NULLABLE), ''), '|',
    COALESCE(MAX(COLUMN_DEFAULT), '<null>')
)
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_plan_approval'
  AND column_name = '$ColumnName';
"@
}

function Get-NodeGateState {
    return "$(Get-NodeGateColumnState 'first_node_completed_at');$(Get-NodeGateColumnState 'first_node_task_id');$(Get-NodeGateColumnState 'first_node_definition_key')"
}

function Get-NodeGateTargetState {
    $tableState = Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MAX(engine), 'missing')) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval';"
    $columnState = Get-NodeGateState
    $markerState = if ($tableState -like '0|*') { 'missing' } else { Get-NodeGateMarkerState }
    return "$tableState|$columnState|$markerState"
}

function Get-NodeGateMarkerState {
    return Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MAX(plan_no), '<none>')) FROM project_plan_approval WHERE plan_no = 'r1-node-gate-marker' AND tenant_id = 1;"
}

function Get-NodeGateLockState {
    return Get-Scalar "SELECT IF(IS_USED_LOCK('project_plan_approval_node_gate_migration_20260813') IS NULL, '0', '1');"
}

function Get-ListColumnTargetState {
    $tableState = Get-Scalar "SELECT CONCAT(COUNT(*), '|', COALESCE(MAX(engine), 'missing')) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'project_list_column_def';"
    $columnState = Get-ListColumnColumnState
    $markerState = if ($tableState -like '0|*') { 'missing' } else { Get-Scalar "SELECT COUNT(*) FROM project_list_column_def WHERE field_code = 'r6-list-column-marker' AND tenant_id = 1;" }
    return "$tableState|$columnState|$markerState"
}

function Get-CompatProcedureState {
    return Get-Scalar "SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = DATABASE() AND routine_name IN ('project_form_group_compat_migration_20260811', 'project_form_field_compat_migration_20260811', 'project_list_column_compat_migration_20260811', 'project_material_requisition_item_compat_migration_20260813', 'project_plan_approval_node_gate_migration_20260813');"
}

function Get-CompatLockState {
    return "$(Get-GroupLockState)|$(Get-FieldLockState)|$(Get-ListColumnLockState)|$(Get-MaterialItemLockState)|$(Get-NodeGateLockState)"
}

function Get-CompatProcedureNames {
    return Get-Scalar "SELECT COALESCE(GROUP_CONCAT(routine_name ORDER BY routine_name SEPARATOR ','), 'none') FROM information_schema.routines WHERE routine_schema = DATABASE() AND routine_name IN ('project_form_group_compat_migration_20260811', 'project_form_field_compat_migration_20260811', 'project_list_column_compat_migration_20260811', 'project_material_requisition_item_compat_migration_20260813', 'project_plan_approval_node_gate_migration_20260813');"
}

function Invoke-CompatFile {
    param(
        [Parameter(Mandatory = $true)] [string] $LocalPath,
        [Parameter(Mandatory = $true)] [string] $ContainerPath
    )

    & docker cp $LocalPath "${containerName}:$ContainerPath"
    if ($LASTEXITCODE -ne 0) { throw "Failed to copy compatibility migration: $LocalPath" }
    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
        sh -c "mysql --default-character-set=utf8mb4 -uroot --database='$databaseName' < $ContainerPath" 2>&1 | ForEach-Object { [string] $_ })
    return [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = $output }
}

function Get-FieldLockState {
    return Get-Scalar "SELECT IF(IS_USED_LOCK('project_form_field_compat_migration_20260811') IS NULL, '0', '1');"
}

function Get-GroupLockState {
    return Get-Scalar "SELECT IF(IS_USED_LOCK('project_form_group_compat_migration_20260811') IS NULL, '0', '1');"
}

function Invoke-ComposeOrderedMigrationWrapper {
    param([Parameter(Mandatory = $true)] [string] $ComposePath)

    $compose = Get-Content -LiteralPath $ComposePath -Raw
    $wrapperMatch = [regex]::Match($compose, '(?s)run_ordered_migrations\(\)\s*\{(.*?)\r?\n\s*\}')
    if (-not $wrapperMatch.Success) { throw "Ordered migration wrapper missing: $ComposePath" }
    $wrapperBody = $wrapperMatch.Groups[1].Value.Replace('$${', '${').Replace('$$?', '$?').Replace('$$status', '$status').Replace('-h mysql', '-h 127.0.0.1')
    $wrapperScript = "run_ordered_migrations() {`n$wrapperBody`n}`nrun_ordered_migrations"
    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName sh -c $wrapperScript 2>&1)
    return [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = $output }
}

function Start-MigrationEntryJob {
    $job = Start-Job -ScriptBlock {
        param($entry, $container, $password, $database)
        $output = @(pwsh -NoProfile -File $entry `
            -Mode Migration `
            -MySqlContainerName $container `
            -MySqlRootPassword $password `
            -DatabaseName $database 2>&1 | ForEach-Object { [string] $_ })
        [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
    } -ArgumentList $entryPath, $containerName, $rootPassword, $databaseName
    return $job
}

function Start-TableLockHolderJob {
    $job = Start-Job -ScriptBlock {
        param($container, $password, $database)
        $sql = "SELECT GET_LOCK('r5_concurrent_entry_table_holder', 0); LOCK TABLES project_base WRITE; SELECT SLEEP(60); UNLOCK TABLES; SELECT RELEASE_LOCK('r5_concurrent_entry_table_holder');"
        $output = @(docker exec --env "MYSQL_PWD=$password" $container mysql -uroot --batch --skip-column-names --database=$database --execute=$sql 2>&1)
        [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
    } -ArgumentList $containerName, $rootPassword, $databaseName
    return $job
}

try {
    $requiredPaths = @($baseSchemaPath, $projectSchemaPath, $seedPath, $compatMigrationPath, $fieldCompatMigrationPath)
    if ($Scenario -ne 'MaterialItemRed' -and $Scenario -ne 'NodeGateRed' -and $Scenario -notin @('ListColumnRed', 'ListColumnMissingTable', 'ListColumnNonInnoDb')) {
        $requiredPaths += $listColumnCompatMigrationPath
    }
    if ($Scenario -ne 'MaterialItemRed') {
        $requiredPaths += $materialItemCompatMigrationPath
    }
    $requiredPaths += $nodeGateCompatMigrationPath
    $requiredPaths += $activeUsernameMigrationPath
    $requiredPaths += $technicalPrepareMigrationPath
    $requiredPaths += $workReportPermissionMigrationPath
    $requiredPaths += $qwenCredentialPermissionMigrationPath
    $requiredPaths += $attachmentPermissionMigrationPath
    foreach ($requiredPath in $requiredPaths) {
        if (-not (Test-Path -LiteralPath $requiredPath -PathType Leaf)) {
            throw "Required SQL file not found: $requiredPath"
        }
    }

    & docker volume create $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to create isolated volume' }
    $volumeCreated = $true

    & docker run -d --name $containerName `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --label 'com.zxjx.task=DB-P2-002-R1' `
        --mount "type=volume,source=$volumeName,target=/var/lib/mysql" `
        mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to start isolated MySQL' }
    $containerCreated = $true

    $ready = $false
    for ($attempt = 1; $attempt -le 90; $attempt++) {
        $readyResult = Invoke-MySqlQuery -Sql 'SELECT 1;' -AllowFailure
        if ($readyResult.ExitCode -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw 'Isolated MySQL did not become ready' }
    & docker exec $containerName mkdir -p /verify
    if ($LASTEXITCODE -ne 0) { throw 'Failed to prepare SQL mount directory' }

    if ($Scenario -eq 'NodeGateRed') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
ALTER TABLE project_plan_approval DROP COLUMN first_node_completed_at;
ALTER TABLE project_plan_approval DROP COLUMN first_node_task_id;
ALTER TABLE project_plan_approval DROP COLUMN first_node_definition_key;
"@ | Out-Null
        $beforeState = Get-NodeGateState
        if ($beforeState -notmatch '^0\|') { throw "Node-gate RED fixture unexpectedly contains target columns: $beforeState" }
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_plan_approval (plan_no, project_id, plan_type, status, tenant_id)
VALUES ('r1-node-gate-marker', 1, 'construction', 'draft', 1);
"@ | Out-Null
        $beforeState = Get-NodeGateState
        $beforeMarkerState = Get-NodeGateMarkerState
        $queryOutput = @(docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql --default-character-set=utf8mb4 -uroot --database=$databaseName --batch --skip-column-names --execute="SELECT first_node_completed_at FROM project_plan_approval WHERE plan_no = 'r1-node-gate-marker';" 2>&1 | ForEach-Object { [string] $_ })
        $queryExitCode = $LASTEXITCODE
        $queryText = $queryOutput -join "`n"
        if ($queryExitCode -eq 0 -or $queryText -notmatch 'ERROR 1054 \(42S22\).*Unknown column .*first_node_completed_at') {
            throw "Node-gate RED did not expose the historical missing-column query failure: exit=$queryExitCode output=$queryText"
        }
        & pwsh -NoProfile -File $entryPath -Mode Upgrade -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | Out-Null
        $upgradeExitCode = $LASTEXITCODE
        $afterState = Get-NodeGateState
        $afterMarkerState = Get-NodeGateMarkerState
        if ($upgradeExitCode -ne 0 -or $afterState -ne "1|datetime|datetime|YES|<null>;1|varchar|varchar(64)|YES|<null>;1|varchar|varchar(255)|YES|<null>" -or $afterMarkerState -ne $beforeMarkerState -or (Get-CompatProcedureState) -ne '0' -or (Get-CompatLockState) -ne '0|0|0|0|0') {
            throw "Node-gate GREEN failed after historical RED: queryExit=$queryExitCode upgradeExit=$upgradeExitCode before=$beforeState/$beforeMarkerState after=$afterState/$afterMarkerState procedures=$(Get-CompatProcedureState) locks=$(Get-CompatLockState)"
        }
        & pwsh -NoProfile -File $entryPath -Mode Upgrade -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | Out-Null
        $secondUpgradeExitCode = $LASTEXITCODE
        if ($secondUpgradeExitCode -ne 0 -or (Get-NodeGateState) -ne $afterState -or (Get-NodeGateMarkerState) -ne $afterMarkerState) {
            throw "Node-gate upgrade is not idempotent: first=$upgradeExitCode second=$secondUpgradeExitCode state=$afterState/$(Get-NodeGateState)"
        }
        Write-Host "[db-upgrade-test] NODE_GATE_RED direct_exit=$queryExitCode reason=ERROR_1054 NODE_GATE_GREEN upgrade=$upgradeExitCode/$secondUpgradeExitCode marker=$afterMarkerState"
    } elseif ($Scenario -in @('NodeGateMissingTable', 'NodeGateNonInnoDb', 'IncompatibleNodeGate', 'NodeGateLockContention')) {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_plan_approval (plan_no, project_id, plan_type, status, tenant_id)
VALUES ('r1-node-gate-marker', 1, 'construction', 'draft', 1);
"@ | Out-Null
        $beforeTargetState = Get-NodeGateTargetState
        $beforeMarkerState = Get-NodeGateMarkerState
        $expectedMessage = ''
        $result = $null
        if ($Scenario -eq 'NodeGateMissingTable') {
            Invoke-MySqlQuery -Sql 'DROP TABLE project_plan_approval;' | Out-Null
            $expectedMessage = 'Compatibility migration requires project_plan_approval'
            $beforeTargetState = Get-NodeGateTargetState
            $beforeMarkerState = 'missing'
            $result = Invoke-CompatFile -LocalPath $nodeGateCompatMigrationPath -ContainerPath '/verify/node-gate-compat.sql'
        } elseif ($Scenario -eq 'NodeGateNonInnoDb') {
            Invoke-MySqlQuery -Sql 'ALTER TABLE project_plan_approval ENGINE=MyISAM;' | Out-Null
            $expectedMessage = 'Compatibility migration requires project_plan_approval'
            $beforeTargetState = Get-NodeGateTargetState
            $result = Invoke-CompatFile -LocalPath $nodeGateCompatMigrationPath -ContainerPath '/verify/node-gate-compat.sql'
        } elseif ($Scenario -eq 'IncompatibleNodeGate') {
            Invoke-MySqlQuery -Sql "ALTER TABLE project_plan_approval MODIFY COLUMN first_node_task_id VARCHAR(8) NULL DEFAULT NULL;" | Out-Null
            $expectedMessage = 'Incompatible project_plan_approval node-gate column; refusing migration'
            $beforeTargetState = Get-NodeGateTargetState
            $result = Invoke-CompatFile -LocalPath $nodeGateCompatMigrationPath -ContainerPath '/verify/node-gate-compat.sql'
        } else {
            $holderJob = Start-Job -ScriptBlock {
                param($container, $password, $database)
                $output = @(docker exec --env "MYSQL_PWD=$password" $container mysql -uroot --batch --skip-column-names --database=$database --execute="SELECT GET_LOCK('project_plan_approval_node_gate_migration_20260813', 0); SELECT SLEEP(5); SELECT RELEASE_LOCK('project_plan_approval_node_gate_migration_20260813');" 2>&1)
                [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
            } -ArgumentList $containerName, $rootPassword, $databaseName
            try {
                $lockReady = $false
                for ($attempt = 1; $attempt -le 120; $attempt++) {
                    if ((Get-NodeGateLockState) -eq '1') { $lockReady = $true; break }
                    Start-Sleep -Milliseconds 50
                }
                if (-not $lockReady) { throw 'Node-gate lock holder did not acquire the migration lock' }
                $expectedMessage = 'project_plan_approval_node_gate_migration_lock_unavailable'
                $beforeTargetState = Get-NodeGateTargetState
                $result = Invoke-CompatFile -LocalPath $nodeGateCompatMigrationPath -ContainerPath '/verify/node-gate-compat.sql'
            } finally {
                Wait-Job -Job $holderJob -Timeout 10 -ErrorAction SilentlyContinue | Out-Null
                Remove-Job -Job $holderJob -Force -ErrorAction SilentlyContinue
            }
        }
        $resultText = ($result.Output -join "`n")
        if ($result.ExitCode -eq 0 -or $resultText -notmatch ("ERROR 1644 \(45000\).*" + [regex]::Escape($expectedMessage))) {
            throw "Node-gate $Scenario did not fail with the exact original SQLSTATE/message: exit=$($result.ExitCode) expected=$expectedMessage output=$resultText"
        }
        & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot --database=$databaseName --execute='DROP PROCEDURE IF EXISTS project_plan_approval_node_gate_migration_20260813;' 2>&1 | Out-Null
        $afterMarkerState = if ($Scenario -eq 'NodeGateMissingTable') { 'missing' } else { Get-NodeGateMarkerState }
        if ((Get-NodeGateTargetState) -ne $beforeTargetState -or $afterMarkerState -ne $beforeMarkerState -or (Get-NodeGateLockState) -ne '0' -or (Get-CompatProcedureState) -ne '0') {
            throw "Node-gate $Scenario changed target or leaked state: before=$beforeTargetState after=$(Get-NodeGateTargetState) procedures=$(Get-CompatProcedureState) lock=$(Get-NodeGateLockState)"
        }
        Write-Host "[db-upgrade-test] NODE_GATE_FAIL_LOUD scenario=$Scenario exit=$($result.ExitCode) reason=$expectedMessage"
    } elseif ($Scenario -eq 'MaterialItemRed') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_material_requisition_item (id, requisition_id, material_id, qty, unit_price, amount, remark, tenant_id)
VALUES (900000001, 1, 1, 1, 0, 0, 'R7 material item marker', 1);
ALTER TABLE project_material_requisition_item DROP COLUMN deleted;
"@ | Out-Null
        $beforeColumnState = Get-MaterialItemColumnState
        $beforeMarkerState = Get-MaterialItemMarkerState
        $queryOutput = @(docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql --default-character-set=utf8mb4 -uroot --database=$databaseName --batch --skip-column-names --execute="SELECT deleted FROM project_material_requisition_item WHERE id = 900000001;" 2>&1 | ForEach-Object { [string] $_ })
        $queryExitCode = $LASTEXITCODE
        $queryText = $queryOutput -join "`n"
        if ($queryExitCode -eq 0 -or $queryText -notmatch 'ERROR 1054 \(42S22\).*Unknown column .*deleted') {
            throw "Material-item RED did not expose the historical deleted-column query failure: exit=$queryExitCode output=$queryText"
        }
        $seedFirstOutput = @(& pwsh -NoProfile -File $entryPath -Mode Seed -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $seedFirstExitCode = $LASTEXITCODE
        $seedSecondOutput = @(& pwsh -NoProfile -File $entryPath -Mode Seed -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $seedSecondExitCode = $LASTEXITCODE
        $migrationFirstOutput = @(& pwsh -NoProfile -File $entryPath -Mode Migration -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $migrationFirstExitCode = $LASTEXITCODE
        $migrationSecondOutput = @(& pwsh -NoProfile -File $entryPath -Mode Migration -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $migrationSecondExitCode = $LASTEXITCODE
        if ($seedFirstExitCode -ne 0 -or $seedSecondExitCode -ne 0 -or $migrationFirstExitCode -ne 0 -or $migrationSecondExitCode -ne 0 -or
            (Get-MaterialItemColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-MaterialItemMarkerDeletedState) -ne '1|0' -or
            (Get-MaterialItemMarkerState) -ne $beforeMarkerState -or (Get-CompatProcedureState) -ne '0' -or (Get-CompatLockState) -ne '0|0|0|0|0') {
            throw "Material-item GREEN failed: red=$queryExitCode seed=$seedFirstExitCode/$seedSecondExitCode migration=$migrationFirstExitCode/$migrationSecondExitCode column=$(Get-MaterialItemColumnState) marker=$(Get-MaterialItemMarkerDeletedState)"
        }
        Write-Host "[db-upgrade-test] MATERIAL_ITEM_RED exit=$queryExitCode reason=$(($queryOutput | Select-Object -Last 1) -replace '\s+', ' ')"
        Write-Host "[db-upgrade-test] MATERIAL_ITEM_GREEN seed=$seedFirstExitCode/$seedSecondExitCode migration=$migrationFirstExitCode/$migrationSecondExitCode"
    } elseif ($Scenario -in @('MaterialItemMissingTable', 'MaterialItemNonInnoDb', 'IncompatibleMaterialItem')) {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql "INSERT INTO project_material_requisition_item (id, requisition_id, material_id, qty, unit_price, amount, remark, tenant_id) VALUES (900000001, 1, 1, 1, 0, 0, 'R7 material item marker', 1);" | Out-Null
        if ($Scenario -eq 'MaterialItemMissingTable') {
            Invoke-MySqlQuery -Sql 'DROP TABLE project_material_requisition_item;' | Out-Null
        } elseif ($Scenario -eq 'MaterialItemNonInnoDb') {
            Invoke-MySqlQuery -Sql 'ALTER TABLE project_material_requisition_item ENGINE=MyISAM;' | Out-Null
        } else {
            Invoke-MySqlQuery -Sql "ALTER TABLE project_material_requisition_item MODIFY COLUMN deleted VARCHAR(8) NULL DEFAULT '1'; UPDATE project_material_requisition_item SET deleted = '1' WHERE id = 900000001;" | Out-Null
        }
        $beforeTargetState = Get-MaterialItemTargetState
        $compatResult = Invoke-CompatFile -LocalPath $materialItemCompatMigrationPath -ContainerPath '/verify/material-item-compat.sql'
        $compatText = ([string]$compatResult.Output) -join "`n"
        $expectedMessage = if ($Scenario -eq 'IncompatibleMaterialItem') { 'Incompatible project_material_requisition_item.deleted column; refusing migration' } else { 'Compatibility migration requires project_material_requisition_item' }
        if ($compatResult.ExitCode -eq 0 -or $compatText -notmatch ('ERROR 1644 \(45000\).*' + [regex]::Escape($expectedMessage)) -or $compatText -match '1146|Unknown table|doesn''t exist|does not exist|SQL file failed') {
            throw "Material-item $Scenario did not fail with the original 45000 message: exit=$($compatResult.ExitCode) output=$compatText"
        }
        Invoke-MySqlQuery -Sql 'DROP PROCEDURE IF EXISTS project_material_requisition_item_compat_migration_20260813;' | Out-Null
        $afterTargetState = Get-MaterialItemTargetState
        if ($beforeTargetState -ne $afterTargetState -or (Get-CompatLockState) -ne '0|0|0|0|0' -or (Get-CompatProcedureState) -ne '0') {
            throw "Material-item $Scenario changed target or leaked state: before=$beforeTargetState after=$afterTargetState"
        }
        Write-Host "[db-upgrade-test] $($Scenario.ToUpperInvariant())_RED exit=$($compatResult.ExitCode) reason=$(($compatResult.Output | Select-Object -Last 1) -replace '\s+', ' ')"
    } elseif ($Scenario -eq 'MaterialItemLockContention') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        $holder = Start-Job -ScriptBlock {
            param($container, $password, $database)
            docker exec --env "MYSQL_PWD=$password" $container mysql -uroot --batch --skip-column-names --database=$database --execute="SELECT GET_LOCK('project_material_requisition_item_compat_migration_20260813', 0); SELECT SLEEP(12); SELECT RELEASE_LOCK('project_material_requisition_item_compat_migration_20260813');" | Out-Null
        } -ArgumentList $containerName, $rootPassword, $databaseName
        try {
            $lockReady = $false
            for ($attempt = 1; $attempt -le 30; $attempt++) { if ((Get-MaterialItemLockState) -eq '1') { $lockReady = $true; break }; Start-Sleep -Milliseconds 200 }
            if (-not $lockReady) { throw 'Failed to establish material-item migration lock contention' }
            $compatResult = Invoke-CompatFile -LocalPath $materialItemCompatMigrationPath -ContainerPath '/verify/material-item-lock.sql'
            $compatText = ([string]$compatResult.Output) -join "`n"
            if ($compatResult.ExitCode -eq 0 -or $compatText -notmatch 'ERROR 1644 \(45000\).*project_material_requisition_item_compat_migration_lock_unavailable') { throw "Material-item lock contention propagated incorrectly: $compatText" }
            Write-Host "[db-upgrade-test] MATERIAL_ITEM_LOCK_CONTENTION_RED exit=$($compatResult.ExitCode) reason=project_material_requisition_item_compat_migration_lock_unavailable"
        } finally { Wait-Job -Job $holder -Timeout 20 | Out-Null; Receive-Job -Job $holder -ErrorAction SilentlyContinue | Out-Null; Remove-Job -Job $holder -Force -ErrorAction SilentlyContinue; Invoke-MySqlQuery -Sql 'DROP PROCEDURE IF EXISTS project_material_requisition_item_compat_migration_20260813;' -AllowFailure | Out-Null }
    } elseif ($Scenario -eq 'ListColumnRed') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_list_column_def (view_id, field_code, title, width, fixed, align, visible, sortable, summary, format_config, sort_no, tenant_id)
VALUES (1, 'r6-list-column-marker', 'R6 list column marker', NULL, NULL, 'left', 1, 0, 0, NULL, 1000, 1);
ALTER TABLE project_list_column_def DROP COLUMN deleted;
"@ | Out-Null
        $beforeColumnState = Get-ListColumnColumnState
        $beforeMarkerState = Get-ListColumnMarkerState
        $seedRedOutput = @(docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
            sh -c 'mysql --default-character-set=utf8mb4 -uroot --database="$1" < /verify/03-seed.sql' sh $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $seedRedExitCode = $LASTEXITCODE
        $seedRedText = $seedRedOutput -join "`n"
        if ($seedRedExitCode -eq 0 -or $seedRedText -notmatch 'ERROR 1054 \(42S22\).*Unknown column ''c\.deleted'' in ''field list''') {
            throw "List-column RED did not expose the direct seed failure: exit=$seedRedExitCode output=$seedRedText"
        }
        if ((Get-ListColumnColumnState) -ne $beforeColumnState -or (Get-ListColumnMarkerState) -ne $beforeMarkerState) {
            throw "List-column RED changed target unexpectedly: before=$beforeColumnState/$beforeMarkerState after=$(Get-ListColumnColumnState)/$(Get-ListColumnMarkerState)"
        }
        $seedFirstOutput = @(& pwsh -NoProfile -File $entryPath -Mode Seed -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $seedFirstExitCode = $LASTEXITCODE
        $seedSecondOutput = @(& pwsh -NoProfile -File $entryPath -Mode Seed -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $seedSecondExitCode = $LASTEXITCODE
        $migrationFirstOutput = @(& pwsh -NoProfile -File $entryPath -Mode Migration -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $migrationFirstExitCode = $LASTEXITCODE
        $migrationSecondOutput = @(& pwsh -NoProfile -File $entryPath -Mode Migration -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $migrationSecondExitCode = $LASTEXITCODE
        if ($seedFirstExitCode -ne 0 -or $seedSecondExitCode -ne 0 -or $migrationFirstExitCode -ne 0 -or $migrationSecondExitCode -ne 0 -or
            (Get-ListColumnColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-ListColumnMarkerDeletedState) -ne '1|0' -or
            (Get-CompatProcedureState) -ne '0' -or (Get-CompatLockState) -ne '0|0|0|0|0') {
            throw "List-column GREEN failed: seed=$seedFirstExitCode/$seedSecondExitCode migration=$migrationFirstExitCode/$migrationSecondExitCode column=$(Get-ListColumnColumnState) marker=$(Get-ListColumnMarkerDeletedState) procedures=$(Get-CompatProcedureState) locks=$(Get-CompatLockState)"
        }
        Write-Host "[db-upgrade-test] LIST_COLUMN_RED exit=$seedRedExitCode reason=$(($seedRedOutput | Select-Object -Last 1) -replace '\s+', ' ')"
        Write-Host "[db-upgrade-test] LIST_COLUMN_GREEN seed=$seedFirstExitCode/$seedSecondExitCode migration=$migrationFirstExitCode/$migrationSecondExitCode"
    } elseif ($Scenario -in @('ListColumnMissingTable', 'ListColumnNonInnoDb')) {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        if ($Scenario -eq 'ListColumnMissingTable') {
            Invoke-MySqlQuery -Sql 'DROP TABLE project_list_column_def;' | Out-Null
        } else {
            Invoke-MySqlQuery -Sql 'ALTER TABLE project_list_column_def ENGINE=MyISAM;' | Out-Null
        }
        $beforeTargetState = Get-ListColumnTargetState
        $compatResult = Invoke-CompatFile -LocalPath $listColumnCompatMigrationPath -ContainerPath '/verify/list-column-compat.sql'
        $compatExitCode = $compatResult.ExitCode
        $compatOutput = @([string]$compatResult.Output)
        $compatText = $compatOutput -join "`n"
        if ($compatExitCode -eq 0 -or $compatText -notmatch 'ERROR 1644 \(45000\).*Compatibility migration requires project_list_column_def' -or $compatText -match '1146|Unknown table|doesn''t exist|does not exist|SQL file failed') {
            throw "List-column $Scenario did not fail with the original 45000 message: exit=$compatExitCode output=$compatText"
        }
        Invoke-MySqlQuery -Sql 'DROP PROCEDURE IF EXISTS project_list_column_compat_migration_20260811;' | Out-Null
        $afterTargetState = Get-ListColumnTargetState
        if ($beforeTargetState -ne $afterTargetState -or (Get-CompatProcedureState) -ne '0' -or (Get-CompatLockState) -ne '0|0|0|0|0') {
            throw "List-column $Scenario changed target or leaked state: before=$beforeTargetState after=$afterTargetState procedures=$(Get-CompatProcedureState) locks=$(Get-CompatLockState)"
        }
        Write-Host "[db-upgrade-test] $($Scenario.ToUpperInvariant())_RED exit=$compatExitCode reason=$(($compatOutput | Select-Object -Last 1) -replace '\s+', ' ')"
    } elseif ($Scenario -eq 'Incompatible') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_form_group_def (form_id, group_code, group_name, icon, collapsible, default_expand, visible_rule, sort_no, tenant_id)
VALUES (1, 'r4-marker', 'R4 compatibility marker', NULL, 1, 1, NULL, 999, 1);
ALTER TABLE project_form_group_def MODIFY COLUMN deleted VARCHAR(8) NULL DEFAULT '1';
UPDATE project_form_group_def SET deleted = '1' WHERE group_code = 'r4-marker' AND tenant_id = 1;
"@ | Out-Null
        $beforeColumnState = Get-FormGroupColumnState
        $beforeMarkerState = Get-FormGroupMarkerState
        $beforeMarkerDeletedState = Get-FormGroupMarkerDeletedState

        $upgradeOutput = @(& pwsh -NoProfile -File $entryPath `
            -Mode Upgrade `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $upgradeExitCode = $LASTEXITCODE
        $upgradeText = $upgradeOutput -join "`n"
        if ($upgradeExitCode -eq 0) {
            throw 'Incompatible form-group deleted column was accepted'
        }
        if ($upgradeText -notmatch 'incompatible.*deleted|deleted.*incompatible') {
            throw "Incompatible form-group failure was not explicit: $upgradeText"
        }
        $afterColumnState = Get-FormGroupColumnState
        $afterMarkerState = Get-FormGroupMarkerState
        $afterMarkerDeletedState = Get-FormGroupMarkerDeletedState
        $afterProcedureState = Get-CompatProcedureState
        if ($beforeColumnState -ne $afterColumnState -or $beforeMarkerState -ne $afterMarkerState -or $beforeMarkerDeletedState -ne $afterMarkerDeletedState -or $afterProcedureState -ne '0') {
            throw "Incompatible form-group target changed: before=$beforeColumnState/$beforeMarkerState/$beforeMarkerDeletedState after=$afterColumnState/$afterMarkerState/$afterMarkerDeletedState procedure=$afterProcedureState"
        }
        $reason = ($upgradeOutput | Select-Object -Last 1) -replace '\s+', ' '
        Write-Host "[db-upgrade-test] INCOMPATIBLE_RED exit=$upgradeExitCode column=$afterColumnState marker=$afterMarkerState reason=$reason"
    } elseif ($Scenario -eq 'IncompatibleField') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_form_field_def (form_id, group_id, field_code, component_type, label, placeholder, span, required, readonly, hidden, visible_rule, linkage_rule, component_props, sort_no, tenant_id)
VALUES (1, NULL, 'r5-field-marker', 'input', 'R5 field marker', NULL, 12, 0, 0, 0, NULL, NULL, NULL, 1000, 1);
ALTER TABLE project_form_field_def MODIFY COLUMN deleted VARCHAR(8) NULL DEFAULT '1';
UPDATE project_form_field_def SET deleted = '1' WHERE field_code = 'r5-field-marker' AND tenant_id = 1;
"@ | Out-Null
        $beforeColumnState = Get-FormFieldColumnState
        $beforeMarkerState = Get-FormFieldMarkerState
        $beforeMarkerDeletedState = Get-FormFieldMarkerDeletedState
        $upgradeOutput = @(& pwsh -NoProfile -File $entryPath `
            -Mode Upgrade `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $upgradeExitCode = $LASTEXITCODE
        $upgradeText = $upgradeOutput -join "`n"
        if ($upgradeExitCode -eq 0) {
            throw 'Incompatible form-field deleted column was accepted'
        }
        if ($upgradeText -notmatch 'incompatible.*deleted|deleted.*incompatible') {
            throw "Incompatible form-field failure was not explicit: $upgradeText"
        }
        if ($upgradeText -notmatch 'ERROR 1644 \(45000\).*Incompatible project_form_field_def\.deleted column; refusing migration' -or $upgradeText -match 'doesn''t exist|does not exist') {
            throw "Incompatible form-field error was not propagated verbatim: $upgradeText"
        }
        $afterColumnState = Get-FormFieldColumnState
        $afterMarkerState = Get-FormFieldMarkerState
        $afterMarkerDeletedState = Get-FormFieldMarkerDeletedState
        $afterProcedureState = Get-CompatProcedureState
        $afterLockState = Get-FieldLockState
        if ($beforeColumnState -ne $afterColumnState -or $beforeMarkerState -ne $afterMarkerState -or $beforeMarkerDeletedState -ne $afterMarkerDeletedState -or $afterProcedureState -ne '0') {
            throw "Incompatible form-field target changed: before=$beforeColumnState/$beforeMarkerState/$beforeMarkerDeletedState after=$afterColumnState/$afterMarkerState/$afterMarkerDeletedState procedure=$afterProcedureState names=$(Get-CompatProcedureNames)"
        }
        if ($afterLockState -ne '0') {
            throw "Incompatible form-field migration did not release its lock: state=$afterLockState"
        }
        $reason = ($upgradeOutput | Select-Object -Last 1) -replace '\s+', ' '
        Write-Host "[db-upgrade-test] INCOMPATIBLE_FIELD_RED exit=$upgradeExitCode column=$afterColumnState marker=$afterMarkerState reason=$reason"
    } elseif ($Scenario -eq 'IncompatibleListColumn') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_list_column_def (view_id, field_code, title, width, fixed, align, visible, sortable, summary, format_config, sort_no, tenant_id)
VALUES (1, 'r6-list-column-marker', 'R6 list column marker', NULL, NULL, 'left', 1, 0, 0, NULL, 1000, 1);
ALTER TABLE project_list_column_def MODIFY COLUMN deleted VARCHAR(8) NULL DEFAULT '1';
UPDATE project_list_column_def SET deleted = '1' WHERE field_code = 'r6-list-column-marker' AND tenant_id = 1;
"@ | Out-Null
        $beforeColumnState = Get-ListColumnColumnState
        $beforeMarkerState = Get-ListColumnMarkerState
        $beforeMarkerDeletedState = Get-ListColumnMarkerDeletedState
        $upgradeOutput = @(& pwsh -NoProfile -File $entryPath `
            -Mode Upgrade `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
        $upgradeExitCode = $LASTEXITCODE
        $upgradeText = $upgradeOutput -join "`n"
        if ($upgradeExitCode -eq 0 -or $upgradeText -notmatch 'incompatible.*deleted|deleted.*incompatible') {
            throw "Incompatible list-column shape was accepted or not explicit: exit=$upgradeExitCode output=$upgradeText"
        }
        $afterColumnState = Get-ListColumnColumnState
        $afterMarkerState = Get-ListColumnMarkerState
        $afterMarkerDeletedState = Get-ListColumnMarkerDeletedState
        if ($beforeColumnState -ne $afterColumnState -or $beforeMarkerState -ne $afterMarkerState -or $beforeMarkerDeletedState -ne $afterMarkerDeletedState -or (Get-ListColumnLockState) -ne '0' -or (Get-CompatProcedureState) -ne '0') {
            throw "Incompatible list-column target changed: before=$beforeColumnState/$beforeMarkerState/$beforeMarkerDeletedState after=$afterColumnState/$afterMarkerState/$afterMarkerDeletedState"
        }
        Write-Host "[db-upgrade-test] INCOMPATIBLE_LIST_COLUMN_RED exit=$upgradeExitCode column=$afterColumnState marker=$afterMarkerState reason=$(($upgradeOutput | Select-Object -Last 1) -replace '\s+', ' ')"
    } elseif ($Scenario -eq 'ListColumnLockContention') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        $holder = Start-Job -ScriptBlock {
            param($container, $password, $database)
            docker exec --env "MYSQL_PWD=$password" $container mysql -uroot --batch --skip-column-names --database=$database --execute="SELECT GET_LOCK('project_list_column_compat_migration_20260811', 0); SELECT SLEEP(12); SELECT RELEASE_LOCK('project_list_column_compat_migration_20260811');" | Out-Null
        } -ArgumentList $containerName, $rootPassword, $databaseName
        try {
            $lockReady = $false
            for ($attempt = 1; $attempt -le 30; $attempt++) {
                if ((Get-ListColumnLockState) -eq '1') { $lockReady = $true; break }
                Start-Sleep -Milliseconds 200
            }
            if (-not $lockReady) { throw 'Failed to establish list-column migration lock contention' }
            $upgradeOutput = @(& pwsh -NoProfile -File $entryPath -Mode Upgrade -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
            $upgradeExitCode = $LASTEXITCODE
            $upgradeText = $upgradeOutput -join "`n"
            if ($upgradeExitCode -eq 0 -or $upgradeText -notmatch 'ERROR 1644 \(45000\).*project_list_column_compat_migration_lock_unavailable' -or $upgradeText -match 'doesn''t exist|does not exist') {
                throw "List-column lock contention error was not propagated verbatim: exit=$upgradeExitCode output=$upgradeText"
            }
            Write-Host "[db-upgrade-test] LIST_COLUMN_LOCK_RED exit=$upgradeExitCode reason=project_list_column_compat_migration_lock_unavailable"
        } finally {
            Wait-Job -Job $holder -Timeout 20 | Out-Null
            Receive-Job -Job $holder -ErrorAction SilentlyContinue | Out-Null
            Remove-Job -Job $holder -Force -ErrorAction SilentlyContinue
        }
    } elseif ($Scenario -eq 'LockContention') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        $holder = Start-Job -ScriptBlock {
            param($container, $password, $database)
            docker exec --env "MYSQL_PWD=$password" $container mysql -uroot --batch --skip-column-names --database=$database --execute="SELECT GET_LOCK('project_form_field_compat_migration_20260811', 0); SELECT SLEEP(12); SELECT RELEASE_LOCK('project_form_field_compat_migration_20260811');" | Out-Null
        } -ArgumentList $containerName, $rootPassword, $databaseName
        try {
            $lockReady = $false
            for ($attempt = 1; $attempt -le 30; $attempt++) {
                if ((Get-FieldLockState) -eq '1') { $lockReady = $true; break }
                Start-Sleep -Milliseconds 200
            }
            if (-not $lockReady) { throw 'Failed to establish field migration lock contention' }
            $upgradeOutput = @(& pwsh -NoProfile -File $entryPath `
                -Mode Upgrade `
                -MySqlContainerName $containerName `
                -MySqlRootPassword $rootPassword `
                -DatabaseName $databaseName 2>&1 | ForEach-Object { [string] $_ })
            $upgradeExitCode = $LASTEXITCODE
            $upgradeText = $upgradeOutput -join "`n"
            if ($upgradeExitCode -eq 0 -or $upgradeText -notmatch 'ERROR 1644 \(45000\).*form_field_compat_migration_lock_unavailable' -or $upgradeText -match 'doesn''t exist|does not exist') {
                throw "Lock contention error was not propagated verbatim: exit=$upgradeExitCode output=$upgradeText"
            }
            Write-Host "[db-upgrade-test] LOCK_CONTENTION_RED exit=$upgradeExitCode reason=form_field_compat_migration_lock_unavailable"
        } finally {
            Wait-Job -Job $holder -Timeout 20 | Out-Null
            Receive-Job -Job $holder -ErrorAction SilentlyContinue | Out-Null
            Remove-Job -Job $holder -Force -ErrorAction SilentlyContinue
        }
    } elseif ($Scenario -eq 'SeedMigration') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql 'ALTER TABLE project_form_field_def DROP COLUMN deleted; ALTER TABLE project_list_column_def DROP COLUMN deleted; ALTER TABLE project_material_requisition_item DROP COLUMN deleted; ALTER TABLE project_plan_approval DROP COLUMN first_node_completed_at; ALTER TABLE project_plan_approval DROP COLUMN first_node_task_id; ALTER TABLE project_plan_approval DROP COLUMN first_node_definition_key;' | Out-Null
        Invoke-MySqlQuery -Sql @"
UPDATE system_role_menu rm
INNER JOIN system_role r ON r.id = rm.role_id AND r.tenant_id = rm.tenant_id
INNER JOIN system_menu m ON m.id = rm.menu_id
SET rm.deleted = b'1'
WHERE r.code = 'tenant_admin'
  AND m.permission IN ('project:attachment:query','project:attachment:create','project:attachment:delete');
"@ | Out-Null
        $seedOutputs = @(& pwsh -NoProfile -File $entryPath -Mode Seed -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1)
        $seedFirstExitCode = $LASTEXITCODE
        $seedOutputs += @(& pwsh -NoProfile -File $entryPath -Mode Seed -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1)
        $seedSecondExitCode = $LASTEXITCODE
        $migrationOutputs = @(& pwsh -NoProfile -File $entryPath -Mode Migration -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1)
        $migrationFirstExitCode = $LASTEXITCODE
        $migrationOutputs += @(& pwsh -NoProfile -File $entryPath -Mode Migration -MySqlContainerName $containerName -MySqlRootPassword $rootPassword -DatabaseName $databaseName 2>&1)
        $migrationSecondExitCode = $LASTEXITCODE
        $tenantAdminAttachmentCount = Get-Scalar "SELECT COUNT(*) FROM system_role_menu rm INNER JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id INNER JOIN system_menu m ON m.id=rm.menu_id WHERE r.code='tenant_admin' AND m.permission LIKE 'project:attachment:%' AND rm.deleted=b'0';"
        $workshopManagerQueryCount = Get-Scalar "SELECT COUNT(*) FROM system_role_menu rm INNER JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id INNER JOIN system_menu m ON m.id=rm.menu_id WHERE r.code='project_workshop_manager' AND m.permission='project:attachment:query' AND rm.deleted=b'0';"
        $workshopManagerWriteCount = Get-Scalar "SELECT COUNT(*) FROM system_role_menu rm INNER JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id INNER JOIN system_menu m ON m.id=rm.menu_id WHERE r.code='project_workshop_manager' AND m.permission IN ('project:attachment:create','project:attachment:delete') AND rm.deleted=b'0';"
        if ($seedFirstExitCode -ne 0 -or $seedSecondExitCode -ne 0 -or $migrationFirstExitCode -ne 0 -or $migrationSecondExitCode -ne 0 -or $tenantAdminAttachmentCount -ne '6' -or $workshopManagerQueryCount -ne '1' -or $workshopManagerWriteCount -ne '0' -or (Get-FormFieldColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-ListColumnColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-MaterialItemColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-NodeGateState) -ne "1|datetime|datetime|YES|<null>;1|varchar|varchar(64)|YES|<null>;1|varchar|varchar(255)|YES|<null>" -or (Get-CompatLockState) -ne '0|0|0|0|0' -or (Get-ActiveUsernameState) -ne '1|varchar|varchar(30)|YES|<null>|STORED GENERATED|1|0|active_username') {
            throw "Independent seed/migration failed: seed=$seedFirstExitCode/$seedSecondExitCode migration=$migrationFirstExitCode/$migrationSecondExitCode attachment=$tenantAdminAttachmentCount workshopQuery=$workshopManagerQueryCount workshopWrite=$workshopManagerWriteCount active=$(Get-ActiveUsernameState) node=$(Get-NodeGateState) locks=$(Get-CompatLockState)"
        }
        Write-Host "[db-upgrade-test] SEED_MIGRATION_GREEN seed=$seedFirstExitCode/$seedSecondExitCode migration=$migrationFirstExitCode/$migrationSecondExitCode attachmentTenantAdmin=$tenantAdminAttachmentCount workshopQuery=$workshopManagerQueryCount workshopWrite=$workshopManagerWriteCount active=$(Get-ActiveUsernameState)"
    } elseif ($Scenario -eq 'ConcurrentEntry') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql @"
INSERT INTO project_form_group_def (form_id, group_code, group_name, icon, collapsible, default_expand, visible_rule, sort_no, tenant_id)
VALUES (1, 'r4-marker', 'R4 compatibility marker', NULL, 1, 1, NULL, 998, 1);
INSERT INTO project_form_field_def (form_id, group_id, field_code, component_type, label, placeholder, span, required, readonly, hidden, visible_rule, linkage_rule, component_props, sort_no, tenant_id)
VALUES (1, NULL, 'r5-field-marker', 'input', 'R5 field marker', NULL, 12, 0, 0, 0, NULL, NULL, NULL, 999, 1);
INSERT INTO project_list_column_def (view_id, field_code, title, width, fixed, align, visible, sortable, summary, format_config, sort_no, tenant_id)
VALUES (1, 'r6-list-column-marker', 'R6 list column marker', NULL, NULL, 'left', 1, 0, 0, NULL, 1000, 1);
INSERT INTO project_material_requisition_item (id, requisition_id, material_id, qty, unit_price, amount, remark, tenant_id)
VALUES (900000001, 1, 1, 1, 0, 0, 'R7 material item marker', 1);
INSERT INTO project_plan_approval (plan_no, project_id, plan_type, status, tenant_id)
VALUES ('r1-node-gate-marker', 1, 'construction', 'draft', 1);
ALTER TABLE project_form_group_def DROP COLUMN deleted;
ALTER TABLE project_form_field_def DROP COLUMN deleted;
ALTER TABLE project_list_column_def DROP COLUMN deleted;
ALTER TABLE project_material_requisition_item DROP COLUMN deleted;
"@ | Out-Null

        $holderJob = Start-TableLockHolderJob
        $firstJob = $null
        $secondJob = $null
        try {
            $holderReady = $false
            for ($attempt = 1; $attempt -le 120; $attempt++) {
                if ((Get-Scalar "SELECT IF(IS_USED_LOCK('r5_concurrent_entry_table_holder') IS NULL, '0', '1');") -eq '1') {
                    $holderReady = $true
                    break
                }
                Start-Sleep -Milliseconds 50
            }
            if (-not $holderReady) { throw 'Complete migration concurrency table-lock holder did not start' }
            $firstJob = Start-MigrationEntryJob
            $routineObserved = $false
            for ($attempt = 1; $attempt -le 240; $attempt++) {
                if ((Get-Scalar "SELECT IF(IS_USED_LOCK('project_revised_flow_20260713') IS NULL, '0', '1');") -eq '1') {
                    $routineObserved = $true
                    break
                }
                if ($firstJob.State -in @('Completed', 'Failed', 'Stopped')) { break }
                Start-Sleep -Milliseconds 50
            }
            if (-not $routineObserved) {
                $firstResult = Receive-Job -Job (Wait-Job -Job $firstJob -Timeout 5) -ErrorAction SilentlyContinue
                throw "Complete migration entry did not expose revised-flow routine: $($firstResult | Out-String)"
            }
            $secondJob = Start-MigrationEntryJob
            Stop-Job -Job $holderJob -ErrorAction SilentlyContinue
            try {
                $firstResult = Receive-Job -Job (Wait-Job -Job $firstJob -Timeout 180) -ErrorAction Stop
                $secondResult = Receive-Job -Job (Wait-Job -Job $secondJob -Timeout 180) -ErrorAction Stop
                $results = @($firstResult, $secondResult)
                $successes = @($results | Where-Object { $_.ExitCode -eq 0 })
                $failures = @($results | Where-Object { $_.ExitCode -eq 1 })
                if ($successes.Count -ne 1 -or $failures.Count -ne 1) {
                    throw "Complete migration concurrency expected one success and one failure: first=$($firstResult.ExitCode) [$($firstResult.Output)] second=$($secondResult.ExitCode) [$($secondResult.Output)]"
                }
                $failedOutput = [string]$failures[0].Output
                $successfulOutput = [string]$successes[0].Output
                if ($successfulOutput -notmatch 'mode=Migration database=ruoyi-vue-pro passed') {
                    throw "Complete migration concurrency successful entry did not report success: $successfulOutput"
                }
                if ($failedOutput -notmatch 'ERROR 1644 \(45000\).*REVISED_FLOW_MIGRATION_ALREADY_RUNNING' -or
                    $failedOutput -match 'project_form_(group|field)_compat|1146|doesn''t exist|does not exist') {
                    throw "Complete migration concurrency failed for the wrong reason: $failedOutput"
                }
                if ((Get-FormGroupMarkerDeletedState) -ne '1|0' -or (Get-FormFieldMarkerDeletedState) -ne '1|0' -or (Get-ListColumnMarkerDeletedState) -ne '1|0' -or (Get-MaterialItemMarkerDeletedState) -ne '1|0' -or (Get-NodeGateMarkerState) -ne '1|r1-node-gate-marker') {
                    throw "Complete migration concurrency damaged compatibility markers: group=$(Get-FormGroupMarkerDeletedState) field=$(Get-FormFieldMarkerDeletedState) list=$(Get-ListColumnMarkerDeletedState)"
                }
                if ((Get-FormGroupColumnState) -ne '1|bit|bit(1)|NO|b''0''' -or (Get-FormFieldColumnState) -ne '1|bit|bit(1)|NO|b''0''' -or (Get-ListColumnColumnState) -ne '1|bit|bit(1)|NO|b''0''' -or (Get-MaterialItemColumnState) -ne '1|bit|bit(1)|NO|b''0''' -or (Get-NodeGateState) -ne "1|datetime|datetime|YES|<null>;1|varchar|varchar(64)|YES|<null>;1|varchar|varchar(255)|YES|<null>") {
                    throw "Complete migration concurrency left invalid deleted columns: group=$(Get-FormGroupColumnState) field=$(Get-FormFieldColumnState) list=$(Get-ListColumnColumnState)"
                }
                if ((Get-CompatProcedureState) -ne '0' -or (Get-FieldLockState) -ne '0' -or (Get-GroupLockState) -ne '0' -or (Get-ListColumnLockState) -ne '0' -or (Get-MaterialItemLockState) -ne '0' -or (Get-NodeGateLockState) -ne '0' -or
                    (Get-Scalar "SELECT IF(IS_USED_LOCK('project_revised_flow_20260713') IS NULL, '0', '1');") -ne '0') {
                    throw "Complete migration concurrency left a routine or lock behind: procedures=$(Get-CompatProcedureState) groupLock=$(Get-GroupLockState) fieldLock=$(Get-FieldLockState) listLock=$(Get-ListColumnLockState) revisedLock=$(Get-Scalar "SELECT IF(IS_USED_LOCK('project_revised_flow_20260713') IS NULL, '0', '1');")"
                }
                Write-Host "[db-upgrade-test] CONCURRENT_ENTRY_GREEN exits=$($results.ExitCode -join '/') failure_reason=REVISED_FLOW_MIGRATION_ALREADY_RUNNING"
            } finally {
                if ($secondJob) { Remove-Job -Job $secondJob -Force -ErrorAction SilentlyContinue }
            }
        } finally {
            if ($firstJob) { Remove-Job -Job $firstJob -Force -ErrorAction SilentlyContinue }
            if ($holderJob) { Remove-Job -Job $holderJob -Force -ErrorAction SilentlyContinue }
        }
    } elseif ($Scenario -eq 'ConcurrentCompat') {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'
        Invoke-MySqlQuery -Sql 'ALTER TABLE project_form_group_def DROP COLUMN deleted; ALTER TABLE project_form_field_def DROP COLUMN deleted; ALTER TABLE project_list_column_def DROP COLUMN deleted; ALTER TABLE project_material_requisition_item DROP COLUMN deleted; ALTER TABLE project_plan_approval DROP COLUMN first_node_completed_at; ALTER TABLE project_plan_approval DROP COLUMN first_node_task_id; ALTER TABLE project_plan_approval DROP COLUMN first_node_definition_key;' | Out-Null
        Invoke-CompatFile -LocalPath $compatMigrationPath -ContainerPath '/verify/group-compat.sql' | Out-Null
        Invoke-CompatFile -LocalPath $fieldCompatMigrationPath -ContainerPath '/verify/field-compat.sql' | Out-Null
        Invoke-CompatFile -LocalPath $listColumnCompatMigrationPath -ContainerPath '/verify/list-column-compat.sql' | Out-Null
        Invoke-CompatFile -LocalPath $materialItemCompatMigrationPath -ContainerPath '/verify/material-item-compat.sql' | Out-Null
        Invoke-CompatFile -LocalPath $nodeGateCompatMigrationPath -ContainerPath '/verify/node-gate-compat.sql' | Out-Null
        $groupJob = Start-Job -ScriptBlock {
            param($container, $password, $database, $path)
            $output = @(docker exec --env "MYSQL_PWD=$password" $container sh -c "mysql --default-character-set=utf8mb4 -uroot --database='$database' < $path" 2>&1)
            [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
        } -ArgumentList $containerName, $rootPassword, $databaseName, '/verify/group-compat.sql'
        $fieldJob = Start-Job -ScriptBlock {
            param($container, $password, $database, $path)
            $output = @(docker exec --env "MYSQL_PWD=$password" $container sh -c "mysql --default-character-set=utf8mb4 -uroot --database='$database' < $path" 2>&1)
            [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
        } -ArgumentList $containerName, $rootPassword, $databaseName, '/verify/field-compat.sql'
        $listColumnJob = Start-Job -ScriptBlock {
            param($container, $password, $database, $path)
            $output = @(docker exec --env "MYSQL_PWD=$password" $container sh -c "mysql --default-character-set=utf8mb4 -uroot --database='$database' < $path" 2>&1)
            [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
        } -ArgumentList $containerName, $rootPassword, $databaseName, '/verify/list-column-compat.sql'
        $materialItemJob = Start-Job -ScriptBlock {
            param($container, $password, $database, $path)
            $output = @(docker exec --env "MYSQL_PWD=$password" $container sh -c "mysql --default-character-set=utf8mb4 -uroot --database='$database' < $path" 2>&1)
            [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
        } -ArgumentList $containerName, $rootPassword, $databaseName, '/verify/material-item-compat.sql'
        $nodeGateJob = Start-Job -ScriptBlock {
            param($container, $password, $database, $path)
            $output = @(docker exec --env "MYSQL_PWD=$password" $container sh -c "mysql --default-character-set=utf8mb4 -uroot --database='$database' < $path" 2>&1)
            [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = ($output -join "`n") }
        } -ArgumentList $containerName, $rootPassword, $databaseName, '/verify/node-gate-compat.sql'
        try {
            $groupResult = Receive-Job -Job (Wait-Job -Job $groupJob) -ErrorAction Stop
            $fieldResult = Receive-Job -Job (Wait-Job -Job $fieldJob) -ErrorAction Stop
            $listColumnResult = Receive-Job -Job (Wait-Job -Job $listColumnJob) -ErrorAction Stop
            $materialItemResult = Receive-Job -Job (Wait-Job -Job $materialItemJob) -ErrorAction Stop
            $nodeGateResult = Receive-Job -Job (Wait-Job -Job $nodeGateJob) -ErrorAction Stop
            if ($groupResult.ExitCode -ne 0 -or $fieldResult.ExitCode -ne 0 -or $listColumnResult.ExitCode -ne 0 -or $materialItemResult.ExitCode -ne 0 -or $nodeGateResult.ExitCode -ne 0 -or (Get-FormGroupColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-FormFieldColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-ListColumnColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-MaterialItemColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-NodeGateState) -ne "1|datetime|datetime|YES|<null>;1|varchar|varchar(64)|YES|<null>;1|varchar|varchar(255)|YES|<null>") {
                throw "Concurrent compatibility migrations failed: group=$($groupResult.ExitCode) field=$($fieldResult.ExitCode) list=$($listColumnResult.ExitCode) material=$($materialItemResult.ExitCode) node=$($nodeGateResult.ExitCode)"
            }
            Write-Host "[db-upgrade-test] CONCURRENT_COMPAT_GREEN group=$($groupResult.ExitCode) field=$($fieldResult.ExitCode) list=$($listColumnResult.ExitCode) material=$($materialItemResult.ExitCode) node=$($nodeGateResult.ExitCode)"
        } finally {
            Remove-Job -Job $groupJob, $fieldJob, $listColumnJob, $materialItemJob, $nodeGateJob -Force -ErrorAction SilentlyContinue
        }
    } elseif ($Scenario -eq 'OrderedMigrationCleanup') {
        $composePaths = @(
            (Join-Path $repoRoot 'script\docker\docker-compose.yml'),
            (Join-Path $repoRoot 'script\docker\docker-compose.dev.yml')
        )
        foreach ($composePath in $composePaths) {
            & pwsh -NoProfile -File $entryPath `
                -Mode Clean `
                -MySqlContainerName $containerName `
                -MySqlRootPassword $rootPassword `
                -DatabaseName $databaseName `
                -AllowDestructiveClean
            if ($LASTEXITCODE -ne 0) { throw "Fixture reset failed before ordered cleanup test: $composePath" }
            Invoke-MySqlQuery -Sql 'ALTER TABLE project_base MODIFY COLUMN project_type VARCHAR(32) NULL;' | Out-Null
            $wrapperResult = Invoke-ComposeOrderedMigrationWrapper -ComposePath $composePath
            $wrapperText = ($wrapperResult.Output -join "`n")
            $routineCount = Get-Scalar "SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = DATABASE() AND routine_name = 'project_base_type_compat_migration_20260821';"
            if ($wrapperResult.ExitCode -eq 0 -or $wrapperText -notmatch 'PROJECT_BASE_TYPE_COLUMN_SHAPE_INVALID' -or $routineCount -ne '0') {
                throw "Ordered migration cleanup did not preserve failure and clear the base-type routine: compose=$composePath exit=$($wrapperResult.ExitCode) routines=$routineCount output=$wrapperText"
            }
            Write-Host "[db-upgrade-test] ORDERED_MIGRATION_CLEANUP_GREEN compose=$([System.IO.Path]::GetFileName($composePath)) exit=$($wrapperResult.ExitCode) routines=$routineCount reason=PROJECT_BASE_TYPE_COLUMN_SHAPE_INVALID"
        }
    } elseif ($Scenario -eq 'Clean') {
        & pwsh -NoProfile -File $entryPath `
            -Mode Clean `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName `
            -AllowDestructiveClean
        if ($LASTEXITCODE -ne 0) { throw 'Unified clean entry failed on first run' }
        $cleanFirstState = Get-State

        & pwsh -NoProfile -File $entryPath `
            -Mode Clean `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName `
            -AllowDestructiveClean
        if ($LASTEXITCODE -ne 0) { throw 'Unified clean entry failed on second run' }
        $cleanSecondState = Get-State
        if ($cleanFirstState -ne $cleanSecondState) {
            throw "Clean entry is not idempotent: first=$cleanFirstState second=$cleanSecondState"
        }
        $greenState = $cleanSecondState
        if ((Get-FormGroupColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-FormGroupMarkerState) -ne '0' -or (Get-FormGroupMarkerDeletedState) -ne '0|9' -or (Get-FormFieldColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-FormFieldMarkerState) -ne '0' -or (Get-FormFieldMarkerDeletedState) -ne '0|9' -or (Get-MaterialItemColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-NodeGateState) -ne "1|datetime|datetime|YES|<null>;1|varchar|varchar(64)|YES|<null>;1|varchar|varchar(255)|YES|<null>" -or (Get-CompatProcedureState) -ne '0' -or (Get-ActiveUsernameState) -ne '1|varchar|varchar(30)|YES|<null>|STORED GENERATED|1|0|active_username') {
            throw 'Clean compatibility migration state is incorrect'
        }
        Write-Host "[db-upgrade-test] CLEAN_GREEN first=$cleanFirstState second=$cleanSecondState active=$(Get-ActiveUsernameState)"
    } elseif ($Scenario -eq 'Fresh') {
        & pwsh -NoProfile -File $entryPath `
            -Mode Fresh `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName
        if ($LASTEXITCODE -ne 0) { throw 'Unified fresh entry failed on first run' }
        $freshFirstState = Get-State

        & pwsh -NoProfile -File $entryPath `
            -Mode Fresh `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName
        if ($LASTEXITCODE -ne 0) { throw 'Unified fresh entry failed on second run' }
        $freshSecondState = Get-State
        if ($freshFirstState -ne $freshSecondState) {
            throw "Fresh entry is not idempotent: first=$freshFirstState second=$freshSecondState"
        }
        $greenState = $freshSecondState
        if ((Get-FormGroupColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-FormGroupMarkerState) -ne '0' -or (Get-FormGroupMarkerDeletedState) -ne '0|9' -or (Get-FormFieldColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-FormFieldMarkerState) -ne '0' -or (Get-FormFieldMarkerDeletedState) -ne '0|9' -or (Get-MaterialItemColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-NodeGateState) -ne "1|datetime|datetime|YES|<null>;1|varchar|varchar(64)|YES|<null>;1|varchar|varchar(255)|YES|<null>" -or (Get-CompatProcedureState) -ne '0' -or (Get-ActiveUsernameState) -ne '1|varchar|varchar(30)|YES|<null>|STORED GENERATED|1|0|active_username') {
            throw 'Fresh compatibility migration state is incorrect'
        }
        Write-Host "[db-upgrade-test] FRESH_GREEN first=$freshFirstState second=$freshSecondState active=$(Get-ActiveUsernameState)"
    } else {
        Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
        Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
        Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'

        Invoke-MySqlQuery -Sql @"
INSERT INTO project_form_group_def (form_id, group_code, group_name, icon, collapsible, default_expand, visible_rule, sort_no, tenant_id)
VALUES (1, 'r4-marker', 'R4 compatibility marker', NULL, 1, 1, NULL, 999, 1);
INSERT INTO project_form_field_def (form_id, group_id, field_code, component_type, label, placeholder, span, required, readonly, hidden, visible_rule, linkage_rule, component_props, sort_no, tenant_id)
VALUES (1, NULL, 'r5-field-marker', 'input', 'R5 field marker', NULL, 12, 0, 0, 0, NULL, NULL, NULL, 1000, 1);
INSERT INTO project_list_column_def (view_id, field_code, title, width, fixed, align, visible, sortable, summary, format_config, sort_no, tenant_id)
VALUES (1, 'r6-list-column-marker', 'R6 list column marker', NULL, NULL, 'left', 1, 0, 0, NULL, 1001, 1);
INSERT INTO project_material_requisition_item (id, requisition_id, material_id, qty, unit_price, amount, remark, tenant_id)
VALUES (900000001, 1, 1, 1, 0, 0, 'R7 material item marker', 1);
INSERT INTO project_plan_approval (plan_no, project_id, plan_type, status, tenant_id)
VALUES ('r1-node-gate-marker', 1, 'construction', 'draft', 1);
ALTER TABLE project_form_group_def DROP COLUMN deleted;
ALTER TABLE project_form_field_def DROP COLUMN deleted;
ALTER TABLE project_list_column_def DROP COLUMN deleted;
ALTER TABLE project_material_requisition_item DROP COLUMN deleted;
ALTER TABLE project_plan_approval DROP COLUMN first_node_completed_at;
ALTER TABLE project_plan_approval DROP COLUMN first_node_task_id;
ALTER TABLE project_plan_approval DROP COLUMN first_node_definition_key;
ALTER TABLE system_users DROP INDEX uk_system_users_active_username;
ALTER TABLE system_users DROP COLUMN active_username;
ALTER TABLE project_cost_apply DROP COLUMN plan_approval_id;
ALTER TABLE project_material_requisition DROP COLUMN plan_approval_id;
DROP TABLE IF EXISTS project_outsourcing_order;
DELETE rm FROM system_role_menu rm INNER JOIN system_menu m ON m.id=rm.menu_id
WHERE m.permission IN ('project:attachment:query','project:attachment:create','project:attachment:delete');
DELETE FROM system_menu WHERE permission IN ('project:attachment:query','project:attachment:create','project:attachment:delete');
"@ | Out-Null

        $redState = Get-State
        $redFormGroupColumnState = Get-FormGroupColumnState
        $redFormGroupMarkerState = Get-FormGroupMarkerState
        $redFormFieldColumnState = Get-FormFieldColumnState
        $redFormFieldMarkerState = Get-FormFieldMarkerState
        Write-Host "[db-upgrade-test] UPGRADE_RED_BASELINE state=$redState"
        $redParts = $redState -split '\|'
        if ($redParts.Count -ne 14 -or
            $redParts[0] -ne '0' -or $redParts[1] -ne '0' -or $redParts[2] -ne '0' -or
            $redParts[3] -ne '0' -or $redParts[4] -ne '0' -or $redParts[5] -ne '0' -or
            $redParts[6] -ne '0' -or $redParts[7] -ne '0' -or $redParts[8] -ne '0' -or
            $redParts[9] -ne '0' -or [int]$redParts[10] -le 0 -or [int]$redParts[11] -le 0 -or $redParts[12] -ne '0' -or $redParts[13] -ne '0') {
            throw "Upgrade RED fixture does not represent the confirmed missing state: $redState"
        }
        if ($redFormGroupColumnState -ne '0||||' -or $redFormGroupMarkerState -ne '1' -or $redFormFieldColumnState -ne '0||||' -or $redFormFieldMarkerState -ne '1') {
            throw "Upgrade RED fixture does not preserve old form-definition rows: group=$redFormGroupColumnState/$redFormGroupMarkerState field=$redFormFieldColumnState/$redFormFieldMarkerState"
        }
        if (-not (Test-Path -LiteralPath $entryPath -PathType Leaf)) {
            throw "Unified database entry is missing: $entryPath"
        }

        & pwsh -NoProfile -File $entryPath `
            -Mode Upgrade `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName
        if ($LASTEXITCODE -ne 0) { throw 'Unified database upgrade entry failed' }

        $greenState = Get-State
        if ((Get-FormGroupColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-FormGroupMarkerState) -ne '1' -or (Get-FormGroupMarkerDeletedState) -ne '1|0' -or (Get-FormFieldColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-FormFieldMarkerState) -ne '1' -or (Get-FormFieldMarkerDeletedState) -ne '1|0' -or (Get-CompatProcedureState) -ne '0' -or (Get-ActiveUsernameState) -ne '1|varchar|varchar(30)|YES|<null>|STORED GENERATED|1|0|active_username') {
            throw "Upgrade compatibility migration did not restore the authoritative form or active username state: active=$(Get-ActiveUsernameState)"
        }
        if ((Get-ListColumnColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-ListColumnMarkerState) -ne '1' -or (Get-ListColumnMarkerDeletedState) -ne '1|0' -or (Get-ListColumnLockState) -ne '0' -or (Get-MaterialItemColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-MaterialItemMarkerDeletedState) -ne '1|0' -or (Get-MaterialItemLockState) -ne '0') {
            throw "Upgrade compatibility migration did not restore the authoritative list-column column or marker row: column=$(Get-ListColumnColumnState) marker=$(Get-ListColumnMarkerState) deleted=$(Get-ListColumnMarkerDeletedState) lock=$(Get-ListColumnLockState)"
        }
        & pwsh -NoProfile -File $entryPath `
            -Mode Upgrade `
            -MySqlContainerName $containerName `
            -MySqlRootPassword $rootPassword `
            -DatabaseName $databaseName
        if ($LASTEXITCODE -ne 0) { throw 'Unified database upgrade entry failed on second run' }
        $upgradeSecondState = Get-State
        if ($greenState -ne $upgradeSecondState -or (Get-ListColumnColumnState) -ne "1|bit|bit(1)|NO|b'0'" -or (Get-ActiveUsernameState) -ne '1|varchar|varchar(30)|YES|<null>|STORED GENERATED|1|0|active_username') {
            throw "Upgrade entry is not idempotent: first=$greenState second=$upgradeSecondState active=$(Get-ActiveUsernameState)"
        }
        Write-Host "[db-upgrade-test] UPGRADE_GREEN first=$greenState second=$upgradeSecondState active=$(Get-ActiveUsernameState)"
    }

    if ($Scenario -notin @('OrderedMigrationCleanup', 'NodeGateRed', 'NodeGateMissingTable', 'NodeGateNonInnoDb', 'IncompatibleNodeGate', 'NodeGateLockContention', 'MaterialItemRed', 'MaterialItemMissingTable', 'MaterialItemNonInnoDb', 'IncompatibleMaterialItem', 'MaterialItemLockContention', 'ListColumnRed', 'ListColumnMissingTable', 'ListColumnNonInnoDb', 'Incompatible', 'IncompatibleField', 'IncompatibleListColumn', 'ListColumnLockContention', 'LockContention', 'SeedMigration', 'ConcurrentCompat', 'ConcurrentEntry')) {
        $greenParts = $greenState -split '\|'
        if ($greenParts.Count -ne 14 -or
            $greenParts[0] -ne '1' -or
            $greenParts[1] -ne '1' -or
            $greenParts[2] -ne '1' -or
            $greenParts[3] -ne '3' -or
            $greenParts[4] -ne '3' -or
            $greenParts[5] -ne '3' -or
            $greenParts[6] -ne '3' -or
            [int]$greenParts[7] -le 0 -or
            $greenParts[8] -ne '0' -or
            $greenParts[9] -ne '0' -or
            $greenParts[10] -ne '0' -or
            $greenParts[11] -ne '0' -or
            $greenParts[12] -ne '1' -or $greenParts[13] -ne '1') {
            throw "Unexpected upgraded state: $greenState"
        }
        if ((Get-ListColumnColumnState) -ne "1|bit|bit(1)|NO|b'0'") {
            throw "Unexpected list-column deleted state: $(Get-ListColumnColumnState)"
        }
    }
    $resultCode = 0
} catch {
    Write-Host "[db-upgrade-test] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($containerCreated) { docker rm -f $containerName 2>$null | Out-Null }
    if ($volumeCreated) { docker volume rm -f $volumeName 2>$null | Out-Null }
    $containerRemaining = docker ps -aq --filter "name=^/$containerName$"
    $volumeRemaining = docker volume ls -q --filter "name=^$volumeName$"
    if ($containerRemaining -or $volumeRemaining) {
        Write-Host '[db-upgrade-test] CLEANUP=FAIL'
        $resultCode = 1
    } else {
        Write-Host '[db-upgrade-test] CLEANUP=PASS containers=0 volumes=0'
    }
}

exit $resultCode
