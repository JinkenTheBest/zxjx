[CmdletBinding()]
param(
    [Parameter()] [ValidateSet('Parameters', 'Validate', 'Up', 'Collect', 'Down')] [string] $Action = 'Validate',
    [Parameter()] [ValidatePattern('^[a-z0-9][a-z0-9-]{5,40}$')] [string] $RunId,
    [Parameter()] [ValidateSet('normal-10', 'peak-20', 'peak-50', 'peak-100')] [string] $LoadProfile = 'normal-10',
    [Parameter()] [switch] $EnableQwen,
    [Parameter()] [string] $QwenSecretFile,
    [Parameter()] [string] $EvidenceRoot = (Join-Path $PSScriptRoot 'evidence')
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'EvidenceRedaction.ps1')
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$configSecurityTest = Join-Path $repoRoot 'script/docker/tests/verify-application-config-security.Tests.ps1'
$scanner = Join-Path $PSScriptRoot 'Test-SensitiveLiterals.ps1'
$collector = Join-Path $PSScriptRoot 'Collect-O13Evidence.ps1'

if (-not $RunId) {
    $randomBytes = [byte[]]::new(4)
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($randomBytes) } finally { $rng.Dispose() }
    $RunId = ([DateTime]::UtcNow.ToString('yyyyMMddHHmmss') + '-' + [Convert]::ToHexString($randomBytes).ToLowerInvariant())
}

$projectName = "zxjx-o13-$RunId"
if ($projectName -eq 'zxjx-o12-m2' -or $projectName -notmatch '^zxjx-o13-[a-z0-9][a-z0-9-]{5,40}$') {
    throw "Unsafe Compose project name '$projectName'."
}

$loadProfiles = @{
    'normal-10' = @{ TargetVus = 10; Duration = '10m'; CanaryVus = 7 }
    'peak-20' = @{ TargetVus = 20; Duration = '2m'; CanaryVus = 7 }
    'peak-50' = @{ TargetVus = 50; Duration = '5m'; CanaryVus = 7 }
    'peak-100' = @{ TargetVus = 100; Duration = '10m'; CanaryVus = 7 }
}
$selectedLoadProfile = $loadProfiles[$LoadProfile]
$approvedBaseUrl = 'http://127.0.0.1:49080/admin-api'
$EvidenceRoot = [System.IO.Path]::GetFullPath($EvidenceRoot)
$WebRoot = Join-Path ([System.IO.Path]::GetTempPath()) "zxjx-o13-web-$RunId"
$env:O13_WEB_ROOT = $WebRoot

function New-RandomSecret {
    $bytes = [byte[]]::new(24)
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
    return [Convert]::ToBase64String($bytes)
}

