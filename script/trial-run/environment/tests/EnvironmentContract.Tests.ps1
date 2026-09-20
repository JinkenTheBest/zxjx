[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$environmentRoot = Split-Path -Parent $PSScriptRoot
$failures = [System.Collections.Generic.List[string]]::new()
$checks = 0

function Assert-Contract {
    param(
        [Parameter(Mandatory)] [bool] $Condition,
        [Parameter(Mandatory)] [string] $Message
    )

    $script:checks++
    if (-not $Condition) {
        $script:failures.Add($Message)
    }
}

function Read-RequiredFile {
    param([Parameter(Mandatory)] [string] $RelativePath)

    $path = Join-Path $environmentRoot $RelativePath
    Assert-Contract (Test-Path -LiteralPath $path -PathType Leaf) "Missing required file: $RelativePath"
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
        return ''
    }
    return Get-Content -LiteralPath $path -Raw
}

$compose = Read-RequiredFile 'compose.yaml'
$gatewayConfig = Read-RequiredFile 'gateway.conf'
$qwenOverride = Read-RequiredFile 'compose.qwen.yaml'
$dockerfile = Read-RequiredFile 'Dockerfile.server'
$runner = Read-RequiredFile 'Invoke-O13Environment.ps1'
$scanner = Read-RequiredFile 'Test-SensitiveLiterals.ps1'
$collector = Read-RequiredFile 'Collect-O13Evidence.ps1'
$redactor = Read-RequiredFile 'EvidenceRedaction.ps1'
$runtimeTests = Read-RequiredFile 'tests/EnvironmentRuntime.Tests.ps1'
$runtimePortBindingTests = Read-RequiredFile 'tests/RuntimePortBinding.Tests.ps1'
$failureModeTests = Read-RequiredFile 'tests/EnvironmentFailureModes.Tests.ps1'
$cleanupIntegrationTests = Read-RequiredFile 'tests/EnvironmentCleanupIntegration.Tests.ps1'
$mysqlFileStorageTests = Read-RequiredFile 'tests/MySqlFileStorage.Tests.ps1'
$mysqlVerifier = Read-RequiredFile 'sql/verify-mysql.sql'
$fileStorageInitializer = Read-RequiredFile 'sql/04-o13-file-storage.sql'
$vectorVerifier = Read-RequiredFile 'sql/verify-pgvector.sql'
$applicationConfigPath = Join-Path $environmentRoot '../../../yudao-server/src/main/resources/application.yaml'
$applicationConfig = Get-Content -LiteralPath $applicationConfigPath -Raw

