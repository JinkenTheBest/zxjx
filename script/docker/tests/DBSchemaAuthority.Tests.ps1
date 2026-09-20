[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$failures = [System.Collections.Generic.List[string]]::new()
$checks = 0

function Assert-Contract {
    param(
        [Parameter(Mandatory = $true)] [bool] $Condition,
        [Parameter(Mandatory = $true)] [string] $Message
    )

    $script:checks++
    if (-not $Condition) {
        $script:failures.Add($Message)
    }
}

function Split-SqlValueList {
    param([Parameter(Mandatory = $true)] [string] $Text)

    $values = [System.Collections.Generic.List[string]]::new()
    $current = [System.Text.StringBuilder]::new()
    $inString = $false
    $escaped = $false

    for ($index = 0; $index -lt $Text.Length; $index++) {
        $character = $Text[$index]
        if ($escaped) {
            [void] $current.Append($character)
            $escaped = $false
            continue
        }
        if ($inString -and $character -eq '\') {
            [void] $current.Append($character)
            $escaped = $true
            continue
        }
        if ($character -eq "'") {
            [void] $current.Append($character)
            if ($inString -and $index + 1 -lt $Text.Length -and $Text[$index + 1] -eq "'") {
                [void] $current.Append($Text[++$index])
            } else {
                $inString = -not $inString
            }
            continue
        }
        if (-not $inString -and $character -eq ',') {
            $values.Add($current.ToString().Trim())
            [void] $current.Clear()
            continue
        }
        [void] $current.Append($character)
    }

    if ($inString -or $escaped) {
        throw 'unterminated SQL string literal'
    }
    $values.Add($current.ToString().Trim())
    return $values.ToArray()
}

function ConvertFrom-SqlQuotedString {
    param([Parameter(Mandatory = $true)] [string] $Token)

    if ($Token.Length -lt 2 -or $Token[0] -ne "'" -or $Token[$Token.Length - 1] -ne "'") {
        throw 'expected a quoted SQL string literal'
    }
    return $Token.Substring(1, $Token.Length - 2).Replace("''", "'").Replace("\'", "'")
}

$historicalPath = Join-Path $repoRoot 'db\project_erp_schema.sql'
$historical = Get-Content -LiteralPath $historicalPath -Raw
$firstCreateTable = $historical.IndexOf('CREATE TABLE', [System.StringComparison]::OrdinalIgnoreCase)
$failLoud = [regex]::Match(
    $historical,
    '(?im)^\s*SIGNAL\s+SQLSTATE\s+[''\"]45000[''\"]\s+SET\s+MESSAGE_TEXT\s*=\s*[''\"]([^''\"]+)[''\"]\s*;'
)

Assert-Contract ($failLoud.Success) 'Historical schema must fail loudly with a top-level SIGNAL before any DDL'
Assert-Contract ($failLoud.Success -and $failLoud.Index -lt $firstCreateTable) 'Historical schema fail-loud guard must precede CREATE TABLE'
Assert-Contract ($failLoud.Success -and $failLoud.Groups[1].Value -match 'db/schema\.sql') 'Historical schema error must direct callers to db/schema.sql'

$referenceFiles = @(
    Get-ChildItem -LiteralPath (Join-Path $repoRoot 'script') -Recurse -File |
        Where-Object { $_.FullName -ne $PSCommandPath -and $_.Extension -in @('.ps1', '.psm1', '.py', '.sh', '.yml', '.yaml') }
)
$historicalReferences = @(
    $referenceFiles | Select-String -Pattern 'project_erp_schema\.sql' -AllMatches -ErrorAction SilentlyContinue
)
Assert-Contract ($historicalReferences.Count -eq 0) (
    'Deployment/verification scripts must not reference db/project_erp_schema.sql: ' +
    (($historicalReferences | ForEach-Object { "$($_.Path):$($_.LineNumber)" }) -join ', ')
)

foreach ($composePath in @('script\docker\docker-compose.yml', 'script\docker\docker-compose.dev.yml')) {
    $compose = Get-Content -LiteralPath (Join-Path $repoRoot $composePath) -Raw
    Assert-Contract ($compose -match '(?m)\.\./\.\./db/schema\.sql:') "$composePath must initialize from db/schema.sql"
    Assert-Contract ($compose -notmatch 'project_erp_schema\.sql') "$composePath must not reference the historical schema copy"
}

$projectSchemaPath = Join-Path $repoRoot 'db\schema.sql'
$projectSchema = Get-Content -LiteralPath $projectSchemaPath -Raw
$activeUsernameDefinition = [regex]::Match(
    $projectSchema,
    '(?is)ALTER\s+TABLE\s+`?system_users`?.*?ADD\s+COLUMN\s+`?active_username`?.*?GENERATED\s+ALWAYS\s+AS\s*\(.*?\)\s+STORED.*?;'
)
$activeUsernameIndexDefinition = [regex]::Match(
    $projectSchema,
    '(?is)ALTER\s+TABLE\s+`?system_users`?.*?ADD\s+UNIQUE\s+(?:KEY|INDEX)\s+`?uk_system_users_active_username`?\s*\(\s*`?active_username`?\s*\)'
)
Assert-Contract $activeUsernameDefinition.Success (
    'db/schema.sql must define system_users.active_username as a STORED generated column'
)
Assert-Contract (
    $activeUsernameDefinition.Success -and
        $activeUsernameDefinition.Value -match '(?is)`?active_username`?\s+VARCHAR\s*\(\s*30\s*\).*?CHARACTER\s+SET\s+utf8mb4.*?COLLATE\s+utf8mb4_unicode_ci'
) 'active_username must match username length, charset, and collation'
Assert-Contract (
    $activeUsernameDefinition.Success -and
        $activeUsernameDefinition.Value.Replace("b''0''", "b'0'") -match '(?is)CASE\s+WHEN\s+`?deleted`?\s*=\s*b''0''\s+THEN\s+`?username`?\s+ELSE\s+NULL\s+END'
) 'active_username must return username only when deleted=b''0'', otherwise NULL'
Assert-Contract (
    $activeUsernameIndexDefinition.Success
) 'active_username must have the named single-column unique index'

$migrationPath = Join-Path $repoRoot 'db\system_active_username_compat_migration_20260820.sql'
$migration = if (Test-Path -LiteralPath $migrationPath) { Get-Content -LiteralPath $migrationPath -Raw } else { '' }
Assert-Contract ($migration -match '(?is)system_users') 'active username compatibility migration must validate system_users'
Assert-Contract ($migration -match "(?is)SIGNAL\s+SQLSTATE\s+'45000'.*duplicate") (
    'active username compatibility migration must fail before DDL when active duplicates exist'
)
Assert-Contract ($migration -match '(?is)system_active_username_compat_migration_20260820') (
    'active username compatibility migration must contain its stable routine name'
)

$orderedMigrationsPath = Join-Path $repoRoot 'db\project_database_migrations.sql'
$orderedMigrations = Get-Content -LiteralPath $orderedMigrationsPath -Raw
$orderedActiveUsernameEntries = [regex]::Matches(
    $orderedMigrations,
    '(?im)^\s*SOURCE\s+/migration/system_active_username_compat_migration_20260820\.sql\s*;\s*$'
).Count
Assert-Contract ($orderedActiveUsernameEntries -eq 1) (
    "project_database_migrations.sql must register active username migration exactly once: entries=$orderedActiveUsernameEntries"
)

$mysqlSeedPath = Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql'
$mysqlSeed = Get-Content -LiteralPath $mysqlSeedPath -Raw
$systemUserInsertCount = [regex]::Matches(
    $mysqlSeed,
    '(?im)^[ \t]*INSERT[ \t]+INTO[ \t]+`system_users`[ \t]*\('
).Count
$systemUserStatements = [regex]::Matches(
    $mysqlSeed,
    '(?im)^[ \t]*INSERT[ \t]+INTO[ \t]+`system_users`[ \t]*\((?<columns>[^\r\n]*)\)[ \t]+VALUES[ \t]*\((?<values>[^\r\n]*)\);[ \t]*\r?$'
)
Assert-Contract ($systemUserStatements.Count -eq $systemUserInsertCount) (
    "Every system_users INSERT must match the authority parser: inserts=$systemUserInsertCount parsed=$($systemUserStatements.Count)"
)

$systemUsers = [System.Collections.Generic.List[object]]::new()
for ($statementIndex = 0; $statementIndex -lt $systemUserStatements.Count; $statementIndex++) {
    $statement = $systemUserStatements[$statementIndex]
    try {
        $columns = @($statement.Groups['columns'].Value.Split(',') | ForEach-Object { $_.Trim().Trim('`') })
        $values = @(Split-SqlValueList -Text $statement.Groups['values'].Value)
        if ($columns.Count -ne $values.Count) {
            throw "column/value count mismatch ($($columns.Count)/$($values.Count))"
        }

        $idIndex = [Array]::IndexOf($columns, 'id')
        $usernameIndex = [Array]::IndexOf($columns, 'username')
        $deletedIndex = [Array]::IndexOf($columns, 'deleted')
        $tenantIndex = [Array]::IndexOf($columns, 'tenant_id')
        if (@($idIndex, $usernameIndex, $deletedIndex, $tenantIndex) -contains -1) {
            throw 'required identity column is missing'
        }
        if ($values[$deletedIndex] -notmatch "^b'([01])'$") {
            throw 'deleted must be a bit literal'
        }

        $systemUsers.Add([pscustomobject]@{
            Id = [long] $values[$idIndex]
            Username = ConvertFrom-SqlQuotedString -Token $values[$usernameIndex]
            Deleted = $Matches[1]
            TenantId = [long] $values[$tenantIndex]
        })
    } catch {
        $failures.Add("system_users INSERT #$($statementIndex + 1) parse failed: $($_.Exception.Message)")
    }
}
Assert-Contract ($systemUsers.Count -eq $systemUserInsertCount) (
    "Every system_users INSERT must yield one identity row: inserts=$systemUserInsertCount parsed=$($systemUsers.Count)"
)

$collationOptions = [System.Globalization.CompareOptions]::IgnoreCase -bor [System.Globalization.CompareOptions]::IgnoreNonSpace
$compareInfo = [System.Globalization.CultureInfo]::InvariantCulture.CompareInfo
$activeUsernameDuplicates = @(
    $systemUsers |
        Where-Object { $_.Deleted -eq '0' } |
        Group-Object -Property {
            [Convert]::ToBase64String($compareInfo.GetSortKey($_.Username.TrimEnd(), $collationOptions).KeyData)
        } |
        Where-Object { $_.Count -gt 1 }
)
$duplicateSummaries = @(
    $activeUsernameDuplicates | ForEach-Object {
        $rows = @($_.Group | Sort-Object Id)
        'ids=[' + (($rows | ForEach-Object { $_.Id }) -join ',') + '] tenants=[' +
            (($rows | ForEach-Object { $_.TenantId }) -join ',') + ']'
    }
)
Assert-Contract ($activeUsernameDuplicates.Count -eq 0) (
    "Active system_users usernames must be globally unique under case-insensitive collation: " +
        "conflicts=$($activeUsernameDuplicates.Count) $($duplicateSummaries -join '; ')"
)

$user104 = @($systemUsers | Where-Object { $_.Id -eq 104 })
$user111 = @($systemUsers | Where-Object { $_.Id -eq 111 })
Assert-Contract ($user104.Count -eq 1) 'Seed must contain exactly one system_users row with id=104'
Assert-Contract ($user111.Count -eq 1) 'Seed must contain exactly one system_users row with id=111'
if ($user104.Count -eq 1) {
    Assert-Contract ($user104[0].Username -ceq 'test') 'Seed user id=104 must retain username=test'
    Assert-Contract ($user104[0].TenantId -eq 1 -and $user104[0].Deleted -eq '0') (
        'Seed user id=104 must retain tenant=1 and deleted=0'
    )
}
if ($user111.Count -eq 1) {
    Assert-Contract ($user111[0].Username -ceq 'test121') 'Seed user id=111 must use username=test121'
    Assert-Contract ($user111[0].TenantId -eq 121 -and $user111[0].Deleted -eq '0') (
        'Seed user id=111 must retain tenant=121 and deleted=0'
    )
}

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Error $_ }
    Write-Host "DB schema authority contract failed: checks=$checks failures=$($failures.Count)"
    exit 1
}

Write-Host "DB schema authority contract passed: checks=$checks"
