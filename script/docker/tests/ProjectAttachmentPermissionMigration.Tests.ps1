param([switch] $StaticOnly)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path (Split-Path (Split-Path $PSScriptRoot -Parent) -Parent) -Parent
$migrationPath = Join-Path $repoRoot 'db/project_attachment_permission_migration_20260822.sql'
$entryPath = Join-Path $repoRoot 'db/project_database_migrations.sql'

function Assert-Contract([bool]$condition, [string]$message) {
    if (-not $condition) { throw "MAT-004 attachment permission migration failed: $message" }
}

Assert-Contract (Test-Path -LiteralPath $migrationPath) 'attachment permission migration is missing'
$migration = Get-Content -Raw -LiteralPath $migrationPath
$entry = Get-Content -Raw -LiteralPath $entryPath
$queryPermission = 'project:attachment:query'
$writePermissions = @('project:attachment:create', 'project:attachment:delete')
$queryRoles = @(
    'tenant_admin',
    'project_leader',
    'project_prod_admin',
    'project_dispatcher',
    'project_workshop_manager',
    'project_workshop_stat',
    'project_worker',
    'project_purchase',
    'project_finance'
)
$writeRoles = @(
    'tenant_admin',
    'project_leader',
    'project_prod_admin',
    'project_dispatcher',
    'project_purchase'
)
Assert-Contract ($migration.Contains($queryPermission)) "migration is missing $queryPermission"
foreach ($permission in $writePermissions) {
    Assert-Contract ($migration.Contains($permission)) "migration is missing $permission"
}
foreach ($role in $queryRoles + $writeRoles) {
    Assert-Contract ($migration.Contains($role)) "migration allowlist is missing $role"
}
Assert-Contract ($migration -match 'NOT EXISTS') 'role-menu insert is not idempotent'
Assert-Contract ($migration -match "SET[\s\S]*deleted.*b'0'") 'soft-deleted bindings are not restored'
Assert-Contract (-not ($migration -match 'tenant_id\s*=\s*1')) 'migration is hard-coded to tenant 1'
Assert-Contract ($entry.Contains('SOURCE /migration/project_attachment_permission_migration_20260822.sql;')) `
    'ordered migration entry is missing attachment permission migration'

Write-Output 'MAT-004 attachment permission migration static contract passed.'
if ($StaticOnly) { exit 0 }

$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-mat-004-perm-$suffix"
$volumeName = "zxjx-mat-004-perm-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "mat-004-$suffix"
$containerCreated = $false
$volumeCreated = $false
$passed = 0

function Assert-Runtime([bool]$condition, [string]$message) {
    if (-not $condition) { throw "MAT-004 attachment permission runtime failed: $message" }
    $script:passed++
}
function Query([string]$sql) {
    $out = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot --batch --skip-column-names `
        "--database=$databaseName" "--execute=$sql" 2>&1)
    if ($LASTEXITCODE -ne 0) { $out | Write-Host; throw 'isolated attachment permission query failed' }
    return (($out | ForEach-Object { [string]$_ } | Select-Object -Last 1).Trim())
}
function Run-Migration {
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" `
        --execute='SOURCE /tmp/attachment-permission.sql' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'attachment permission migration failed' }
}
function Wait-MySql {
    for ($i = 0; $i -lt 60; $i++) {
        & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot --execute='SELECT 1' 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 1
    }
    throw 'isolated attachment permission MySQL did not become ready'
}

