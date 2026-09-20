[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$environmentRoot = Split-Path -Parent $PSScriptRoot
$runner = Join-Path $environmentRoot 'Invoke-O13Environment.ps1'
$collector = Join-Path $environmentRoot 'Collect-O13Evidence.ps1'
$tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) (
    'zxjx-o13-failure-modes-' + [guid]::NewGuid().ToString('N'))
$failures = [System.Collections.Generic.List[string]]::new()
$passed = 0
$dangerousSamples = @(
    @{ Label = 'json-api-key'; Value = 'O13_CANARY_JSON_API_KEY' },
    @{ Label = 'json-password'; Value = 'O13_CANARY_JSON_PASSWORD' },
    @{ Label = 'authorization-equals'; Value = 'O13_CANARY_AUTH_EQUALS' },
    @{ Label = 'authorization-colon'; Value = 'O13_CANARY_AUTH_COLON' },
    @{ Label = 'camel-secret-key'; Value = 'O13_CANARY_CAMEL_SECRET_KEY' },
    @{ Label = 'camel-access-token'; Value = 'O13_CANARY_CAMEL_ACCESS_TOKEN' },
    @{ Label = 'upper-api-key'; Value = 'O13_CANARY_UPPER_API_KEY' },
    @{ Label = 'snake-secret-key'; Value = 'O13_CANARY_SNAKE_SECRET_KEY' }
)

$global:O13FailureDockerCalls = [System.Collections.Generic.List[string]]::new()
$global:O13FailureProject = ''
$global:O13FailureRunId = ''
$global:O13FailureCollectExitCode = 0
$global:O13FailureDownExitCode = 0
$global:O13FailureResourcesPresent = $true
$global:O13FailureDangerousLogs = $false
$global:O13FailureOrphans = $false

function Assert-True {
    param([Parameter(Mandatory)] [bool] $Condition, [Parameter(Mandatory)] [string] $Message)
    if (-not $Condition) { throw $Message }
}

function docker {
    $dockerArgs = @($args | ForEach-Object { "$_" })
    $command = $dockerArgs -join ' '
    $global:O13FailureDockerCalls.Add($command)
    $global:LASTEXITCODE = 0

    if ($dockerArgs[0] -eq 'ps') {
        $hasCanonical = $command -match 'com\.docker\.compose\.project='
        $hasRunId = $command -match 'com\.zxjx\.o13\.run-id='
        $hasCustomProject = $command -match 'com\.zxjx\.o13\.project='
        if ($global:O13FailureOrphans -and -not $global:O13FailureResourcesPresent) {
            if ($hasCanonical -and -not $hasRunId) { return 'container-canonical' }
            if ($hasRunId -and -not $hasCanonical -and -not $hasCustomProject) { return 'container-runid' }
            return
        }
        if ($global:O13FailureResourcesPresent) { return 'container-o13-1' }
        return
    }
    if ($dockerArgs[0] -eq 'inspect') {
        return "$global:O13FailureProject|$global:O13FailureRunId"
    }
    if ($dockerArgs[0] -in @('volume', 'network') -and $dockerArgs[1] -eq 'ls') {
        $kind = $dockerArgs[0]
        $hasCanonical = $command -match 'com\.docker\.compose\.project='
        $hasRunId = $command -match 'com\.zxjx\.o13\.run-id='
        $hasCustomProject = $command -match 'com\.zxjx\.o13\.project='
        if ($global:O13FailureOrphans -and -not $global:O13FailureResourcesPresent) {
            if ($hasCanonical -and -not $hasRunId) { return "$kind-canonical" }
            if ($hasRunId -and -not $hasCanonical -and -not $hasCustomProject) { return "$kind-runid" }
            return
        }
        if ($global:O13FailureResourcesPresent) { return "$kind-o13-1" }
        return
    }
    if ($dockerArgs[0] -eq 'compose') {
        if ($dockerArgs -contains 'down') {
            $global:LASTEXITCODE = $global:O13FailureDownExitCode
            if ($global:O13FailureDownExitCode -eq 0) {
                $global:O13FailureResourcesPresent = $false
                return 'removed exact O13 resources'
            }
            return 'simulated docker down failure'
        }
        if ($dockerArgs -contains 'ps') { return '[{"Name":"server"}]' }
        if ($dockerArgs -contains 'images') { return 'server pinned@sha256:test' }
        if ($dockerArgs -contains 'logs') {
            if ($global:O13FailureDangerousLogs) {
                $output = @(
                    '{"apiKey":"O13_CANARY_JSON_API_KEY"}',
                    '{"password":"O13_CANARY_JSON_PASSWORD"}',
                    'Authorization=Bearer O13_CANARY_AUTH_EQUALS',
                    'Authorization: Bearer O13_CANARY_AUTH_COLON',
                    '{"SecretKey":"O13_CANARY_CAMEL_SECRET_KEY"}',
                    '{"accessToken":"O13_CANARY_CAMEL_ACCESS_TOKEN"}',
                    'APIKEY=O13_CANARY_UPPER_API_KEY',
                    'secret_key: O13_CANARY_SNAKE_SECRET_KEY'
                )
            } else {
                $output = @('bounded safe log')
            }
            $global:LASTEXITCODE = $global:O13FailureCollectExitCode
            return $output
        }
    }
    throw "Unexpected fake docker command: $command"
}

