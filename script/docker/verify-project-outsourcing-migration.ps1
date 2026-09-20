$ErrorActionPreference = 'Stop'

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$schemaPath = Join-Path $repoRoot 'db\schema.sql'
$migrationPath = Join-Path $repoRoot 'db\project_outsourcing_migration_20260723.sql'
$validFixturePath = Join-Path $PSScriptRoot 'fixtures\project-outsourcing-valid-upgrade.sql'
$invalidFixturePath = Join-Path $PSScriptRoot 'fixtures\project-outsourcing-invalid-upgrade.sql'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$resourcePrefix = "zxjx-outsourcing-migration-$suffix"
$containerName = "$resourcePrefix-mysql"
$networkName = "$resourcePrefix-network"
$volumeName = "$resourcePrefix-volume"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "outsourcing-verify-$suffix"
$waitAttempts = 90
$waitIntervalSeconds = 2

$networkCreated = $false
$volumeCreated = $false
$containerCreated = $false
$resultCode = 1
$expectedColumnFingerprint = '554a24fae55ef9a8224afc51778ce6d3615c90456f00c275949d9e9cad004f69'
$expectedIndexFingerprint = '6d186f72be7c522105466ea90ba08c938a2dd27414355597ce47fffd7337d70c'
$expectedTableFingerprint = 'e0e8e9ab9fa6331f49c3d14963fb9b17b0956487018b9daf31126ae7d4832de8'

$outsourcingColumns = [ordered]@{
    project_outsourcing_vendor = @(
        'id', 'vendor_code', 'vendor_name', 'status', 'contact_name', 'contact_phone', 'tax_number',
        'default_tax_rate', 'remark'
    )
    project_outsourcing_order = @(
        'id', 'order_no', 'project_id', 'plan_approval_id', 'vendor_id', 'vendor_code_snapshot',
        'vendor_name_snapshot', 'order_type', 'currency', 'planned_start_date', 'planned_end_date',
        'status', 'released_by', 'released_at', 'reconciliation_time', 'cancel_reason', 'remark'
    )
    project_outsourcing_order_item = @(
        'id', 'order_id', 'item_role', 'return_of_item_id', 'material_id', 'material_code_snapshot',
        'material_name_snapshot', 'spec_model_snapshot', 'unit_snapshot', 'planned_quantity',
        'cancelled_quantity', 'settlement_basis', 'settlement_quantity', 'tax_included_unit_price',
        'tax_rate', 'remark'
    )
    project_outsourcing_issue = @(
        'id', 'issue_no', 'order_id', 'project_id', 'status', 'request_id', 'confirmed_by',
        'confirmed_at', 'reverse_request_id', 'reversed_by', 'reversed_at', 'reverse_reason', 'remark'
    )
    project_outsourcing_issue_item = @(
        'id', 'issue_id', 'order_item_id', 'material_id', 'material_code_snapshot',
        'material_name_snapshot', 'spec_model_snapshot', 'unit_snapshot', 'quantity',
        'inventory_unit_cost', 'source_warehouse_code', 'source_warehouse_name',
        'target_warehouse_code', 'target_warehouse_name', 'source_stock_ledger_id',
        'target_stock_ledger_id'
    )
    project_outsourcing_receipt = @(
        'id', 'receipt_no', 'order_id', 'project_id', 'status', 'request_id', 'confirmed_by',
        'confirmed_at', 'reverse_request_id', 'reversed_by', 'reversed_at', 'reverse_reason', 'remark'
    )
    project_outsourcing_receipt_item = @(
        'id', 'receipt_id', 'order_item_id', 'item_type', 'material_id', 'material_code_snapshot',
        'material_name_snapshot', 'spec_model_snapshot', 'unit_snapshot', 'quantity',
        'source_warehouse_code', 'source_warehouse_name', 'target_warehouse_code',
        'target_warehouse_name', 'source_stock_ledger_id', 'target_stock_ledger_id'
    )
    project_outsourcing_receipt_consumption_mapping = @(
        'id', 'receipt_id', 'output_receipt_item_id', 'sort_no', 'source_issue_item_id', 'quantity'
    )
    project_outsourcing_virtual_outflow_allocation = @(
        'id', 'outflow_type', 'outflow_id', 'outflow_item_id', 'source_issue_item_id',
        'source_stock_ledger_id', 'quantity', 'unit_cost', 'amount'
    )
    project_outsourcing_output_cost_allocation = @(
        'id', 'output_receipt_item_id', 'consumption_allocation_id', 'allocated_input_quantity',
        'allocated_input_cost', 'output_quantity', 'service_gross_amount', 'service_net_amount',
        'service_tax_amount', 'output_unit_cost', 'rounding_remainder'
    )
    project_outsourcing_reconciliation = @(
        'id', 'reconciliation_no', 'order_id', 'project_id', 'status', 'active_slot',
        'service_gross_amount', 'service_net_amount', 'service_tax_amount', 'company_loss_cost',
        'vendor_loss_deduction', 'adjustment_amount', 'payable_amount', 'request_id', 'confirmed_by',
        'confirmed_at', 'reverse_request_id', 'reversed_by', 'reversed_at', 'reverse_reason', 'remark'
    )
    project_outsourcing_reconciliation_charge = @(
        'id', 'reconciliation_id', 'charge_type', 'order_item_id', 'loss_id', 'settlement_basis',
        'quantity', 'tax_included_unit_price', 'tax_rate', 'gross_amount', 'net_amount', 'tax_amount',
        'remark'
    )
    project_outsourcing_reconciliation_loss = @(
        'id', 'reconciliation_id', 'order_item_id', 'quantity', 'responsibility', 'reason',
        'unit_cost', 'amount'
    )
    project_outsourcing_reconciliation_cancel_snapshot = @(
        'id', 'reconciliation_id', 'order_item_id', 'cancelled_quantity_before',
        'cancelled_quantity_delta'
    )
    project_outsourcing_command_dedup = @(
        'id', 'request_id', 'action', 'business_type', 'business_id', 'request_hash', 'status',
        'result_id', 'result_json'
    )
}

$commonColumns = @('creator', 'create_time', 'updater', 'update_time', 'deleted', 'tenant_id')
$ledgerColumns = [ordered]@{
    project_stock_ledger = @('idempotency_key', 'reverse_flag', 'reverse_source_id')
    project_cost_ledger = @('idempotency_key', 'reverse_flag', 'reverse_source_id')
}

