[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$environmentRoot = Split-Path -Parent $PSScriptRoot
$composePath = Join-Path $environmentRoot 'compose.yaml'
$runner = Join-Path $environmentRoot 'Invoke-O13Environment.ps1'
$runId = 'env001-' + [DateTime]::UtcNow.ToString('yyyyMMddHHmmss')
$projectName = "zxjx-o13-$runId"
$evidenceRoot = Join-Path ([System.IO.Path]::GetTempPath()) (
    'zxjx-o13-runtime-port-' + [guid]::NewGuid().ToString('N'))
$upAttempted = $false
$started = $false

function Get-LabelValues {
    param(
        [Parameter(Mandatory)] [string[]] $Arguments
    )

    $values = @(& docker @Arguments 2>&1)
    if ($LASTEXITCODE -ne 0) {
        throw "Docker resource query failed: docker $($Arguments -join ' ')"
    }
    return @($values | Where-Object { -not [string]::IsNullOrWhiteSpace("$_") })
}

function Assert-NoO13Conflict {
    $containers = Get-LabelValues @('ps', '-a', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.ID}}')
    $containers += Get-LabelValues @('ps', '-a', '--filter',
        "label=com.zxjx.o13.run-id=$runId", '--format', '{{.ID}}')
    $portUsers = Get-LabelValues @('ps', '-a', '--filter', 'publish=49080',
        '--format', '{{.ID}}')
    $volumes = Get-LabelValues @('volume', 'ls', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.Name}}')
    $volumes += Get-LabelValues @('volume', 'ls', '--filter',
        "label=com.zxjx.o13.run-id=$runId", '--format', '{{.Name}}')
    $networks = Get-LabelValues @('network', 'ls', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.Name}}')
    $networks += Get-LabelValues @('network', 'ls', '--filter',
        "label=com.zxjx.o13.run-id=$runId", '--format', '{{.Name}}')
    if (@($containers | Sort-Object -Unique).Count -ne 0 -or
        $portUsers.Count -ne 0 -or
        @($volumes | Sort-Object -Unique).Count -ne 0 -or
        @($networks | Sort-Object -Unique).Count -ne 0) {
        throw "Preflight conflict: project/run-id/49080 is already in use."
    }
}

function Get-ServerContainerId {
    $containerId = @(& docker compose --project-name $projectName -f $composePath ps -q server 2>&1)
    if ($LASTEXITCODE -ne 0 -or $containerId.Count -ne 1 -or
        [string]::IsNullOrWhiteSpace("$containerId")) {
        throw 'O13 server container was not discoverable after startup.'
    }
    return "$containerId".Trim()
}

function Get-GatewayContainerId {
    $containerId = @(& docker compose --project-name $projectName -f $composePath ps -q gateway 2>&1)
    if ($LASTEXITCODE -ne 0 -or $containerId.Count -ne 1 -or
        [string]::IsNullOrWhiteSpace("$containerId")) {
        throw 'O13 gateway container was not discoverable after startup.'
    }
    return "$containerId".Trim()
}

function Get-ResidualCounts {
    $containers = Get-LabelValues @('ps', '-a', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.ID}}')
    $containers += Get-LabelValues @('ps', '-a', '--filter',
        "label=com.zxjx.o13.run-id=$runId", '--format', '{{.ID}}')
    $volumes = Get-LabelValues @('volume', 'ls', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.Name}}')
    $volumes += Get-LabelValues @('volume', 'ls', '--filter',
        "label=com.zxjx.o13.run-id=$runId", '--format', '{{.Name}}')
    $networks = Get-LabelValues @('network', 'ls', '--filter',
        "label=com.docker.compose.project=$projectName", '--format', '{{.Name}}')
    $networks += Get-LabelValues @('network', 'ls', '--filter',
        "label=com.zxjx.o13.run-id=$runId", '--format', '{{.Name}}')
    return [ordered]@{
        containers = @($containers | Sort-Object -Unique).Count
        volumes = @($volumes | Sort-Object -Unique).Count
        networks = @($networks | Sort-Object -Unique).Count
    }
}