$env:O13_RUN_ID = $RunId
$env:COMPOSE_PROJECT_NAME = $projectName
$env:O13_MYSQL_ROOT_PASSWORD = New-RandomSecret
$env:O13_PGVECTOR_PASSWORD = New-RandomSecret
$composeFiles = @('-f', (Join-Path $PSScriptRoot 'compose.yaml'))
$qwenCleanupArguments = ''
if ($EnableQwen) {
    if (-not $QwenSecretFile -or -not (Test-Path -LiteralPath $QwenSecretFile -PathType Leaf)) {
        throw 'Qwen override requires an existing -QwenSecretFile.'
    }
    $resolvedQwenSecretFile = (Resolve-Path -LiteralPath $QwenSecretFile).Path
    $relativeSecretPath = [System.IO.Path]::GetRelativePath($repoRoot, $resolvedQwenSecretFile)
    if ($relativeSecretPath -eq '.' -or
        (-not [System.IO.Path]::IsPathRooted($relativeSecretPath) -and
            $relativeSecretPath -ne '..' -and
            -not $relativeSecretPath.StartsWith('..' + [System.IO.Path]::DirectorySeparatorChar))) {
        throw 'Qwen secret file must be outside the repository.'
    }
    $env:QWEN_SECRET_FILE = $resolvedQwenSecretFile
    $composeFiles += @('-f', (Join-Path $PSScriptRoot 'compose.qwen.yaml'))
    $qwenCleanupArguments = " -EnableQwen -QwenSecretFile `"$($env:QWEN_SECRET_FILE)`""
}
$composeArgs = @('compose', '--project-name', $projectName) + $composeFiles

function Update-EvidenceChecksums {
    param([Parameter(Mandatory)] [string] $EvidenceDirectory)

    $checksumPath = Join-Path $EvidenceDirectory 'SHA256SUMS'
    $temporaryPath = "$checksumPath.tmp-$PID-$([guid]::NewGuid().ToString('N'))"
    try {
        Get-ChildItem -LiteralPath $EvidenceDirectory -File | Where-Object {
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

function Write-RunnerEvidence {
    param(
        [Parameter(Mandatory)] [string] $EvidenceDirectory,
        [Parameter(Mandatory)] [string] $FileName,
        [Parameter()] [AllowNull()] [object[]] $Content
    )

    try {
        $protected = @(Protect-O13SensitiveText $Content)
        Assert-NoO13SensitiveLiteral -Lines $protected -OutputFile $FileName
        $protected | Set-Content -LiteralPath (Join-Path $EvidenceDirectory $FileName) `
            -Encoding utf8NoBOM
    }
    catch {
        throw "Evidence write failed for $FileName`: $($_.Exception.Message)"
    }
}

function Get-ResidualResourceSet {
    param(
        [Parameter(Mandatory)] [ValidateSet('container', 'volume', 'network')] [string] $ResourceType,
        [Parameter(Mandatory)] [string] $ProjectName,
        [Parameter(Mandatory)] [string] $RunId
    )

    switch ($ResourceType) {
        'container' {
            $prefix = @('ps', '-a')
            $format = '{{.ID}}'
        }
        'volume' {
            $prefix = @('volume', 'ls')
            $format = '{{.Name}}'
        }
        'network' {
            $prefix = @('network', 'ls')
            $format = '{{.Name}}'
        }
    }
    $queries = @(
        @{ Name = 'canonical-project'; Arguments = $prefix + @(
            '--filter', "label=com.docker.compose.project=$ProjectName", '--format', $format) },
        @{ Name = 'run-id'; Arguments = $prefix + @(
            '--filter', "label=com.zxjx.o13.run-id=$RunId", '--format', $format) }
    )
    $values = [System.Collections.Generic.List[string]]::new()
    $queryErrors = [System.Collections.Generic.List[string]]::new()
    foreach ($query in $queries) {
        $arguments = @($query.Arguments)
        $result = @(& docker @arguments 2>&1)
        $exitCode = $LASTEXITCODE
        if ($exitCode -ne 0) {
            $queryErrors.Add("$($query.Name) exit=$exitCode")
            continue
        }
        foreach ($value in $result) {
            if (-not [string]::IsNullOrWhiteSpace("$value")) {
                $values.Add("$value")
            }
        }
    }
    if ($queryErrors.Count -gt 0) {
        throw "Cleanup $ResourceType absence query failed: $($queryErrors -join '; ')."
    }
    return @($values | Sort-Object -Unique)
}

function Assert-LocalImages {
    $images = @(
        'mysql@sha256:d36d39a64cd12a5c1cc9e6aa2bfb5f8d4c81a2f6586e0a04a9ae13939db02209',
        'redis@sha256:6ab0b6e7381779332f97b8ca76193e45b0756f38d4c0dcda72dbb3c32061ab99',
        'pgvector/pgvector@sha256:7d400e340efb42f4d8c9c12c6427adb253f726881a9985d2a471bf0eed824dff',
        'nginx@sha256:65645c7bb6a0661892a8b03b89d0743208a18dd2f3f17a54ef4b76fb8e2f2a10',
        'maven@sha256:e20e4fc05fb5480c884a1f750c362ed0e91aca15cec5736e12796713710ec9b3',
        'eclipse-temurin@sha256:9fd5233e39b963aad25dae3ca002c5a1b435c378f6d484c24f0c68be34b54b72'
    )
    foreach ($image in $images) {
        & docker image inspect $image *> $null
        if ($LASTEXITCODE -ne 0) {
            throw "Required pinned image is not available locally: $image"
        }
    }
}

