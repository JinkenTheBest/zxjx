param(
    [switch] $StaticOnly
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path (Split-Path (Split-Path $PSScriptRoot -Parent) -Parent) -Parent
$schemaPath = Join-Path $repoRoot 'db/schema.sql'
$migrationPath = Join-Path $repoRoot 'db/project_ai_qwen_credential_migration_20260821.sql'
$entryPath = Join-Path $repoRoot 'db/project_database_migrations.sql'
$composePaths = @(
    (Join-Path $repoRoot 'script/docker/docker-compose.yml'),
    (Join-Path $repoRoot 'script/docker/docker-compose.dev.yml')
)

function Assert-Contract([bool]$condition, [string]$message) {
    if (-not $condition) {
        throw "MAT-015-A contract failed: $message"
    }
}

Assert-Contract (Test-Path -LiteralPath $schemaPath) "missing schema file: $schemaPath"
$schema = Get-Content -Raw -LiteralPath $schemaPath
Assert-Contract ($schema -match '(?is)CREATE\s+TABLE\s+IF\s+NOT\s+EXISTS\s+project_ai_qwen_credential') `
    'project_ai_qwen_credential table is missing from db/schema.sql'

Assert-Contract (Test-Path -LiteralPath $migrationPath) "missing migration file: $migrationPath"
$migration = Get-Content -Raw -LiteralPath $migrationPath
Assert-Contract ($migration -match 'project_ai_qwen_credential') 'migration does not name project_ai_qwen_credential'
Assert-Contract ($schema -match '(?is)version\s+BIGINT\s+NOT NULL\s+DEFAULT\s+0') `
    'schema version must default to 0'
Assert-Contract ($migration -match '(?is)version\s+BIGINT\s+NOT NULL\s+DEFAULT\s+0') `
    'migration version must default to 0'

Assert-Contract (Test-Path -LiteralPath $entryPath) "missing migration entry: $entryPath"
$entry = Get-Content -Raw -LiteralPath $entryPath
$sourceLine = 'SOURCE /migration/project_ai_qwen_credential_migration_20260821.sql;'
Assert-Contract (([regex]::Matches($entry, [regex]::Escape($sourceLine))).Count -eq 1) `
    "ordered migration entry must contain exactly one: $sourceLine"

foreach ($composePath in $composePaths) {
    Assert-Contract (Test-Path -LiteralPath $composePath) "missing compose file: $composePath"
    $compose = Get-Content -Raw -LiteralPath $composePath
    Assert-Contract ($compose -match [regex]::Escape('../../db/project_ai_qwen_credential_migration_20260821.sql:/migration/project_ai_qwen_credential_migration_20260821.sql:ro')) `
        "compose file does not mount the Qwen migration: $composePath"
}

Write-Output 'MAT-015-A static contract passed.'
if ($StaticOnly) {
    exit 0
}

$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-mat-015-a-$suffix"
$volumeName = "zxjx-mat-015-a-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "mat-015-a-$suffix"
$migrationContainerPath = '/tmp/project_ai_qwen_credential_migration_20260821.sql'
$containerCreated = $false
$volumeCreated = $false
$passed = 0

function Assert-Runtime([bool]$condition, [string]$message) {
    if (-not $condition) {
        throw "MAT-015-A runtime failed: $message"
    }
    $script:passed++
}

function Invoke-MySqlQuery([string]$sql, [switch]$AllowFailure) {
    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
        mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names `
        "--database=$databaseName" "--execute=$sql" 2>&1)
    $exitCode = $LASTEXITCODE
    if (-not $AllowFailure -and $exitCode -ne 0) {
        $output | ForEach-Object { Write-Host "[mat-015-a] mysql: $_" }
        throw "MySQL query failed with exit=$exitCode"
    }
    [pscustomobject]@{ ExitCode = $exitCode; Output = $output }
}

function Get-Scalar([string]$sql) {
    $result = Invoke-MySqlQuery $sql
    return (($result.Output | ForEach-Object { [string] $_ } | Select-Object -Last 1).Trim())
}

function Invoke-MySqlFile([string]$localPath) {
    & docker cp $localPath "${containerName}:$migrationContainerPath" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "docker cp failed for migration file" }
    $result = Invoke-MySqlQuery "SOURCE $migrationContainerPath"
    if ($result.ExitCode -ne 0) { throw "Qwen migration failed" }
}

function Wait-MySql {
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        $result = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
            mysql -uroot --batch --skip-column-names --execute='SELECT 1;' 2>&1)
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 1
    }
    throw 'isolated MySQL did not become ready'
}