function Assert-Clean {
    $counts = Get-ResidualCounts
    if ($counts.containers -ne 0 -or $counts.volumes -ne 0 -or $counts.networks -ne 0) {
        throw "O13 cleanup incomplete: containers=$($counts.containers) volumes=$($counts.volumes) networks=$($counts.networks)."
    }
}

function Get-HostResponse {
    param([Parameter(Mandatory)] [string] $Path)

    return Invoke-WebRequest -UseBasicParsing -Uri "http://127.0.0.1:49080$Path" -TimeoutSec 15
}

function Get-ResponseText {
    param([Parameter(Mandatory)] [object] $Response)

    if ($Response.Content -is [byte[]]) {
        return [System.Text.Encoding]::UTF8.GetString($Response.Content)
    }
    return "$($Response.Content)"
}

function Assert-FrontendSurface {
    param(
        [Parameter(Mandatory)] [string] $Path,
        [Parameter(Mandatory)] [string] $DeepPath,
        [Parameter(Mandatory)] [string] $Marker,
        [Parameter(Mandatory)] [string] $Name
    )

    $index = Get-HostResponse -Path $Path
    $indexText = Get-ResponseText -Response $index
    $indexType = "$($index.Headers['Content-Type'])"
    if ($index.StatusCode -ne 200 -or $indexType -notmatch '(?i)text/html' -or $indexText -notmatch [regex]::Escape($Marker)) {
        throw "$Name entry was not the expected HTML application: status=$($index.StatusCode) type=$indexType body=$indexText"
    }

    $deep = Get-HostResponse -Path $DeepPath
    $deepText = Get-ResponseText -Response $deep
    $deepType = "$($deep.Headers['Content-Type'])"
    if ($deep.StatusCode -ne 200 -or $deepType -notmatch '(?i)text/html' -or $deepText -notmatch [regex]::Escape($Marker)) {
        throw "$Name deep route did not history-fallback to its application: status=$($deep.StatusCode) type=$deepType body=$deepText"
    }

    $scriptMatch = [regex]::Match($indexText, '(?i)<script[^>]+src=["'']([^"'']+\.js(?:\?[^"'']*)?)["'']')
    $styleMatch = [regex]::Match($indexText, '(?i)<link[^>]+href=["'']([^"'']+\.css(?:\?[^"'']*)?)["'']')
    if (-not $scriptMatch.Success -or -not $styleMatch.Success) {
        throw "$Name entry did not expose both a JavaScript and CSS asset: body=$indexText"
    }

    foreach ($asset in @(@{ Path = $scriptMatch.Groups[1].Value; Mime = 'javascript|ecmascript'; Kind = 'JavaScript' },
            @{ Path = $styleMatch.Groups[1].Value; Mime = 'text/css'; Kind = 'CSS' })) {
        $assetPath = $asset.Path
        if ($assetPath -notmatch '^/') {
            $assetPath = (Split-Path -Parent $Path).TrimEnd('/') + '/' + $assetPath
        }
        $assetResponse = Get-HostResponse -Path $assetPath
        $assetType = "$($assetResponse.Headers['Content-Type'])"
        if ($assetResponse.StatusCode -ne 200 -or $assetType -notmatch "(?i)$($asset.Mime)") {
            throw "$Name $($asset.Kind) asset was not reachable with a reasonable MIME type: path=$assetPath status=$($assetResponse.StatusCode) type=$assetType"
        }
    }
}

function Assert-UpFailureCleaned {
    $counts = Get-ResidualCounts
    if ($counts.containers -eq 0 -and $counts.volumes -eq 0 -and $counts.networks -eq 0) {
        return
    }

    $env:O13_RUN_ID = $runId
    $env:COMPOSE_PROJECT_NAME = $projectName
    $cleanupSecret = [guid]::NewGuid().ToString('N')
    $env:O13_MYSQL_ROOT_PASSWORD = $cleanupSecret
    $env:O13_PGVECTOR_PASSWORD = $cleanupSecret
    & docker compose --project-name $projectName -f $composePath down --volumes
    $downExitCode = $LASTEXITCODE
    Assert-Clean
    if ($downExitCode -ne 0) {
        throw 'Exact O13 fallback cleanup returned a non-zero exit code.'
    }
    throw "O13 Up failed without cleaning resources: containers=$($counts.containers) volumes=$($counts.volumes) networks=$($counts.networks)."
}