# Format: table|index|non_unique|ordered columns.
$requiredIndexes = @(
    'project_outsourcing_vendor|uk_outsourcing_vendor_code|0|vendor_code,tenant_id',
    'project_outsourcing_vendor|idx_outsourcing_vendor_status|1|status,tenant_id',
    'project_outsourcing_order|uk_outsourcing_order_no|0|order_no,tenant_id',
    'project_outsourcing_order|idx_outsourcing_order_project|1|project_id,tenant_id',
    'project_outsourcing_order|idx_outsourcing_order_plan|1|plan_approval_id,tenant_id',
    'project_outsourcing_order|idx_outsourcing_order_vendor|1|vendor_id,tenant_id',
    'project_outsourcing_order|idx_outsourcing_order_status|1|status,tenant_id',
    'project_outsourcing_order_item|idx_outsourcing_order_item_order|1|order_id,tenant_id',
    'project_outsourcing_order_item|idx_outsourcing_order_item_material|1|material_id,tenant_id',
    'project_outsourcing_order_item|idx_outsourcing_order_item_return|1|return_of_item_id,tenant_id',
    'project_outsourcing_issue|uk_outsourcing_issue_no|0|issue_no,tenant_id',
    'project_outsourcing_issue|idx_outsourcing_issue_order|1|order_id,tenant_id',
    'project_outsourcing_issue|idx_outsourcing_issue_project|1|project_id,tenant_id',
    'project_outsourcing_issue|idx_outsourcing_issue_status|1|status,tenant_id',
    'project_outsourcing_issue_item|idx_outsourcing_issue_item_issue|1|issue_id,tenant_id',
    'project_outsourcing_issue_item|idx_outsourcing_issue_item_order_item|1|order_item_id,tenant_id',
    'project_outsourcing_issue_item|idx_outsourcing_issue_item_material|1|material_id,tenant_id',
    'project_outsourcing_receipt|uk_outsourcing_receipt_no|0|receipt_no,tenant_id',
    'project_outsourcing_receipt|idx_outsourcing_receipt_order|1|order_id,tenant_id',
    'project_outsourcing_receipt|idx_outsourcing_receipt_project|1|project_id,tenant_id',
    'project_outsourcing_receipt|idx_outsourcing_receipt_status|1|status,tenant_id',
    'project_outsourcing_receipt_item|idx_outsourcing_receipt_item_receipt|1|receipt_id,tenant_id',
    'project_outsourcing_receipt_item|idx_outsourcing_receipt_item_order_item|1|order_item_id,tenant_id',
    'project_outsourcing_receipt_item|idx_outsourcing_receipt_item_material|1|material_id,tenant_id',
    'project_outsourcing_receipt_consumption_mapping|uk_outsourcing_receipt_consumption_item_sort|0|output_receipt_item_id,sort_no,tenant_id',
    'project_outsourcing_receipt_consumption_mapping|uk_outsourcing_receipt_consumption_item_source|0|output_receipt_item_id,source_issue_item_id,tenant_id',
    'project_outsourcing_receipt_consumption_mapping|idx_outsourcing_receipt_consumption_receipt|1|receipt_id,tenant_id',
    'project_outsourcing_receipt_consumption_mapping|idx_outsourcing_receipt_consumption_source|1|source_issue_item_id,tenant_id',
    'project_outsourcing_virtual_outflow_allocation|uk_outsourcing_virtual_allocation|0|outflow_type,outflow_item_id,source_issue_item_id,tenant_id',
    'project_outsourcing_virtual_outflow_allocation|idx_outsourcing_virtual_allocation_outflow|1|outflow_type,outflow_id,tenant_id',
    'project_outsourcing_virtual_outflow_allocation|idx_outsourcing_virtual_allocation_source|1|source_issue_item_id,tenant_id',
    'project_outsourcing_output_cost_allocation|uk_outsourcing_output_consumption|0|consumption_allocation_id,output_receipt_item_id,tenant_id',
    'project_outsourcing_output_cost_allocation|idx_outsourcing_output_cost_item|1|output_receipt_item_id,tenant_id',
    'project_outsourcing_reconciliation|uk_outsourcing_reconciliation_no|0|reconciliation_no,tenant_id',
    'project_outsourcing_reconciliation|uk_outsourcing_reconciliation_active|0|tenant_id,order_id,active_slot',
    'project_outsourcing_reconciliation|idx_outsourcing_reconciliation_project|1|project_id,tenant_id',
    'project_outsourcing_reconciliation|idx_outsourcing_reconciliation_status|1|status,tenant_id',
    'project_outsourcing_reconciliation_charge|idx_outsourcing_reconciliation_charge_parent|1|reconciliation_id,tenant_id',
    'project_outsourcing_reconciliation_charge|idx_outsourcing_reconciliation_charge_item|1|order_item_id,tenant_id',
    'project_outsourcing_reconciliation_charge|idx_outsourcing_reconciliation_charge_loss|1|loss_id,tenant_id',
    'project_outsourcing_reconciliation_loss|idx_outsourcing_reconciliation_loss_parent|1|reconciliation_id,tenant_id',
    'project_outsourcing_reconciliation_loss|idx_outsourcing_reconciliation_loss_item|1|order_item_id,tenant_id',
    'project_outsourcing_reconciliation_cancel_snapshot|uk_outsourcing_reconciliation_cancel_item|0|reconciliation_id,order_item_id,tenant_id',
    'project_outsourcing_reconciliation_cancel_snapshot|idx_outsourcing_reconciliation_cancel_item|1|order_item_id,tenant_id',
    'project_outsourcing_command_dedup|uk_outsourcing_command|0|tenant_id,request_id,action',
    'project_outsourcing_command_dedup|idx_outsourcing_command_business|1|business_type,business_id,tenant_id',
    'project_outsourcing_command_dedup|idx_outsourcing_command_status|1|status,tenant_id',
    'project_stock_ledger|uk_stock_ledger_reverse_source|0|tenant_id,reverse_source_id',
    'project_cost_ledger|uk_cost_ledger_idempotency|0|tenant_id,idempotency_key',
    'project_cost_ledger|uk_cost_ledger_reverse_source|0|tenant_id,reverse_source_id'
)

function Write-Stage {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Stage,
        [Parameter(Mandatory = $true)]
        [string] $Status
    )

    Write-Host "[verify-project-outsourcing-migration] stage=$Stage status=$Status"
}

function Invoke-Docker {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [string[]] $Arguments,
        [switch] $RequireFailure,
        [switch] $Quiet
    )

    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $commandOutput = @(& docker @Arguments 2>&1)
        $commandExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }

    $outputLines = @($commandOutput | ForEach-Object { [string] $_ })
    if (-not $Quiet) {
        $outputLines | ForEach-Object {
            Write-Host "[verify-project-outsourcing-migration] docker: $_"
        }
    }
    Write-Host "[verify-project-outsourcing-migration] step=$Step exit=$commandExitCode"

    if ($RequireFailure) {
        if ($commandExitCode -eq 0) {
            throw "$Step unexpectedly succeeded"
        }
    } elseif ($commandExitCode -ne 0) {
        throw "$Step failed with exit code $commandExitCode"
    }

    return [pscustomobject]@{
        ExitCode = $commandExitCode
        Output = $outputLines
    }
}

function Invoke-MySqlFile {
    param(
        [Parameter(Mandatory = $true)]
        [string] $ContainerPath,
        [Parameter(Mandatory = $true)]
        [string] $Step
    )

    Invoke-Docker -Step $Step -Arguments @(
        'exec', '--env', "MYSQL_PWD=$rootPassword", $containerName, 'sh', '-c',
        "mysql --default-character-set=utf8mb4 -uroot '$databaseName' < '$ContainerPath'"
    ) | Out-Null
}

function Invoke-MySqlQuery {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Sql,
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [bool] $UseDatabase = $true
    )

    $arguments = @(
        'exec', '--env', "MYSQL_PWD=$rootPassword", $containerName,
        'mysql', '--default-character-set=utf8mb4', '-uroot', '--batch', '--skip-column-names',
        '--execute', $Sql
    )
    if ($UseDatabase) {
        $arguments += $databaseName
    }
    $queryResult = Invoke-Docker -Step $Step -Arguments $arguments -Quiet
    return $queryResult.Output
}

function Reset-Database {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step
    )

    Invoke-MySqlQuery -Sql (
        'DROP DATABASE IF EXISTS `ruoyi-vue-pro`; ' +
        'CREATE DATABASE `ruoyi-vue-pro` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;'
    ) -Step $Step -UseDatabase $false | Out-Null
}

