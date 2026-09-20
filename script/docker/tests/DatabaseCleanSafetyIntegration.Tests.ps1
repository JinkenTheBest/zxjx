[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$entryPath = Join-Path $repoRoot 'script\docker\Invoke-ProjectDatabase.ps1'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 10)
$databaseName = 'ruoyi-vue-pro'
$rootPassword = "db-p2-002-safety-$suffix"
$labelKey = 'com.zxjx.task'
$labelValue = 'DB-P2-002-R1'
$createdContainers = [System.Collections.Generic.List[string]]::new()
$createdVolumes = [System.Collections.Generic.List[string]]::new()
$resultCode = 1

function Invoke-Entry {
    param(
        [Parameter(Mandatory = $true)] [string] $ContainerName,
        [string] $Database = $databaseName
    )

    $output = @(& pwsh -NoProfile -File $entryPath `
        -Mode Clean `
        -MySqlContainerName $ContainerName `
        -MySqlRootPassword $rootPassword `
        -DatabaseName $Database `
        -AllowDestructiveClean 2>&1)
    return [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = $output }
}

function Wait-MySql {
    param([Parameter(Mandatory = $true)] [string] $ContainerName)

    for ($attempt = 1; $attempt -le 90; $attempt++) {
        & docker exec --env "MYSQL_PWD=$rootPassword" $ContainerName `
            mysql --default-character-set=utf8mb4 -h 127.0.0.1 -uroot --batch --skip-column-names `
            --database=$databaseName --execute='SELECT 1;' 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 2
    }
    throw "MySQL did not become ready: $ContainerName"
}

function New-IsolatedMySql {
    param(
        [Parameter(Mandatory = $true)] [string] $ContainerName,
        [Parameter(Mandatory = $true)] [string] $VolumeName,
        [switch] $WithTaskLabel
    )

    & docker volume create $VolumeName | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Failed to create volume: $VolumeName" }
    $createdVolumes.Add($VolumeName)

    $runArguments = @(
        'run', '-d', '--name', $ContainerName,
        '--env', "MYSQL_ROOT_PASSWORD=$rootPassword",
        '--env', "MYSQL_DATABASE=$databaseName",
        '--mount', "type=volume,source=$VolumeName,target=/var/lib/mysql"
    )
    if ($WithTaskLabel) {
        $runArguments += @('--label', "$labelKey=$labelValue")
    }
    $runArguments += @('mysql:8.4', '--character-set-server=utf8mb4', '--collation-server=utf8mb4_unicode_ci')
    & docker @runArguments | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Failed to start container: $ContainerName" }
    $createdContainers.Add($ContainerName)
    Wait-MySql -ContainerName $ContainerName
}

function Set-Marker {
    param([Parameter(Mandatory = $true)] [string] $ContainerName)

    & docker exec --env "MYSQL_PWD=$rootPassword" $ContainerName `
        mysql --default-character-set=utf8mb4 -h 127.0.0.1 -uroot --database=$databaseName `
        --execute='CREATE TABLE r2_clean_marker (id BIGINT PRIMARY KEY); INSERT INTO r2_clean_marker VALUES (1);' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Failed to create marker: $ContainerName" }
}

function Get-MarkerCount {
    param([Parameter(Mandatory = $true)] [string] $ContainerName)

    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $ContainerName `
        mysql --default-character-set=utf8mb4 -h 127.0.0.1 -uroot --batch --skip-column-names `
        --database=$databaseName --execute='SELECT COUNT(*) FROM r2_clean_marker;' 2>&1)
    if ($LASTEXITCODE -ne 0) { return 'MISSING' }
    return ([string]$output | Select-Object -Last 1).Trim()
}

function Get-Scalar {
    param(
        [Parameter(Mandatory = $true)] [string] $ContainerName,
        [Parameter(Mandatory = $true)] [string] $Sql
    )

    $output = @(& docker exec --env "MYSQL_PWD=$rootPassword" $ContainerName `
        mysql --default-character-set=utf8mb4 -h 127.0.0.1 -uroot --batch --skip-column-names `
        --database=$databaseName --execute=$Sql 2>&1)
    if ($LASTEXITCODE -ne 0) { throw "MySQL query failed: $ContainerName" }
    return ([string]($output | Select-Object -Last 1)).Trim()
}

try {
    if (-not (Test-Path -LiteralPath $entryPath -PathType Leaf)) {
        throw "Entry not found: $entryPath"
    }

    $unlabeledName = "zxjx-db-p2-002-unlabeled-$suffix"
    $unlabeledVolume = "zxjx-db-p2-002-unlabeled-$suffix"
    New-IsolatedMySql -ContainerName $unlabeledName -VolumeName $unlabeledVolume
    Set-Marker -ContainerName $unlabeledName
    $unlabeledResult = Invoke-Entry -ContainerName $unlabeledName
    $unlabeledMarker = Get-MarkerCount -ContainerName $unlabeledName
    if ($unlabeledResult.ExitCode -eq 0 -or $unlabeledMarker -ne '1') {
        throw "Unlabeled target was not rejected before SQL: exit=$($unlabeledResult.ExitCode) marker=$unlabeledMarker"
    }
    Write-Host "[db-clean-safety] RED_UNLABELED exit=$($unlabeledResult.ExitCode) marker=$unlabeledMarker"

    $wrongName = "zxjx-db-not-task-$suffix"
    $wrongNameVolume = "zxjx-db-not-task-$suffix"
    New-IsolatedMySql -ContainerName $wrongName -VolumeName $wrongNameVolume -WithTaskLabel
    Set-Marker -ContainerName $wrongName
    $wrongNameResult = Invoke-Entry -ContainerName $wrongName
    $wrongNameMarker = Get-MarkerCount -ContainerName $wrongName
    if ($wrongNameResult.ExitCode -eq 0 -or $wrongNameMarker -ne '1') {
        throw "Wrong-name target was not rejected before SQL: exit=$($wrongNameResult.ExitCode) marker=$wrongNameMarker"
    }
    Write-Host "[db-clean-safety] RED_WRONG_NAME exit=$($wrongNameResult.ExitCode) marker=$wrongNameMarker"

    $validName = "zxjx-db-p2-002-valid-$suffix"
    $validVolume = "zxjx-db-p2-002-valid-$suffix"
    New-IsolatedMySql -ContainerName $validName -VolumeName $validVolume -WithTaskLabel
    $validFirst = Invoke-Entry -ContainerName $validName
    if ($validFirst.ExitCode -ne 0) { throw "Valid clean failed: exit=$($validFirst.ExitCode)" }
    & docker exec --env "MYSQL_PWD=$rootPassword" $validName `
        mysql --default-character-set=utf8mb4 -h 127.0.0.1 -uroot --database=$databaseName `
        --execute="ALTER TABLE project_cost_apply MODIFY COLUMN plan_approval_id VARCHAR(64) NULL; INSERT INTO project_cost_apply (apply_no, project_id, applicant_user_id, applicant_dept_id, cost_type, amount, occur_date, description, approval_status, tenant_id, plan_approval_id) VALUES ('r2-incompatible', 1, 1, 1, 'test', 1.00, '2026-08-11', 'R2_KEEP_ME', 'draft', 1, 'R2_KEEP_ME');" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to create incompatible plan_approval_id fixture' }
    $incompatibleResult = @(& pwsh -NoProfile -File $entryPath `
        -Mode Migration `
        -MySqlContainerName $validName `
        -MySqlRootPassword $rootPassword `
        -DatabaseName $databaseName 2>&1)
    $incompatibleExitCode = $LASTEXITCODE
    $incompatibleType = Get-Scalar -ContainerName $validName -Sql "SELECT DATA_TYPE FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_cost_apply' AND column_name='plan_approval_id';"
    $incompatibleValue = Get-Scalar -ContainerName $validName -Sql "SELECT plan_approval_id FROM project_cost_apply WHERE apply_no='r2-incompatible';"
    if ($incompatibleExitCode -eq 0 -or $incompatibleType -ne 'varchar' -or $incompatibleValue -ne 'R2_KEEP_ME') {
        throw "Incompatible column did not fail-loud without mutation: exit=$incompatibleExitCode type=$incompatibleType value=$incompatibleValue"
    }
    Write-Host "[db-clean-safety] INCOMPATIBLE_COLUMN_GREEN exit=$incompatibleExitCode type=$incompatibleType value=$incompatibleValue"
    Set-Marker -ContainerName $validName
    $nonAuthoritative = Invoke-Entry -ContainerName $validName -Database 'r2-not-authoritative'
    $nonAuthoritativeMarker = Get-MarkerCount -ContainerName $validName
    if ($nonAuthoritative.ExitCode -eq 0 -or $nonAuthoritativeMarker -ne '1') {
        throw "Non-authoritative database was not rejected before SQL: exit=$($nonAuthoritative.ExitCode) marker=$nonAuthoritativeMarker"
    }
    $validSecond = Invoke-Entry -ContainerName $validName
    if ($validSecond.ExitCode -ne 0) { throw "Valid clean second run failed: exit=$($validSecond.ExitCode)" }
    Write-Host "[db-clean-safety] GREEN_VALID first=$($validFirst.ExitCode) non_authoritative=$($nonAuthoritative.ExitCode) second=$($validSecond.ExitCode)"

    $sharedResult = Invoke-Entry -ContainerName 'yudao-mysql'
    if ($sharedResult.ExitCode -eq 0) {
        throw 'Shared yudao-mysql was not rejected'
    }
    Write-Host "[db-clean-safety] GREEN_SHARED_REJECT exit=$($sharedResult.ExitCode)"
    $resultCode = 0
} catch {
    Write-Host "[db-clean-safety] ERROR: $($_.Exception.Message)"
    $resultCode = 1
} finally {
    foreach ($containerName in $createdContainers) {
        docker rm -f $containerName 2>$null | Out-Null
    }
    foreach ($volumeName in $createdVolumes) {
        docker volume rm -f $volumeName 2>$null | Out-Null
    }
    $remainingContainers = @($createdContainers | ForEach-Object { docker ps -aq --filter "name=^/$($_)$" }) | Where-Object { $_ }
    $remainingVolumes = @($createdVolumes | ForEach-Object { docker volume ls -q --filter "name=^$($_)$" }) | Where-Object { $_ }
    if ($remainingContainers -or $remainingVolumes) {
        Write-Host '[db-clean-safety] CLEANUP=FAIL'
        $resultCode = 1
    } else {
        Write-Host '[db-clean-safety] CLEANUP=PASS containers=0 volumes=0'
    }
}

exit $resultCode
