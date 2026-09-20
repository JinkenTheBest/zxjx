[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "mat-007-e-r2-acceptance-$suffix"
$volumeName = "mat-007-e-r2-acceptance-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "mat-007-e-r2-$suffix"
$baseSchemaPath = Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql'
$projectSchemaPath = Join-Path $repoRoot 'db\schema.sql'
$seedPath = Join-Path $repoRoot 'db\seed.sql'
$acceptanceMigrationPath = Join-Path $repoRoot 'db\project_acceptance_application_migration_20260821.sql'
$tenantPackageMigrationPath = Join-Path $repoRoot 'db\tenant_package_menu_policy_migration_20260810.sql'
$containerCreated = $false
$volumeCreated = $false
$resultCode = 1

function Invoke-MySqlQuery {
    param([Parameter(Mandatory = $true)] [string] $Sql)

    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
        mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names `
        "--database=$databaseName" "--execute=$Sql" 2>&1)
    if ($LASTEXITCODE -ne 0) {
        $output | ForEach-Object { Write-Host "[acceptance-migration-test] mysql: $_" }
        throw "MySQL query failed: $Sql"
    }
    return $output
}

function Invoke-MySqlFile {
    param(
        [Parameter(Mandatory = $true)] [string] $LocalPath,
        [Parameter(Mandatory = $true)] [string] $ContainerPath
    )

    & docker cp $LocalPath "${containerName}:$ContainerPath" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Failed to copy SQL file: $LocalPath" }
    Invoke-MySqlQuery -Sql "SOURCE $ContainerPath" | Out-Null
}

function Get-Scalar {
    param([Parameter(Mandatory = $true)] [string] $Sql)
    return ((Invoke-MySqlQuery -Sql $Sql | ForEach-Object { [string] $_ } | Select-Object -Last 1).Trim())
}

try {
    foreach ($path in @($baseSchemaPath, $projectSchemaPath, $seedPath,
            $acceptanceMigrationPath, $tenantPackageMigrationPath)) {
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
            throw "Required SQL file not found: $path"
        }
    }

    & docker volume create $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to create isolated volume' }
    $volumeCreated = $true
    & docker run -d --name $containerName `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --label 'com.zxjx.task=MAT-007-E-R2' `
        --label 'com.zxjx.worktree=eca7' `
        --label 'com.zxjx.purpose=acceptance-permissions' `
        --mount "type=volume,source=$volumeName,target=/var/lib/mysql" `
        mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to start isolated MySQL' }
    $containerCreated = $true

    $ready = $false
    for ($attempt = 1; $attempt -le 90; $attempt++) {
        $readyResult = @(docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
            mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names `
            --execute='SELECT 1;' 2>&1)
        if ($LASTEXITCODE -eq 0 -and (($readyResult -join '').Trim() -eq '1')) {
            $ready = $true
            break
        }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw 'Isolated MySQL did not become ready' }
    & docker exec $containerName mkdir -p /verify | Out-Null

    Invoke-MySqlFile -LocalPath $baseSchemaPath -ContainerPath '/verify/01-base.sql'
    Invoke-MySqlFile -LocalPath $projectSchemaPath -ContainerPath '/verify/02-project.sql'
    Invoke-MySqlFile -LocalPath $seedPath -ContainerPath '/verify/03-seed.sql'

    Invoke-MySqlQuery -Sql @"
DROP TABLE project_acceptance_application;
DELETE FROM system_role_menu WHERE menu_id IN (7946, 7947, 7948);
DELETE FROM system_menu WHERE id IN (7946, 7947, 7948);
UPDATE system_tenant SET package_id = 111 WHERE id = 121;
UPDATE system_tenant SET package_id = 112 WHERE id = 122;
INSERT INTO system_tenant_package
    (id, name, status, remark, menu_ids, creator, updater, deleted)
VALUES (112, 'MAT-007-E-R2 package', 0, 'fixture', '[]', 'test', 'test', b'0');
INSERT INTO system_role
    (name, code, sort, data_scope, data_scope_dept_ids, status, type, remark, creator, updater, deleted, tenant_id)
VALUES ('MAT R2 project role', 'project_leader', 99, 1, '', 0, 2, 'fixture', 'test', 'test', b'0', 1);
"@ | Out-Null

Invoke-MySqlFile -LocalPath $acceptanceMigrationPath -ContainerPath '/verify/acceptance.sql'
$expectedRoleCount = [int](Get-Scalar @"
SELECT COUNT(*)
FROM system_role
WHERE deleted = b'0' AND tenant_id IN (1, 121, 122)
  AND code IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
               'project_workshop_manager', 'project_workshop_stat', 'tenant_admin');
"@)
$expectedActiveCount = $expectedRoleCount * 3
$firstActive = Get-Scalar @"
SELECT COUNT(*)
FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.tenant_id = rm.tenant_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
WHERE rm.deleted = b'0'
  AND r.code IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                 'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND m.id IN (7946, 7947, 7948);
"@
if ([int]$firstActive -ne $expectedActiveCount) {
    throw "First authorization expected $expectedActiveCount active rows for $expectedRoleCount roles, got $firstActive"
}

Invoke-MySqlFile -LocalPath $acceptanceMigrationPath -ContainerPath '/verify/acceptance.sql'
$secondActive = Get-Scalar "SELECT COUNT(*) FROM system_role_menu WHERE deleted = b'0' AND menu_id IN (7946, 7947, 7948);"
$duplicateRows = Get-Scalar @"
SELECT COUNT(*) FROM (
    SELECT role_id, menu_id, tenant_id, COUNT(*) AS row_count
    FROM system_role_menu
    WHERE menu_id IN (7946, 7947, 7948)
    GROUP BY role_id, menu_id, tenant_id
    HAVING COUNT(*) > 1
) duplicate_rows;
"@
if ([int]$secondActive -ne $expectedActiveCount -or $duplicateRows -ne '0') {
    throw "Second authorization is not idempotent: active=$secondActive duplicates=$duplicateRows"
}

$softDeletedId = Get-Scalar @"
SELECT rm.id
FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.tenant_id = rm.tenant_id
WHERE r.tenant_id = 121 AND r.code = 'tenant_admin' AND rm.menu_id = 7946
LIMIT 1;
"@
Invoke-MySqlQuery -Sql "UPDATE system_role_menu SET deleted = b'1' WHERE id = $softDeletedId;" | Out-Null
Invoke-MySqlFile -LocalPath $acceptanceMigrationPath -ContainerPath '/verify/acceptance.sql'
$restored = Get-Scalar "SELECT CAST(deleted AS UNSIGNED) FROM system_role_menu WHERE id = $softDeletedId;"
if ($restored -ne '0') { throw "Soft-deleted role-menu row was not restored: deleted=$restored" }

Invoke-MySqlFile -LocalPath $tenantPackageMigrationPath -ContainerPath '/verify/tenant-package.sql'
Invoke-MySqlFile -LocalPath $tenantPackageMigrationPath -ContainerPath '/verify/tenant-package.sql'
$packageMissing = Get-Scalar @"
SELECT COUNT(*)
FROM system_tenant_package p
WHERE p.id IN (111, 112) AND p.deleted = b'0'
  AND (JSON_CONTAINS(p.menu_ids, CAST(7946 AS JSON), '$') = 0
       OR JSON_CONTAINS(p.menu_ids, CAST(7947 AS JSON), '$') = 0
       OR JSON_CONTAINS(p.menu_ids, CAST(7948 AS JSON), '$') = 0);
"@
$nonWhitelist = Get-Scalar @"
SELECT COUNT(*)
FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.tenant_id = rm.tenant_id
WHERE r.code = 'common' AND rm.deleted = b'0' AND rm.menu_id IN (7946, 7947, 7948);
"@
$tenantCount = Get-Scalar @"
SELECT COUNT(DISTINCT r.tenant_id)
FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.tenant_id = rm.tenant_id
WHERE rm.deleted = b'0' AND r.tenant_id IN (1, 121, 122)
  AND r.code IN ('project_leader', 'tenant_admin')
  AND rm.menu_id IN (7946, 7947, 7948);
"@
if ($packageMissing -ne '0' -or $nonWhitelist -ne '0' -or $tenantCount -ne '3') {
    throw "Package/tenant isolation failed: packageMissing=$packageMissing nonWhitelist=$nonWhitelist tenantCount=$tenantCount"
}

$version = Get-Scalar 'SELECT VERSION();'
Write-Host "ACCEPTANCE_MIGRATION_GREEN mysql=$version firstActive=$firstActive secondActive=$secondActive restored=$restored packageMissing=$packageMissing nonWhitelist=$nonWhitelist tenantCount=$tenantCount duplicates=$duplicateRows"
$resultCode = 0
} catch {
    Write-Host "[acceptance-migration-test] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($containerCreated) {
        $label = @(docker inspect --format '{{index .Config.Labels "com.zxjx.task"}}' $containerName 2>$null)
        if (($label -join '').Trim() -eq 'MAT-007-E-R2') {
            docker rm -f $containerName 2>$null | Out-Null
        } else {
            Write-Host '[acceptance-migration-test] Refused cleanup: task label mismatch'
            $resultCode = 1
        }
    }
    if ($volumeCreated) { docker volume rm -f $volumeName 2>$null | Out-Null }
    $containerRemaining = docker ps -aq --filter "name=^/$containerName$"
    $volumeRemaining = docker volume ls -q --filter "name=^$volumeName$"
    if ($containerRemaining -or $volumeRemaining) {
        Write-Host '[acceptance-migration-test] CLEANUP=FAIL'
        $resultCode = 1
    } else {
        Write-Host '[acceptance-migration-test] CLEANUP=PASS containers=0 volumes=0'
    }
}

exit $resultCode
