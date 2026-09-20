[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$entryPath = Join-Path $repoRoot 'script\docker\Invoke-ProjectDatabase.ps1'
$script = Get-Content -LiteralPath $entryPath -Raw
$migrationEntryPath = Join-Path $repoRoot 'db\project_database_migrations.sql'
$migrationEntry = Get-Content -LiteralPath $migrationEntryPath -Raw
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
$attachmentPermissionMigrationPath = Join-Path $repoRoot 'db\project_attachment_permission_migration_20260822.sql'
$aiAnalysisSnapshotMigrationPath = Join-Path $repoRoot 'db\project_ai_analysis_snapshot_migration_20260824.sql'
$dispatchHistoryAuditMigrationPath = Join-Path $repoRoot 'db\project_dispatch_history_audit_migration_20260825.sql'
$warrantyMigrationPath = Join-Path $repoRoot 'db\project_warranty_migration_20260825.sql'
$workReportCompletedQtyMigrationPath = Join-Path $repoRoot 'db\project_work_report_completed_qty_migration_20260822.sql'
$costLedgerWorkHoursMigrationPath = Join-Path $repoRoot 'db\project_cost_ledger_work_hours_migration_20260824.sql'
$processTaskPlanDatesMigrationPath = Join-Path $repoRoot 'db\project_process_task_plan_dates_migration_20260824.sql'
$schemaPath = Join-Path $repoRoot 'db\schema.sql'
$schema = Get-Content -LiteralPath $schemaPath -Raw
$qwenMigration = Get-Content -LiteralPath $qwenCredentialMigrationPath -Raw
$qwenPermissionMigration = Get-Content -LiteralPath $qwenCredentialPermissionMigrationPath -Raw
$acceptanceApplicationMigrationPath = Join-Path $repoRoot 'db\project_acceptance_application_migration_20260821.sql'
$acceptanceApplicationMigrationRuntimeTestPath = Join-Path $repoRoot 'script\docker\tests\ProjectAcceptanceApplicationMigration.Tests.ps1'
$acceptanceApplicationMigration = Get-Content -LiteralPath $acceptanceApplicationMigrationPath -Raw
$warrantyMigration = Get-Content -LiteralPath $warrantyMigrationPath -Raw
$workReportCompletedQtyMigration = Get-Content -LiteralPath $workReportCompletedQtyMigrationPath -Raw
$costLedgerWorkHoursMigration = Get-Content -LiteralPath $costLedgerWorkHoursMigrationPath -Raw
$seed = Get-Content -LiteralPath (Join-Path $repoRoot 'db\seed.sql') -Raw
$aiDashboardMenuSeedBlock = [regex]::Match($seed, '(?s)-- AI dashboard menu and role bindings\..*?-- Default AI threshold rules\.').Value
$aiRoleMappingBlock = [regex]::Match($seed, '(?s)-- AI analysis permissions are limited to management roles for now\..*?-- Business object definitions\.').Value
$outsourcingMenuSeedBlock = [regex]::Match($seed, '(?s)-- Project outsourcing seed start\..*?INSERT INTO `system_role_menu`').Value
$systemMenuStatements = [regex]::Matches($seed, '(?is)INSERT\s+INTO\s+`?system_menu`?.*?;')
$menuIdOccurrences = @{}
foreach ($systemMenuStatement in $systemMenuStatements) {
    foreach ($menuIdMatch in [regex]::Matches($systemMenuStatement.Value, '(?im)^\s*(?:\(\s*|(?:UNION\s+ALL\s+)?SELECT\s+)(\d+)(?:\s+AS\s+`?id`?)?,')) {
        $menuId = [int64]$menuIdMatch.Groups[1].Value
        if (-not $menuIdOccurrences.ContainsKey($menuId)) {
            $menuIdOccurrences[$menuId] = [System.Collections.Generic.List[int]]::new()
        }
        $menuIdOccurrences[$menuId].Add($systemMenuStatement.Index)
    }
}
$duplicateMenuIds = @($menuIdOccurrences.GetEnumerator() |
    Where-Object { $_.Value.Count -gt 1 } |
    ForEach-Object { [int64]$_.Key } |
    Sort-Object)
$legacyDuplicateMenuIds = @([int64]7950, [int64]7951)
$unexpectedDuplicateMenuIds = @($duplicateMenuIds |
    Where-Object { $legacyDuplicateMenuIds -notcontains $_ })
$safetyTestPath = Join-Path $repoRoot 'script\docker\tests\DatabaseCleanSafetyIntegration.Tests.ps1'
$failures = [System.Collections.Generic.List[string]]::new()
$checks = 0
$migrationPathsBlock = [regex]::Match($script, '(?s)\$migrationPaths = @\((.*?)\r?\n\)').Groups[1].Value
$schemaWarrantyTable = [regex]::Match($schema, '(?s)CREATE TABLE IF NOT EXISTS project_warranty_case \(.*?\) ENGINE=InnoDB').Value

function Assert-Contract {
    param(
        [Parameter(Mandatory = $true)] [bool] $Condition,
        [Parameter(Mandatory = $true)] [string] $Message
    )

    $script:checks++
    if (-not $Condition) { $script:failures.Add($Message) }
}

foreach ($composeName in @('docker-compose.yml', 'docker-compose.dev.yml')) {
    $composeForOrderedFailureContract = Get-Content -LiteralPath (Join-Path $repoRoot "script\docker\$composeName") -Raw
    $orderedWrapperForFailureContract = [regex]::Match($composeForOrderedFailureContract, '(?s)run_ordered_migrations\(\)\s*\{(.*?)\r?\n\s*\}')
    Assert-Contract $orderedWrapperForFailureContract.Success `
        "$composeName must wrap the ordered migration command for failure cleanup"
    if ($orderedWrapperForFailureContract.Success) {
        $orderedWrapperBodyForFailureContract = $orderedWrapperForFailureContract.Groups[1].Value
        Assert-Contract ($orderedWrapperBodyForFailureContract -match '< /migration/project_database_migrations\.sql') `
            "$composeName ordered migration wrapper must invoke project_database_migrations.sql"
        Assert-Contract ($orderedWrapperBodyForFailureContract -match 'status=\$\$\?' -and $orderedWrapperBodyForFailureContract -match 'return \$\$status') `
            "$composeName ordered migration wrapper must return the original mysql exit code"
        Assert-Contract ($orderedWrapperBodyForFailureContract -match 'DROP PROCEDURE IF EXISTS project_base_type_compat_migration_20260821') `
            "$composeName ordered migration wrapper must clean the base-type procedure after failure"
        Assert-Contract ($orderedWrapperBodyForFailureContract -match 'DROP PROCEDURE IF EXISTS project_dispatch_history_audit_migration_20260825') `
            "$composeName ordered migration wrapper must clean the dispatch-history audit procedure after failure"
    }
}

Assert-Contract ($script -match "ValidateSet\('Clean', 'Fresh', 'Upgrade', 'Migration', 'Seed'\)") `
    'Entry must expose explicit clean/fresh/upgrade/migration/seed modes'
Assert-Contract ($script -match "project_plan_reference_compat_migration_20260811\.sql") `
    'Entry must include the plan-reference compatibility migration'
Assert-Contract ($script -match "project_form_group_compat_migration_20260811\.sql") `
    'Entry must include the form-group deleted-column compatibility migration'
Assert-Contract ($script -match "project_form_field_compat_migration_20260811\.sql") `
    'Entry must include the form-field deleted-column compatibility migration'
Assert-Contract ($script -match "project_list_column_compat_migration_20260811\.sql") `
    'Entry must include the list-column deleted-column compatibility migration'
Assert-Contract ($script -match "project_material_requisition_item_compat_migration_20260813\.sql") `
    'Entry must include the material-item deleted-column compatibility migration'
Assert-Contract ($script -match "project_plan_approval_node_gate_migration_20260813\.sql") `
    'Entry must include the approval node-gate compatibility migration'
Assert-Contract (Test-Path -LiteralPath $planApprovalContractMigrationPath -PathType Leaf) `
    'Plan-approval contract migration must be present'
Assert-Contract ($script -match "project_plan_approval_contract_migration_20260824\.sql") `
    'Entry must copy the plan-approval contract migration for the ordered entry'
Assert-Contract ($migrationEntry -match "SOURCE /migration/project_plan_approval_contract_migration_20260824\.sql;") `
    'Ordered migration entry must execute the plan-approval contract migration'
Assert-Contract ($script -match "system_active_username_compat_migration_20260820\.sql") `
    'Entry must copy the active-username migration for the ordered entry'
Assert-Contract ($script -match "project_technical_prepare_fields_migration_20260820\.sql") `
    'Entry must copy the MAT-004 technical-preparation migration for the ordered entry'
Assert-Contract ($script -match "project_base_type_compat_migration_20260821\.sql") `
    'Entry must copy the MAT-015 base-type compatibility migration for the ordered entry'
Assert-Contract ($migrationPathsBlock -match '\$baseTypeCompatMigrationPath') `
    'Entry migration paths must include the MAT-015 base-type compatibility migration'
Assert-Contract ($script -match "project_work_report_create_permission_migration_20260821\.sql") `
    'Entry must copy the MAT-006-A1 permission migration for the ordered entry'
Assert-Contract ($script -match "tenant_package_menu_policy_migration_20260810\.sql") `
    'Entry must include the tenant package menu migration'
Assert-Contract ($script -match "project_ai_qwen_credential_migration_20260821\.sql") `
    'Entry must include the Qwen credential migration'
Assert-Contract ($script -match "project_ai_qwen_credential_permission_migration_20260821\.sql") `
    'Entry must include the Qwen credential permission migration'
Assert-Contract ($script -match "project_dispatch_history_audit_migration_20260825\.sql") `
    'Entry must include the dispatch-history audit migration'
Assert-Contract ($migrationPathsBlock -match '\$dispatchHistoryAuditMigrationPath') `
    'Entry migration paths must include the dispatch-history audit migration'
Assert-Contract (([regex]::Matches($script, 'project_dispatch_history_audit_migration_20260825\.sql')).Count -eq 1) `
    'Entry must copy the dispatch-history audit migration exactly once'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_dispatch_history_audit_migration_20260825\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the dispatch-history audit migration exactly once'
Assert-Contract (Test-Path -LiteralPath $dispatchHistoryAuditMigrationPath -PathType Leaf) `
    'Dispatch-history audit migration must be present'
Assert-Contract ($script -match "project_warranty_migration_20260825\.sql") `
    'Entry must copy the MAT-010 warranty migration for the ordered entry'
Assert-Contract ($migrationPathsBlock -match '\$warrantyMigrationPath') `
    'Entry migration paths must include the MAT-010 warranty migration'
Assert-Contract (([regex]::Matches($script, 'project_warranty_migration_20260825\.sql')).Count -eq 1) `
    'Entry must copy the MAT-010 warranty migration exactly once'
Assert-Contract (Test-Path -LiteralPath $processTaskPlanDatesMigrationPath -PathType Leaf) `
    'Process-task plan-date migration must be present'
Assert-Contract ($script -match 'project_process_task_plan_dates_migration_20260824\.sql') `
    'Entry must include the process-task plan-date migration for the ordered entry'
Assert-Contract ($migrationPathsBlock -match '\$processTaskPlanDatesMigrationPath') `
    'Entry migration paths must include the process-task plan-date migration'
Assert-Contract (([regex]::Matches($script, 'project_process_task_plan_dates_migration_20260824\.sql')).Count -eq 1) `
    'Entry must copy the process-task plan-date migration exactly once'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_process_task_plan_dates_migration_20260824\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the process-task plan-date migration exactly once'
Assert-Contract ($migrationEntry -match '(?s)SOURCE /migration/project_warranty_migration_20260825\.sql;\s*SOURCE /migration/project_process_task_plan_dates_migration_20260824\.sql;') `
    'Process-task plan-date migration must run after the current warranty migration'
Assert-Contract ($script -match 'project_work_report_completed_qty_migration_20260822\.sql') `
    'Entry must include the work-report completed-quantity migration'
Assert-Contract ($script -match 'project_cost_ledger_work_hours_migration_20260824\.sql') `
    'Entry must include the cost-ledger work-hours migration'
Assert-Contract ($migrationPathsBlock -match '\$workReportCompletedQtyMigrationPath' -and
        $migrationPathsBlock -match '\$costLedgerWorkHoursMigrationPath') `
    'Entry migration paths must include both MAT-006-B migrations'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_work_report_completed_qty_migration_20260822\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the completed-quantity migration exactly once'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_cost_ledger_work_hours_migration_20260824\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the work-hours migration exactly once'
$workReportIdempotencyEntryIndex = $migrationEntry.IndexOf('SOURCE /migration/project_work_report_idempotency_migration_20260730.sql', [System.StringComparison]::Ordinal)
$workReportCompletedQtyEntryIndex = $migrationEntry.IndexOf('SOURCE /migration/project_work_report_completed_qty_migration_20260822.sql', [System.StringComparison]::Ordinal)
$costLedgerWorkHoursEntryIndex = $migrationEntry.IndexOf('SOURCE /migration/project_cost_ledger_work_hours_migration_20260824.sql', [System.StringComparison]::Ordinal)
$revisedFlowEntryIndex = $migrationEntry.IndexOf('SOURCE /migration/project_revised_flow_migration_20260713.sql', [System.StringComparison]::Ordinal)
Assert-Contract ($workReportIdempotencyEntryIndex -ge 0 -and
        $workReportCompletedQtyEntryIndex -gt $workReportIdempotencyEntryIndex -and
        $costLedgerWorkHoursEntryIndex -gt $workReportCompletedQtyEntryIndex -and
        $revisedFlowEntryIndex -gt $costLedgerWorkHoursEntryIndex) `
    'MAT-006-B migrations must run after work-report idempotency and before revised-flow migration'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_warranty_migration_20260825\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the MAT-010 warranty migration exactly once'
Assert-Contract (Test-Path -LiteralPath $warrantyMigrationPath -PathType Leaf) `
    'MAT-010 warranty migration must be present'
Assert-Contract ($warrantyMigration -match 'CREATE TABLE IF NOT EXISTS project_warranty_case') `
    'MAT-010 warranty migration must create the warranty table idempotently'
Assert-Contract (Test-Path -LiteralPath $workReportCompletedQtyMigrationPath -PathType Leaf) `
    'Work-report completed-quantity migration must be present'
Assert-Contract (Test-Path -LiteralPath $costLedgerWorkHoursMigrationPath -PathType Leaf) `
    'Cost-ledger work-hours migration must be present'
Assert-Contract ($workReportCompletedQtyMigration -match 'ALTER TABLE `project_work_report`' -and
        $workReportCompletedQtyMigration -match '`completed_qty` DECIMAL\(18,4\)') `
    'Work-report completed-quantity migration must add the completed quantity column'
Assert-Contract ($costLedgerWorkHoursMigration -match 'ALTER TABLE `project_cost_ledger`' -and
        $costLedgerWorkHoursMigration -match '`work_hours` DECIMAL\(18,4\)') `
    'Cost-ledger work-hours migration must add the work-hours column'
foreach ($warrantyColumn in @(
        'id BIGINT NOT NULL',
        'tenant_id BIGINT NOT NULL',
        'signoff_id BIGINT NOT NULL',
        'project_id BIGINT NOT NULL',
        'warranty_status VARCHAR(20) NOT NULL',
        'after_sale_status VARCHAR(20) NOT NULL',
        'attachment_refs JSON NOT NULL',
        'handling_records JSON NOT NULL',
        'history JSON NOT NULL',
        'version INT NOT NULL',
        'deleted BIT NOT NULL'
    )) {
    Assert-Contract ($warrantyMigration -match [regex]::Escape($warrantyColumn)) `
        "MAT-010 warranty migration must preserve column contract: $warrantyColumn"
}
Assert-Contract ($warrantyMigration -match 'UNIQUE KEY uk_warranty_tenant_signoff') `
    'MAT-010 warranty migration must preserve tenant/signoff uniqueness'
Assert-Contract ($warrantyMigration -match 'idx_warranty_tenant_project' -and $warrantyMigration -match 'idx_warranty_tenant_deleted') `
    'MAT-010 warranty migration must preserve tenant-safe project and deleted indexes'
Assert-Contract ($warrantyMigration -notmatch '(?i)DROP TABLE|DELETE FROM') `
    'MAT-010 warranty migration must not remove existing business data'
Assert-Contract ($schemaWarrantyTable.Length -gt 0) `
    'Authoritative schema must define the MAT-010 warranty table'
foreach ($schemaWarrantyContract in @(
        'id BIGINT NOT NULL',
        'tenant_id BIGINT NOT NULL',
        'signoff_id BIGINT NOT NULL',
        'project_id BIGINT NOT NULL',
        'warranty_status VARCHAR(20) NOT NULL',
        'after_sale_status VARCHAR(20) NOT NULL',
        'attachment_refs JSON NOT NULL',
        'handling_records JSON NOT NULL',
        'history JSON NOT NULL',
        'version INT NOT NULL DEFAULT 0',
        'deleted BIT NOT NULL DEFAULT b''0''',
        'UNIQUE KEY uk_warranty_tenant_signoff',
        'KEY idx_warranty_tenant_project (tenant_id, project_id)',
        'KEY idx_warranty_tenant_deleted (tenant_id, deleted)'
    )) {
    Assert-Contract ($schemaWarrantyTable -match [regex]::Escape($schemaWarrantyContract)) `
        "Authoritative schema must preserve warranty table contract: $schemaWarrantyContract"
}
Assert-Contract (Test-Path -LiteralPath $attachmentPermissionMigrationPath -PathType Leaf) `
    'Attachment permission migration must be present'
Assert-Contract ($migrationPathsBlock -match '\$attachmentPermissionMigrationPath') `
    'Entry migration paths must include the attachment permission migration'
Assert-Contract (([regex]::Matches($script, 'project_attachment_permission_migration_20260822\.sql')).Count -eq 1) `
    'Entry must copy the attachment permission migration exactly once'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_attachment_permission_migration_20260822\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the attachment permission migration exactly once'
Assert-Contract (Test-Path -LiteralPath $aiAnalysisSnapshotMigrationPath -PathType Leaf) `
    'AI snapshot migration must be present'
Assert-Contract ($script -match "project_ai_analysis_snapshot_migration_20260824\.sql") `
    'Entry must copy the AI snapshot migration for the ordered entry'
Assert-Contract ($migrationPathsBlock -match '\$aiAnalysisSnapshotMigrationPath') `
    'Entry migration paths must include the AI snapshot migration'
Assert-Contract (([regex]::Matches($script, 'project_ai_analysis_snapshot_migration_20260824\.sql')).Count -eq 1) `
    'Entry must copy the AI snapshot migration exactly once'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_ai_analysis_snapshot_migration_20260824\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the AI snapshot migration exactly once'
Assert-Contract (Test-Path -LiteralPath $qwenCredentialMigrationPath -PathType Leaf) `
    'Qwen credential migration must be present'
Assert-Contract ($script -match "project_acceptance_application_migration_20260821\.sql") `
    'Entry must copy the acceptance application migration for the ordered entry'
Assert-Contract (Test-Path -LiteralPath $acceptanceApplicationMigrationPath -PathType Leaf) `
    'Acceptance application migration must be present'
Assert-Contract (Test-Path -LiteralPath $acceptanceApplicationMigrationRuntimeTestPath -PathType Leaf) `
    'Acceptance application migration MySQL integration test must be present'
Assert-Contract ($acceptanceApplicationMigration -match 'CREATE TABLE IF NOT EXISTS `project_acceptance_application`') `
    'Acceptance application migration must create the table idempotently'
Assert-Contract ($acceptanceApplicationMigration -match 'INSERT INTO `system_menu`') `
    'Acceptance application migration must own idempotent menu permissions'
Assert-Contract ($acceptanceApplicationMigration -match 'INSERT INTO `system_role_menu`') `
    'Acceptance application migration must own idempotent role permissions'
Assert-Contract ($seed -match '(?s)\(7949, ''质保管理'', ''project:warranty:query''') `
    'Seed must add the idempotent warranty management menu'
Assert-Contract ($seed -match '(?s)\(7950, ''质保记录新增'', ''project:warranty:create''') `
    'Seed must add the warranty create permission'
Assert-Contract ($seed -match '(?s)\(7951, ''质保售后处理'', ''project:warranty:update''') `
    'Seed must add the warranty update permission'
Assert-Contract ($seed -match '(?s)7949.*ON DUPLICATE KEY UPDATE.*`deleted` = b''0''') `
    'Warranty menu seed must be idempotent and restore only its own rows'
Assert-Contract ($seed -match 'project:warranty:query' -and $seed -match 'project:warranty:create' -and $seed -match 'project:warranty:update') `
    'Seed must assign all warranty permissions through role mappings'
Assert-Contract ($migrationEntry -match "(?s)SOURCE /migration/project_ai_qwen_credential_migration_20260821\.sql;") `
    'Ordered migration entry must execute the Qwen credential migration'
Assert-Contract ($migrationEntry -match "(?s)SOURCE /migration/project_acceptance_application_migration_20260821\.sql;") `
    'Ordered migration entry must execute the acceptance application migration'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_acceptance_application_migration_20260821\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the acceptance application migration exactly once'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_ai_qwen_credential_migration_20260821\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the Qwen credential migration exactly once'
Assert-Contract (Test-Path -LiteralPath $qwenCredentialPermissionMigrationPath -PathType Leaf) `
    'Qwen credential permission migration must be present'
Assert-Contract ($migrationEntry -match "(?s)SOURCE /migration/project_ai_qwen_credential_permission_migration_20260821\.sql;.*SOURCE /migration/tenant_package_menu_policy_migration_20260810\.sql;") `
    'Ordered migration entry must normalize tenant packages after adding Qwen permissions'
Assert-Contract (([regex]::Matches($migrationEntry, 'SOURCE /migration/project_ai_qwen_credential_permission_migration_20260821\.sql;')).Count -eq 1) `
    'Ordered migration entry must execute the Qwen credential permission migration exactly once'
Assert-Contract ($qwenPermissionMigration -match 'system_role_menu' -and $qwenPermissionMigration -match 'tenant_id') `
    'Qwen credential permission migration must preserve tenant-scoped role mappings'
Assert-Contract ($qwenPermissionMigration -notmatch 'DASHSCOPE_API_KEY|yudao\.project\.ai\.qwen\.api-key') `
    'Qwen credential permission migration must not contain or copy a Qwen API key configuration value'
Assert-Contract ($seed -match "(?s)\(7840, 'AI 分析', 'project:ai:query'.*'project/ai/index'") `
    'Qwen credential entry must retain its existing project/ai/index route'
Assert-Contract (($seed -match "(?s)\(7843, 'AI 规则查询', 'project:ai-rule:query'.*\(7846, 'AI 规则删除', 'project:ai-rule:delete'") -and
        ($seed -match "(?s)\(7847, 'Qwen 凭据查询', 'project:ai-credential:query'.*\(7848, 'Qwen 凭据更新', 'project:ai-credential:update'")) `
    'Existing AI rule and Qwen credential permissions must retain their IDs and semantics'
Assert-Contract ($unexpectedDuplicateMenuIds.Count -eq 0) `
    "AI menu change must not introduce system-menu ID collisions across all VALUES and UNION ALL sources; unexpected duplicates: $($unexpectedDuplicateMenuIds -join ', ')"
Assert-Contract (($duplicateMenuIds -notcontains [int64]7979) -and ($duplicateMenuIds -notcontains [int64]7980)) `
    'Selected AI dashboard IDs must each be globally unique across all system-menu sources'
Assert-Contract ($menuIdOccurrences.ContainsKey([int64]7979) -and $menuIdOccurrences[[int64]7979].Count -eq 1 -and
        $menuIdOccurrences.ContainsKey([int64]7980) -and $menuIdOccurrences[[int64]7980].Count -eq 1) `
    'Selected AI dashboard IDs must each have exactly one parsed seed declaration'
Assert-Contract ($outsourcingMenuSeedBlock -match "(?s)SELECT 7951, '外协供应商', 'project:outsourcing-vendor:query'.*SELECT 7952, '外协供应商新增', 'project:outsourcing-vendor:create'.*SELECT 7953, '外协供应商修改', 'project:outsourcing-vendor:update'") `
    'Outsourcing vendor menu IDs 7951/7952/7953 must retain their query/create/update semantics'
Assert-Contract ($aiDashboardMenuSeedBlock -match "(?s)\(7979, 'AI辅助分析', 'project:ai:query'.*'ai/dashboard'.*'project/ai/dashboard'") `
    'Seed must add the AI dashboard menu with the real dashboard component'
Assert-Contract ($aiDashboardMenuSeedBlock -match "(?s)\(7980, 'AI辅助分析触发', 'project:ai:analyze'.*7979") `
    'Seed must add the AI dashboard analyze button under its dashboard menu'
Assert-Contract ($aiDashboardMenuSeedBlock -match '(?s)ON DUPLICATE KEY UPDATE.*`deleted` = b''0''') `
    'AI dashboard menu seed must be idempotent and restore soft-deleted menu rows'
Assert-Contract ($aiDashboardMenuSeedBlock -match 'project:ai:query' -and $aiDashboardMenuSeedBlock -match 'project:ai:analyze') `
    'AI dashboard seed must use the formal query and analyze permissions'
Assert-Contract ($aiRoleMappingBlock -match 'project_leader' -and $aiRoleMappingBlock -match 'project_prod_admin') `
    'AI dashboard seed must preserve existing project role mappings'
Assert-Contract ($aiRoleMappingBlock -match 'project:ai:query' -and $aiRoleMappingBlock -match 'project:ai:analyze') `
    'AI dashboard role mappings must use the formal query and analyze permissions'
Assert-Contract ($aiRoleMappingBlock -match 'NOT EXISTS' -and $aiRoleMappingBlock -match 'SET rm\.(`deleted`|deleted)\s*=\s*b''0''') `
    'AI dashboard role bindings must restore soft-deleted rows'
Assert-Contract ($aiRoleMappingBlock -match 'm\.(`permission`|permission)\s*=\s*x\.(`permission_code`|permission_code)') `
    'AI dashboard role bindings must follow permission codes for the new dashboard menu'
Assert-Contract ($schema -notmatch 'DASHSCOPE_API_KEY|yudao\.project\.ai\.qwen\.api-key') `
    'Schema must not contain or copy a Qwen API key configuration value'
Assert-Contract ($qwenMigration -notmatch 'DASHSCOPE_API_KEY|yudao\.project\.ai\.qwen\.api-key') `
    'Qwen migration must not contain or copy a Qwen API key configuration value'
Assert-Contract ($script -match '(?s)if \(\$Mode -eq ''Clean''\).*Invoke-MigrationEntry') `
    'Clean mode must explicitly run the ordered migrations after recreating the database'
Assert-Contract ($migrationEntry -match "tenant_package_menu_policy_migration_20260810\.sql") `
    'Ordered migration entry must explicitly execute the tenant package menu migration'
$acceptanceMigrationEntryIndex = $migrationEntry.IndexOf('SOURCE /migration/project_acceptance_application_migration_20260821.sql', [System.StringComparison]::Ordinal)
$tenantPackageMigrationEntryIndex = $migrationEntry.IndexOf('SOURCE /migration/tenant_package_menu_policy_migration_20260810.sql', [System.StringComparison]::Ordinal)
Assert-Contract ($acceptanceMigrationEntryIndex -ge 0 -and $tenantPackageMigrationEntryIndex -gt $acceptanceMigrationEntryIndex) `
    'Acceptance application migration must run before tenant package menu normalization'
Assert-Contract ($acceptanceApplicationMigration -notmatch 'WHERE r\.\x60tenant_id\x60 = 1') `
    'Acceptance application migration must authorize matching roles in every tenant'
Assert-Contract ($acceptanceApplicationMigration -match '(?s)UPDATE `system_role_menu`.*`deleted` = b''0''') `
    'Acceptance application migration must restore soft-deleted role-menu rows'
Assert-Contract ($migrationEntry -match "(?s)SOURCE /migration/project_form_group_compat_migration_20260811\.sql;.*SOURCE /migration/bpm_schema_migration_20260804\.sql;") `
    'Ordered migration entry must run the form-group compatibility migration first'
Assert-Contract ($migrationEntry -match "(?s)SOURCE /migration/project_form_group_compat_migration_20260811\.sql;\s*SOURCE /migration/project_form_field_compat_migration_20260811\.sql;") `
    'Ordered migration entry must run the form-field compatibility migration after the form-group migration'
Assert-Contract ($migrationEntry -match "(?s)SOURCE /migration/project_material_requisition_item_compat_migration_20260813\.sql;\s*SOURCE /migration/project_plan_approval_node_gate_migration_20260813\.sql;") `
    'Ordered migration entry must run the approval node-gate compatibility migration after the material-item migration'
Assert-Contract ($script -match '(?s)Invoke-PreSeedCompatibilityMigration\s+Invoke-MySqlFile -Path \$seedPath') `
    'Clean/fresh/upgrade/seed paths must run compatibility migration before seed'
Assert-Contract (Test-Path -LiteralPath $compatMigrationPath -PathType Leaf) `
    'Form-group compatibility migration must be present'
Assert-Contract (Test-Path -LiteralPath $fieldCompatMigrationPath -PathType Leaf) `
    'Form-field compatibility migration must be present'
Assert-Contract (Test-Path -LiteralPath $listColumnCompatMigrationPath -PathType Leaf) `
    'List-column compatibility migration must be present'
Assert-Contract (Test-Path -LiteralPath $materialItemCompatMigrationPath -PathType Leaf) `
    'Material-item compatibility migration must be present'
Assert-Contract (Test-Path -LiteralPath $nodeGateCompatMigrationPath -PathType Leaf) `
    'Approval node-gate compatibility migration must be present'
Assert-Contract (Test-Path -LiteralPath $activeUsernameMigrationPath -PathType Leaf) `
    'Active-username migration must be present'
Assert-Contract (Test-Path -LiteralPath $technicalPrepareMigrationPath -PathType Leaf) `
    'MAT-004 technical-preparation migration must be present'
Assert-Contract (Test-Path -LiteralPath $baseTypeCompatMigrationPath -PathType Leaf) `
    'MAT-015 base-type compatibility migration must be present'
Assert-Contract (Test-Path -LiteralPath $workReportPermissionMigrationPath -PathType Leaf) `
    'MAT-006-A1 permission migration must be present'
Assert-Contract ($seed -notmatch "tenant_package_menu_policy_migration_20260810\.sql") `
    'Seed must remain metadata-only and must not hide the tenant package migration'
Assert-Contract (Test-Path -LiteralPath $safetyTestPath -PathType Leaf) `
    'Clean safety integration test must be present'
Assert-Contract ($script -match 'deploy-project-processes\.ps1') `
    'Entry must reuse the formal BPM deployment script'
Assert-Contract ($script -match '\-DeployBpm') `
    'BPM deployment must be explicit and opt-in'
Assert-Contract ($script -match 'Refusing destructive clean for shared container') `
    'Clean must fail closed for shared containers'
Assert-Contract ($script -match 'zxjx-db-p2-002-') `
    'Clean must require the task-scoped isolated container name prefix'
Assert-Contract ($script -match 'com\.zxjx\.task') `
    'Clean must verify the task-scoped Docker label'
Assert-Contract ($script -match 'DB-P2-002-R1') `
    'Clean must verify the task label value'
Assert-Contract ($script -match 'DROP PROCEDURE IF EXISTS project_base_type_compat_migration_20260821') `
    'Entry must clean up the MAT-015 base-type compatibility routine after a failed migration'
Assert-Contract ($script -match "authoritativeDatabaseName = 'ruoyi-vue-pro'" -and $script -match 'DatabaseName -ne \$authoritativeDatabaseName') `
    'Entry must reject non-authoritative database names'
Assert-Contract ($script -match '--database="\$1"' -and $script -notmatch '\$MYSQL_DATABASE') `
    'SQL file execution must use the validated DatabaseName parameter'
Assert-Contract ($script -notmatch 'ACT_RE_|FLW_') `
    'Entry must not write Flowable tables directly'
Assert-Contract ($script -notmatch 'system_role_menu|system_tenant_package|system_menu') `
    'Entry must delegate metadata changes to seed/migration files'
Assert-Contract ($script -notmatch 'system\s+prune|volume\s+prune|network\s+prune|--remove-orphans') `
    'Entry must not use broad Docker cleanup operations'

foreach ($composeName in @('docker-compose.yml', 'docker-compose.dev.yml')) {
    $compose = Get-Content -LiteralPath (Join-Path $repoRoot "script\docker\$composeName") -Raw
    $schemaCommandIndex = $compose.IndexOf('< /migration/01-schema.sql', [System.StringComparison]::Ordinal)
    $compatCommandIndex = $compose.IndexOf('run_compat /migration/project_form_group_compat_migration_20260811.sql', [System.StringComparison]::Ordinal)
    $fieldCompatCommandIndex = $compose.IndexOf('run_compat /migration/project_form_field_compat_migration_20260811.sql', [System.StringComparison]::Ordinal)
    $listColumnCompatCommandIndex = $compose.IndexOf('run_compat /migration/project_list_column_compat_migration_20260811.sql', [System.StringComparison]::Ordinal)
    $materialItemCompatCommandIndex = $compose.IndexOf('run_compat /migration/project_material_requisition_item_compat_migration_20260813.sql', [System.StringComparison]::Ordinal)
    $nodeGateCompatCommandIndex = $compose.IndexOf('run_compat /migration/project_plan_approval_node_gate_migration_20260813.sql', [System.StringComparison]::Ordinal)
    $seedCommandIndex = $compose.IndexOf('< /migration/02-seed.sql', [System.StringComparison]::Ordinal)
    $orderedWrapper = [regex]::Match($compose, '(?s)run_ordered_migrations\(\)\s*\{(.*?)\r?\n\s*\}')
    $orderedInvocation = [regex]::Match($compose, '(?m)^\s*run_ordered_migrations\s*$')
    $orderedMigrationCommandIndex = $orderedInvocation.Index
    Assert-Contract ($compose -match '(?ms)^  project-database-upgrade:\s*') `
        "$composeName must run the project database upgrade service"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_form_group_compat_migration_20260811\.sql:/migration/project_form_group_compat_migration_20260811\.sql:ro\s*$') `
        "$composeName must mount the form-group compatibility migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_form_field_compat_migration_20260811\.sql:/migration/project_form_field_compat_migration_20260811\.sql:ro\s*$') `
        "$composeName must mount the form-field compatibility migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_list_column_compat_migration_20260811\.sql:/migration/project_list_column_compat_migration_20260811\.sql:ro\s*$') `
        "$composeName must mount the list-column compatibility migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_material_requisition_item_compat_migration_20260813\.sql:/migration/project_material_requisition_item_compat_migration_20260813\.sql:ro\s*$') `
        "$composeName must mount the material-item compatibility migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_plan_approval_node_gate_migration_20260813\.sql:/migration/project_plan_approval_node_gate_migration_20260813\.sql:ro\s*$') `
        "$composeName must mount the approval node-gate compatibility migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_plan_approval_contract_migration_20260824\.sql:/migration/project_plan_approval_contract_migration_20260824\.sql:ro\s*$') `
        "$composeName must mount the plan-approval contract migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/system_active_username_compat_migration_20260820\.sql:/migration/system_active_username_compat_migration_20260820\.sql:ro\s*$') `
        "$composeName must mount the active-username migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_technical_prepare_fields_migration_20260820\.sql:/migration/project_technical_prepare_fields_migration_20260820\.sql:ro\s*$') `
        "$composeName must mount the MAT-004 technical-preparation migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_base_type_compat_migration_20260821\.sql:/migration/project_base_type_compat_migration_20260821\.sql:ro\s*$') `
        "$composeName must mount the MAT-015 base-type compatibility migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_work_report_create_permission_migration_20260821\.sql:/migration/project_work_report_create_permission_migration_20260821\.sql:ro\s*$') `
        "$composeName must mount the MAT-006-A1 permission migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_ai_qwen_credential_migration_20260821\.sql:/migration/project_ai_qwen_credential_migration_20260821\.sql:ro\s*$') `
        "$composeName must mount the Qwen credential migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_ai_qwen_credential_permission_migration_20260821\.sql:/migration/project_ai_qwen_credential_permission_migration_20260821\.sql:ro\s*$') `
        "$composeName must mount the Qwen credential permission migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_acceptance_application_migration_20260821\.sql:/migration/project_acceptance_application_migration_20260821\.sql:ro\s*$') `
        "$composeName must mount the acceptance application migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_attachment_permission_migration_20260822\.sql:/migration/project_attachment_permission_migration_20260822\.sql:ro\s*$') `
        "$composeName must mount the attachment permission migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_ai_analysis_snapshot_migration_20260824\.sql:/migration/project_ai_analysis_snapshot_migration_20260824\.sql:ro\s*$') `
        "$composeName must mount the AI snapshot migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_dispatch_history_audit_migration_20260825\.sql:/migration/project_dispatch_history_audit_migration_20260825\.sql:ro\s*$') `
        "$composeName must mount the dispatch-history audit migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_warranty_migration_20260825\.sql:/migration/project_warranty_migration_20260825\.sql:ro\s*$') `
        "$composeName must mount the MAT-010 warranty migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_process_task_plan_dates_migration_20260824\.sql:/migration/project_process_task_plan_dates_migration_20260824\.sql:ro\s*$') `
        "$composeName must mount the process-task plan-date migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_work_report_completed_qty_migration_20260822\.sql:/migration/project_work_report_completed_qty_migration_20260822\.sql:ro\s*$') `
        "$composeName must mount the work-report completed-quantity migration at its ordered-entry path"
    Assert-Contract ($compose -match '(?m)^\s*- ../../db/project_cost_ledger_work_hours_migration_20260824\.sql:/migration/project_cost_ledger_work_hours_migration_20260824\.sql:ro\s*$') `
        "$composeName must mount the cost-ledger work-hours migration at its ordered-entry path"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_form_field_compat_migration_20260811') `
        "$composeName must clean up the field compatibility routine after a failed pre-seed migration"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_material_requisition_item_compat_migration_20260813') `
        "$composeName must clean up the material-item compatibility routine after a failed pre-seed migration"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_plan_approval_node_gate_migration_20260813') `
        "$composeName must clean up the approval node-gate compatibility routine after a failed pre-seed migration"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_plan_approval_contract_migration_20260824') `
        "$composeName must clean up the plan-approval contract routine after an ordered migration failure"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_list_column_compat_migration_20260811') `
        "$composeName must clean up the list-column compatibility routine after a failed pre-seed migration"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_base_type_compat_migration_20260821') `
        "$composeName must clean up the MAT-015 base-type compatibility routine after a failed migration"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_ai_qwen_credential_permission_migration_20260821') `
        "$composeName must include Qwen permission migration in ordered failure cleanup"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_dispatch_history_audit_migration_20260825') `
        "$composeName must include dispatch-history audit migration in ordered failure cleanup"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_process_task_plan_dates_migration_20260824') `
        "$composeName must clean up the process-task plan-date migration after failure"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_work_report_completed_qty_20260822') `
        "$composeName must clean up the completed-quantity migration after failure"
    Assert-Contract ($compose -match 'DROP PROCEDURE IF EXISTS project_cost_ledger_work_hours_20260824') `
        "$composeName must clean up the work-hours migration after failure"
    Assert-Contract ($compose -match 'project_database_migrations\.sql') `
        "$composeName must use the ordered migration entry"
    Assert-Contract ($compose -match 'db/schema\.sql') `
        "$composeName must run the authoritative schema before migrations"
    Assert-Contract ($compose -match 'db/seed\.sql') `
        "$composeName must run the seed before migrations"
    Assert-Contract ($orderedWrapper.Success -and $orderedInvocation.Success) `
        "$composeName must invoke the ordered migration through its cleanup wrapper"
    if ($orderedWrapper.Success) {
        $orderedWrapperBody = $orderedWrapper.Groups[1].Value
        Assert-Contract ($orderedWrapperBody -match '< /migration/project_database_migrations\.sql' -and $orderedWrapperBody -match 'status=\$\$\?' -and $orderedWrapperBody -match 'return \$\$status') `
            "$composeName ordered migration wrapper must preserve the original mysql exit code"
        Assert-Contract ($orderedWrapperBody -match 'DROP PROCEDURE IF EXISTS project_base_type_compat_migration_20260821') `
            "$composeName ordered migration wrapper must clean the base-type procedure after failure"
        Assert-Contract ($orderedWrapperBody -match 'DROP PROCEDURE IF EXISTS project_ai_qwen_credential_permission_migration_20260821') `
            "$composeName ordered migration wrapper must clean the Qwen permission migration after failure"
        Assert-Contract ($orderedWrapperBody -match 'DROP PROCEDURE IF EXISTS project_dispatch_history_audit_migration_20260825') `
            "$composeName ordered migration wrapper must clean the dispatch-history audit procedure after failure"
        Assert-Contract ($orderedWrapperBody -match 'DROP PROCEDURE IF EXISTS project_process_task_plan_dates_migration_20260824') `
            "$composeName ordered migration wrapper must clean the process-task plan-date migration after failure"
        Assert-Contract ($orderedWrapperBody -match 'DROP PROCEDURE IF EXISTS project_work_report_completed_qty_20260822') `
            "$composeName ordered migration wrapper must clean the completed-quantity migration after failure"
        Assert-Contract ($orderedWrapperBody -match 'DROP PROCEDURE IF EXISTS project_cost_ledger_work_hours_20260824') `
            "$composeName ordered migration wrapper must clean the work-hours migration after failure"
        Assert-Contract (([regex]::Matches($compose, '< /migration/project_database_migrations\.sql')).Count -eq 1) `
            "$composeName must invoke the ordered migration SQL exactly once through the wrapper"
    }
    Assert-Contract ($schemaCommandIndex -ge 0 -and $compatCommandIndex -gt $schemaCommandIndex -and $fieldCompatCommandIndex -gt $compatCommandIndex -and $listColumnCompatCommandIndex -gt $fieldCompatCommandIndex -and $materialItemCompatCommandIndex -gt $listColumnCompatCommandIndex -and $nodeGateCompatCommandIndex -gt $materialItemCompatCommandIndex -and $seedCommandIndex -gt $nodeGateCompatCommandIndex -and $orderedMigrationCommandIndex -gt $seedCommandIndex) `
        "$composeName must execute schema, all pre-seed compatibility migrations, seed, then ordered migrations"
    if ($composeName -eq 'docker-compose.yml') {
        Assert-Contract ($compose -match 'condition: service_completed_successfully') `
            "$composeName must gate the application on successful database upgrade"
    }
}

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Error $_ }
    Write-Host "Database entry contract failed: checks=$checks failures=$($failures.Count)"
    exit 1
}

Write-Host "Database entry contract passed: checks=$checks"
