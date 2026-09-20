[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$taskTag = 'MAT-006-A1'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-mat-006-a1-$suffix"
$volumeName = "zxjx-mat-006-a1-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "mat-006-a1-$suffix"
$migrationPath = Join-Path $repoRoot 'db\project_work_report_create_permission_migration_20260821.sql'
$containerCreated = $false
$volumeCreated = $false
$resultCode = 1

function Invoke-MySqlQuery {
    param([Parameter(Mandatory = $true)] [string] $Sql)

    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
        mysql --default-character-set=utf8mb4 --batch --skip-column-names `
        "--database=$databaseName" "--execute=$Sql" 2>&1)
    if ($LASTEXITCODE -ne 0) {
        $output | ForEach-Object { Write-Host "[MAT-006-A1] mysql: $_" }
        throw "MySQL query failed"
    }
    return (($output | ForEach-Object { [string] $_ }) -join "`n").Trim()
}

function Invoke-MySqlFile {
    param(
        [Parameter(Mandatory = $true)] [string] $LocalPath,
        [Parameter(Mandatory = $true)] [string] $ContainerPath
    )

    & docker cp $LocalPath "${containerName}:$ContainerPath" | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to copy SQL file: $LocalPath"
    }
    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
        sh -c "mysql --default-character-set=utf8mb4 -uroot --database='$databaseName' < '$ContainerPath'" 2>&1)
    if ($LASTEXITCODE -ne 0) {
        $output | ForEach-Object { Write-Host "[MAT-006-A1] mysql file: $_" }
        throw "SQL file failed: $LocalPath"
    }
}

function Get-Scalar {
    param([Parameter(Mandatory = $true)] [string] $Sql)
    return (Invoke-MySqlQuery -Sql $Sql)
}

function Wait-ForMySql {
    for ($attempt = 1; $attempt -le 60; $attempt++) {
        & docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
            mysqladmin --user=root --host=127.0.0.1 ping --silent 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) {
            return
        }
        Start-Sleep -Milliseconds 500
    }
    throw 'MySQL container did not become ready'
}

