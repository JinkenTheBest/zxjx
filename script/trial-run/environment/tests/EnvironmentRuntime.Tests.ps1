[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$environmentRoot = Split-Path -Parent $PSScriptRoot
$runner = Join-Path $environmentRoot 'Invoke-O13Environment.ps1'
$collector = Join-Path $environmentRoot 'Collect-O13Evidence.ps1'
$fileStorageInitializer = Join-Path $environmentRoot 'sql/04-o13-file-storage.sql'
$composePath = Join-Path $environmentRoot 'compose.yaml'
$tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) (
    'zxjx-o13-environment-' + [guid]::NewGuid().ToString('N'))
$global:O13TestResourcesPresent = $true
$global:O13TestExpectedRunId = ''
$global:O13TestExpectedProject = ''
$global:O13TestDockerCalls = [System.Collections.Generic.List[string]]::new()
$global:O13TestDangerousLogs = $false

function Assert-True {
    param([Parameter(Mandatory)] [bool] $Condition, [Parameter(Mandatory)] [string] $Message)
    if (-not $Condition) { throw $Message }
}

function docker {
    $dockerArgs = @($args | ForEach-Object { "$_" })
    $command = $dockerArgs -join ' '
    $global:O13TestDockerCalls.Add($command)
    $global:LASTEXITCODE = 0

    if ($dockerArgs[0] -eq 'image' -and $dockerArgs[1] -eq 'inspect') { return }
    if ($dockerArgs[0] -eq 'inspect') {
        return "$global:O13TestExpectedProject|$global:O13TestExpectedRunId"
    }
    if ($dockerArgs[0] -eq 'ps') {
        if ($global:O13TestResourcesPresent) { return 'container-o13-1' }
        return
    }
    if ($dockerArgs[0] -eq 'volume' -and $dockerArgs[1] -eq 'ls') {
        if ($global:O13TestResourcesPresent) { return 'volume-o13-1' }
        return
    }
    if ($dockerArgs[0] -eq 'network' -and $dockerArgs[1] -eq 'ls') {
        if ($global:O13TestResourcesPresent) { return 'network-o13-1' }
        return
    }
    if ($dockerArgs[0] -eq 'compose') {
        if ($dockerArgs -contains 'down') {
            $global:O13TestResourcesPresent = $false
            return 'removed exact O13 project resources'
        }
        if ($dockerArgs -contains 'config') { return 'compose config valid' }
        if ($dockerArgs -contains 'ps') { return '[{"Name":"server"}]' }
        if ($dockerArgs -contains 'images') { return 'server pinned@sha256:test' }
        if ($dockerArgs -contains 'logs') {
            if ($global:O13TestDangerousLogs) {
                return @(
                    '{"ApiKey":"O13_RUNTIME_JSON_API_KEY"}',
                    '{"PASSWORD":"O13_RUNTIME_JSON_PASSWORD"}',
                    'Authorization=Bearer O13_RUNTIME_AUTH_EQUALS',
                    'authorization: bearer O13_RUNTIME_AUTH_COLON',
                    '{"secretKey":"O13_RUNTIME_CAMEL_SECRET_KEY"}',
                    'accessToken=O13_RUNTIME_ACCESS_TOKEN'
                )
            }
            return 'bounded sanitized logs'
        }
    }
    throw "Unexpected fake docker command: $command"
}

