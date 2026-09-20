$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
$lockPath = Join-Path $repoRoot 'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiSnapshotLockService.java'
$applicationPath = Join-Path $repoRoot 'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiSnapshotApplicationService.java'
$jobPath = Join-Path $repoRoot 'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/job/ai/ProjectAiAnalysisJob.java'
$mapperPath = Join-Path $repoRoot 'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiAnalysisTaskMapper.java'
$executorPath = Join-Path $repoRoot 'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiSnapshotExecutorService.java'
$taskPath = Join-Path $repoRoot 'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiAnalysisTaskDO.java'
$seedPath = Join-Path $repoRoot 'db/seed.sql'

$lock = Get-Content -Raw $lockPath
$application = Get-Content -Raw $applicationPath
$job = Get-Content -Raw $jobPath
$mapper = Get-Content -Raw $mapperPath
$task = Get-Content -Raw $taskPath
$seed = Get-Content -Raw $seedPath
$failures = [System.Collections.Generic.List[string]]::new()

$acquire = [regex]::Match($lock, '(?s)public ProjectAiAnalysisTaskDO acquire\(.*?\n    \}')
if (-not $acquire.Success) {
    $failures.Add('snapshot lock acquire method must be present')
} elseif ($acquire.Value -match 'claimIfAvailable\(') {
    $failures.Add('snapshot acquire must leave a new task pending for the executor')
}

if (-not (Test-Path $executorPath)) {
    $failures.Add('dedicated snapshot executor must exist')
} else {
    $executor = Get-Content -Raw $executorPath
    if ($executor -notmatch 'ProjectAiAnalysisService') {
        $failures.Add('snapshot executor must call the existing structured analysis service')
    }
    if ($executor -notmatch 'completeSnapshot\(' -or $executor -notmatch 'failSnapshot\(') {
        $failures.Add('snapshot executor must close success/partial and failure paths explicitly')
    }
    if ($executor -notmatch 'claimPending\(' -or $executor -notmatch 'completeSnapshot\(.*runningTask') {
        $failures.Add('snapshot executor must use the token-guarded claim and terminal path')
    }
    if ($executor -match 'ExceptionUtil|getRootCauseMessage') {
        $failures.Add('snapshot persistence and summaries must not include arbitrary exception messages')
    }
    if ($executor -notmatch 'REPORT_ANALYSIS_FAILED' -or $executor -notmatch 'SNAPSHOT_EXECUTION_FAILED') {
        $failures.Add('snapshot failures must use fixed report and terminal failure markers')
    }
    if ($executor -notmatch 'reportCode\s*\+\s*": "\s*\+\s*REPORT_ANALYSIS_FAILED') {
        $failures.Add('partial snapshot failures must retain only reportCode and the fixed report failure marker')
    }
    if ($executor -match '(?s)log\.error\(.*?,\s*ex\s*\);') {
        $failures.Add('snapshot logs must not serialize the caught exception')
    }
}

if ($mapper -notmatch 'selectPendingSnapshotList') {
    $failures.Add('snapshot executor must have a pending snapshot query')
}
if ($job -notmatch 'executeAllPendingSnapshots') {
    $failures.Add('daily snapshot job must execute queued snapshots')
}
if ($job -notmatch '@TenantJob') {
    $failures.Add('daily snapshot job must execute once for each active tenant')
}
if ($seed -notmatch "'projectAiAnalysisJob'\s*,\s*'snapshot'\s*,\s*'0 0 2 \* \* \?'") {
    $failures.Add('daily snapshot job must be seeded with one explicit daily cron dispatch')
}
if ($job -notmatch 'SNAPSHOT_EXECUTION_FAILED') {
    $failures.Add('daily snapshot outward failure must use the fixed terminal marker')
}
if ($application -notmatch 'SNAPSHOT_EXECUTION_FAILED') {
    $failures.Add('manual and scheduled snapshot orchestration must expose only the fixed terminal marker')
}
if ($application -notmatch 'buildSnapshotScope\(Long tenantId, Long userId') {
    $failures.Add('snapshot scope identity must include the representative user')
}
if ($task -notmatch 'scopeUserId') {
    $failures.Add('snapshot task must persist the representative data-scope user')
}
if ($task -notmatch 'snapshotVersion') {
    $failures.Add('snapshot task must persist the manual refresh run/version')
}
if ($executor -notmatch 'SecurityContextHolder' -or $executor -notmatch 'getScopeUserId\(') {
    $failures.Add('scheduled snapshot analysis must execute under its persisted data-scope user')
}
if ($application -match 'AI snapshot permission range enumeration failed"\s*,\s*ex') {
    $failures.Add('snapshot permission enumeration must not retain an arbitrary exception as its public root cause')
}
$failSnapshot = [regex]::Match($application, '(?s)public boolean failSnapshot\(.*?\n    \}')
if (-not $failSnapshot.Success -or $failSnapshot.Value -notmatch 'SNAPSHOT_EXECUTION_FAILED\.equals\(errorMessage\)') {
    $failures.Add('snapshot terminal persistence must reject non-canonical error messages')
}
if ($application -notmatch '\.modelName\("snapshot-lifecycle-v1"\)') {
    $failures.Add('snapshot results must persist an explicit lifecycle version')
}
if ($application -notmatch '\.evidenceJson\(evidenceJson') {
    $failures.Add('snapshot results must persist structured source evidence')
}
if ($application -notmatch 'resultMapper\.insert\(' -or $application -match 'resultMapper\.(delete|deleteBy)') {
    $failures.Add('snapshot result versions must be appended and retained, never deleted')
}
$manual = [regex]::Match($application, '(?s)public ProjectAiAnalysisTaskDO refreshCurrentUser\(.*?\n    \}')
if (-not $manual.Success -or $manual.Value -notmatch 'executeSnapshot|executePendingSnapshots') {
    $failures.Add('manual refresh must execute the queued snapshot')
}

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Host "[snapshot-execution-contract] RED $_" }
    exit 1
}

Write-Host '[snapshot-execution-contract] GREEN snapshot enqueue/execute/terminal wiring is present'
