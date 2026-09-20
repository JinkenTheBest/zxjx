[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$containerName = "zxjx-db-mat-016-a-r1-$suffix"
$volumeName = "zxjx-db-mat-016-a-r1-$suffix"
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "mat-016-a-r1-$suffix"
$entryPath = Join-Path $repoRoot 'script\docker\Invoke-ProjectDatabase.ps1'
$containerCreated = $false
$volumeCreated = $false
$resultCode = 1

function Invoke-MySqlQuery {
    param(
        [Parameter(Mandatory = $true)] [string] $Sql,
        [switch] $AllowFailure
    )

    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $containerName `
        mysql --default-character-set=utf8mb4 -uroot --batch --skip-column-names `
        "--database=$databaseName" "--execute=$Sql" 2>&1)
    $exitCode = $LASTEXITCODE
    if (-not $AllowFailure -and $exitCode -ne 0) {
        $output | ForEach-Object { Write-Host "[snapshot-migration-test] mysql: $_" }
        throw "MySQL query failed exit=$exitCode"
    }
    return [pscustomobject]@{ ExitCode = $exitCode; Output = $output }
}

function Invoke-Entry {
    param([Parameter(Mandatory = $true)] [string] $Mode)

    $output = @(& pwsh -NoProfile -File $entryPath -Mode $Mode `
        -MySqlContainerName $containerName -MySqlRootPassword $rootPassword `
        -DatabaseName $databaseName 2>&1)
    if ($LASTEXITCODE -ne 0) {
        $output | ForEach-Object { Write-Host "[snapshot-migration-test] entry: $_" }
        throw "database entry failed mode=$Mode exit=$LASTEXITCODE"
    }
}

try {
    & docker volume create $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to create isolated volume' }
    $volumeCreated = $true

    & docker run -d --name $containerName `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --label 'com.zxjx.task=MAT-016-A-R1' `
        --mount "type=volume,source=$volumeName,target=/var/lib/mysql" `
        mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to start isolated MySQL' }
    $containerCreated = $true

    $ready = $false
    for ($attempt = 1; $attempt -le 90; $attempt++) {
        $readyResult = Invoke-MySqlQuery -Sql 'SELECT 1;' -AllowFailure
        if ($readyResult.ExitCode -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw 'Isolated MySQL did not become ready' }

    Invoke-Entry -Mode Fresh
    Invoke-Entry -Mode Migration
    Invoke-Entry -Mode Migration

    $stateSql = @"
SELECT CONCAT(
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_analysis_task' AND column_name='scope_key'), '|',
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_analysis_task' AND column_name='scope_user_id'), '|',
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_analysis_task' AND column_name='snapshot_date'), '|',
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_ai_analysis_task' AND column_name='execution_token'), '|',
    (SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_ai_analysis_task' AND index_name='uk_ai_snapshot_scope_date'), '|',
    COALESCE((SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',') FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_ai_analysis_task' AND index_name='uk_ai_snapshot_scope_date'), '<null>'), '|',
    (SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_ai_analysis_task' AND index_name='uk_ai_snapshot_scope_date_trigger')
);
"@
    $state = ((Invoke-MySqlQuery -Sql $stateSql).Output | Select-Object -Last 1).Trim()
    if ($state -ne '1|1|1|1|1|tenant_id,scope_key,snapshot_date|0') {
        throw "snapshot migration state is incorrect after dual replay: $state"
    }

    $dailyInsertSql = @"
INSERT INTO project_ai_analysis_task
    (task_no, biz_type, biz_id, trigger_type, scope_key, scope_user_id, snapshot_date, status, tenant_id)
VALUES ('mat-016-a-r1-daily', 'ai_analysis', 0, 'daily_snapshot', '1:stable-scope', 11, '2026-08-24', 'running', 1);
"@
    Invoke-MySqlQuery -Sql $dailyInsertSql | Out-Null
    $manualInsertSql = @"
INSERT INTO project_ai_analysis_task
    (task_no, biz_type, biz_id, trigger_type, scope_key, scope_user_id, snapshot_date, status, tenant_id)
VALUES ('mat-016-a-r1-manual', 'ai_analysis', 0, 'manual_refresh', '1:stable-scope', 11, '2026-08-24', 'running', 1);
"@
    $duplicate = Invoke-MySqlQuery -AllowFailure -Sql $manualInsertSql
    if ($duplicate.ExitCode -eq 0) {
        throw 'snapshot unique key allowed daily and manual rows for one scope/date'
    }

    Write-Host "[snapshot-migration-test] GREEN state=$state duplicateExit=$($duplicate.ExitCode) replay=2"
    $resultCode = 0
} catch {
    Write-Host "[snapshot-migration-test] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    if ($containerCreated) { docker rm -f $containerName 2>$null | Out-Null }
    if ($volumeCreated) { docker volume rm -f $volumeName 2>$null | Out-Null }
    $containerRemaining = docker ps -aq --filter "name=^/$containerName$"
    $volumeRemaining = docker volume ls -q --filter "name=^$volumeName$"
    if ($containerRemaining -or $volumeRemaining) {
        Write-Host '[snapshot-migration-test] CLEANUP=FAIL'
        $resultCode = 1
    } else {
        Write-Host '[snapshot-migration-test] CLEANUP=PASS containers=0 volumes=0'
    }
}

exit $resultCode