function Assert-ChecksumManifest {
    param([Parameter(Mandatory)] [string] $EvidenceDirectory)

    $checksumPath = Join-Path $EvidenceDirectory 'SHA256SUMS'
    Assert-True (Test-Path -LiteralPath $checksumPath -PathType Leaf) 'SHA256SUMS is missing.'
    $entries = @{}
    foreach ($line in Get-Content -LiteralPath $checksumPath) {
        Assert-True ($line -match '^(?<hash>[0-9A-F]{64})  (?<name>.+)$') `
            "Invalid SHA256SUMS line: $line"
        Assert-True ($Matches.name -ne 'SHA256SUMS') 'SHA256SUMS must not hash itself.'
        Assert-True ($Matches.name -notmatch '\.tmp(?:-|$)') 'Temporary files must not enter SHA256SUMS.'
        $entries[$Matches.name] = $Matches.hash
    }
    $expectedFiles = @(Get-ChildItem -LiteralPath $EvidenceDirectory -File | Where-Object {
        $_.Name -ne 'SHA256SUMS' -and $_.Name -notmatch '\.tmp(?:-|$)'
    })
    Assert-True ($entries.Count -eq $expectedFiles.Count) 'SHA256SUMS does not cover every evidence file.'
    foreach ($file in $expectedFiles) {
        Assert-True ($entries.ContainsKey($file.Name)) "Missing checksum for $($file.Name)."
        Assert-True ((Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash -eq
            $entries[$file.Name]) "Checksum mismatch for $($file.Name)."
    }
}

try {
    New-Item -ItemType Directory -Path $tempRoot -Force | Out-Null

    Assert-True (Test-Path -LiteralPath $fileStorageInitializer -PathType Leaf) `
        'Runtime requires the isolated file-storage initializer.'
    $composeText = Get-Content -LiteralPath $composePath -Raw
    Assert-True ($composeText -match '04-o13-file-storage\.sql') `
        'Runtime must mount the isolated file-storage initializer after the shared seed.'
    Assert-True ($composeText -notmatch '--yudao\.project\.ai\.qwen\.(?:api-key|embedding-endpoint|chat-endpoint)') `
        'Runtime base command must not override Qwen configtree properties.'

    $global:O13TestExpectedRunId = 'stale-exit-20260730'
    $global:O13TestExpectedProject = "zxjx-o13-$global:O13TestExpectedRunId"
    & cmd.exe /d /c exit 37
    Assert-True ($LASTEXITCODE -eq 37) 'Native failure precondition was not established.'
    & $runner -Action Validate -RunId $global:O13TestExpectedRunId | Out-Null
    Assert-True (@($global:O13TestDockerCalls | Where-Object {
        $_ -match 'compose.*config --quiet'
    }).Count -eq 1) 'Runner did not reach Compose validation after the successful scanner.'

    $global:O13TestExpectedRunId = 'repeat-collect-20260730'
    $global:O13TestExpectedProject = "zxjx-o13-$global:O13TestExpectedRunId"
    $global:O13TestResourcesPresent = $true
    & $collector -RunId $global:O13TestExpectedRunId -ProjectName $global:O13TestExpectedProject `
        -EvidenceRoot $tempRoot
    $evidenceDirectory = Join-Path $tempRoot $global:O13TestExpectedRunId
    Assert-ChecksumManifest $evidenceDirectory
    & $collector -RunId $global:O13TestExpectedRunId -ProjectName $global:O13TestExpectedProject `
        -EvidenceRoot $tempRoot
    Assert-ChecksumManifest $evidenceDirectory

    $global:O13TestExpectedRunId = 'cleanup-absence-20260730'
    $global:O13TestExpectedProject = "zxjx-o13-$global:O13TestExpectedRunId"
    $global:O13TestResourcesPresent = $true
    $global:O13TestDockerCalls.Clear()
    & $runner -Action Down -RunId $global:O13TestExpectedRunId -EvidenceRoot $tempRoot
    $cleanupDirectory = Join-Path $tempRoot $global:O13TestExpectedRunId
    Assert-True (Test-Path -LiteralPath (Join-Path $cleanupDirectory 'cleanup-down.txt')) `
        'Down output was not persisted.'
    $absencePath = Join-Path $cleanupDirectory 'cleanup-absence.json'
    Assert-True (Test-Path -LiteralPath $absencePath -PathType Leaf) `
        'Cleanup absence evidence was not persisted.'
    $absence = Get-Content -LiteralPath $absencePath -Raw | ConvertFrom-Json
    Assert-True ($absence.runId -eq $global:O13TestExpectedRunId -and
        $absence.composeProject -eq $global:O13TestExpectedProject) 'Cleanup identity evidence is incorrect.'
    Assert-True ($absence.containerCount -eq 0 -and $absence.volumeCount -eq 0 -and
        $absence.networkCount -eq 0) 'Cleanup absence counts must all be zero.'
    foreach ($resourceCommand in @('ps', 'volume ls', 'network ls')) {
        Assert-True (@($global:O13TestDockerCalls | Where-Object {
            $_ -match "$resourceCommand.*com\.docker\.compose\.project=" -and
            $_ -notmatch 'com\.zxjx\.o13\.run-id='
        }).Count -ge 1) "Cleanup must query $resourceCommand by canonical Compose project alone."
        Assert-True (@($global:O13TestDockerCalls | Where-Object {
            $_ -match "$resourceCommand.*com\.zxjx\.o13\.run-id=" -and
            $_ -notmatch 'com\.docker\.compose\.project=' -and
            $_ -notmatch 'com\.zxjx\.o13\.project='
        }).Count -eq 1) "Cleanup must query $resourceCommand by run-id alone."
    }
    Assert-ChecksumManifest $cleanupDirectory

    $repoSecretError = $null
    try {
        & $runner -Action Parameters -RunId 'repo-secret-20260730' -EnableQwen `
            -QwenSecretFile (Join-Path $environmentRoot 'compose.qwen.yaml') | Out-Null
    }
    catch {
        $repoSecretError = $_.Exception.Message
    }
    Assert-True ($repoSecretError -match 'outside the repository') `
        'Qwen secret files inside the repository must be rejected.'

    $secretCanary = 'O13_RUNTIME_SECRET_CANARY_DO_NOT_EMIT'
    $secretPath = Join-Path $tempRoot 'qwen-secret.txt'
    Set-Content -LiteralPath $secretPath -Value $secretCanary -Encoding ascii
    $global:O13TestExpectedRunId = 'secret-boundary-20260730'
    $global:O13TestExpectedProject = "zxjx-o13-$global:O13TestExpectedRunId"
    $global:O13TestResourcesPresent = $true
    $global:O13TestDangerousLogs = $true
    $env:QWEN_SECRET_FILE = $secretPath
    $parameters = & $runner -Action Parameters -RunId $global:O13TestExpectedRunId `
        -EnableQwen -QwenSecretFile $secretPath
    Assert-True (($parameters -join "`n") -notmatch [regex]::Escape($secretCanary)) `
        'Runtime parameters must never contain secret file contents.'
    & $collector -RunId $global:O13TestExpectedRunId -ProjectName $global:O13TestExpectedProject `
        -EnableQwen -EvidenceRoot $tempRoot
    $secretEvidenceDirectory = Join-Path $tempRoot $global:O13TestExpectedRunId
    $evidenceText = @(Get-ChildItem -LiteralPath $secretEvidenceDirectory -File | ForEach-Object {
        Get-Content -LiteralPath $_.FullName -Raw
    }) -join "`n"
    $runtimeCanaries = @(
        @{ Label = 'secret-file'; Value = $secretCanary },
        @{ Label = 'json-api-key'; Value = 'O13_RUNTIME_JSON_API_KEY' },
        @{ Label = 'json-password'; Value = 'O13_RUNTIME_JSON_PASSWORD' },
        @{ Label = 'authorization-equals'; Value = 'O13_RUNTIME_AUTH_EQUALS' },
        @{ Label = 'authorization-colon'; Value = 'O13_RUNTIME_AUTH_COLON' },
        @{ Label = 'camel-secret-key'; Value = 'O13_RUNTIME_CAMEL_SECRET_KEY' },
        @{ Label = 'camel-access-token'; Value = 'O13_RUNTIME_ACCESS_TOKEN' }
    )
    foreach ($sample in $runtimeCanaries) {
        Assert-True ($evidenceText -notmatch [regex]::Escape($sample.Value)) `
            "Collected evidence contains dangerous sample: $($sample.Label)"
    }
    Assert-True ((@($global:O13TestDockerCalls) -join "`n") -notmatch [regex]::Escape($secretCanary)) `
        'Docker command arguments must never contain secret file contents.'

    Write-Host 'Environment runtime tests passed: 7 checks.'
}
finally {
    Remove-Item Env:QWEN_SECRET_FILE -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $tempRoot -Recurse -Force -ErrorAction SilentlyContinue
    Remove-Variable -Scope Global -Name O13TestResourcesPresent, O13TestExpectedRunId, `
        O13TestExpectedProject, O13TestDockerCalls, O13TestDangerousLogs -ErrorAction SilentlyContinue
}
