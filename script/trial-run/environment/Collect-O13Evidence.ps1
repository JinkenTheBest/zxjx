[CmdletBinding()]
param(
    [Parameter(Mandatory)] [ValidatePattern('^[a-z0-9][a-z0-9-]{5,40}$')] [string] $RunId,
    [Parameter(Mandatory)] [ValidatePattern('^zxjx-o13-[a-z0-9][a-z0-9-]{5,40}$')] [string] $ProjectName,
    [Parameter()] [switch] $EnableQwen,
    [Parameter()] [string] $EvidenceRoot = (Join-Path $PSScriptRoot 'evidence'),
    [Parameter()] [ValidatePattern('^[1-9][0-9]*[smh]$')] [string] $LogSince = '30m',
    [Parameter()] [ValidateRange(1, 10000)] [int] $LogTail = 2000
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'EvidenceRedaction.ps1')
$expectedProject = "zxjx-o13-$RunId"
if ($ProjectName -ne $expectedProject -or $ProjectName -eq 'zxjx-o12-m2') {
    throw "Refusing evidence collection for unexpected Compose project '$ProjectName'."
}

$composeFiles = @('-f', (Join-Path $PSScriptRoot 'compose.yaml'))
if ($EnableQwen) {
    $composeFiles += @('-f', (Join-Path $PSScriptRoot 'compose.qwen.yaml'))
}
$composeArgs = @('compose', '--project-name', $ProjectName) + $composeFiles
$evidenceDirectory = Join-Path $EvidenceRoot $RunId
New-Item -ItemType Directory -Path $evidenceDirectory -Force | Out-Null

function Update-ChecksumManifest {
    $checksumPath = Join-Path $evidenceDirectory 'SHA256SUMS'
    $temporaryPath = "$checksumPath.tmp-$PID-$([guid]::NewGuid().ToString('N'))"
    try {
        Get-ChildItem -LiteralPath $evidenceDirectory -File | Where-Object {
            $_.Name -ne 'SHA256SUMS' -and $_.Name -notmatch '\.tmp(?:-|$)'
        } | Get-FileHash -Algorithm SHA256 |
            Sort-Object Path |
            ForEach-Object { "$($_.Hash)  $([System.IO.Path]::GetFileName($_.Path))" } |
            Set-Content -LiteralPath $temporaryPath -Encoding ascii
        [System.IO.File]::Move($temporaryPath, $checksumPath, $true)
    }
    finally {
        Remove-Item -LiteralPath $temporaryPath -Force -ErrorAction SilentlyContinue
    }
}

function Write-EvidenceText {
    param(
        [Parameter(Mandatory)] [string] $OutputFile,
        [Parameter()] [AllowNull()] [object[]] $Content
    )

    $protected = @(Protect-O13SensitiveText $Content)
    Assert-NoO13SensitiveLiteral -Lines $protected -OutputFile $OutputFile
    try {
        $protected | Set-Content -LiteralPath (Join-Path $evidenceDirectory $OutputFile) -Encoding utf8NoBOM
    }
    catch {
        throw "Evidence write failed for $OutputFile`: $($_.Exception.Message)"
    }
}

function Invoke-Capture {
    param([Parameter(Mandatory)] [string] $OutputFile, [Parameter(Mandatory)] [string[]] $Arguments)
    $output = & docker @Arguments 2>&1
    $exitCode = $LASTEXITCODE
    try {
        Write-EvidenceText -OutputFile $OutputFile -Content $output
    }
    catch {
        $writeError = $_.Exception.Message
        if ($exitCode -ne 0) {
            throw "$writeError; docker exit=$exitCode"
        }
        throw
    }
    if ($exitCode -ne 0) {
        throw "Docker evidence command failed for $OutputFile with docker exit=$exitCode."
    }
}

$collectionError = $null
try {
    $containerIds = @(& docker ps -a --filter "label=com.docker.compose.project=$ProjectName" --format '{{.ID}}')
    if ($LASTEXITCODE -ne 0 -or $containerIds.Count -eq 0) {
        throw "No containers found for exact Compose project '$ProjectName'."
    }
    foreach ($containerId in $containerIds) {
        $labels = & docker inspect --format '{{ index .Config.Labels "com.docker.compose.project" }}|{{ index .Config.Labels "com.zxjx.o13.run-id" }}' $containerId
        if ($LASTEXITCODE -ne 0 -or $labels.Trim() -ne "$ProjectName|$RunId") {
            throw "Container label mismatch in Compose project '$ProjectName'."
        }
    }

    Invoke-Capture 'compose-ps.json' ($composeArgs + @('ps', '--all', '--format', 'json'))
    Invoke-Capture 'compose-images.txt' ($composeArgs + @('images'))
    Invoke-Capture 'compose-logs.txt' ($composeArgs + @(
        'logs', '--no-color', '--timestamps', '--since', $LogSince, '--tail', "$LogTail"))
    Invoke-Capture 'schema-verifier-logs.txt' ($composeArgs + @(
        'logs', '--no-color', '--timestamps', '--since', $LogSince, '--tail', "$LogTail",
        'mysql-schema-verifier', 'pgvector-schema-verifier'))

    $manifest = [ordered]@{
        runId = $RunId
        composeProject = $ProjectName
        collectedAtUtc = [DateTime]::UtcNow.ToString('o')
        qwenOverrideEnabled = [bool] $EnableQwen
        logSince = $LogSince
        logTail = $LogTail
        containerCount = $containerIds.Count
    }
    Write-EvidenceText -OutputFile 'manifest.json' -Content ($manifest | ConvertTo-Json)
    Write-EvidenceText -OutputFile 'COMPLETE' -Content 'evidence-collected-before-cleanup'
}
catch {
    $collectionError = $_.Exception.Message
    Remove-Item -LiteralPath (Join-Path $evidenceDirectory 'COMPLETE') -Force -ErrorAction SilentlyContinue
    try {
        Write-EvidenceText -OutputFile 'collection-error.txt' -Content $collectionError
    }
    catch {
        $collectionError = "$($_.Exception.Message); original collection error: $collectionError"
    }
}
finally {
    try {
        Update-ChecksumManifest
    }
    catch {
        $checksumError = "Evidence write failed for SHA256SUMS: $($_.Exception.Message)"
        if ($collectionError) {
            $collectionError = "$checksumError; original collection error: $collectionError"
        } else {
            $collectionError = $checksumError
        }
    }
}

if ($collectionError) {
    throw $collectionError
}
Write-Host "Evidence collected: $evidenceDirectory"