function Assert-SchemaContract {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Phase
    )

    $tableNames = @($outsourcingColumns.Keys)
    $quotedTableNames = ($tableNames | ForEach-Object { "'$_'" }) -join ','

    $tableRows = @(Invoke-MySqlQuery -Step "$Phase query table collations" -Sql (
        'SELECT TABLE_NAME, TABLE_COLLATION FROM information_schema.TABLES ' +
        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ($quotedTableNames) ORDER BY TABLE_NAME;"
    ))
    $actualTables = @{}
    foreach ($row in $tableRows) {
        if ([string]::IsNullOrWhiteSpace($row)) {
            continue
        }
        $parts = $row -split "`t", 2
        if ($parts.Count -ne 2) {
            throw "$Phase returned malformed table metadata: $row"
        }
        $actualTables[$parts[0]] = $parts[1]
    }
    foreach ($tableName in $tableNames) {
        if (-not $actualTables.ContainsKey($tableName)) {
            throw "$Phase missing required table $tableName"
        }
        if ($actualTables[$tableName] -cne 'utf8mb4_unicode_ci') {
            throw "$Phase table $tableName has collation $($actualTables[$tableName])"
        }
    }
    if ($actualTables.Count -ne 15) {
        throw "$Phase expected 15 outsourcing tables but found $($actualTables.Count)"
    }

    $metadataTables = @($tableNames) + @($ledgerColumns.Keys)
    $quotedMetadataTables = ($metadataTables | ForEach-Object { "'$_'" }) -join ','
    $columnRows = @(Invoke-MySqlQuery -Step "$Phase query required columns" -Sql (
        'SELECT TABLE_NAME, COLUMN_NAME FROM information_schema.COLUMNS ' +
        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ($quotedMetadataTables);"
    ))
    $actualColumns = @{}
    foreach ($row in $columnRows) {
        if ([string]::IsNullOrWhiteSpace($row)) {
            continue
        }
        $parts = $row -split "`t", 2
        if ($parts.Count -ne 2) {
            throw "$Phase returned malformed column metadata: $row"
        }
        $actualColumns["$($parts[0]).$($parts[1])"] = $true
    }
    foreach ($tableName in $tableNames) {
        foreach ($columnName in @($outsourcingColumns[$tableName]) + $commonColumns) {
            if (-not $actualColumns.ContainsKey("$tableName.$columnName")) {
                throw "$Phase missing required column $tableName.$columnName"
            }
        }
    }
    foreach ($tableName in $ledgerColumns.Keys) {
        foreach ($columnName in $ledgerColumns[$tableName]) {
            if (-not $actualColumns.ContainsKey("$tableName.$columnName")) {
                throw "$Phase missing required column $tableName.$columnName"
            }
        }
    }

    $indexRows = @(Invoke-MySqlQuery -Step "$Phase query required indexes" -Sql (
        'SELECT TABLE_NAME, INDEX_NAME, NON_UNIQUE, ' +
        "GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR ',') " +
        'FROM information_schema.STATISTICS ' +
        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ($quotedMetadataTables) " +
        'GROUP BY TABLE_NAME, INDEX_NAME, NON_UNIQUE;'
    ))
    $actualIndexes = @{}
    foreach ($row in $indexRows) {
        if ([string]::IsNullOrWhiteSpace($row)) {
            continue
        }
        $parts = $row -split "`t", 4
        if ($parts.Count -ne 4) {
            throw "$Phase returned malformed index metadata: $row"
        }
        $actualIndexes["$($parts[0])|$($parts[1])"] = "$($parts[2])|$($parts[3])"
    }
    foreach ($requiredIndex in $requiredIndexes) {
        $parts = $requiredIndex -split '\|', 4
        $key = "$($parts[0])|$($parts[1])"
        $expectedDefinition = "$($parts[2])|$($parts[3])"
        if (-not $actualIndexes.ContainsKey($key)) {
            throw "$Phase missing required index $key"
        }
        if ($actualIndexes[$key] -cne $expectedDefinition) {
            throw "$Phase index $key expected $expectedDefinition but found $($actualIndexes[$key])"
        }
    }

    $columnFingerprint = @(Invoke-MySqlQuery -Step "$Phase fingerprint columns" -Sql (
        'SET SESSION group_concat_max_len = 1048576; ' +
        'SELECT SHA2(GROUP_CONCAT(CONCAT_WS(''|'', TABLE_NAME, ORDINAL_POSITION, COLUMN_NAME, ' +
        'COLUMN_TYPE, IS_NULLABLE, COALESCE(COLUMN_DEFAULT, ''<NULL>''), EXTRA, ' +
        'COALESCE(COLLATION_NAME, '''')) ORDER BY TABLE_NAME, ORDINAL_POSITION SEPARATOR ''#~#''), 256) ' +
        'FROM information_schema.COLUMNS ' +
        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ($quotedTableNames);"
    )) | Select-Object -Last 1
    $indexFingerprint = @(Invoke-MySqlQuery -Step "$Phase fingerprint indexes" -Sql (
        'SET SESSION group_concat_max_len = 1048576; ' +
        'SELECT SHA2(GROUP_CONCAT(CONCAT_WS(''|'', TABLE_NAME, INDEX_NAME, NON_UNIQUE, SEQ_IN_INDEX, ' +
        'COLUMN_NAME, COALESCE(SUB_PART, ''<NULL>''), INDEX_TYPE) ' +
        'ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX SEPARATOR ''#~#''), 256) ' +
        'FROM information_schema.STATISTICS ' +
        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ($quotedTableNames);"
    )) | Select-Object -Last 1
    $tableFingerprint = @(Invoke-MySqlQuery -Step "$Phase fingerprint tables" -Sql (
        'SELECT SHA2(GROUP_CONCAT(CONCAT_WS(''|'', TABLE_NAME, ENGINE, TABLE_COLLATION, TABLE_TYPE) ' +
        'ORDER BY TABLE_NAME SEPARATOR ''#~#''), 256) ' +
        'FROM information_schema.TABLES ' +
        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ($quotedTableNames);"
    )) | Select-Object -Last 1
    if ($columnFingerprint -cne $expectedColumnFingerprint) {
        throw "$Phase column fingerprint mismatch: $columnFingerprint"
    }
    if ($indexFingerprint -cne $expectedIndexFingerprint) {
        throw "$Phase index fingerprint mismatch: $indexFingerprint"
    }
    if ($tableFingerprint -cne $expectedTableFingerprint) {
        throw "$Phase table fingerprint mismatch: $tableFingerprint"
    }
    Write-Host (
        "[verify-project-outsourcing-migration] fingerprint phase=$Phase " +
        "columns=$columnFingerprint indexes=$indexFingerprint tables=$tableFingerprint"
    )

    Write-Host (
        "[verify-project-outsourcing-migration] contract phase=$Phase tables=15 " +
        "collation=utf8mb4_unicode_ci indexes=$($requiredIndexes.Count)"
    )
}

function Get-MigrationTargetSchemaState {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Phase
    )

    $targetTableNames = @($outsourcingColumns.Keys) + @('project_stock_ledger', 'project_cost_ledger')
    $quotedTableNames = ($targetTableNames | ForEach-Object { "'$_'" }) -join ','
    $state = @(Invoke-MySqlQuery -Step "$Phase snapshot migration target schema" -Sql (
        'SET SESSION group_concat_max_len = 1048576; ' +
        'SELECT CONCAT(' +
        '''target_tables_sha256='', COALESCE((SELECT SHA2(GROUP_CONCAT(CONCAT_WS(''|'', TABLE_NAME, ' +
        'ENGINE, COALESCE(TABLE_COLLATION, ''''), TABLE_TYPE) ORDER BY TABLE_NAME SEPARATOR ''#~#''), 256) ' +
        'FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() ' +
        "AND TABLE_NAME IN ($quotedTableNames)), '<none>'), " +
        ''';target_columns_sha256='', COALESCE((SELECT SHA2(GROUP_CONCAT(CONCAT_WS(''|'', TABLE_NAME, ' +
        'ORDINAL_POSITION, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COALESCE(COLUMN_DEFAULT, ''<NULL>''), ' +
        'EXTRA, COALESCE(COLLATION_NAME, ''''), COALESCE(GENERATION_EXPRESSION, '''')) ' +
        'ORDER BY TABLE_NAME, ORDINAL_POSITION SEPARATOR ''#~#''), 256) ' +
        'FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() ' +
        "AND TABLE_NAME IN ($quotedTableNames)), '<none>'), " +
        ''';target_statistics_sha256='', COALESCE((SELECT SHA2(GROUP_CONCAT(CONCAT_WS(''|'', TABLE_NAME, ' +
        'INDEX_NAME, NON_UNIQUE, SEQ_IN_INDEX, COALESCE(COLUMN_NAME, ''''), COALESCE(SUB_PART, ''<NULL>''), ' +
        'INDEX_TYPE, COALESCE(EXPRESSION, '''')) ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX ' +
        'SEPARATOR ''#~#''), 256) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() ' +
        "AND TABLE_NAME IN ($quotedTableNames)), '<none>'), " +
        ''';routines='', (SELECT COUNT(*) FROM information_schema.ROUTINES ' +
        'WHERE ROUTINE_SCHEMA = DATABASE() ' +
        'AND ROUTINE_NAME = ''project_outsourcing_migration_20260723''));'
    )) | Select-Object -Last 1
    if ([string]::IsNullOrWhiteSpace($state)) {
        throw "$Phase returned an empty migration target schema snapshot"
    }
    Write-Host "[verify-project-outsourcing-migration] schema-state phase=$Phase value=$state"
    return $state
}

function Assert-CostLedgerResumeContract {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Phase,
        [Parameter(Mandatory = $true)]
        [string] $ExpectedLegacyData
    )

    $columnRows = @(Invoke-MySqlQuery -Step "$Phase query cost ledger extension columns" -Sql (
        'SELECT CONCAT_WS(''|'', ORDINAL_POSITION, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, ' +
        'COALESCE(COLUMN_DEFAULT, ''<NULL>''), COALESCE(COLLATION_NAME, ''<NULL>''), EXTRA, COLUMN_COMMENT) ' +
        'FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() ' +
        'AND TABLE_NAME = ''project_cost_ledger'' ' +
        'AND COLUMN_NAME IN (''idempotency_key'',''reverse_flag'',''reverse_source_id'') ' +
        'ORDER BY ORDINAL_POSITION;'
    )) | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }
    $columnState = $columnRows -join '#'
    $expectedColumnState = (
        '9|idempotency_key|varchar(100)|YES|<NULL>|utf8mb4_unicode_ci||幂等键#' +
        '10|reverse_flag|tinyint(1)|NO|0|<NULL>||是否反向流水#' +
        '11|reverse_source_id|bigint|YES|<NULL>|<NULL>||反向来源流水 ID'
    )
    if ($columnState -cne $expectedColumnState) {
        throw "$Phase cost ledger extension column shape mismatch: $columnState"
    }

    $indexRows = @(Invoke-MySqlQuery -Step "$Phase query cost ledger extension indexes" -Sql (
        'SELECT CONCAT_WS(''|'', INDEX_NAME, NON_UNIQUE, INDEX_TYPE, IS_VISIBLE, ' +
        'GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR '',''), ' +
        'MAX(COALESCE(SUB_PART, 0))) FROM information_schema.STATISTICS ' +
        'WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ''project_cost_ledger'' ' +
        'AND INDEX_NAME IN (''uk_cost_ledger_idempotency'',''uk_cost_ledger_reverse_source'') ' +
        'GROUP BY INDEX_NAME, NON_UNIQUE, INDEX_TYPE, IS_VISIBLE ORDER BY INDEX_NAME;'
    )) | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }
    $indexState = $indexRows -join '#'
    $expectedIndexState = (
        'uk_cost_ledger_idempotency|0|BTREE|YES|tenant_id,idempotency_key|0#' +
        'uk_cost_ledger_reverse_source|0|BTREE|YES|tenant_id,reverse_source_id|0'
    )
    if ($indexState -cne $expectedIndexState) {
        throw "$Phase cost ledger extension index shape mismatch: $indexState"
    }

    $legacyData = @(Invoke-MySqlQuery -Step "$Phase query preserved cost ledger data" -Sql (
        'SELECT CONCAT_WS(''|'',id,project_id,source_type,source_id,cost_type,amount,occur_date,remark,' +
        'deleted+0,tenant_id) FROM project_cost_ledger WHERE id=98723201;'
    )) | Select-Object -Last 1
    if ($legacyData -cne $ExpectedLegacyData) {
        throw "$Phase changed legacy cost ledger data: expected=$ExpectedLegacyData actual=$legacyData"
    }

    $extensionData = @(Invoke-MySqlQuery -Step "$Phase query cost ledger extension data" -Sql (
        'SELECT CONCAT_WS(''|'',COALESCE(idempotency_key,''<NULL>''),reverse_flag,' +
        'COALESCE(reverse_source_id,''<NULL>'')) FROM project_cost_ledger WHERE id=98723201;'
    )) | Select-Object -Last 1
    if ($extensionData -cne '<NULL>|0|<NULL>') {
        throw "$Phase cost ledger extension defaults mismatch: $extensionData"
    }

    $routineCount = @(Invoke-MySqlQuery -Step "$Phase assert migration routine cleanup" -Sql (
        'SELECT COUNT(*) FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = DATABASE() ' +
        'AND ROUTINE_NAME = ''project_outsourcing_migration_20260723'';'
    )) | Select-Object -Last 1
    if ([int] $routineCount -ne 0) {
        throw "$Phase left project_outsourcing_migration_20260723 routine behind"
    }

    return "columns=$columnState;indexes=$indexState;legacy=$legacyData;extensions=$extensionData;routines=0"
}

function Invoke-ExpectedMigrationFailure {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [string] $Marker
    )

    $invalidResult = Invoke-Docker -Step $Step -RequireFailure -Arguments @(
        'exec', '--env', "MYSQL_PWD=$rootPassword", $containerName, 'sh', '-c',
        "mysql --default-character-set=utf8mb4 -uroot '$databaseName' < '/verify/02-migration.sql'"
    )
    $combinedOutput = $invalidResult.Output -join "`n"
    if (-not $combinedOutput.Contains($Marker)) {
        throw "$Step failed without $Marker"
    }
    $routineCount = @(Invoke-MySqlQuery -Step "$Step assert migration routine cleanup" -Sql (
        'SELECT COUNT(*) FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = DATABASE() ' +
        'AND ROUTINE_NAME = ''project_outsourcing_migration_20260723'';'
    )) | Select-Object -Last 1
    if ([int] $routineCount -ne 0) {
        throw "$Step left project_outsourcing_migration_20260723 routine behind"
    }
    Write-Host "[verify-project-outsourcing-migration] expected-failure marker=$Marker status=PASS"
}

try {
    Write-Stage -Stage 'preflight' -Status 'BEGIN'
    foreach ($requiredPath in @($schemaPath, $migrationPath, $validFixturePath, $invalidFixturePath)) {
        if (-not (Test-Path -LiteralPath $requiredPath -PathType Leaf)) {
            throw "Required file not found: $requiredPath"
        }
    }
    $schemaPath = (Resolve-Path -LiteralPath $schemaPath).Path
    $migrationPath = (Resolve-Path -LiteralPath $migrationPath).Path
    $validFixturePath = (Resolve-Path -LiteralPath $validFixturePath).Path
    $invalidFixturePath = (Resolve-Path -LiteralPath $invalidFixturePath).Path
    $migrationSql = Get-Content -LiteralPath $migrationPath -Raw
    $partialColumnMarkerSql = (
        'SET v_message = CONCAT(''outsourcing_partial_schema_shape_conflict columns '', ' +
        'v_existing_table_name);'
    )
    $firstMigrationDdlSql = 'ADD COLUMN `idempotency_key` VARCHAR(100)'
    $finalColumnMarkerSql = (
        'SET v_message = CONCAT(''outsourcing_schema_shape_conflict columns '', ' +
        'v_schema_column_hash);'
    )
    $partialColumnMarkerOffset = $migrationSql.IndexOf($partialColumnMarkerSql)
    $firstMigrationDdlOffset = $migrationSql.IndexOf($firstMigrationDdlSql)
    $finalColumnMarkerOffset = $migrationSql.IndexOf($finalColumnMarkerSql)
    if ($partialColumnMarkerOffset -lt 0 -or $firstMigrationDdlOffset -lt 0 -or $finalColumnMarkerOffset -lt 0) {
        throw 'Migration SQL is missing the deterministic outsourcing column marker contract'
    }
    if (-not ($partialColumnMarkerOffset -lt $firstMigrationDdlOffset `
            -and $firstMigrationDdlOffset -lt $finalColumnMarkerOffset)) {
        throw (
            'Migration SQL column marker order must be partial-table preflight, DDL, then final fingerprint; ' +
            "partial=$partialColumnMarkerOffset ddl=$firstMigrationDdlOffset final=$finalColumnMarkerOffset"
        )
    }
    Write-Host (
        '[verify-project-outsourcing-migration] marker-contract ' +
        'order=partial-column-preflight,ddl,final-column-fingerprint status=PASS'
    )
    Invoke-Docker -Step 'verify Docker daemon' -Arguments @('version', '--format', '{{.Server.Version}}') | Out-Null
    Write-Stage -Stage 'preflight' -Status 'PASS'

    Write-Stage -Stage 'resources' -Status 'BEGIN'
    Invoke-Docker -Step 'create isolated network' -Arguments @('network', 'create', $networkName) | Out-Null
    $networkCreated = $true
    Invoke-Docker -Step 'create isolated volume' -Arguments @('volume', 'create', $volumeName) | Out-Null
    $volumeCreated = $true

    $dataMount = "type=volume,source=$volumeName,target=/var/lib/mysql"
    $schemaMount = "type=bind,source=$schemaPath,target=/verify/01-schema.sql,readonly"
    $migrationMount = "type=bind,source=$migrationPath,target=/verify/02-migration.sql,readonly"
    $validFixtureMount = "type=bind,source=$validFixturePath,target=/verify/03-valid-fixture.sql,readonly"
    $invalidFixtureMount = "type=bind,source=$invalidFixturePath,target=/verify/04-invalid-fixture.sql,readonly"
    Invoke-Docker -Step 'start isolated MySQL 8.4 container' -Arguments @(
        'run', '-d', '--name', $containerName,
        '--network', $networkName, '--network-alias', 'mysql',
        '--env', "MYSQL_ROOT_PASSWORD=$rootPassword",
        '--env', "MYSQL_DATABASE=$databaseName",
        '--mount', $dataMount,
        '--mount', $schemaMount,
        '--mount', $migrationMount,
        '--mount', $validFixtureMount,
        '--mount', $invalidFixtureMount,
        '--health-cmd', 'mysqladmin ping -h 127.0.0.1 -uroot --password=$MYSQL_ROOT_PASSWORD --silent',
        '--health-interval', '2s', '--health-timeout', '5s', '--health-retries', '30',
        '--health-start-period', '10s',
        'mysql:8.4', '--character-set-server=utf8mb4',
        '--collation-server=utf8mb4_unicode_ci', '--default-time-zone=+08:00'
    ) | Out-Null
    $containerCreated = $true
    Write-Stage -Stage 'resources' -Status 'PASS'

    Write-Stage -Stage 'mysql-health' -Status 'BEGIN'
    $ready = $false
    $lastHealthStatus = 'unknown'
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $healthResult = Invoke-Docker -Step "inspect health attempt $attempt" -Arguments @(
            'inspect', '--format', '{{if .State.Health}}{{.State.Health.Status}}{{else}}missing{{end}}',
            $containerName
        ) -Quiet
        $lastHealthStatus = ($healthResult.Output -join '').Trim()
        if ($lastHealthStatus -ceq 'healthy') {
            $pidResult = Invoke-Docker -Step "inspect PID 1 attempt $attempt" -Arguments @(
                'exec', $containerName, 'cat', '/proc/1/comm'
            ) -Quiet
            $pidName = ($pidResult.Output -join '').Trim()
            if ($pidName -match '^mysqld') {
                $ready = $true
                break
            }
        }
        Start-Sleep -Seconds $waitIntervalSeconds
    }
    if (-not $ready) {
        Invoke-Docker -Step 'collect MySQL logs after health timeout' -Arguments @('logs', $containerName) | Out-Null
        throw "MySQL health did not stabilize within $($waitAttempts * $waitIntervalSeconds) seconds; last=$lastHealthStatus"
    }
    Invoke-MySqlQuery -Sql 'SELECT 1;' -Step 'authenticated readiness query' | Out-Null
    Write-Host "[verify-project-outsourcing-migration] mysql healthy attempt=$attempt/$waitAttempts"
    Write-Stage -Stage 'mysql-health' -Status 'PASS'

    Write-Stage -Stage 'fresh-schema' -Status 'BEGIN'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'fresh schema import'
    Assert-SchemaContract -Phase 'fresh'
    Write-Stage -Stage 'fresh-schema' -Status 'PASS'

    for ($prefixCount = 1; $prefixCount -le 14; $prefixCount++) {
        $phase = "recoverable-partial-prefix-$prefixCount"
        Write-Stage -Stage $phase -Status 'BEGIN'
        Reset-Database -Step "reset database for $phase"
        Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step "$phase baseline schema import"
        $tableNames = @($outsourcingColumns.Keys)
        $missingSuffix = @($tableNames[$prefixCount..($tableNames.Count - 1)])
        $dropTableList = ($missingSuffix | ForEach-Object { "``$_``" }) -join ', '
        Invoke-MySqlQuery -Step "drop missing suffix after prefix $prefixCount" `
            -Sql "DROP TABLE IF EXISTS $dropTableList;" | Out-Null
        Invoke-MySqlFile -ContainerPath '/verify/02-migration.sql' -Step "$phase resume migration"
        Assert-SchemaContract -Phase $phase
        Write-Stage -Stage $phase -Status 'PASS'
    }

    Write-Stage -Stage 'recoverable-partial-old-output-index' -Status 'BEGIN'
    Reset-Database -Step 'reset database for recoverable partial old output index'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' `
        -Step 'recoverable partial old output index baseline schema import'
    $tableNames = @($outsourcingColumns.Keys)
    $missingSuffix = @($tableNames[10..($tableNames.Count - 1)])
    $dropTableList = ($missingSuffix | ForEach-Object { "``$_``" }) -join ', '
    Invoke-MySqlQuery -Step 'drop suffix after output cost table' -Sql (
        "DROP TABLE IF EXISTS $dropTableList; " +
        'ALTER TABLE project_outsourcing_output_cost_allocation ' +
        'DROP INDEX uk_outsourcing_output_consumption, ADD UNIQUE KEY ' +
        'uk_outsourcing_output_consumption (consumption_allocation_id, tenant_id);'
    ) | Out-Null
    Invoke-MySqlFile -ContainerPath '/verify/02-migration.sql' `
        -Step 'recoverable partial old output index resume migration'
    Assert-SchemaContract -Phase 'recoverable-partial-old-output-index'
    Write-Stage -Stage 'recoverable-partial-old-output-index' -Status 'PASS'

    $costLedgerInterruptionPoints = @(
        [ordered]@{
            Name = 'after-idempotency-column'
            AlterClauses = @(
                'ADD COLUMN idempotency_key VARCHAR(100) NULL COMMENT ''幂等键'' AFTER remark'
            )
        },
        [ordered]@{
            Name = 'after-reverse-flag-column'
            AlterClauses = @(
                'ADD COLUMN idempotency_key VARCHAR(100) NULL COMMENT ''幂等键'' AFTER remark',
                'ADD COLUMN reverse_flag TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否反向流水'' AFTER idempotency_key'
            )
        },
        [ordered]@{
            Name = 'after-reverse-source-column'
            AlterClauses = @(
                'ADD COLUMN idempotency_key VARCHAR(100) NULL COMMENT ''幂等键'' AFTER remark',
                'ADD COLUMN reverse_flag TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否反向流水'' AFTER idempotency_key',
                'ADD COLUMN reverse_source_id BIGINT NULL COMMENT ''反向来源流水 ID'' AFTER reverse_flag'
            )
        },
        [ordered]@{
            Name = 'after-idempotency-index'
            AlterClauses = @(
                'ADD COLUMN idempotency_key VARCHAR(100) NULL COMMENT ''幂等键'' AFTER remark',
                'ADD COLUMN reverse_flag TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否反向流水'' AFTER idempotency_key',
                'ADD COLUMN reverse_source_id BIGINT NULL COMMENT ''反向来源流水 ID'' AFTER reverse_flag',
                'ADD UNIQUE KEY uk_cost_ledger_idempotency (tenant_id, idempotency_key)'
            )
        }
    )
    foreach ($interruptionPoint in $costLedgerInterruptionPoints) {
        $phase = "recoverable-cost-ledger-$($interruptionPoint.Name)"
        Write-Stage -Stage $phase -Status 'BEGIN'
        Reset-Database -Step "reset database for $phase"
        Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step "$phase baseline schema import"
        Invoke-MySqlQuery -Step "$phase restore legacy cost ledger shape and data" -Sql (
            'ALTER TABLE project_cost_ledger ' +
            'DROP INDEX uk_cost_ledger_reverse_source, ' +
            'DROP INDEX uk_cost_ledger_idempotency, ' +
            'DROP COLUMN reverse_source_id, ' +
            'DROP COLUMN reverse_flag, ' +
            'DROP COLUMN idempotency_key; ' +
            'INSERT INTO project_cost_ledger ' +
            '(id,project_id,source_type,source_id,cost_type,amount,occur_date,remark,deleted,tenant_id) ' +
            'VALUES (98723201,1,''LEGACY'',98723201,''MATERIAL'',25.50,''2026-07-22'',' +
            '''O12 resumable legacy cost row'',b''0'',723);'
        ) | Out-Null
        $legacyDataBefore = @(Invoke-MySqlQuery -Step "$phase snapshot legacy cost ledger data" -Sql (
            'SELECT CONCAT_WS(''|'',id,project_id,source_type,source_id,cost_type,amount,occur_date,remark,' +
            'deleted+0,tenant_id) FROM project_cost_ledger WHERE id=98723201;'
        )) | Select-Object -Last 1
        if ([string]::IsNullOrWhiteSpace($legacyDataBefore)) {
            throw "$phase returned an empty legacy cost ledger data snapshot"
        }
        $alterClauses = @($interruptionPoint.AlterClauses) -join ', '
        Invoke-MySqlQuery -Step "$phase create interrupted cost ledger shape" `
            -Sql "ALTER TABLE project_cost_ledger $alterClauses;" | Out-Null

        Invoke-MySqlFile -ContainerPath '/verify/02-migration.sql' -Step "$phase resume migration"
        Assert-SchemaContract -Phase "$phase-first-application"
        $firstApplicationState = Assert-CostLedgerResumeContract `
            -Phase "$phase-first-application" -ExpectedLegacyData $legacyDataBefore

        Invoke-MySqlFile -ContainerPath '/verify/02-migration.sql' -Step "$phase second migration application"
        Assert-SchemaContract -Phase "$phase-second-application"
        $secondApplicationState = Assert-CostLedgerResumeContract `
            -Phase "$phase-second-application" -ExpectedLegacyData $legacyDataBefore
        if ($secondApplicationState -cne $firstApplicationState) {
            throw (
                "$phase second application changed schema, data, or routine state; " +
                "first=$firstApplicationState second=$secondApplicationState"
            )
        }
        Write-Stage -Stage $phase -Status 'PASS'
    }

    Write-Stage -Stage 'partial-malformed-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for partial malformed preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'partial malformed baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'partial malformed restore legacy shape'
    Invoke-MySqlQuery -Step 'create one malformed outsourcing table' -Sql (
        'CREATE TABLE project_outsourcing_vendor (' +
        'id BIGINT NOT NULL, default_tax_rate DECIMAL(8,3) NOT NULL, PRIMARY KEY (id)' +
        ') ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;'
    ) | Out-Null
    $partialStateBefore = Get-MigrationTargetSchemaState -Phase 'partial-malformed-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'partial malformed outsourcing schema migration fails' `
        -Marker 'outsourcing_partial_schema_shape_conflict'
    $partialStateAfter = Get-MigrationTargetSchemaState -Phase 'partial-malformed-after'
    if ($partialStateAfter -cne $partialStateBefore) {
        throw (
            'partial malformed migration changed schema before reporting incompatibility; ' +
            "before=$partialStateBefore after=$partialStateAfter"
        )
    }
    Write-Stage -Stage 'partial-malformed-preflight' -Status 'PASS'

    Write-Stage -Stage 'malformed-cost-ledger-engine-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for malformed cost ledger engine preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'malformed cost engine baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'malformed cost engine restore legacy shape'
    Invoke-MySqlQuery -Step 'corrupt cost ledger engine' -Sql (
        'ALTER TABLE project_cost_ledger ENGINE=MEMORY;'
    ) | Out-Null
    $malformedCostEngineStateBefore = Get-MigrationTargetSchemaState -Phase 'malformed-cost-engine-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'malformed cost ledger engine migration fails' `
        -Marker 'outsourcing_cost_ledger_table_shape_invalid'
    $malformedCostEngineStateAfter = Get-MigrationTargetSchemaState -Phase 'malformed-cost-engine-after'
    if ($malformedCostEngineStateAfter -cne $malformedCostEngineStateBefore) {
        throw 'malformed cost ledger engine migration changed schema or routine state before failing'
    }
    Write-Stage -Stage 'malformed-cost-ledger-engine-preflight' -Status 'PASS'

    Write-Stage -Stage 'malformed-cost-ledger-collation-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for malformed cost ledger collation preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'malformed cost collation baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'malformed cost collation restore legacy shape'
    Invoke-MySqlQuery -Step 'corrupt cost ledger default collation' -Sql (
        'ALTER TABLE project_cost_ledger DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin;'
    ) | Out-Null
    $malformedCostCollationStateBefore = Get-MigrationTargetSchemaState -Phase 'malformed-cost-collation-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'malformed cost ledger collation migration fails' `
        -Marker 'outsourcing_cost_ledger_table_shape_invalid'
    $malformedCostCollationStateAfter = Get-MigrationTargetSchemaState -Phase 'malformed-cost-collation-after'
    if ($malformedCostCollationStateAfter -cne $malformedCostCollationStateBefore) {
        throw 'malformed cost ledger collation migration changed schema or routine state before failing'
    }
    Write-Stage -Stage 'malformed-cost-ledger-collation-preflight' -Status 'PASS'

    Write-Stage -Stage 'malformed-stock-reverse-column-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for malformed stock reverse column preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'malformed stock column baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'malformed stock column restore legacy shape'
    Invoke-MySqlQuery -Step 'corrupt stock reverse source column' -Sql (
        'ALTER TABLE project_stock_ledger MODIFY COLUMN reverse_source_id TEXT NULL;'
    ) | Out-Null
    $malformedStockColumnStateBefore = Get-MigrationTargetSchemaState -Phase 'malformed-stock-column-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'malformed stock reverse source column migration fails' `
        -Marker 'outsourcing_stock_reverse_source_column_shape_invalid'
    $malformedStockColumnStateAfter = Get-MigrationTargetSchemaState -Phase 'malformed-stock-column-after'
    if ($malformedStockColumnStateAfter -cne $malformedStockColumnStateBefore) {
        throw 'malformed stock reverse source column migration changed schema or routine state before failing'
    }
    Write-Stage -Stage 'malformed-stock-reverse-column-preflight' -Status 'PASS'

    Write-Stage -Stage 'malformed-ledger-column-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for malformed ledger column preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'malformed ledger column baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'malformed ledger column restore legacy shape'
    Invoke-MySqlQuery -Step 'create malformed cost idempotency column' -Sql (
        'ALTER TABLE project_cost_ledger ADD COLUMN idempotency_key VARCHAR(64) NULL AFTER remark;'
    ) | Out-Null
    $malformedColumnStateBefore = Get-MigrationTargetSchemaState -Phase 'malformed-ledger-column-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'malformed cost ledger column migration fails' `
        -Marker 'outsourcing_cost_ledger_column_shape_invalid'
    $malformedColumnStateAfter = Get-MigrationTargetSchemaState -Phase 'malformed-ledger-column-after'
    if ($malformedColumnStateAfter -cne $malformedColumnStateBefore) {
        throw 'malformed cost ledger column migration changed schema before reporting incompatibility'
    }
    Write-Stage -Stage 'malformed-ledger-column-preflight' -Status 'PASS'

    Write-Stage -Stage 'malformed-ledger-index-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for malformed ledger index preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'malformed ledger index baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'malformed ledger index restore legacy shape'
    Invoke-MySqlQuery -Step 'create malformed stock reverse index' -Sql (
        'ALTER TABLE project_stock_ledger ADD UNIQUE KEY uk_stock_ledger_reverse_source ' +
        '(reverse_source_id, tenant_id);'
    ) | Out-Null
    $malformedIndexStateBefore = Get-MigrationTargetSchemaState -Phase 'malformed-ledger-index-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'malformed stock ledger index migration fails' `
        -Marker 'outsourcing_index_shape_invalid stock_reverse'
    $malformedIndexStateAfter = Get-MigrationTargetSchemaState -Phase 'malformed-ledger-index-after'
    if ($malformedIndexStateAfter -cne $malformedIndexStateBefore) {
        throw 'malformed stock ledger index migration changed schema before reporting incompatibility'
    }
    Write-Stage -Stage 'malformed-ledger-index-preflight' -Status 'PASS'

    Write-Stage -Stage 'duplicate-ledger-idempotency-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for duplicate ledger idempotency preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'duplicate ledger idempotency baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'duplicate ledger idempotency restore legacy shape'
    Invoke-MySqlQuery -Step 'create duplicate cost idempotency keys' -Sql (
        'ALTER TABLE project_cost_ledger ADD COLUMN idempotency_key VARCHAR(100) NULL AFTER remark; ' +
        'UPDATE project_cost_ledger SET idempotency_key=''duplicate-o12-key'' WHERE id=98723201; ' +
        'INSERT INTO project_cost_ledger ' +
        '(id,project_id,source_type,source_id,cost_type,amount,occur_date,remark,idempotency_key,deleted,tenant_id) ' +
        'VALUES (98723202,1,''LEGACY'',98723202,''MATERIAL'',1.00,''2026-07-22'',''duplicate'', ' +
        '''duplicate-o12-key'',b''0'',723);'
    ) | Out-Null
    $duplicateKeyStateBefore = Get-MigrationTargetSchemaState -Phase 'duplicate-ledger-idempotency-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'duplicate cost ledger idempotency migration fails' `
        -Marker 'outsourcing_cost_idempotency_conflict'
    $duplicateKeyStateAfter = Get-MigrationTargetSchemaState -Phase 'duplicate-ledger-idempotency-after'
    if ($duplicateKeyStateAfter -cne $duplicateKeyStateBefore) {
        throw 'duplicate cost ledger idempotency migration changed schema before reporting conflict'
    }
    Write-Stage -Stage 'duplicate-ledger-idempotency-preflight' -Status 'PASS'

    Write-Stage -Stage 'duplicate-ledger-reverse-source-preflight' -Status 'BEGIN'
    Reset-Database -Step 'reset database for duplicate ledger reverse source preflight'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'duplicate ledger reverse source baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'duplicate ledger reverse source restore legacy shape'
    Invoke-MySqlQuery -Step 'create duplicate cost reverse sources' -Sql (
        'ALTER TABLE project_cost_ledger ADD COLUMN reverse_source_id BIGINT NULL AFTER remark; ' +
        'UPDATE project_cost_ledger SET reverse_source_id=98723201 WHERE id=98723201; ' +
        'INSERT INTO project_cost_ledger ' +
        '(id,project_id,source_type,source_id,cost_type,amount,occur_date,remark,reverse_source_id,deleted,tenant_id) ' +
        'VALUES (98723202,1,''LEGACY'',98723202,''MATERIAL'',1.00,''2026-07-22'',''duplicate'', ' +
        '98723201,b''0'',723);'
    ) | Out-Null
    $duplicateReverseStateBefore = Get-MigrationTargetSchemaState -Phase 'duplicate-ledger-reverse-source-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'duplicate cost ledger reverse source migration fails' `
        -Marker 'outsourcing_reverse_source_conflict'
    $duplicateReverseStateAfter = Get-MigrationTargetSchemaState -Phase 'duplicate-ledger-reverse-source-after'
    if ($duplicateReverseStateAfter -cne $duplicateReverseStateBefore) {
        throw 'duplicate cost ledger reverse source migration changed schema before reporting conflict'
    }
    Write-Stage -Stage 'duplicate-ledger-reverse-source-preflight' -Status 'PASS'

    Write-Stage -Stage 'valid-upgrade' -Status 'BEGIN'
    Reset-Database -Step 'reset database for valid fixture'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'valid fixture baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/03-valid-fixture.sql' -Step 'apply valid legacy fixture'
    Invoke-MySqlFile -ContainerPath '/verify/02-migration.sql' -Step 'valid migration first application'
    Write-Stage -Stage 'legacy-output-cost-index-upgrade' -Status 'BEGIN'
    Invoke-MySqlQuery -Step 'create legacy output cost unique index and existing row' -Sql (
        'ALTER TABLE project_outsourcing_output_cost_allocation ' +
        'DROP INDEX uk_outsourcing_output_consumption, ADD UNIQUE KEY ' +
        'uk_outsourcing_output_consumption (consumption_allocation_id, tenant_id); ' +
        'INSERT INTO project_outsourcing_virtual_outflow_allocation ' +
        '(id,outflow_type,outflow_id,outflow_item_id,source_issue_item_id,source_stock_ledger_id,' +
        'quantity,unit_cost,amount,deleted,tenant_id) VALUES ' +
        '(98724001,''INPUT_CONSUMPTION'',98724001,98724001,98724001,98724001,' +
        '2.0000,10.00,20.00,b''0'',723); ' +
        'INSERT INTO project_outsourcing_output_cost_allocation ' +
        '(id,output_receipt_item_id,consumption_allocation_id,allocated_input_quantity,' +
        'allocated_input_cost,output_quantity,service_gross_amount,service_net_amount,' +
        'service_tax_amount,output_unit_cost,rounding_remainder,deleted,tenant_id) VALUES ' +
        '(98724101,98724201,98724001,1.0000,10.00,1.0000,0.00,0.00,0.00,10.00,0.00,b''0'',723);'
    ) | Out-Null
    Invoke-MySqlFile -ContainerPath '/verify/02-migration.sql' -Step 'upgrade legacy output cost unique index'
    $legacyOutputCostExistingRow = @(Invoke-MySqlQuery -Step 'legacy-output-cost-existing-row' -Sql (
        'SELECT CONCAT_WS(''|'',id,output_receipt_item_id,consumption_allocation_id,' +
        'allocated_input_quantity,allocated_input_cost,tenant_id) ' +
        'FROM project_outsourcing_output_cost_allocation WHERE id=98724101;'
    )) | Select-Object -Last 1
    if ($legacyOutputCostExistingRow -cne '98724101|98724201|98724001|1.0000|10.00|723') {
        throw 'legacy output cost allocation rows were not preserved'
    }
    Invoke-MySqlQuery -Step 'legacy-output-cost-second-output' -Sql (
        'INSERT INTO project_outsourcing_output_cost_allocation ' +
        '(id,output_receipt_item_id,consumption_allocation_id,allocated_input_quantity,' +
        'allocated_input_cost,output_quantity,service_gross_amount,service_net_amount,' +
        'service_tax_amount,output_unit_cost,rounding_remainder,deleted,tenant_id) VALUES ' +
        '(98724102,98724202,98724001,1.0000,10.00,1.0000,0.00,0.00,0.00,10.00,0.00,b''0'',723);'
    ) | Out-Null
    $duplicateSegmentResult = Invoke-Docker -Step 'legacy-output-cost-duplicate-segment' `
        -RequireFailure -Quiet -Arguments @(
            'exec', '--env', "MYSQL_PWD=$rootPassword", $containerName,
            'mysql', '--default-character-set=utf8mb4', '-uroot', '--execute',
            ('INSERT INTO project_outsourcing_output_cost_allocation ' +
             '(id,output_receipt_item_id,consumption_allocation_id,allocated_input_quantity,' +
             'allocated_input_cost,output_quantity,service_gross_amount,service_net_amount,' +
             'service_tax_amount,output_unit_cost,rounding_remainder,deleted,tenant_id) VALUES ' +
             '(98724103,98724202,98724001,1.0000,10.00,1.0000,0.00,0.00,0.00,10.00,0.00,b''0'',723);'),
            $databaseName
        )
    if (($duplicateSegmentResult.Output -join "`n") -notmatch 'Duplicate entry') {
        throw 'legacy output cost duplicate segment failed for an unexpected reason'
    }
    Invoke-MySqlFile -ContainerPath '/verify/02-migration.sql' -Step 'valid migration second application'
    Assert-SchemaContract -Phase 'valid-rerun'
    Write-Stage -Stage 'legacy-output-cost-index-upgrade' -Status 'PASS'
    Write-Stage -Stage 'valid-upgrade' -Status 'PASS'

    Write-Stage -Stage 'malformed-schema' -Status 'BEGIN'
    Invoke-MySqlQuery -Step 'corrupt existing outsourcing table shape' -Sql (
        'ALTER TABLE project_outsourcing_vendor ' +
        'MODIFY COLUMN default_tax_rate DECIMAL(8,3) NOT NULL;'
    ) | Out-Null
    $malformedVendorColumnShape = @(Invoke-MySqlQuery `
        -Step 'assert malformed vendor column shape' -Sql (
            'SELECT CONCAT_WS(''|'',COLUMN_NAME,COLUMN_TYPE,IS_NULLABLE) ' +
            'FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() ' +
            'AND TABLE_NAME=''project_outsourcing_vendor'' AND COLUMN_NAME=''default_tax_rate'';'
        )) | Select-Object -Last 1
    if ($malformedVendorColumnShape -cne 'default_tax_rate|decimal(8,3)|NO') {
        throw "malformed outsourcing schema fixture has unexpected shape: $malformedVendorColumnShape"
    }
    $malformedSchemaStateBefore = Get-MigrationTargetSchemaState -Phase 'malformed-schema-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'malformed outsourcing schema migration fails' `
        -Marker 'outsourcing_partial_schema_shape_conflict columns project_outsou'
    $malformedSchemaStateAfter = Get-MigrationTargetSchemaState -Phase 'malformed-schema-after'
    if ($malformedSchemaStateAfter -cne $malformedSchemaStateBefore) {
        throw 'malformed outsourcing schema migration changed schema before reporting incompatibility'
    }
    Write-Stage -Stage 'malformed-schema' -Status 'PASS'

    Write-Stage -Stage 'invalid-upgrade' -Status 'BEGIN'
    Reset-Database -Step 'reset database for invalid fixture'
    Invoke-MySqlFile -ContainerPath '/verify/01-schema.sql' -Step 'invalid fixture baseline schema import'
    Invoke-MySqlFile -ContainerPath '/verify/04-invalid-fixture.sql' -Step 'apply invalid legacy fixture'
    $invalidUpgradeStateBefore = Get-MigrationTargetSchemaState -Phase 'invalid-upgrade-before'
    Invoke-ExpectedMigrationFailure `
        -Step 'invalid fixture migration fails' `
        -Marker 'outsourcing_reverse_source_conflict'
    $invalidUpgradeStateAfter = Get-MigrationTargetSchemaState -Phase 'invalid-upgrade-after'
    if ($invalidUpgradeStateAfter -cne $invalidUpgradeStateBefore) {
        throw 'invalid fixture migration changed schema before reporting conflict'
    }
    Write-Stage -Stage 'invalid-upgrade' -Status 'PASS'

    $resultCode = 0
    Write-Host '[verify-project-outsourcing-migration] DONE verification=PASS'
} catch {
    Write-Host "[verify-project-outsourcing-migration] ERROR: $($_.Exception.Message)"
    if ($containerCreated) {
        try {
            $diagnosticRows = @(Invoke-MySqlQuery -Step 'collect outsourcing table diagnostics' -Sql (
                'SELECT TABLE_NAME, ENGINE, TABLE_COLLATION, TABLE_TYPE FROM information_schema.TABLES ' +
                'WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME LIKE ''project_outsourcing_%'' ' +
                'ORDER BY TABLE_NAME;'
            ))
            $diagnosticRows | ForEach-Object {
                Write-Host "[verify-project-outsourcing-migration] diagnostic: $_"
            }
        } catch {
            Write-Host "[verify-project-outsourcing-migration] DIAGNOSTIC ERROR: $($_.Exception.Message)"
        }
    }
    $resultCode = 1
} finally {
    Write-Stage -Stage 'cleanup' -Status 'BEGIN'
    if ($containerCreated) {
        try {
            Invoke-Docker -Step "remove exact container $containerName" -Arguments @(
                'container', 'rm', '--force', $containerName
            ) | Out-Null
        } catch {
            Write-Host "[verify-project-outsourcing-migration] CLEANUP ERROR: $($_.Exception.Message)"
            $resultCode = 1
        }
    } else {
        Write-Host '[verify-project-outsourcing-migration] cleanup container=SKIP not-created'
    }
    if ($networkCreated) {
        try {
            Invoke-Docker -Step "remove exact network $networkName" -Arguments @(
                'network', 'rm', $networkName
            ) | Out-Null
        } catch {
            Write-Host "[verify-project-outsourcing-migration] CLEANUP ERROR: $($_.Exception.Message)"
            $resultCode = 1
        }
    } else {
        Write-Host '[verify-project-outsourcing-migration] cleanup network=SKIP not-created'
    }
    if ($volumeCreated) {
        try {
            Invoke-Docker -Step "remove exact volume $volumeName" -Arguments @(
                'volume', 'rm', '--force', $volumeName
            ) | Out-Null
        } catch {
            Write-Host "[verify-project-outsourcing-migration] CLEANUP ERROR: $($_.Exception.Message)"
            $resultCode = 1
        }
    } else {
        Write-Host '[verify-project-outsourcing-migration] cleanup volume=SKIP not-created'
    }
    if ($resultCode -eq 0) {
        Write-Stage -Stage 'cleanup' -Status 'PASS'
    } else {
        Write-Stage -Stage 'cleanup' -Status 'FAIL'
    }
}

exit $resultCode