function Reset-FakeDocker {
    param([Parameter(Mandatory)] [string] $RunId)
    $global:O13FailureRunId = $RunId
    $global:O13FailureProject = "zxjx-o13-$RunId"
    $global:O13FailureCollectExitCode = 0
    $global:O13FailureDownExitCode = 0
    $global:O13FailureResourcesPresent = $true
    $global:O13FailureDangerousLogs = $false
    $global:O13FailureOrphans = $false
    $global:O13FailureDockerCalls.Clear()
}

function Assert-ChecksumManifest {
    param([Parameter(Mandatory)] [string] $Directory)
    $manifest = Join-Path $Directory 'SHA256SUMS'
    Assert-True (Test-Path -LiteralPath $manifest -PathType Leaf) 'SHA256SUMS is missing after failure.'
    foreach ($line in Get-Content -LiteralPath $manifest) {
        Assert-True ($line -match '^(?<hash>[0-9A-F]{64})  (?<name>.+)$') "Invalid checksum line: $line"
        $file = Join-Path $Directory $Matches.name
        Assert-True (Test-Path -LiteralPath $file -PathType Leaf) "Missing checksummed evidence: $($Matches.name)"
        Assert-True ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -eq $Matches.hash) `
            "Stale checksum after failure: $($Matches.name)"
    }
}

function Invoke-Case {
    param([Parameter(Mandatory)] [string] $Name, [Parameter(Mandatory)] [scriptblock] $Body)
    try {
        & $Body
        $script:passed++
    }
    catch {
        $script:failures.Add("$Name`: $($_.Exception.Message)")
    }
}