Assert-Contract ($compose -notmatch '(?m)^\s*container_name\s*:') 'compose.yaml must not set container_name'
Assert-Contract ($compose -match '(?ms)^  gateway:\s.*?image:\s+nginx@sha256:[0-9a-f]{64}') 'Gateway must use a fixed nginx digest image'
Assert-Contract ($compose -match '(?ms)^  gateway:\s.*?published:\s*''49080''[\s\S]*target:\s*80') 'Only the gateway may bind 127.0.0.1:49080'
Assert-Contract ($compose -match '(?ms)^  server:\s.*?networks:\s*\[backend\]') 'Server must remain on the internal backend network only'
Assert-Contract ($compose -match '(?ms)^  gateway:\s.*?networks:\s*\[backend,\s*edge\]') 'Gateway must join backend and edge networks'
Assert-Contract ($compose -match '(?ms)^  edge:\s*\r?\n\s+internal:\s*false') 'Gateway edge network must be non-internal'
Assert-Contract ($compose -notmatch '(?m)^\s*-\s*"?(3306|5432|6379):') 'Database and cache ports must not be published'
Assert-Contract ([regex]::Matches($compose, '(?m)^\s*ports\s*:').Count -eq 1) 'compose.yaml must contain exactly one ports section'
Assert-Contract ($compose -notmatch '(?m)image:\s*[^\r\n@]+:[^\r\n@]+\s*$') 'Every runtime image must be pinned by digest'
Assert-Contract ($compose -match 'com\.zxjx\.o13\.run-id') 'Services and resources must carry the O13 run-id label'
Assert-Contract ($compose -match '01-ruoyi-vue-pro\.sql[\s\S]*02-project-schema\.sql[\s\S]*03-project-seed\.sql[\s\S]*04-o13-file-storage\.sql') 'Fresh MySQL SQL mounts must include the isolated file-storage override last'
Assert-Contract ($compose -match 'condition:\s*service_completed_successfully') 'Server startup must wait for schema verification'
Assert-Contract ($compose -match 'pg_isready\s+-h\s+127\.0\.0\.1') 'pgvector healthcheck must validate TCP readiness before network verifier startup'
Assert-Contract ($compose -match 'http://127\.0\.0\.1:48080/actuator/health\s') 'Server healthcheck must use the enabled actuator health endpoint'
Assert-Contract ($compose -notmatch '/actuator/health/readiness') 'Server healthcheck must not use the disabled readiness group'
Assert-Contract ($compose -notmatch '--yudao\.project\.ai\.qwen\.(?:api-key|embedding-endpoint|chat-endpoint)') 'Base Compose command must not override Qwen configtree properties'
Assert-Contract ($gatewayConfig -match '(?m)^\s*proxy_pass\s+http://server:48080;') 'Gateway must proxy only to server:48080'
Assert-Contract ($gatewayConfig -match 'proxy_read_timeout\s+300s') 'Gateway must allow long-running API responses'
Assert-Contract ($gatewayConfig -match 'proxy_send_timeout\s+300s') 'Gateway must allow long-running API requests'
Assert-Contract ($gatewayConfig -match 'client_max_body_size\s+100m') 'Gateway must support bounded upload bodies'
Assert-Contract ($gatewayConfig -match 'proxy_request_buffering\s+off') 'Gateway must stream request bodies'
Assert-Contract ($gatewayConfig -match 'X-Forwarded-(For|Proto)') 'Gateway must forward required request context headers'
Assert-Contract ($compose -match '(?m)\$\{O13_WEB_ROOT:\?Set O13_WEB_ROOT\}/admin:/usr/share/nginx/html/admin:ro') 'Gateway must mount the built PC site from the isolated web root'
Assert-Contract ($compose -match '(?m)\$\{O13_WEB_ROOT:\?Set O13_WEB_ROOT\}/m:/usr/share/nginx/html/m:ro') 'Gateway must mount the built H5 site from the isolated web root'
Assert-Contract ($gatewayConfig -match '(?ms)location \^~ /admin-api/.*?proxy_pass\s+http://server:48080;') 'Gateway must proxy admin-api before static routes'
Assert-Contract ($gatewayConfig -match '(?ms)location \^~ /actuator/.*?proxy_pass\s+http://server:48080;') 'Gateway must proxy actuator before static routes'
Assert-Contract ($gatewayConfig -match '(?ms)location /admin/.*?try_files\s+\$uri\s+\$uri/\s+/admin/index\.html;') 'Gateway must history-fallback PC routes to the PC index'
Assert-Contract ($gatewayConfig -match '(?ms)location /m/.*?try_files\s+\$uri\s+\$uri/\s+/m/index\.html;') 'Gateway must history-fallback H5 routes to the H5 index'
Assert-Contract ($applicationConfig -match 'api-key:\s*\$\{DASHSCOPE_API_KEY:\}') 'Qwen API key must have an empty application default'

Assert-Contract ($qwenOverride -match 'configtree:/run/secrets/') 'Qwen override must use Spring configtree'
Assert-Contract ($qwenOverride -match 'yudao\.project\.ai\.qwen\.api-key') 'Qwen secret target must map to the exact Spring property'
Assert-Contract ($qwenOverride -notmatch '(?m)^\s*(DASHSCOPE_API_KEY|QWEN_API_KEY)\s*:') 'Qwen key must never be passed through an environment variable'
Assert-Contract ($qwenOverride -match '\$\{QWEN_SECRET_FILE:\?') 'Qwen override must require an explicit secret file'
Assert-Contract ($qwenOverride -match '(?m)^\s*-\s*qwen-egress\s*$') 'Qwen override must add the dedicated egress network'