try {
    Assert-NoO13Conflict
    $upAttempted = $true
    & $runner -Action Up -RunId $runId -EvidenceRoot $evidenceRoot
    if ($LASTEXITCODE -ne 0) { throw 'O13 Up returned a non-zero exit code.' }
    $started = $true

    $serverId = Get-ServerContainerId
    $health = (& docker inspect --format '{{.State.Health.Status}}' $serverId 2>&1).Trim()
    if ($LASTEXITCODE -ne 0 -or $health -ne 'healthy') {
        throw "Container health is not healthy: '$health'."
    }

    $gatewayId = Get-GatewayContainerId
    $gatewayHealth = (& docker inspect --format '{{.State.Health.Status}}' $gatewayId 2>&1).Trim()
    if ($LASTEXITCODE -ne 0 -or $gatewayHealth -ne 'healthy') {
        throw "Gateway health is not healthy: '$gatewayHealth'."
    }

    $serverPublished = (& docker inspect --format '{{json .NetworkSettings.Ports}}' $serverId 2>&1).Trim()
    if ($LASTEXITCODE -ne 0 -or $serverPublished -match '49080|HostPort') {
        throw "Server must not publish a host port: $serverPublished"
    }

    $gatewayPublished = (& docker inspect --format '{{json .NetworkSettings.Ports}}' $gatewayId 2>&1).Trim()
    if ($LASTEXITCODE -ne 0 -or $gatewayPublished -notmatch '"80/tcp"\s*:\s*\[\s*\{[^}]*"HostIp"\s*:\s*"127\.0\.0\.1"[^}]*"HostPort"\s*:\s*"49080"') {
        throw "Gateway did not report the expected published port: $gatewayPublished"
    }

    $response = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:49080/actuator/health'
    $responseContent = if ($response.Content -is [byte[]]) {
        [System.Text.Encoding]::UTF8.GetString($response.Content)
    }
    else {
        "$($response.Content)"
    }
    if ($response.StatusCode -ne 200 -or $responseContent -notmatch '"status"\s*:\s*"UP"') {
        throw "Host health was not HTTP 200/UP: status=$($response.StatusCode) body=$responseContent."
    }

    Assert-FrontendSurface -Path '/admin/' -DeepPath '/admin/project/base' `
        -Marker '智造项目审批平台' -Name 'PC'
    Assert-FrontendSurface -Path '/m/' -DeepPath '/m/report' `
        -Marker '项目现场 H5' -Name 'H5'

    $apiResponse = Get-HostResponse -Path '/admin-api/does-not-exist'
    $apiText = Get-ResponseText -Response $apiResponse
    $apiType = "$($apiResponse.Headers['Content-Type'])"
    if ($apiType -notmatch '(?i)application/json' -or $apiText -notmatch '"code"') {
        throw "Admin API was swallowed by static routing: status=$($apiResponse.StatusCode) type=$apiType body=$apiText"
    }

    Write-Host "Runtime frontend gateway passed: run-id=$runId host=200 pc=/admin/ h5=/m/ api=/admin-api server=internal-only gateway=127.0.0.1:49080->80"
}
catch {
    $failure = $_.Exception.Message
    if ($started) {
        throw "Runtime port binding failed after Up reported success: $failure"
    }
    throw "Runtime port binding failed closed: $failure"
}
finally {
    if ($started) {
        & $runner -Action Down -RunId $runId -EvidenceRoot $evidenceRoot
        if ($LASTEXITCODE -ne 0) { throw 'O13 Down returned a non-zero exit code.' }
    }
    elseif ($upAttempted) {
        Assert-UpFailureCleaned
    }
    Assert-Clean
    Remove-Item -LiteralPath $evidenceRoot -Recurse -Force -ErrorAction SilentlyContinue
}
