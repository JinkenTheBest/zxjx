$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$baseSchemaPath = (Resolve-Path (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql')).Path
$projectSchemaPath = (Resolve-Path (Join-Path $repoRoot 'db\schema.sql')).Path
$seedPath = (Resolve-Path (Join-Path $repoRoot 'db\seed.sql')).Path
$migrationPath = (Resolve-Path (Join-Path $repoRoot 'db\tenant_package_menu_policy_migration_20260810.sql')).Path
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-tenant-package-menu-mysql-$suffix"
$volumeName = "zxjx-tenant-package-menu-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "tenant-package-menu-verify-$suffix"
$waitAttempts = 60
$waitIntervalSeconds = 2

$containerCreated = $false
$volumeCreated = $false
$resultCode = 1

function Write-StepExitCode {
    param([string] $Step, [int] $ExitCode)
    Write-Host "[verify-tenant-package-menu-policy] $Step exit=$ExitCode"
}

function Invoke-MySqlFile {
    param([string] $ContainerPath, [string] $Step)
    $previous = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName sh -c `
            "mysql --default-character-set=utf8mb4 -uroot '$databaseName' < '$ContainerPath'" 2>&1)
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    $output | ForEach-Object { Write-Host "[verify-tenant-package-menu-policy] mysql: $_" }
    Write-StepExitCode $Step $exitCode
    if ($exitCode -ne 0) { throw "$Step failed" }
}

function Invoke-MySqlCommand {
    param([string] $Sql, [string] $Step, [bool] $UseDatabase = $true)
    $arguments = @('exec', '--env', "MYSQL_PWD=$rootPassword", $containerName,
        'mysql', '--default-character-set=utf8mb4', '-uroot', '--batch', '--skip-column-names',
        '--execute', $Sql)
    if ($UseDatabase) { $arguments += $databaseName }
    $previous = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& docker @arguments 2>&1)
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    $output | ForEach-Object { Write-Host "[verify-tenant-package-menu-policy] mysql: $_" }
    Write-StepExitCode $Step $exitCode
    if ($exitCode -ne 0) { throw "$Step failed" }
    return @($output)
}

function Assert-Policy {
    param([string] $Step)
    $sql = @'
SET SESSION group_concat_max_len = 65535;
WITH RECURSIVE active_menu_tree AS (
    SELECT id, parent_id FROM system_menu WHERE parent_id = 0 AND status = 0 AND deleted = b'0'
    UNION ALL
    SELECT child.id, child.parent_id FROM system_menu child
    INNER JOIN active_menu_tree parent ON parent.id = child.parent_id
    WHERE child.status = 0 AND child.deleted = b'0'
), project_menu_tree AS (
    SELECT id FROM active_menu_tree WHERE id = 7800
    UNION ALL
    SELECT child.id FROM active_menu_tree child
    INNER JOIN project_menu_tree parent ON parent.id = child.parent_id
), platform_menu_tree AS (
    SELECT id FROM active_menu_tree WHERE id IN (1138, 1225)
    UNION ALL
    SELECT child.id FROM active_menu_tree child
    INNER JOIN platform_menu_tree parent ON parent.id = child.parent_id
)
SELECT
    (SELECT COUNT(*) FROM project_menu_tree) AS project_count,
    (SELECT COUNT(*) FROM project_menu_tree project_menu
        WHERE NOT JSON_CONTAINS(package.menu_ids, CAST(project_menu.id AS JSON), '$')) AS missing_project_count,
    (SELECT COUNT(*) FROM platform_menu_tree platform_menu
        WHERE JSON_CONTAINS(package.menu_ids, CAST(platform_menu.id AS JSON), '$')) AS included_platform_count
FROM system_tenant_package package
WHERE package.id = 111 AND package.deleted = b'0';
SELECT COUNT(*) FROM system_role_menu role_menu
INNER JOIN system_role role_record ON role_record.id = role_menu.role_id AND role_record.tenant_id = role_menu.tenant_id
INNER JOIN system_tenant tenant_record ON tenant_record.id = role_record.tenant_id AND tenant_record.package_id = 111
WHERE role_menu.deleted = b'0' AND role_menu.menu_id IN (1138, 1139, 1225, 1226);
SELECT COUNT(*) FROM system_role_menu role_menu
INNER JOIN system_role role_record ON role_record.id = role_menu.role_id AND role_record.tenant_id = role_menu.tenant_id
INNER JOIN system_tenant tenant_record ON tenant_record.id = role_record.tenant_id AND tenant_record.package_id = 111
WHERE role_menu.deleted = b'0' AND role_menu.menu_id = 7800;
'@
    $rows = Invoke-MySqlCommand $sql $Step
    $values = @($rows | Where-Object { $_ -match '^\d+\t\d+\t\d+$|^\d+$' } | ForEach-Object { $_.ToString().Trim() })
    if ($values.Count -lt 3) { throw "$Step returned incomplete assertions: $($values -join ', ')" }
    $policy = $values[0].Split("`t")
    if ([int]$policy[0] -le 0 -or [int]$policy[1] -ne 0 -or [int]$policy[2] -ne 0) {
        throw "$Step package policy failed: $($values[0])"
    }
    if ([int]$values[1] -ne 0) { throw "$Step left active platform role menus: $($values[1])" }
    if ([int]$values[2] -le 0) { throw "$Step removed all project role menus: $($values[2])" }
}

try {
    foreach ($requiredPath in @($baseSchemaPath, $projectSchemaPath, $seedPath, $migrationPath)) {
        if (-not (Test-Path -LiteralPath $requiredPath -PathType Leaf)) { throw "Required file not found: $requiredPath" }
    }

    & docker volume create $volumeName
    $exitCode = $LASTEXITCODE
    Write-StepExitCode 'create isolated MySQL volume' $exitCode
    if ($exitCode -ne 0) { throw "Failed to create Docker volume $volumeName" }
    $volumeCreated = $true

    & docker run -d --name $containerName `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --mount "type=volume,source=$volumeName,target=/var/lib/mysql" `
        --mount "type=bind,source=$baseSchemaPath,target=/verify/01-base.sql,readonly" `
        --mount "type=bind,source=$projectSchemaPath,target=/verify/02-project.sql,readonly" `
        --mount "type=bind,source=$seedPath,target=/verify/03-seed.sql,readonly" `
        --mount "type=bind,source=$migrationPath,target=/verify/04-migration.sql,readonly" `
        mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci --default-time-zone=+08:00
    $exitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated MySQL 8.4 container' $exitCode
    if ($exitCode -ne 0) { throw "Failed to start Docker container $containerName" }
    $containerCreated = $true

    $ready = $false
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot --batch --skip-column-names -e 'SELECT 1;' 2>$null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds $waitIntervalSeconds
    }
    Write-StepExitCode "authenticated SELECT 1 (attempt $attempt/$waitAttempts)" $(if ($ready) { 0 } else { 1 })
    if (-not $ready) { throw 'MySQL did not become ready' }

    Invoke-MySqlFile '/verify/01-base.sql' 'fresh import base schema'
    Invoke-MySqlFile '/verify/02-project.sql' 'fresh import project schema'
    Invoke-MySqlFile '/verify/03-seed.sql' 'fresh seed first run'
    Invoke-MySqlFile '/verify/03-seed.sql' 'fresh seed idempotent rerun'
    Invoke-MySqlCommand @'
INSERT INTO system_role_menu (role_id, menu_id, creator, tenant_id)
SELECT 109, 7800, 'verify', 121
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu WHERE role_id = 109 AND menu_id = 7800 AND tenant_id = 121);
INSERT INTO system_role_menu (role_id, menu_id, creator, tenant_id)
SELECT 109, 1138, 'verify', 121
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu WHERE role_id = 109 AND menu_id = 1138 AND tenant_id = 121);
INSERT INTO system_role_menu (role_id, menu_id, creator, tenant_id)
SELECT 109, 1225, 'verify', 121
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu WHERE role_id = 109 AND menu_id = 1225 AND tenant_id = 121);
'@ 'create clean role menu fixture'
    Invoke-MySqlFile '/verify/04-migration.sql' 'fresh migration first run'
    Invoke-MySqlFile '/verify/04-migration.sql' 'fresh migration idempotent rerun'
    Assert-Policy 'fresh policy and role menu assertions'

    Invoke-MySqlCommand 'DROP DATABASE IF EXISTS `ruoyi-vue-pro`; CREATE DATABASE `ruoyi-vue-pro` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;' 'reset isolated database for upgrade path' $false
    Invoke-MySqlFile '/verify/01-base.sql' 'upgrade import base schema'
    Invoke-MySqlFile '/verify/02-project.sql' 'upgrade import project schema'
    Invoke-MySqlFile '/verify/03-seed.sql' 'upgrade import legacy seed'
    Invoke-MySqlCommand @'