try {
    New-Item -ItemType Directory -Path $tempRoot -Force | Out-Null

    Invoke-Case 'collector-failure-blocks-down' {
        $runId = 'collector-fails-down-succeeds'
        Reset-FakeDocker $runId
        $global:O13FailureCollectExitCode = 23
        $caught = $null
        try { & $runner -Action Down -RunId $runId -EvidenceRoot $tempRoot } catch { $caught = $_.Exception.Message }
        Assert-True ($caught -match 'cleanup blocked') `
            'Down must report that cleanup is blocked by collection failure.'
        Assert-True $global:O13FailureResourcesPresent `
            'Down must preserve the isolated environment when collection fails.'
        Assert-True (@($global:O13FailureDockerCalls | Where-Object {
            $_ -match '(?:^|\s)down(?:\s|$)'
        }).Count -eq 0) `
            'Exact Compose down must not run after collection failure.'
        $directory = Join-Path $tempRoot $runId
        Assert-True (Test-Path -LiteralPath (Join-Path $directory 'cleanup-collection-error.txt')) `
            'Collection failure was not persisted by Down.'
        Assert-ChecksumManifest $directory
    }

    Invoke-Case 'collector-failure-prevents-down-attempt' {
        $runId = 'collector-and-down-fail'
        Reset-FakeDocker $runId
        $global:O13FailureCollectExitCode = 23
        $global:O13FailureDownExitCode = 41
        $caught = $null
        try { & $runner -Action Down -RunId $runId -EvidenceRoot $tempRoot } catch { $caught = $_.Exception.Message }
        Assert-True ($caught -match 'cleanup blocked.*23') `
            'Collection failure must have stable priority before destruction.'
        Assert-True $global:O13FailureResourcesPresent `
            'Resources must remain available for audit after collection failure.'
        Assert-True (@($global:O13FailureDockerCalls | Where-Object {
            $_ -match '(?:^|\s)down(?:\s|$)'
        }).Count -eq 0) `
            'Docker down must not be attempted after collection failure.'
        $directory = Join-Path $tempRoot $runId
        Assert-True (-not (Test-Path -LiteralPath (Join-Path $directory 'cleanup-down-error.txt'))) `
            'A skipped Docker down must not create false down-failure evidence.'
        Assert-True (Test-Path -LiteralPath (Join-Path $directory 'cleanup-collection-error.txt')) `
            'Collection failure was lost when Docker down also failed.'
        Assert-ChecksumManifest $directory
    }

    Invoke-Case 'dangerous-log-sample' {
        $runId = 'dangerous-log-sample'
        Reset-FakeDocker $runId
        $global:O13FailureDangerousLogs = $true
        & $runner -Action Down -RunId $runId -EvidenceRoot $tempRoot
        $directory = Join-Path $tempRoot $runId
        $text = @(Get-ChildItem -LiteralPath $directory -File | ForEach-Object {
            Get-Content -LiteralPath $_.FullName -Raw
        }) -join "`n"
        foreach ($sample in $dangerousSamples) {
            Assert-True ($text -notmatch [regex]::Escape($sample.Value)) `
                "Dangerous sample reached evidence: $($sample.Label)"
        }
        Assert-True ($text -match '\[REDACTED\]') 'Dangerous log values were not redacted.'
        $logCalls = @($global:O13FailureDockerCalls | Where-Object { $_ -match 'compose.*logs' })
        Assert-True ($logCalls.Count -eq 2) 'Expected two bounded log collection calls.'
        Assert-True ((@($logCalls | Where-Object { $_ -match '--since\s+\S+.*--tail\s+\d+' })).Count -eq 2) `
            'Every log collection call must have --since and --tail bounds.'
        Assert-ChecksumManifest $directory
    }

    Invoke-Case 'canonical-runid-orphans' {
        $runId = 'canonical-runid-orphans'
        Reset-FakeDocker $runId
        $global:O13FailureOrphans = $true
        $caught = $null
        try { & $runner -Action Down -RunId $runId -EvidenceRoot $tempRoot } catch { $caught = $_.Exception.Message }
        Assert-True ($caught -match 'containers=2 volumes=2 networks=2') `
            'Cleanup must detect the union of canonical and run-id labelled orphans.'
        $directory = Join-Path $tempRoot $runId
        $absence = Get-Content -LiteralPath (Join-Path $directory 'cleanup-absence.json') -Raw | ConvertFrom-Json
        Assert-True ($absence.containerCount -eq 2 -and $absence.volumeCount -eq 2 -and
            $absence.networkCount -eq 2) 'Absence evidence must retain orphan counts.'
        Assert-ChecksumManifest $directory
    }

    Invoke-Case 'evidence-write-conflict' {
        $runId = 'evidence-write-conflict'
        Reset-FakeDocker $runId
        $global:O13FailureCollectExitCode = 29
        $directory = Join-Path $tempRoot $runId
        New-Item -ItemType Directory -Path (Join-Path $directory 'compose-logs.txt') -Force | Out-Null
        $caught = $null
        try { & $collector -RunId $runId -ProjectName $global:O13FailureProject -EvidenceRoot $tempRoot } catch {
            $caught = $_.Exception.Message
        }
        Assert-True ($caught -match '^Evidence write failed.*docker exit=29') `
            'Evidence write failure must have stable priority while retaining the Docker error.'
        Assert-True (Test-Path -LiteralPath (Join-Path $directory 'collection-error.txt')) `
            'Collector failure log is missing after evidence write failure.'
        Assert-ChecksumManifest $directory
    }

    if ($failures.Count -gt 0) {
        $failures | ForEach-Object { Write-Error $_ -ErrorAction Continue }
        throw "Environment failure-mode tests failed: $($failures.Count) of $($passed + $failures.Count) cases failed."
    }
    Write-Host "Environment failure-mode tests passed: $passed cases."
}
finally {
    Remove-Item -LiteralPath $tempRoot -Recurse -Force -ErrorAction SilentlyContinue
    Remove-Variable -Scope Global -Name O13FailureDockerCalls, O13FailureProject, O13FailureRunId, `
        O13FailureCollectExitCode, O13FailureDownExitCode, O13FailureResourcesPresent, `
        O13FailureDangerousLogs, O13FailureOrphans -ErrorAction SilentlyContinue
}