Assert-Contract ($dockerfile -match '(?m)^FROM\s+[^\s]+@sha256:[0-9a-f]{64}') 'Dockerfile builder must use a local pinned digest'
Assert-Contract (($dockerfile | Select-String -Pattern '(?m)^FROM\s+[^\s]+@sha256:[0-9a-f]{64}' -AllMatches).Matches.Count -ge 2) 'Every Dockerfile stage must use a pinned digest'
Assert-Contract ($dockerfile -match '(?m)^RUN\s+.*mvn') 'Dockerfile must build the current server source'

Assert-Contract ($runner -match 'zxjx-o13-') 'Runner must derive a unique O13 Compose project name'
Assert-Contract ($runner -match 'zxjx-o12-m2') 'Runner must explicitly protect the O12 MySQL project'
Assert-Contract ($runner -match 'Test-SensitiveLiterals\.ps1') 'Runner must scan before any build/up action'
Assert-Contract ($runner -match 'verify-application-config-security\.Tests\.ps1') 'Runner must execute the application configuration security test'
Assert-Contract ($runner -match 'verify-application-config-security\.Tests\.ps1[\s\S]*Test-SensitiveLiterals\.ps1[\s\S]*docker\s+@composeArgs\s+config') 'Application security and literal scans must run before Compose validation'
Assert-Contract ($runner -match 'Collect-O13Evidence\.ps1[\s\S]*docker\s+compose[\s\S]*down') 'Runner must collect evidence before cleanup'
Assert-Contract ($runner -match '--project-name') 'Every Compose command must use the exact project name'
Assert-Contract ($runner -match '--pull\s+never') 'Environment startup must not pull images implicitly'
Assert-Contract ($runner -match "ValidateSet\('normal-10',\s*'peak-20',\s*'peak-50',\s*'peak-100'\)") 'Runner must expose only the approved load profiles'
Assert-Contract ($runner -match 'normal-10[\s\S]*TargetVus\s*=\s*10[\s\S]*Duration\s*=\s*''10m''') 'Runner must expose the normal 10-user profile'
Assert-Contract ($runner -match 'peak-20[\s\S]*TargetVus\s*=\s*20[\s\S]*Duration\s*=\s*''2m''') 'Runner must expose the 20 VU peak stage'
Assert-Contract ($runner -match 'peak-50[\s\S]*TargetVus\s*=\s*50[\s\S]*Duration\s*=\s*''5m''') 'Runner must expose the 50 VU peak stage'
Assert-Contract ($runner -match 'peak-100[\s\S]*TargetVus\s*=\s*100[\s\S]*Duration\s*=\s*''10m''') 'Runner must expose the 100 VU peak stage'
Assert-Contract ($runner -match 'CanaryVus\s*=\s*7') 'Every approved profile must retain seven permission canaries'
Assert-Contract ($runner -match 'http://127\.0\.0\.1:49080/admin-api') 'Runtime parameters must retain the approved loopback URL'
Assert-Contract ($runner -match "Arguments @\('install',\s*'--frozen-lockfile'[\s\S]*'--ignore-scripts'") 'Runner must install frontend dependencies from lockfiles without drift'
Assert-Contract ($runner -match 'VITE_BASE_PATH[\s\S]*?/admin/') 'Runner must build PC assets with /admin/ base path'
Assert-Contract ($runner -match 'VITE_BASE[\s\S]*?/m/') 'Runner must build H5 assets with /m/ base path'
Assert-Contract ($runner -match 'VITE_API_URL[\s\S]*?/admin-api') 'Runner must build both frontends against the same-origin API path'
Assert-Contract ($runner -match 'O13_WEB_ROOT') 'Runner must pass the isolated web root to Compose'
Assert-Contract ($runner -match 'outDir=.*mobileRoot[\s\S]*base=/m/') 'Runner must place H5 output in the isolated web root with the /m/ base'
Assert-Contract ($runner -notmatch '(?i)--remove-orphans') 'Production cleanup must never use --remove-orphans'
Assert-Contract ($cleanupIntegrationTests -notmatch '(?i)--remove-orphans') 'Cleanup integration tests must never use --remove-orphans'
Assert-Contract ($mysqlFileStorageTests -notmatch '(?i)--remove-orphans') 'MySQL file-storage tests must never use --remove-orphans'
Assert-Contract ($runner -match 'cleanupAction[\s\S]*qwenCleanupArguments') 'Runtime parameters must preserve the Qwen override in cleanup instructions'
Assert-Contract ($runner -match 'qwenCleanupArguments[\s\S]*-EnableQwen[\s\S]*-QwenSecretFile') 'Qwen cleanup must retain both the override and exact secret file'