UPDATE system_tenant_package SET menu_ids = '[7801,1138,1139,1225,1226]' WHERE id = 111;
UPDATE system_role_menu SET deleted = b'0' WHERE tenant_id = 121 AND role_id = 109 AND menu_id IN (1138, 1139, 1225, 1226);
INSERT INTO system_role_menu (role_id, menu_id, creator, tenant_id)
SELECT 109, 7800, 'verify', 121
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu WHERE role_id = 109 AND menu_id = 7800 AND tenant_id = 121);
'@ 'create simulated legacy package and role menus'
    Invoke-MySqlFile '/verify/04-migration.sql' 'upgrade migration first run'
    Assert-Policy 'upgrade policy and role menu assertions'
    Invoke-MySqlFile '/verify/04-migration.sql' 'upgrade migration idempotent rerun'
    Assert-Policy 'upgrade idempotent policy and role menu assertions'

    $resultCode = 0
    Write-Host '[verify-tenant-package-menu-policy] clean and upgrade policy verification passed'
} catch {
    Write-Host "[verify-tenant-package-menu-policy] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($containerCreated) {
        & docker rm -f $containerName
        $exitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated MySQL container' $exitCode
        if ($exitCode -ne 0) { $resultCode = 1 }
    }
    if ($volumeCreated) {
        & docker volume rm -f $volumeName
        $exitCode = $LASTEXITCODE
        Write-StepExitCode 'remove isolated MySQL volume' $exitCode
        if ($exitCode -ne 0) { $resultCode = 1 }
    }
}

exit $resultCode
