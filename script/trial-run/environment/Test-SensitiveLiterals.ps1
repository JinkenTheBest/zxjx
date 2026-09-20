[CmdletBinding()]
param(
    [Parameter()] [string] $Root = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
)

$ErrorActionPreference = 'Stop'
$rootPath = (Resolve-Path -LiteralPath $Root).Path
$configExtensions = @('.yaml', '.yml', '.properties', '.env')
$sensitiveKeyPattern = '(?i)(?:^|[._-])(api[-_.]?key|secret[-_.]?key|access[-_.]?key|client[-_.]?secret|password|token)$'
$yamlPattern = '^\s*(?:"(?<key>[A-Za-z0-9_.-]+)"|''(?<key>[A-Za-z0-9_.-]+)''|(?<key>[A-Za-z0-9_.-]+))\s*:\s*(?<raw>.*?)\s*$'
$inlineYamlPattern = '(?<!\$)[{,]\s*(?:"(?<key>[A-Za-z0-9_.-]+)"|''(?<key>[A-Za-z0-9_.-]+)''|(?<key>[A-Za-z0-9_.-]+))\s*:\s*(?<raw>\$\{[^}]*\}|[^,}]*)'
$propertyPattern = '^\s*(?<key>[A-Za-z0-9_.-]+)\s*=\s*(?<raw>.*?)\s*$'
$excludedPathPattern = '[\\/](?:\.git|\.worktrees|build|target|node_modules|tests?|fixtures|evidence)[\\/]'
$findings = [System.Collections.Generic.List[object]]::new()

function Get-ConfigFiles {
    $files = [System.Collections.Generic.List[string]]::new()
    $applicationConfig = Join-Path $rootPath 'yudao-server/src/main/resources/application.yaml'
    if (Test-Path -LiteralPath $applicationConfig -PathType Leaf) {
        $files.Add((Resolve-Path -LiteralPath $applicationConfig).Path)
    }
    $environmentRoot = Join-Path $rootPath 'script/trial-run/environment'
    if (Test-Path -LiteralPath $environmentRoot -PathType Container) {
        Get-ChildItem -LiteralPath $environmentRoot -Recurse -File | Where-Object {
            ($configExtensions -contains $_.Extension.ToLowerInvariant() -or $_.Name -like '.env*') -and
            $_.FullName -notmatch $excludedPathPattern
        } | ForEach-Object { $files.Add($_.FullName) }
    }
    return $files | Sort-Object -Unique
}

function Test-SafeReference {
    param([Parameter(Mandatory)] [AllowEmptyString()] [string] $Raw)

    $candidate = ($Raw -replace '\s+#.*$', '').Trim()
    return $candidate -eq '' -or
        $candidate -in @("''", '""', 'null', '~') -or
        $candidate -match '^\$\{[A-Za-z_][A-Za-z0-9_]*(?:(?::[-+]?)|(?::?\?[^}]*))?\}$'
}

foreach ($file in Get-ConfigFiles) {
    $lineNumber = 0
    foreach ($line in Get-Content -LiteralPath $file) {
        $lineNumber++
        if ($line -match '^\s*#') {
            continue
        }
        $matches = [System.Collections.Generic.List[System.Text.RegularExpressions.Match]]::new()
        $yamlMatch = [regex]::Match($line, $yamlPattern)
        if ($yamlMatch.Success) {
            $matches.Add($yamlMatch)
        } else {
            $propertyMatch = [regex]::Match($line, $propertyPattern)
            if ($propertyMatch.Success) {
                $matches.Add($propertyMatch)
            }
        }
        foreach ($inlineMatch in [regex]::Matches($line, $inlineYamlPattern)) {
            $matches.Add($inlineMatch)
        }
        foreach ($match in $matches) {
            $key = $match.Groups['key'].Value
            if ($key -notmatch $sensitiveKeyPattern -or (Test-SafeReference $match.Groups['raw'].Value)) {
                continue
            }
            $relativePath = [System.IO.Path]::GetRelativePath($rootPath, $file).Replace('\', '/')
            $findings.Add([pscustomobject]@{ Path = $relativePath; Line = $lineNumber; Key = $key })
        }
    }
}

foreach ($finding in $findings) {
    Write-Host "Sensitive literal: path=$($finding.Path) line=$($finding.Line) key=$($finding.Key)"
}

if ($findings.Count -gt 0) {
    Write-Error "Sensitive literal scan failed: count=$($findings.Count)"
    exit 1
}

Write-Host 'Sensitive literal scan passed: count=0'