Assert-Contract ($scanner -match 'line') 'Sensitive literal findings must include a line number'
Assert-Contract ($scanner -match 'key') 'Sensitive literal findings must include the key name'
Assert-Contract ($scanner -match 'count') 'Sensitive literal findings must include a total count'
Assert-Contract ($scanner -notmatch 'Write-(Host|Output).*value') 'Sensitive literal scanner must not print matched values'
Assert-Contract ($scanner -match 'yudao-server[\\/]src[\\/]main[\\/]resources[\\/]application\.yaml') 'Scanner must include the real server application.yaml'
Assert-Contract ($scanner -match 'script[\\/]trial-run[\\/]environment') 'Scanner must include O13 isolated environment configuration'
foreach ($excluded in @('\.git', '\.worktrees', 'build', 'target', 'node_modules', 'tests?')) {
    Assert-Contract ($scanner -match $excluded) "Scanner must explicitly exclude $excluded"
}

Assert-Contract ($collector -match 'com\.docker\.compose\.project') 'Collector must verify the exact Compose project label'
Assert-Contract ($collector -match 'com\.zxjx\.o13\.run-id') 'Collector must verify the exact run-id label'
Assert-Contract ($collector -match 'SHA256SUMS[\s\S]*\.tmp') 'Checksum manifest must use an explicitly excluded temporary file'
Assert-Contract ($collector -match '(Move|Replace)') 'Checksum manifest must be atomically replaced'
Assert-Contract ($collector -match 'logs[\s\S]*--since[\s\S]*--tail') 'Log collection must have explicit time and line bounds'
Assert-Contract ($collector -match 'EvidenceRedaction\.ps1') 'Collector must use the shared evidence redactor'
Assert-Contract ($runner -match 'EvidenceRedaction\.ps1') 'Runner must use the shared evidence redactor'
Assert-Contract ($redactor -match 'REDACTED') 'Shared evidence redactor must replace sensitive values'
Assert-Contract ($redactor -match 'Authorization[\s\S]*Bearer') 'Shared evidence redactor must cover Bearer authorization values'
foreach ($variant in @('api[-_.]?key', 'secret[-_.]?key', 'access[-_.]?token', 'password')) {
    Assert-Contract ($redactor -match [regex]::Escape($variant)) "Shared evidence redactor must cover $variant"
}
Assert-Contract ($redactor -match 'Assert-NoO13SensitiveLiteral') 'Shared redactor must assert that no covered literal remains'
Assert-Contract ($collector -match 'collection-error\.txt') 'Failed collection must persist a sanitized error record'
Assert-Contract ($runner -match 'cleanup-down\.txt') 'Runner must persist Compose down output'
Assert-Contract ($runner -match 'cleanup-collection-error\.txt') 'Runner must persist collection errors during Down'
Assert-Contract ($runner -match 'cleanup-down-error\.txt') 'Runner must persist Docker down errors'
Assert-Contract ($runner -match 'cleanup-absence\.json') 'Runner must persist cleanup absence evidence'
Assert-Contract ($runner -match 'com\.docker\.compose\.project[\s\S]*com\.zxjx\.o13\.run-id') 'Cleanup must query canonical project and run-id labels independently'
Assert-Contract ($runner -match 'Sort-Object\s+-Unique') 'Cleanup must verify the union of canonical and run-id resource sets'
Assert-Contract ($runtimeTests -match 'stale-exit-20260730') 'Runtime tests must cover stale native exit codes'
Assert-Contract ($runtimeTests -match 'repeat-collect-20260730') 'Runtime tests must cover repeated collection'
Assert-Contract ($runtimePortBindingTests -match '/admin/' -and $runtimePortBindingTests -match '/m/') 'Runtime binding tests must exercise both frontend entrypoints'
Assert-Contract ($runtimePortBindingTests -match 'text/html' -and $runtimePortBindingTests -match 'javascript\|ecmascript') 'Runtime binding tests must validate HTML and JavaScript MIME types'
Assert-Contract ($runtimePortBindingTests -match 'admin-api' -and $runtimePortBindingTests -match 'actuator/health') 'Runtime binding tests must preserve API and actuator reachability'
Assert-Contract ($failureModeTests -match 'collector-fails-down-succeeds') 'Failure-mode tests must cover cleanup after collection failure'
Assert-Contract ($failureModeTests -match 'collector-and-down-fail') 'Failure-mode tests must cover deterministic dual-failure priority'
Assert-Contract ($failureModeTests -match 'dangerous-log-sample') 'Failure-mode tests must prove dangerous logs do not reach evidence'
Assert-Contract ($failureModeTests -match 'canonical-runid-orphans') 'Failure-mode tests must cover the union of orphan label sets'
Assert-Contract ($failureModeTests -match 'evidence-write-conflict') 'Failure-mode tests must cover evidence-write error priority'
Assert-Contract ($mysqlVerifier -match 'information_schema') 'MySQL verifier must validate schema shape'
Assert-Contract ($fileStorageInitializer -match 'UPDATE\s+`?infra_file_config`?[\s\S]*`?master`?\s*=\s*b?''0''') 'Isolated SQL must demote every file client before selecting the master'
Assert-Contract ($fileStorageInitializer -match 'WHERE\s+`?id`?\s*=\s*4') 'Isolated SQL must target database file client id=4'
Assert-Contract ($fileStorageInitializer -match 'http://127\.0\.0\.1:49080') 'Isolated SQL must set the approved loopback file domain'
Assert-Contract ($mysqlVerifier -match 'infra_file_config[\s\S]*O13 MySQL file storage verification failed') 'MySQL verifier must fail loudly on an invalid isolated file-storage configuration'
Assert-Contract ($vectorVerifier -match '(pg_catalog|information_schema)') 'pgvector verifier must validate schema shape'