try {
    & docker volume create $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to create isolated volume' }
    $volumeCreated = $true
    & docker run --detach --name $containerName `
        --label 'com.zxjx.task=MAT-015-A' `
        --label 'com.zxjx.worktree=e75ab991' `
        --label 'com.zxjx.purpose=qwen-credential-migration' `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --volume "${volumeName}:/var/lib/mysql" `
        mysql:8.4 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'failed to create isolated MySQL container' }
    $containerCreated = $true
    Wait-MySql

    Invoke-MySqlFile $migrationPath
    Assert-Runtime ((Get-Scalar "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_ai_qwen_credential' AND engine='InnoDB';") -eq '1') 'migration did not create the InnoDB table'
    Invoke-MySqlFile $migrationPath
    Assert-Runtime ((Get-Scalar "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_ai_qwen_credential';") -eq '1') 'second migration replay removed the table'

    $expectedColumns = 'id,tenant_id,ciphertext,nonce,key_version,fingerprint,status,version,creator,create_time,updater,update_time,deleted'
    Assert-Runtime ((Get-Scalar "SELECT GROUP_CONCAT(column_name ORDER BY ordinal_position SEPARATOR ',') FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_qwen_credential';") -eq $expectedColumns) 'credential column set/order is not authoritative'
    Assert-Runtime ((Get-Scalar "SELECT column_type FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_qwen_credential' AND column_name='ciphertext';") -eq 'varbinary(4096)') 'ciphertext is not binary varbinary(4096)'
    Assert-Runtime ((Get-Scalar "SELECT column_type FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_qwen_credential' AND column_name='nonce';") -eq 'varbinary(12)') 'nonce is not binary varbinary(12)'
    Assert-Runtime ((Get-Scalar "SELECT column_default FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_qwen_credential' AND column_name='version';") -eq '0') 'version default is not 0'
    Assert-Runtime ((Get-Scalar "SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_ai_qwen_credential' AND index_name='uk_project_ai_qwen_credential_tenant' AND non_unique=0 AND column_name='tenant_id';") -eq '1') 'tenant_id unique constraint is missing'

    Invoke-MySqlQuery "INSERT INTO project_ai_qwen_credential (tenant_id,ciphertext,nonce,key_version,fingerprint) VALUES (101,UNHEX('001122'),UNHEX('0102030405060708090a0b0c'),'v1',REPEAT('a',64));" | Out-Null
    Assert-Runtime ((Get-Scalar "SELECT version FROM project_ai_qwen_credential WHERE tenant_id=101;") -eq '0') 'insert without explicit version did not default to 0'
    $duplicate = Invoke-MySqlQuery "INSERT INTO project_ai_qwen_credential (tenant_id,ciphertext,nonce,key_version,fingerprint) VALUES (101,UNHEX('ff'),UNHEX('0102030405060708090a0b0c'),'v1',REPEAT('b',64));" -AllowFailure
    Assert-Runtime ($duplicate.ExitCode -ne 0) 'duplicate active tenant credential was accepted'
    Invoke-MySqlQuery "INSERT INTO project_ai_qwen_credential (tenant_id,ciphertext,nonce,key_version,fingerprint) VALUES (202,UNHEX('334455'),UNHEX('0d0e0f101112131415161718'),'v1',REPEAT('c',64));" | Out-Null
    Assert-Runtime ((Get-Scalar 'SELECT COUNT(*) FROM project_ai_qwen_credential WHERE tenant_id IN (101,202) AND deleted=b''0'';') -eq '2') 'tenant records are not isolated'

    Invoke-MySqlFile $migrationPath
    Assert-Runtime ((Get-Scalar "SELECT HEX(ciphertext) FROM project_ai_qwen_credential WHERE tenant_id=101;") -eq '001122') 'migration replay changed existing ciphertext'

    $jobs = 1..2 | ForEach-Object {
        Start-Job -ScriptBlock {
            param($container, $password, $database, $sourcePath)
            $result = @(& docker exec --env "MYSQL_PWD=$password" $container mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names "--database=$database" "--execute=SOURCE $sourcePath" 2>&1)
            [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = $result }
        } -ArgumentList $containerName, $rootPassword, $databaseName, $migrationContainerPath
    }
    $jobResults = $jobs | Wait-Job | Receive-Job
    $jobs | Remove-Job -Force
    Assert-Runtime (($jobResults | Where-Object ExitCode -eq 0).Count -eq 2) 'concurrent migration entry was not safe and idempotent'
    Assert-Runtime ((Get-Scalar "SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema=DATABASE() AND routine_name LIKE 'project_ai_qwen_credential%';") -eq '0') 'migration left a routine behind'
    Write-Output "MAT-015-A isolated runtime passed: assertions=$passed container=$containerName"
}
finally {
    if ($containerCreated) {
        & docker rm --force $containerName | Out-Null
    }
    if ($volumeCreated) {
        & docker volume rm $volumeName | Out-Null
    }
    $remainingContainers = @(& docker ps --all --filter "name=^/$containerName$" --format '{{.Names}}')
    $remainingVolumes = @(& docker volume ls --filter "name=^$volumeName$" --format '{{.Name}}')
    if ($remainingContainers.Count -ne 0 -or $remainingVolumes.Count -ne 0) {
        throw "MAT-015-A cleanup failed: containers=$($remainingContainers.Count) volumes=$($remainingVolumes.Count)"
    }
}