try {
    if (-not (Test-Path -LiteralPath $migrationPath -PathType Leaf)) {
        throw "Missing migration: $migrationPath"
    }

    & docker volume create $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to create isolated volume' }
    $volumeCreated = $true

    & docker run --detach --name $containerName `
        --label "com.zxjx.task=$taskTag" `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --volume "${volumeName}:/var/lib/mysql" `
        mysql:8.4 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to create isolated MySQL container' }
    $containerCreated = $true
    Wait-ForMySql

    Invoke-MySqlFile -LocalPath (Join-Path $repoRoot 'sql\mysql\ruoyi-vue-pro.sql') -ContainerPath '/tmp/01-base.sql'
    Invoke-MySqlFile -LocalPath (Join-Path $repoRoot 'db\schema.sql') -ContainerPath '/tmp/02-project.sql'
    Invoke-MySqlFile -LocalPath (Join-Path $repoRoot 'db\seed.sql') -ContainerPath '/tmp/03-seed.sql'

    $tenantAdminOtherMenusBefore = Get-Scalar @"
SELECT COALESCE(GROUP_CONCAT(CONCAT(r.id, ':', rm.menu_id, ':', CAST(rm.deleted AS UNSIGNED)) ORDER BY r.id, rm.menu_id SEPARATOR ','), '')
FROM system_role r
LEFT JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.menu_id <> 7944
WHERE r.code = 'tenant_admin' AND r.deleted = b'0';
"@
    $tenantAdminCreateBefore = Get-Scalar @"
SELECT COUNT(*)
FROM system_role r
JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.deleted = b'0'
WHERE r.code = 'tenant_admin' AND r.deleted = b'0' AND rm.menu_id = 7944;
"@
    $activePermissionRolesBefore = Get-Scalar @"
SELECT COALESCE(GROUP_CONCAT(DISTINCT r.code ORDER BY r.code SEPARATOR ','), '')
FROM system_role r
JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.deleted = b'0'
WHERE r.deleted = b'0' AND rm.menu_id = 7944;
"@
    Write-Host "[MAT-006-A1] RED tenant_admin_create_before=$tenantAdminCreateBefore active_roles_before=$activePermissionRolesBefore"
    if ($tenantAdminCreateBefore -ne '0' -or $activePermissionRolesBefore -notin @('', 'project_dispatcher,project_leader,project_prod_admin,project_workshop_manager,project_workshop_stat')) {
        throw "RED fixture is not the confirmed missing tenant_admin state"
    }

    Invoke-MySqlFile -LocalPath $migrationPath -ContainerPath '/tmp/work-report-create.sql'

    $tenantAdminCreateAfterFirst = Get-Scalar @"
SELECT COUNT(*)
FROM system_role r
JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.deleted = b'0'
WHERE r.code = 'tenant_admin' AND r.deleted = b'0' AND rm.menu_id = 7944;
"@
    if ($tenantAdminCreateAfterFirst -ne '2') {
        throw "Expected both existing tenant_admin roles to receive 7944, got $tenantAdminCreateAfterFirst"
    }
    $tenantAdminOtherMenusAfterFirst = Get-Scalar @"
SELECT COALESCE(GROUP_CONCAT(CONCAT(r.id, ':', rm.menu_id, ':', CAST(rm.deleted AS UNSIGNED)) ORDER BY r.id, rm.menu_id SEPARATOR ','), '')
FROM system_role r
LEFT JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.menu_id <> 7944
WHERE r.code = 'tenant_admin' AND r.deleted = b'0';
"@
    if ($tenantAdminOtherMenusAfterFirst -ne $tenantAdminOtherMenusBefore) {
        throw 'First migration changed tenant_admin menus other than 7944'
    }

    Invoke-MySqlFile -LocalPath $migrationPath -ContainerPath '/tmp/work-report-create-second.sql'
    $tenantAdminCreateAfterSecond = Get-Scalar @"
SELECT COUNT(*)
FROM system_role r
JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.deleted = b'0'
WHERE r.code = 'tenant_admin' AND r.deleted = b'0' AND rm.menu_id = 7944;
"@
    $tenantAdminCreateRowsAfterSecond = Get-Scalar @"
SELECT COUNT(*)
FROM system_role r
JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.menu_id = 7944
WHERE r.code = 'tenant_admin' AND r.deleted = b'0';
"@
    $tenantAdminOtherMenusAfterSecond = Get-Scalar @"
SELECT COALESCE(GROUP_CONCAT(CONCAT(r.id, ':', rm.menu_id, ':', CAST(rm.deleted AS UNSIGNED)) ORDER BY r.id, rm.menu_id SEPARATOR ','), '')
FROM system_role r
LEFT JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.menu_id <> 7944
WHERE r.code = 'tenant_admin' AND r.deleted = b'0';
"@
    if ($tenantAdminCreateAfterSecond -ne '2' -or $tenantAdminCreateRowsAfterSecond -ne '2' -or $tenantAdminOtherMenusAfterSecond -ne $tenantAdminOtherMenusBefore) {
        throw 'Repeated migration duplicated 7944 or changed other tenant_admin menus'
    }

    Invoke-MySqlQuery -Sql @"
UPDATE system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.tenant_id = rm.tenant_id
SET rm.deleted = b'1'
WHERE r.code = 'tenant_admin' AND rm.menu_id = 7944;
"@ | Out-Null
    Invoke-MySqlFile -LocalPath $migrationPath -ContainerPath '/tmp/work-report-create-restore.sql'
    $tenantAdminCreateAfterRestore = Get-Scalar @"
SELECT COUNT(*)
FROM system_role r
JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.deleted = b'0'
WHERE r.code = 'tenant_admin' AND r.deleted = b'0' AND rm.menu_id = 7944;
"@
    $activePermissionRolesAfter = Get-Scalar @"
SELECT COALESCE(GROUP_CONCAT(DISTINCT r.code ORDER BY r.code SEPARATOR ','), '')
FROM system_role r
JOIN system_role_menu rm ON rm.role_id = r.id AND rm.tenant_id = r.tenant_id AND rm.deleted = b'0'
WHERE r.deleted = b'0' AND rm.menu_id = 7944;
"@
    if ($tenantAdminCreateAfterRestore -ne '2' -or $activePermissionRolesAfter -ne 'project_dispatcher,project_leader,project_prod_admin,project_workshop_manager,project_workshop_stat,tenant_admin') {
        throw "Migration restore did not produce the exact role allowlist: tenant_admin=$tenantAdminCreateAfterRestore roles=$activePermissionRolesAfter"
    }
    Write-Host '[MAT-006-A1] GREEN tenant_admin first=2 repeated_rows=2 restore=2 exact_role_allowlist=pass'
    $resultCode = 0
} catch {
    Write-Host "[MAT-006-A1] ERROR $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($containerCreated) {
        & docker rm --force $containerName | Out-Null
        if ($LASTEXITCODE -ne 0) { Write-Host '[MAT-006-A1] cleanup container failed' }
    }
    if ($volumeCreated) {
        & docker volume rm $volumeName | Out-Null
        if ($LASTEXITCODE -ne 0) { Write-Host '[MAT-006-A1] cleanup volume failed' }
    }
}

exit $resultCode
