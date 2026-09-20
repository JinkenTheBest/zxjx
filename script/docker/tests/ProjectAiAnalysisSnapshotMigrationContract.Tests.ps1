[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$migrationPath = Join-Path $repoRoot 'db\project_ai_analysis_snapshot_migration_20260824.sql'

function Assert-Contract {
    param(
        [Parameter(Mandatory = $true)] [bool] $Condition,
        [Parameter(Mandatory = $true)] [string] $Message
    )
    if (-not $Condition) {
        throw $Message
    }
}

Assert-Contract (Test-Path -LiteralPath $migrationPath -PathType Leaf) `
    'AI snapshot migration must be present'

$migration = Get-Content -LiteralPath $migrationPath -Raw
Assert-Contract ($migration -match 'ADD COLUMN `scope_user_id` BIGINT') `
    'AI snapshot migration must persist the representative data-scope user'
Assert-Contract ($migration -match 'ADD COLUMN `snapshot_version` BIGINT') `
    'AI snapshot migration must persist a run/version for manual refresh history'
Assert-Contract ($migration -match '(?s)ADD UNIQUE KEY `uk_ai_snapshot_scope_date_version`\s*\(`tenant_id`,\s*`scope_key`,\s*`snapshot_date`,\s*`snapshot_version`\)') `
    'AI snapshot single-flight key must include the explicit run/version'
Assert-Contract ($migration -match 'DROP INDEX `uk_ai_snapshot_scope_date`') `
    'AI snapshot migration must remove the old terminal-reuse uniqueness key'
Assert-Contract ($migration -notmatch 'ADD UNIQUE KEY `uk_ai_snapshot_scope_date_trigger`') `
    'AI snapshot single-flight key must not include trigger type'

Write-Host 'AI snapshot migration contract RED/GREEN contract passed'