function Invoke-O13FrontendCommand {
    param(
        [Parameter(Mandatory)] [string] $WorkingDirectory,
        [Parameter(Mandatory)] [string[]] $Arguments,
        [Parameter(Mandatory)] [string] $EvidenceFile
    )

    Push-Location $WorkingDirectory
    try {
        $output = @(& pnpm @Arguments 2>&1)
        $exitCode = $LASTEXITCODE
    }
    finally {
        Pop-Location
    }
    $evidenceDirectory = Join-Path $EvidenceRoot $RunId
    New-Item -ItemType Directory -Path $evidenceDirectory -Force | Out-Null
    Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory -FileName $EvidenceFile -Content $output
    if ($exitCode -ne 0) {
        $tail = ($output | Select-Object -Last 80) -join "`n"
        throw "Frontend command failed: pnpm $($Arguments -join ' ') exit=$exitCode`n$tail"
    }
}

function Build-O13FrontendAssets {
    $adminRoot = Join-Path $WebRoot 'admin'
    $mobileRoot = Join-Path $WebRoot 'm'
    $adminSource = Join-Path $repoRoot 'yudao-ui/yudao-ui-admin-vue3'
    $mobileSource = Join-Path $repoRoot 'mobile-h5'
    if (Test-Path -LiteralPath $WebRoot) {
        Remove-Item -LiteralPath $WebRoot -Recurse -Force
    }
    New-Item -ItemType Directory -Path $adminRoot, $mobileRoot -Force | Out-Null

    $saved = @{}
    foreach ($name in @('VITE_BASE_PATH', 'VITE_BASE', 'VITE_BASE_URL', 'VITE_API_URL',
            'VITE_API_BASE_URL', 'VITE_OUT_DIR', 'VITE_APP_DEFAULT_LOGIN_TENANT',
            'VITE_APP_DEFAULT_LOGIN_USERNAME', 'VITE_APP_DEFAULT_LOGIN_PASSWORD')) {
        $saved[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
    }
    try {
        $env:VITE_BASE_PATH = '/admin/'
        $env:VITE_BASE = '/admin/'
        $env:VITE_BASE_URL = ''
        $env:VITE_API_URL = '/admin-api'
        $env:VITE_API_BASE_URL = '/admin-api'
        $env:VITE_APP_DEFAULT_LOGIN_TENANT = ''
        $env:VITE_APP_DEFAULT_LOGIN_USERNAME = ''
        $env:VITE_APP_DEFAULT_LOGIN_PASSWORD = ''
        $env:VITE_OUT_DIR = $adminRoot
        Invoke-O13FrontendCommand -WorkingDirectory $adminSource `
            -Arguments @('install', '--frozen-lockfile', '--ignore-scripts', '--prefer-offline') `
            -EvidenceFile 'build-pc-install.txt'
        Invoke-O13FrontendCommand -WorkingDirectory $adminSource `
            -Arguments @('run', 'build:prod') `
            -EvidenceFile 'build-pc.txt'

        $env:VITE_BASE_PATH = '/m/'
        $env:VITE_BASE = '/m/'
        $env:VITE_OUT_DIR = $mobileRoot
        Invoke-O13FrontendCommand -WorkingDirectory $mobileSource `
            -Arguments @('install', '--frozen-lockfile', '--ignore-scripts', '--prefer-offline') `
            -EvidenceFile 'build-h5-install.txt'
        Invoke-O13FrontendCommand -WorkingDirectory $mobileSource `
            -Arguments @('run', 'build', "--outDir=$mobileRoot", '--base=/m/') `
            -EvidenceFile 'build-h5.txt'
    }
    finally {
        foreach ($name in $saved.Keys) {
            [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process')
        }
    }

    foreach ($site in @(@{ Name = 'PC'; Root = $adminRoot }, @{ Name = 'H5'; Root = $mobileRoot })) {
        $indexPath = Join-Path $site.Root 'index.html'
        if (-not (Test-Path -LiteralPath $indexPath -PathType Leaf)) {
            throw "$($site.Name) frontend build did not produce $indexPath."
        }
        if (-not (Get-ChildItem -LiteralPath $site.Root -Recurse -File -Filter '*.js')) {
            throw "$($site.Name) frontend build produced no JavaScript asset."
        }
        if (-not (Get-ChildItem -LiteralPath $site.Root -Recurse -File -Filter '*.css')) {
            throw "$($site.Name) frontend build produced no CSS asset."
        }
    }
}

function Remove-O13FrontendAssets {
    if (Test-Path -LiteralPath $WebRoot) {
        Remove-Item -LiteralPath $WebRoot -Recurse -Force
    }
}

function Assert-O13HostEndpoint {
    param(
        [Parameter(Mandatory)] [string] $ServerContainerId,
        [Parameter(Mandatory)] [string] $GatewayContainerId
    )

    $serverHealth = (& docker inspect --format '{{.State.Health.Status}}' $ServerContainerId 2>&1).Trim()
    if ($LASTEXITCODE -ne 0 -or $serverHealth -ne 'healthy') {
        throw "Server container health is not healthy: '$serverHealth'."
    }

    $serverPublishedJson = @(& docker inspect --format '{{json .NetworkSettings.Ports}}' $ServerContainerId 2>&1)
    $serverInspectExitCode = $LASTEXITCODE
    if ($serverInspectExitCode -ne 0) {
        throw "Server published-port inspection failed with exit code $serverInspectExitCode."
    }
    $serverPublishedText = $serverPublishedJson -join "`n"
    if ($serverPublishedText -match 'HostPort|49080') {
        throw "Server must not publish a host port: $serverPublishedText"
    }

    $gatewayHealth = (& docker inspect --format '{{.State.Health.Status}}' $GatewayContainerId 2>&1).Trim()
    if ($LASTEXITCODE -ne 0 -or $gatewayHealth -ne 'healthy') {
        throw "Gateway container health is not healthy: '$gatewayHealth'."
    }

    $publishedJson = @(& docker inspect --format '{{json .NetworkSettings.Ports}}' $GatewayContainerId 2>&1)
    $inspectExitCode = $LASTEXITCODE
    if ($inspectExitCode -ne 0) {
        throw "Gateway published-port inspection failed with exit code $inspectExitCode."
    }
    try {
        $published = ($publishedJson -join "`n") | ConvertFrom-Json
    }
    catch {
        throw "Gateway published-port inspection returned invalid JSON: $($_.Exception.Message)"
    }
    $bindings = @($published.'80/tcp')
    if ($bindings.Count -ne 1 -or $bindings[0].HostIp -ne '127.0.0.1' -or
        $bindings[0].HostPort -ne '49080') {
        throw "Gateway published port is not 127.0.0.1:49080 -> 80: $($publishedJson -join "`n")"
    }

    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri $approvedBaseUrl.Replace('/admin-api', '/actuator/health') `
            -TimeoutSec 15
    }
    catch {
        throw "O13 host health request failed for http://127.0.0.1:49080/actuator/health: $($_.Exception.Message)"
    }
    $responseContent = if ($response.Content -is [byte[]]) {
        [System.Text.Encoding]::UTF8.GetString($response.Content)
    }
    else {
        "$($response.Content)"
    }
    if ($response.StatusCode -ne 200 -or $responseContent -notmatch '"status"\s*:\s*"UP"') {
        throw "O13 host health was not HTTP 200/UP: status=$($response.StatusCode) body=$responseContent"
    }
}

function Invoke-O13StartupFailureCleanup {
    param([Parameter(Mandatory)] [string] $StartupError)

    $evidenceDirectory = Join-Path $EvidenceRoot $RunId
    $cleanupErrors = [System.Collections.Generic.List[string]]::new()
    try {
        New-Item -ItemType Directory -Path $evidenceDirectory -Force | Out-Null
    }
    catch {
        $cleanupErrors.Add("Evidence directory creation failed: $($_.Exception.Message)")
    }

    if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
        try {
            Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                -FileName 'startup-error.txt' -Content $StartupError
        }
        catch {
            $cleanupErrors.Add($_.Exception.Message)
        }
    }

    try {
        & $collector -RunId $RunId -ProjectName $projectName -EnableQwen:$EnableQwen `
            -EvidenceRoot $EvidenceRoot
    }
    catch {
        $collectorError = $_.Exception.Message
        if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
            try {
                Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                    -FileName 'startup-collection-error.txt' -Content $collectorError
            }
            catch {
                $cleanupErrors.Add($_.Exception.Message)
            }
        }
    }

    $downOutput = @(& docker compose --project-name $projectName @composeFiles down --volumes 2>&1)
    $downExitCode = $LASTEXITCODE
    if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
        try {
            Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                -FileName 'startup-down.txt' -Content $downOutput
        }
        catch {
            $cleanupErrors.Add($_.Exception.Message)
        }
    }
    if ($downExitCode -ne 0) {
        $cleanupErrors.Add("Startup cleanup down failed with exit code $downExitCode")
    }

    $residual = @{}
    try {
        foreach ($resourceType in @('container', 'volume', 'network')) {
            $residual[$resourceType] = @(Get-ResidualResourceSet -ResourceType $resourceType `
                -ProjectName $projectName -RunId $RunId)
        }
        if ($residual.container.Count -ne 0 -or $residual.volume.Count -ne 0 -or
            $residual.network.Count -ne 0) {
            $cleanupErrors.Add("Startup cleanup left resources: containers=$($residual.container.Count) volumes=$($residual.volume.Count) networks=$($residual.network.Count)")
        }
    }
    catch {
        $cleanupErrors.Add($_.Exception.Message)
    }

    try {
        Remove-O13FrontendAssets
    }
    catch {
        $cleanupErrors.Add("Frontend asset cleanup failed: $($_.Exception.Message)")
    }

    if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
        try {
            $absence = [ordered]@{
                runId = $RunId
                composeProject = $projectName
                verifiedAtUtc = [DateTime]::UtcNow.ToString('o')
                containerCount = @($residual.container).Count
                volumeCount = @($residual.volume).Count
                networkCount = @($residual.network).Count
            }
            Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                -FileName 'startup-cleanup-absence.json' -Content ($absence | ConvertTo-Json)
            Update-EvidenceChecksums -EvidenceDirectory $evidenceDirectory
        }
        catch {
            $cleanupErrors.Add("Startup cleanup evidence failed: $($_.Exception.Message)")
        }
    }

    if ($cleanupErrors.Count -gt 0) {
        throw "O13 startup failed closed but exact cleanup failed: $($cleanupErrors -join ' | ') Startup error: $StartupError"
    }
    throw "O13 startup failed closed and exact cleanup completed. Startup error: $StartupError"
}

