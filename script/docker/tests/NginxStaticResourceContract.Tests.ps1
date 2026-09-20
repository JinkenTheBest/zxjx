[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$configPath = Join-Path $repoRoot 'script\docker\nginx.conf'
$config = Get-Content -LiteralPath $configPath -Raw
$failures = [System.Collections.Generic.List[string]]::new()
$checks = 0

function Assert-Contract {
    param(
        [Parameter(Mandatory = $true)] [bool] $Condition,
        [Parameter(Mandatory = $true)] [string] $Message
    )

    $script:checks++
    if (-not $Condition) { $script:failures.Add($Message) }
}

Assert-Contract (Test-Path -LiteralPath $configPath -PathType Leaf) `
    'Nginx configuration must exist'
Assert-Contract ($config -match '(?m)^\s*location = /project-mark\.svg\s*\{') `
    'Root project-mark.svg must have an exact location'
Assert-Contract ($config -match '(?ms)location = /project-mark\.svg\s*\{\s*alias /usr/share/nginx/html/admin/project-mark\.svg;\s*\}') `
    'Root project-mark.svg must alias the built PC asset exactly'
Assert-Contract (([regex]::Matches($config, '(?m)^\s*location = /project-mark\.svg\s*\{')).Count -eq 1) `
    'Root project-mark.svg exact location must be unique'
Assert-Contract (([regex]::Matches($config, '(?m)^\s*alias /usr/share/nginx/html/admin/project-mark\.svg;')).Count -eq 1) `
    'Project-mark alias must be unique'

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Error $_ }
    throw "NginxStaticResourceContract failed: $($failures.Count) failure(s) across $checks check(s)"
}

Write-Host "NginxStaticResourceContract passed: $checks checks"
