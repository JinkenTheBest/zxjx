[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$scanner = Join-Path (Split-Path -Parent $PSScriptRoot) 'Test-SensitiveLiterals.ps1'
$tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) ("zxjx-o13-scanner-" + [guid]::NewGuid().ToString('N'))
$safeRoot = Join-Path $tempRoot 'safe'
$unsafeRoot = Join-Path $tempRoot 'unsafe'

try {
    $safeApplication = Join-Path $safeRoot 'yudao-server/src/main/resources/application.yaml'
    $safeEnvironment = Join-Path $safeRoot 'script/trial-run/environment/compose.yaml'
    $unsafeApplication = Join-Path $unsafeRoot 'yudao-server/src/main/resources/application.yaml'
    $unsafeEnvironment = Join-Path $unsafeRoot 'script/trial-run/environment/compose.yaml'
    foreach ($path in @($safeApplication, $safeEnvironment, $unsafeApplication, $unsafeEnvironment)) {
        New-Item -ItemType Directory -Path (Split-Path -Parent $path) -Force | Out-Null
    }
    Set-Content -LiteralPath $safeApplication -Value "api-key: `${DASHSCOPE_API_KEY:}`nsecret-key: ''`nclient-secret:" -Encoding utf8NoBOM
    Set-Content -LiteralPath $safeEnvironment -Value "password: `${O13_MYSQL_ROOT_PASSWORD:?required}" -Encoding utf8NoBOM
    Set-Content -LiteralPath $unsafeApplication -Value "provider:`n  api-key: scanner-test-secret-value`n  token: `${PROVIDER_TOKEN:-scanner-test-fallback}`n  `"secret-key`": quoted-secret-value`n  'password': quoted-password-value`ninline: { client-secret: inline-secret-value }" -Encoding utf8NoBOM
    Set-Content -LiteralPath $unsafeEnvironment -Value "access-key: isolated-literal-value" -Encoding utf8NoBOM

    foreach ($excluded in @('.worktrees/other/application.yaml', '.git/config.yaml',
        'build/application.yaml', 'target/application.yaml', 'node_modules/pkg/application.yaml',
        'yudao-server/src/test/resources/application.yaml',
        'script/trial-run/environment/tests/fixtures/application.yaml')) {
        $excludedPath = Join-Path $safeRoot $excluded
        New-Item -ItemType Directory -Path (Split-Path -Parent $excludedPath) -Force | Out-Null
        Set-Content -LiteralPath $excludedPath -Value 'api-key: excluded-test-literal' -Encoding utf8NoBOM
    }

    $safeOutput = & pwsh -NoProfile -NonInteractive -ExecutionPolicy Bypass -File $scanner -Root $safeRoot 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) {
        throw "Scanner rejected environment-backed or empty values: $safeOutput"
    }

    $unsafeOutput = & pwsh -NoProfile -NonInteractive -ExecutionPolicy Bypass -File $scanner -Root $unsafeRoot 2>&1 | Out-String
    if ($LASTEXITCODE -eq 0) {
        throw 'Scanner accepted a literal API key.'
    }
    if ($unsafeOutput -notmatch 'key=api-key' -or $unsafeOutput -notmatch 'line=2' -or
        $unsafeOutput -notmatch 'key=token' -or $unsafeOutput -notmatch 'line=3' -or
        $unsafeOutput -notmatch 'key=secret-key' -or $unsafeOutput -notmatch 'line=4' -or
        $unsafeOutput -notmatch 'key=password' -or $unsafeOutput -notmatch 'line=5' -or
        $unsafeOutput -notmatch 'key=client-secret' -or $unsafeOutput -notmatch 'line=6' -or
        $unsafeOutput -notmatch 'key=access-key' -or $unsafeOutput -notmatch 'count=6') {
        throw "Scanner did not report the required key/line/count metadata: $unsafeOutput"
    }
    if ($unsafeOutput -match 'scanner-test-secret-value|scanner-test-fallback|quoted-secret-value|quoted-password-value|inline-secret-value|isolated-literal-value') {
        throw 'Scanner leaked the matched secret value.'
    }

    Write-Host 'Sensitive literal scanner tests passed: 2 checks.'
}
finally {
    Remove-Item -LiteralPath $tempRoot -Recurse -Force -ErrorAction SilentlyContinue
}