try {
    & docker volume create $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to create attachment permission volume' }
    $volumeCreated = $true
    & docker run --detach --name $containerName --label 'com.zxjx.task=MAT-004' `
        --label 'com.zxjx.purpose=attachment-permission-migration' --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" --volume "${volumeName}:/var/lib/mysql" mysql:8.4 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to create attachment permission container' }
    $containerCreated = $true
    Wait-MySql
    $schema = @'
CREATE TABLE system_menu (id BIGINT PRIMARY KEY, name VARCHAR(100), permission VARCHAR(100), type TINYINT,
  sort INT, parent_id BIGINT, path VARCHAR(100), icon VARCHAR(100), component VARCHAR(100), component_name VARCHAR(100),
  status TINYINT, visible BIT, keep_alive BIT, always_show BIT, creator VARCHAR(64), updater VARCHAR(64),
  update_time TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP, deleted BIT);
CREATE TABLE system_role (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(100), tenant_id BIGINT, deleted BIT);
CREATE TABLE system_role_menu (role_id BIGINT, menu_id BIGINT, creator VARCHAR(64), updater VARCHAR(64),
  deleted BIT, tenant_id BIGINT, update_time TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP);
INSERT INTO system_menu VALUES
  (7936,'业务附件查询','project:attachment:query',3,80,7800,'','','','',0,b'1',b'1',b'1','system','system',CURRENT_TIMESTAMP,b'0'),
  (7937,'业务附件新增','project:attachment:create',3,81,7800,'','','','',0,b'1',b'1',b'1','system','system',CURRENT_TIMESTAMP,b'0'),
  (7938,'业务附件删除','project:attachment:delete',3,82,7800,'','','','',0,b'1',b'1',b'1','system','system',CURRENT_TIMESTAMP,b'0'),
  (7940,'其它项目菜单','project:other:query',3,90,7800,'','','','',0,b'1',b'1',b'1','system','system',CURRENT_TIMESTAMP,b'0');
INSERT INTO system_role (code,tenant_id,deleted) VALUES
  ('tenant_admin',1,b'0'),('project_leader',1,b'0'),('project_prod_admin',1,b'0'),
  ('project_dispatcher',1,b'0'),('project_purchase',1,b'0'),
  ('project_workshop_manager',1,b'0'),('project_workshop_stat',1,b'0'),('project_worker',1,b'0'),
  ('project_finance',1,b'0'),('tenant_admin',2,b'0'),('project_leader',2,b'0'),
  ('project_prod_admin',2,b'0'),('project_dispatcher',2,b'0'),('project_purchase',2,b'0'),
  ('project_finance',2,b'0'),('project_workshop_manager',2,b'0'),('project_workshop_stat',2,b'0'),
  ('project_worker',2,b'0');
'@
    $schemaPath = Join-Path $env:TEMP "mat-004-perm-$suffix.sql"
    Set-Content -LiteralPath $schemaPath -Value $schema -NoNewline
    & docker cp $schemaPath "${containerName}:/tmp/schema.sql" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to copy attachment permission schema' }
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" `
        --execute='SOURCE /tmp/schema.sql' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'attachment permission schema failed' }
    Remove-Item -LiteralPath $schemaPath -Force
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute="INSERT INTO system_role_menu (role_id,menu_id,creator,updater,deleted,tenant_id) SELECT r.id,m.id,'test','test',b'0',r.tenant_id FROM system_role r JOIN system_menu m ON r.code='project_leader' AND m.permission='project:other:query';" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'unrelated role-menu fixture failed' }
    & docker cp $migrationPath "${containerName}:/tmp/attachment-permission.sql" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to copy attachment permission migration' }

    Run-Migration
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_menu WHERE id IN (7936,7937,7938) AND status=0 AND deleted=b'0';") -eq '3') 'attachment menus are not active'
    $queryBindingCount = Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code IN ('tenant_admin','project_leader','project_prod_admin','project_dispatcher','project_workshop_manager','project_workshop_stat','project_worker','project_purchase','project_finance') AND m.permission='project:attachment:query' AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);"
    Assert-Runtime ($queryBindingCount -eq '18') "first replay did not authorize query across both tenants: actual=$queryBindingCount"
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code IN ('tenant_admin','project_leader','project_prod_admin','project_dispatcher','project_purchase') AND m.permission IN ('project:attachment:create','project:attachment:delete') AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);") -eq '20') 'first replay did not authorize write roles across both tenants'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code='tenant_admin' AND m.permission LIKE 'project:attachment:%' AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);") -eq '6') 'tenant_admin did not receive all attachment permissions'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code IN ('project_finance','project_workshop_manager','project_workshop_stat','project_worker') AND m.permission='project:attachment:query' AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);") -eq '8') 'query permission was omitted for read-only roles'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code IN ('project_finance','project_workshop_manager','project_workshop_stat','project_worker') AND m.permission IN ('project:attachment:create','project:attachment:delete') AND rm.deleted=b'0';") -eq '0') 'read-only roles received write attachment permissions'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code='project_leader' AND m.permission='project:other:query' AND rm.deleted=b'0';") -eq '2') 'unrelated menu binding changed'
    Run-Migration
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code IN ('tenant_admin','project_leader','project_prod_admin','project_dispatcher','project_workshop_manager','project_workshop_stat','project_worker','project_purchase','project_finance') AND m.permission='project:attachment:query' AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);") -eq '18') 'duplicate replay changed query binding count'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code IN ('tenant_admin','project_leader','project_prod_admin','project_dispatcher','project_purchase') AND m.permission IN ('project:attachment:create','project:attachment:delete') AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);") -eq '20') 'duplicate replay changed write binding count'
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute="UPDATE system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id SET rm.deleted=b'1' WHERE r.code IN ('tenant_admin','project_purchase') AND m.permission='project:attachment:create';" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'soft-delete fixture failed' }
    Run-Migration
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code IN ('tenant_admin','project_purchase') AND m.permission='project:attachment:create' AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);") -eq '4') 'soft-deleted bindings were not restored across tenants'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu WHERE tenant_id=1 AND deleted=b'0';") -eq '20') 'tenant 1 binding count changed after replay'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu WHERE tenant_id=2 AND deleted=b'0';") -eq '20') 'tenant 2 binding count changed after replay'
    Write-Output "MAT-004 attachment permission runtime passed: assertions=$passed container=$containerName"
}
finally {
    if ($containerCreated) { & docker rm --force $containerName | Out-Null }
    if ($volumeCreated) { & docker volume rm $volumeName | Out-Null }
    $remainingContainers = @(& docker ps --all --filter "name=^/$containerName$" --format '{{.Names}}')
    $remainingVolumes = @(& docker volume ls --filter "name=^$volumeName$" --format '{{.Name}}')
    if ($remainingContainers.Count -ne 0 -or $remainingVolumes.Count -ne 0) {
        throw "MAT-004 cleanup failed: containers=$($remainingContainers.Count) volumes=$($remainingVolumes.Count)"
    }
}