if ($Action -in @('Validate', 'Up')) {
    & $configSecurityTest
    & $scanner -Root $repoRoot
    Assert-LocalImages
    & docker @composeArgs config --quiet
    if ($LASTEXITCODE -ne 0) { throw 'Compose configuration validation failed.' }
}

switch ($Action) {
    'Parameters' {
        [ordered]@{
            runId = $RunId
            composeProject = $projectName
            loadProfile = $LoadProfile
            targetVus = $selectedLoadProfile.TargetVus
            duration = $selectedLoadProfile.Duration
            canaryVus = $selectedLoadProfile.CanaryVus
            baseUrl = $approvedBaseUrl
            environment = 'isolated'
            cleanupAction = "Invoke-O13Environment.ps1 -Action Down -RunId $RunId -LoadProfile $LoadProfile -EvidenceRoot `"$EvidenceRoot`"$qwenCleanupArguments"
        } | ConvertTo-Json
    }
    'Validate' {
        Write-Host "Environment validation passed for run-id=$RunId project=$projectName profile=$LoadProfile vus=$($selectedLoadProfile.TargetVus) duration=$($selectedLoadProfile.Duration) canary-vus=7"
    }
    'Up' {
        try {
            Build-O13FrontendAssets
            & docker compose --project-name $projectName @composeFiles up -d --build --pull never --wait
            if ($LASTEXITCODE -ne 0) { throw 'O13 environment startup failed.' }
            $serverContainerId = @(& docker compose --project-name $projectName @composeFiles ps -q server 2>&1)
            if ($LASTEXITCODE -ne 0 -or $serverContainerId.Count -ne 1 -or
                [string]::IsNullOrWhiteSpace("$serverContainerId")) {
                throw 'O13 server container was not discoverable after startup.'
            }
            $gatewayContainerId = @(& docker compose --project-name $projectName @composeFiles ps -q gateway 2>&1)
            if ($LASTEXITCODE -ne 0 -or $gatewayContainerId.Count -ne 1 -or
                [string]::IsNullOrWhiteSpace("$gatewayContainerId")) {
                throw 'O13 gateway container was not discoverable after startup.'
            }
            Assert-O13HostEndpoint -ServerContainerId "$serverContainerId".Trim() `
                -GatewayContainerId "$gatewayContainerId".Trim()
            Write-Host "O13 environment ready: run-id=$RunId url=$approvedBaseUrl profile=$LoadProfile vus=$($selectedLoadProfile.TargetVus) duration=$($selectedLoadProfile.Duration) canary-vus=7"
        }
        catch {
            Invoke-O13StartupFailureCleanup -StartupError $_.Exception.Message
        }
    }
    'Collect' {
        & $collector -RunId $RunId -ProjectName $projectName -EnableQwen:$EnableQwen `
            -EvidenceRoot $EvidenceRoot
    }
    'Down' {
        $evidenceDirectory = Join-Path $EvidenceRoot $RunId
        $collectionError = $null
        $destructionErrors = [System.Collections.Generic.List[string]]::new()
        $evidenceErrors = [System.Collections.Generic.List[string]]::new()
        try {
            New-Item -ItemType Directory -Path $evidenceDirectory -Force | Out-Null
        }
        catch {
            $evidenceErrors.Add("Evidence directory creation failed: $($_.Exception.Message)")
        }

        try {
            & $collector -RunId $RunId -ProjectName $projectName -EnableQwen:$EnableQwen `
                -EvidenceRoot $EvidenceRoot
        }
        catch {
            $collectionError = $_.Exception.Message
            if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
                try {
                    Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                        -FileName 'cleanup-collection-error.txt' -Content $collectionError
                }
                catch {
                    $evidenceErrors.Add($_.Exception.Message)
                }
            }
        }

        $completePath = Join-Path $evidenceDirectory 'COMPLETE'
        if (-not $collectionError -and
            -not (Test-Path -LiteralPath $completePath -PathType Leaf)) {
            $collectionError = 'Evidence COMPLETE marker is missing.'
            try {
                Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                    -FileName 'cleanup-collection-error.txt' -Content $collectionError
            }
            catch {
                $evidenceErrors.Add($_.Exception.Message)
            }
        }
        if ($collectionError) {
            if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
                try {
                    Update-EvidenceChecksums -EvidenceDirectory $evidenceDirectory
                }
                catch {
                    $evidenceErrors.Add("Evidence write failed for SHA256SUMS: $($_.Exception.Message)")
                }
            }
            $evidenceDetail = if ($evidenceErrors.Count -gt 0) {
                " Evidence error: $($evidenceErrors -join ' | ')"
            } else { '' }
            throw "Evidence collection failed; cleanup blocked to preserve the isolated environment. Collection error: $collectionError.$evidenceDetail"
        }

        $downOutput = @(& docker compose --project-name $projectName @composeFiles `
            down --volumes 2>&1)
        $downExitCode = $LASTEXITCODE
        if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
            try {
                Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                    -FileName 'cleanup-down.txt' -Content $downOutput
            }
            catch {
                $evidenceErrors.Add($_.Exception.Message)
            }
        }
        if ($downExitCode -ne 0) {
            $downError = "Docker down failed with exit code $downExitCode"
            $destructionErrors.Add($downError)
            if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
                try {
                    Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                        -FileName 'cleanup-down-error.txt' -Content $downError
                }
                catch {
                    $evidenceErrors.Add($_.Exception.Message)
                }
            }
        }

        $containerIds = @()
        $volumeNames = @()
        $networkNames = @()
        $absenceError = $null
        try {
            $containerIds = @(Get-ResidualResourceSet -ResourceType container `
                -ProjectName $projectName -RunId $RunId)
            $volumeNames = @(Get-ResidualResourceSet -ResourceType volume `
                -ProjectName $projectName -RunId $RunId)
            $networkNames = @(Get-ResidualResourceSet -ResourceType network `
                -ProjectName $projectName -RunId $RunId)
            if ($containerIds.Count -ne 0 -or $volumeNames.Count -ne 0 -or $networkNames.Count -ne 0) {
                $absenceError = "Cleanup absence verification failed: containers=$($containerIds.Count) volumes=$($volumeNames.Count) networks=$($networkNames.Count)."
                $destructionErrors.Add($absenceError)
            }
        }
        catch {
            $absenceError = $_.Exception.Message
            $destructionErrors.Add($absenceError)
        }

        try {
            Remove-O13FrontendAssets
        }
        catch {
            $destructionErrors.Add("Frontend asset cleanup failed: $($_.Exception.Message)")
        }

        if (Test-Path -LiteralPath $evidenceDirectory -PathType Container) {
            try {
                $absence = [ordered]@{
                runId = $RunId
                composeProject = $projectName
                verifiedAtUtc = [DateTime]::UtcNow.ToString('o')
                    containerCount = $containerIds.Count
                    volumeCount = $volumeNames.Count
                    networkCount = $networkNames.Count
                }
                Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                    -FileName 'cleanup-absence.json' -Content ($absence | ConvertTo-Json)
                if ($absenceError) {
                    Write-RunnerEvidence -EvidenceDirectory $evidenceDirectory `
                        -FileName 'cleanup-absence-error.txt' -Content $absenceError
                }
            }
            catch {
                $evidenceErrors.Add($_.Exception.Message)
            }

            try {
                Update-EvidenceChecksums -EvidenceDirectory $evidenceDirectory
            }
            catch {
                $evidenceErrors.Add("Evidence write failed for SHA256SUMS: $($_.Exception.Message)")
            }
        }

        $collectionDetail = if ($collectionError) { " Collection error: $collectionError" } else { '' }
        $evidenceDetail = if ($evidenceErrors.Count -gt 0) {
            " Evidence error: $($evidenceErrors -join ' | ')"
        } else { '' }
        if ($destructionErrors.Count -gt 0) {
            throw "Cleanup failed for exact Compose project '$projectName': $($destructionErrors -join ' | ').$collectionDetail$evidenceDetail"
        }
        if ($evidenceErrors.Count -gt 0) {
            throw "Cleanup evidence failed for exact Compose project '$projectName'.$collectionDetail$evidenceDetail"
        }
        if ($collectionError) {
            throw "Evidence collection failed before cleanup; exact cleanup succeeded. Collection error: $collectionError"
        }
        Write-Host "Cleaned exact Compose project: $projectName (zxjx-o12-m2 protected)"
    }
}
