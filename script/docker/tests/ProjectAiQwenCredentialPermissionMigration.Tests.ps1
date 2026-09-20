param([switch] $StaticOnly)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path (Split-Path (Split-Path $PSScriptRoot -Parent) -Parent) -Parent
$migrationPath = Join-Path $repoRoot 'db/project_ai_qwen_credential_permission_migration_20260821.sql'
$seedPath = Join-Path $repoRoot 'db/seed.sql'
$entryPath = Join-Path $repoRoot 'db/project_database_migrations.sql'

function Assert-Contract([bool]$condition, [string]$message) {
    if (-not $condition) { throw "MAT-015-B permission migration failed: $message" }
}

Assert-Contract (Test-Path -LiteralPath $migrationPath) 'permission migration is missing'
$migration = Get-Content -Raw -LiteralPath $migrationPath
$seed = Get-Content -Raw -LiteralPath $seedPath
$entry = Get-Content -Raw -LiteralPath $entryPath
$permissions = @(
    'project:ai-credential:query',
    'project:ai-credential:update'
)
foreach ($permission in $permissions) {
    Assert-Contract ((($migration -split [regex]::Escape($permission)).Count - 1) -eq 4) `
        "migration must use $permission in create/update and both role-menu paths"
    Assert-Contract ($seed.Contains($permission)) "seed is missing $permission"
}
Assert-Contract ($migration -match "NOT EXISTS") 'role-menu insert is not idempotent'
Assert-Contract ($migration -match "code.*project_leader.*project_prod_admin") 'role allowlist is missing management roles'
Assert-Contract (-not ($migration -match 'project:ai-qwen-credential')) 'legacy permission must not be granted'
Assert-Contract ($entry.Contains('SOURCE /migration/project_ai_qwen_credential_permission_migration_20260821.sql;')) `
    'ordered migration entry is missing permission migration'
Assert-Contract ($entry.IndexOf('SOURCE /migration/project_ai_qwen_credential_permission_migration_20260821.sql;') -lt $entry.IndexOf('SOURCE /migration/tenant_package_menu_policy_migration_20260810.sql;')) `
    'permission migration must run before package normalization'
Assert-Contract (-not ($migration -match '(?i)api[-_ ]?key|ciphertext|nonce|fingerprint')) `
    'permission migration must not handle credential material'

Write-Output 'MAT-015-B permission migration static contract passed.'
if ($StaticOnly) { exit 0 }

$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-mat-015-b-perm-$suffix"
$volumeName = "zxjx-mat-015-b-perm-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "mat-015-b-$suffix"
$containerCreated = $false
$volumeCreated = $false
$passed = 0

function Assert-Runtime([bool]$condition, [string]$message) {
    if (-not $condition) { throw "MAT-015-B permission runtime failed: $message" }
    $script:passed++
}
function Query([string]$sql) {
    $out = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot --batch --skip-column-names `
        "--database=$databaseName" "--execute=$sql" 2>&1)
    if ($LASTEXITCODE -ne 0) { $out | Write-Host; throw 'isolated permission query failed' }
    return (($out | ForEach-Object { [string]$_ } | Select-Object -Last 1).Trim())
}
function Wait-MySql {
    for ($i = 0; $i -lt 60; $i++) {
        & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot --execute='SELECT 1' 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 1
    }
    throw 'isolated permission MySQL did not become ready'
}
try {
    & docker volume create $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to create permission volume' }
    $volumeCreated = $true
    & docker run --detach --name $containerName --label 'com.zxjx.task=MAT-015-B' `
        --label 'com.zxjx.purpose=qwen-credential-permission' --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" --volume "${volumeName}:/var/lib/mysql" mysql:8.4 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to create permission container' }
    $containerCreated = $true
    Wait-MySql
    $schema = @'
CREATE TABLE system_menu (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(100), permission VARCHAR(100), type TINYINT,
  sort INT, parent_id BIGINT, path VARCHAR(100), icon VARCHAR(100), component VARCHAR(100), component_name VARCHAR(100),
  status TINYINT, visible BIT, keep_alive BIT, always_show BIT, creator VARCHAR(64), updater VARCHAR(64),
  update_time TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP, deleted BIT);
CREATE TABLE system_role (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(100), tenant_id BIGINT, deleted BIT);
CREATE TABLE system_role_menu (role_id BIGINT, menu_id BIGINT, creator VARCHAR(64), updater VARCHAR(64),
  deleted BIT, tenant_id BIGINT, update_time TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE system_tenant_package (id BIGINT PRIMARY KEY, menu_ids VARCHAR(4096) NOT NULL, updater VARCHAR(64), update_time TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP, deleted BIT);
CREATE TABLE system_tenant (id BIGINT PRIMARY KEY, package_id BIGINT, deleted BIT);
INSERT INTO system_menu VALUES (7840,'AI', 'project:ai:query',2,60,7800,'','','','',0,b'1',b'1',b'1','system','system',CURRENT_TIMESTAMP,b'0');
INSERT INTO system_menu VALUES (7841,'Other', 'project:other:query',2,61,7800,'','','','',0,b'1',b'1',b'1','system','system',CURRENT_TIMESTAMP,b'0');
INSERT INTO system_menu (id,name,permission,type,sort,parent_id,status,visible,keep_alive,always_show,creator,updater,deleted)
VALUES (7800,'Project','project:query',2,1,0,0,b'1',b'1',b'1','system','system',b'0');
INSERT INTO system_tenant_package (id,menu_ids,deleted) VALUES (111,'[7800,7840]',b'0'),(112,'[7800,7841]',b'0');
INSERT INTO system_tenant VALUES (1,111,b'0'),(2,112,b'0');
INSERT INTO system_role (code,tenant_id,deleted) VALUES
  ('project_leader',1,b'0'),('project_prod_admin',1,b'0'),('project_dispatcher',1,b'0'),
  ('project_leader',2,b'0'),('project_prod_admin',2,b'0'),('project_dispatcher',2,b'0');
'@
    $schemaPath = Join-Path $env:TEMP "mat-015-b-perm-$suffix.sql"
    Set-Content -LiteralPath $schemaPath -Value $schema -NoNewline
    & docker cp $schemaPath "${containerName}:/tmp/schema.sql" | Out-Null
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute='SOURCE /tmp/schema.sql' | Out-Null
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute="INSERT INTO system_role_menu (role_id,menu_id,creator,updater,deleted,tenant_id) SELECT r.id,m.id,'test','test',b'0',r.tenant_id FROM system_role r JOIN system_menu m ON r.code='project_leader' AND m.permission='project:other:query';" | Out-Null
    Remove-Item -LiteralPath $schemaPath -Force
    & docker cp $migrationPath "${containerName}:/tmp/permission.sql" | Out-Null
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute='SOURCE /tmp/permission.sql' | Out-Null
    $packageMigrationPath = Join-Path $repoRoot 'db/tenant_package_menu_policy_migration_20260810.sql'
    & docker cp $packageMigrationPath "${containerName}:/tmp/package-policy.sql" | Out-Null
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute='SOURCE /tmp/package-policy.sql' | Out-Null
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_menu WHERE permission LIKE 'project:ai-credential:%' AND deleted=b'0';") -eq '2') 'first replay did not create two menus'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_tenant_package p JOIN system_tenant t ON t.package_id=p.id WHERE t.deleted=b'0' AND p.deleted=b'0' AND EXISTS (SELECT 1 FROM system_menu m WHERE m.permission LIKE 'project:ai-credential:%' AND NOT JSON_CONTAINS(p.menu_ids, CAST(m.id AS JSON), '$'));") -eq '0') 'package normalization missed a valid second-tenant package'
    $managerBindingCount = Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id AND m.permission IN ('project:ai-credential:query','project:ai-credential:update') WHERE r.code IN ('project_leader','project_prod_admin') AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);"
    Assert-Runtime ($managerBindingCount -eq '8') "manager role bindings missing across tenants (actual=$managerBindingCount)"
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id AND m.permission IN ('project:ai-credential:query','project:ai-credential:update') WHERE r.code IN ('project_leader','project_prod_admin') AND rm.tenant_id=1 AND rm.deleted=b'0';") -eq '4') 'tenant 1 manager bindings missing'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id AND m.permission IN ('project:ai-credential:query','project:ai-credential:update') WHERE r.code IN ('project_leader','project_prod_admin') AND rm.tenant_id=2 AND rm.deleted=b'0';") -eq '4') 'tenant 2 manager bindings missing'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id WHERE r.code='project_dispatcher' AND rm.deleted=b'0';") -eq '0') 'migration granted a non-manager role'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code='project_leader' AND m.permission='project:other:query' AND rm.deleted=b'0';") -eq '2') 'migration changed unrelated menu bindings'
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute="UPDATE system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id SET rm.deleted=b'1' WHERE r.code='project_leader' AND m.permission='project:ai-credential:update';" | Out-Null
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute='SOURCE /tmp/permission.sql' | Out-Null
    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot "--database=$databaseName" --execute='SOURCE /tmp/package-policy.sql' | Out-Null
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id JOIN system_menu m ON m.id=rm.menu_id WHERE r.code='project_leader' AND m.permission='project:ai-credential:update' AND rm.deleted=b'0' AND rm.tenant_id IN (1,2);") -eq '2') 'replay did not restore soft-deleted bindings across tenants'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu WHERE tenant_id=1 AND deleted=b'0';") -eq '5') 'tenant 1 replay duplicated or changed bindings'
    Assert-Runtime ((Query "SELECT COUNT(*) FROM system_role_menu WHERE tenant_id=2 AND deleted=b'0';") -eq '5') 'tenant 2 replay duplicated or changed bindings'
    Write-Output "MAT-015-B permission runtime passed: assertions=$passed container=$containerName"
}
finally {
    if ($containerCreated) { & docker rm --force $containerName | Out-Null }
    if ($volumeCreated) { & docker volume rm $volumeName | Out-Null }
    $remainingContainers = @(& docker ps --all --filter "name=^/$containerName$" --format '{{.Names}}')
    $remainingVolumes = @(& docker volume ls --filter "name=^$volumeName$" --format '{{.Name}}')
    if ($remainingContainers.Count -ne 0 -or $remainingVolumes.Count -ne 0) {
        throw "MAT-015-B cleanup failed: containers=$($remainingContainers.Count) volumes=$($remainingVolumes.Count)"
    }
}
