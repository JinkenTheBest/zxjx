[CmdletBinding()]
param(
    [switch] $StaticOnly
)

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$schemaPath = Join-Path $repoRoot 'db\schema.sql'
$erpSchemaPath = Join-Path $repoRoot 'db\project_erp_schema.sql'
$migrationPath = Join-Path $repoRoot 'db\project_ai_rule_migration_20260824.sql'
$entryPath = Join-Path $repoRoot 'db\project_database_migrations.sql'
$invokePath = Join-Path $repoRoot 'script\docker\Invoke-ProjectDatabase.ps1'
$composePaths = @(
    (Join-Path $repoRoot 'script\docker\docker-compose.yml'),
    (Join-Path $repoRoot 'script\docker\docker-compose.dev.yml')
)

function Assert-Contract([bool] $condition, [string] $message) {
    if (-not $condition) {
        throw "MAT-015-C migration contract failed: $message"
    }
}

foreach ($path in @($schemaPath, $erpSchemaPath, $migrationPath, $entryPath, $invokePath)) {
    Assert-Contract (Test-Path -LiteralPath $path -PathType Leaf) "missing file: $path"
}

$schema = Get-Content -Raw -LiteralPath $schemaPath
$erpSchema = Get-Content -Raw -LiteralPath $erpSchemaPath
$migration = Get-Content -Raw -LiteralPath $migrationPath
$entry = Get-Content -Raw -LiteralPath $entryPath
$invoke = Get-Content -Raw -LiteralPath $invokePath

Assert-Contract ($schema -match '(?is)CREATE\s+TABLE\s+IF\s+NOT\s+EXISTS\s+project_ai_rule_def') `
    'db/schema.sql must define project_ai_rule_def'
Assert-Contract ($schema -match '(?is)version\s+BIGINT\s+NOT\s+NULL\s+DEFAULT\s+1') `
    'db/schema.sql must define version default 1'
Assert-Contract ($erpSchema -match '(?is)version\s+BIGINT\s+NOT\s+NULL\s+DEFAULT\s+1') `
    'db/project_erp_schema.sql must define version default 1'
Assert-Contract ($migration -match '(?is)CREATE\s+TABLE\s+IF\s+NOT\s+EXISTS\s+`project_ai_rule_def`') `
    'migration must create the rule table idempotently'
Assert-Contract ($migration -match '(?is)information_schema\.columns' -and $migration -match '(?is)ADD\s+COLUMN\s+`version`') `
    'migration must repair version column conditionally'
Assert-Contract ($migration -match '(?is)information_schema\.statistics' -and $migration -match '(?is)idx_ai_rule_version') `
    'migration must repair the version index conditionally'
Assert-Contract ($migration -match '(?is)WHERE\s+`version`\s+IS\s+NULL\s+OR\s+`version`\s+<\s+1') `
    'migration must normalize invalid legacy versions'
Assert-Contract (([regex]::Matches($entry, 'SOURCE /migration/project_ai_rule_migration_20260824\.sql;')).Count -eq 1) `
    'ordered migration entry must contain the rule migration exactly once'
Assert-Contract ($invoke -match 'project_ai_rule_migration_20260824\.sql') `
    'host migration runner must include the rule migration'

foreach ($composePath in $composePaths) {
    $compose = Get-Content -Raw -LiteralPath $composePath
    Assert-Contract ($compose -match [regex]::Escape('../../db/project_ai_rule_migration_20260824.sql:/migration/project_ai_rule_migration_20260824.sql:ro')) `
        "compose file does not mount the rule migration: $composePath"
}

Assert-Contract ($migration -notmatch 'DASHSCOPE_API_KEY|QWEN|qwen|api[-_ ]?key') `
    'rule migration must not contain Qwen or secret material'

Write-Output 'MAT-015-C static migration contract passed.'
if (-not $StaticOnly) {
    Write-Output 'MAT-015-C isolated MySQL replay is coordinator-owned and was not started by this employee.'
}
