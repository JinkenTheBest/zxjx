function New-BackendDevClasspathJar {
    param([string]$RepoRoot, [string]$DependencyFile)
    $directories = @(
        'yudao-server/target/classes',
        'yudao-module-project/yudao-module-project-api/target/classes',
        'yudao-module-project/yudao-module-project-biz/target/classes'
    )
    $entries = foreach ($directory in $directories) {
        $resolved = (Resolve-Path (Join-Path $RepoRoot $directory) -ErrorAction Stop).Path
        ([Uri]($resolved.TrimEnd('\', '/') + '/')).AbsoluteUri
    }
    $dependencies = ([IO.File]::ReadAllText($DependencyFile)).Trim().Split(';')
    foreach ($dependency in $dependencies) {
        if ([IO.Path]::GetFileName($dependency) -match '^yudao-module-project-(api|biz)-.*\.jar$') { continue }
        if (!(Test-Path -LiteralPath $dependency -PathType Leaf)) {
            throw "后端启动类路径生成失败：依赖不存在：$dependency"
        }
        $entries += ([Uri]([IO.Path]::GetFullPath($dependency))).AbsoluteUri
    }
    # Manifest续行以空格开头；URI编码保证ASCII，按70字节折行满足JAR规范。
    $line = 'Class-Path: ' + ($entries -join ' ')
    $manifest = "Manifest-Version: 1.0`r`n"
    while ($line.Length -gt 70) {
        $manifest += $line.Substring(0, 70) + "`r`n"
        $line = ' ' + $line.Substring(70)
    }
    $manifest += $line + "`r`n`r`n"
    Add-Type -AssemblyName System.IO.Compression
    $jarPath = Join-Path $RepoRoot 'yudao-server/target/dev-classpath.jar'
    $stream = [IO.File]::Open($jarPath, [IO.FileMode]::Create)
    try {
        $archive = [IO.Compression.ZipArchive]::new($stream, [IO.Compression.ZipArchiveMode]::Create)
        try {
            $entryStream = $archive.CreateEntry('META-INF/MANIFEST.MF').Open()
            try {
                $bytes = [Text.Encoding]::ASCII.GetBytes($manifest)
                $entryStream.Write($bytes, 0, $bytes.Length)
            } finally { $entryStream.Dispose() }
        } finally { $archive.Dispose() }
    } finally { $stream.Dispose() }
    return $jarPath
}