function Get-MergedComposeModel {
    param([Parameter(Mandatory)] [bool] $EnableQwen)

    $saved = @{}
    foreach ($name in @('O13_RUN_ID', 'COMPOSE_PROJECT_NAME', 'O13_MYSQL_ROOT_PASSWORD',
            'O13_PGVECTOR_PASSWORD', 'QWEN_SECRET_FILE', 'O13_WEB_ROOT')) {
        $saved[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
    }
    $secretFile = Join-Path ([System.IO.Path]::GetTempPath()) ('o13-compose-secret-' + [guid]::NewGuid().ToString('N'))
    try {
        Set-Content -LiteralPath $secretFile -Value 'O13_COMPOSE_SECRET_CANARY_DO_NOT_EMIT' -Encoding ascii
        $env:O13_RUN_ID = 'compose-contract-20260730'
        $env:COMPOSE_PROJECT_NAME = 'zxjx-o13-compose-contract-20260730'
        $env:O13_MYSQL_ROOT_PASSWORD = 'mysql-contract-value'
        $env:O13_PGVECTOR_PASSWORD = 'pgvector-contract-value'
        $env:QWEN_SECRET_FILE = $secretFile
        $env:O13_WEB_ROOT = Join-Path ([System.IO.Path]::GetTempPath()) 'o13-web-contract-20260730'
        $arguments = @('compose', '--project-name', $env:COMPOSE_PROJECT_NAME,
            '-f', (Join-Path $environmentRoot 'compose.yaml'))
        if ($EnableQwen) {
            $arguments += @('-f', (Join-Path $environmentRoot 'compose.qwen.yaml'))
        }
        $arguments += @('config', '--format', 'json')
        $output = @(& docker @arguments 2>&1)
        if ($LASTEXITCODE -ne 0) {
            throw "Compose model rendering failed with exit code $LASTEXITCODE."
        }
        $rendered = $output -join "`n"
        Assert-Contract ($rendered -notmatch 'O13_COMPOSE_SECRET_CANARY_DO_NOT_EMIT') 'Compose config output must never contain secret file contents'
        return $rendered | ConvertFrom-Json
    }
    finally {
        Remove-Item -LiteralPath $secretFile -Force -ErrorAction SilentlyContinue
        foreach ($name in $saved.Keys) {
            [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process')
        }
    }
}

$baseModel = Get-MergedComposeModel -EnableQwen $false
$qwenModel = Get-MergedComposeModel -EnableQwen $true
$baseServer = $baseModel.services.server
$baseGateway = $baseModel.services.gateway
$qwenServer = $qwenModel.services.server
$baseCommand = @($baseServer.command) -join "`n"
$qwenCommand = @($qwenServer.command) -join "`n"
Assert-Contract ($baseCommand -notmatch 'qwen\.(?:api-key|embedding-endpoint|chat-endpoint)') 'Rendered base command must not contain Qwen overrides'
Assert-Contract ($qwenCommand -notmatch 'qwen\.(?:api-key|embedding-endpoint|chat-endpoint)') 'Rendered Qwen command must not override configtree values'
Assert-Contract ($null -eq $baseServer.secrets) 'Non-Qwen server must not mount secrets'
Assert-Contract (-not ($baseModel.PSObject.Properties.Name -contains 'secrets')) 'Non-Qwen model must not define secrets'
Assert-Contract (@($baseServer.networks.PSObject.Properties.Name) -join ',' -eq 'backend') 'Non-Qwen server must only join the internal backend network'
Assert-Contract ($null -eq $baseServer.ports) 'Server must not publish a host port'
Assert-Contract ($null -ne $baseGateway) 'Base model must define the HTTP gateway service'
if ($null -ne $baseGateway) {
    Assert-Contract (@($baseGateway.networks.PSObject.Properties.Name) -join ',' -eq 'backend,edge') 'Gateway must join exactly backend and edge'
    Assert-Contract (@($baseGateway.ports).Count -eq 1 -and $baseGateway.ports[0].host_ip -eq '127.0.0.1' -and
        "$($baseGateway.ports[0].published)" -eq '49080' -and "$($baseGateway.ports[0].target)" -eq '80') 'Gateway must own the exact loopback host port'
    Assert-Contract ($baseGateway.image -match '^nginx@sha256:[0-9a-f]{64}$') 'Gateway image must remain digest pinned'
    Assert-Contract ($null -eq $baseGateway.environment) 'Gateway must not receive environment credentials'
    Assert-Contract ($null -eq $baseGateway.secrets) 'Gateway must not mount secrets'
}
Assert-Contract ($baseModel.networks.backend.internal -eq $true) 'Non-Qwen backend network must be internal'
Assert-Contract ($baseModel.networks.edge.internal -ne $true) 'Base edge network must be non-internal'
Assert-Contract (-not ($baseModel.networks.PSObject.Properties.Name -contains 'qwen-egress')) 'Non-Qwen model must not define an egress network'
Assert-Contract (@($qwenServer.networks.PSObject.Properties.Name) -contains 'qwen-egress') 'Qwen server must join the dedicated egress network'
Assert-Contract ($qwenModel.networks.'qwen-egress'.internal -ne $true) 'Qwen egress network must permit external access'
Assert-Contract (@($qwenServer.secrets).Count -eq 1) 'Qwen server must mount exactly one secret'
Assert-Contract ($qwenServer.secrets[0].target -eq 'yudao.project.ai.qwen.api-key') 'Qwen secret target must remain the exact configtree property'
Assert-Contract ((($qwenServer.environment | ConvertTo-Json -Compress) -notmatch '(?i)(DASHSCOPE|QWEN.*KEY|api-key)')) 'Qwen key must not enter the server environment'

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Error $_ -ErrorAction Continue }
    throw "Environment contract failed: $($failures.Count) of $checks checks failed."
}

Write-Host "Environment contract passed: $checks checks."
