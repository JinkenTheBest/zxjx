param(
    [ValidateSet('Prepare', 'Start', 'Refresh')]
    [string]$Action = 'Start'
)
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path $PSScriptRoot -Parent
$toolRoot = Join-Path $repoRoot '.local-tools'
$jdkRoot = Join-Path $toolRoot 'jdk8/jdk8u504-b01'
$maven = Join-Path $toolRoot 'apache-maven-3.9.11/bin/mvn.cmd'
if (!(Test-Path "$jdkRoot/bin/java.exe") -or !(Test-Path $maven)) {
    throw '后端开发启动失败：缺少项目.local-tools内的便携JDK8或Maven3.9.11。'
}
$previousJava = $env:JAVA_HOME
$previousPath = $env:Path
$env:JAVA_HOME = $jdkRoot
$env:Path = "$jdkRoot/bin;$previousPath"
Push-Location $repoRoot
try {
    switch ($Action) {
        'Prepare' {
            & $maven -Pdevtools -pl yudao-server -am '-Dmaven.test.skip=true' install
        }
        'Refresh' {
            & $maven -Pdevtools -pl yudao-server,yudao-module-project/yudao-module-project-biz -am '-Dmaven.test.skip=true' compile
        }
        'Start' {
            $trigger = Join-Path $repoRoot 'yudao-server/target/classes/.reloadtrigger'
            if (!(Test-Path (Split-Path $trigger -Parent))) {
                throw '后端开发启动失败：请先运行本脚本 -Action Prepare。'
            }
            # 运行类路径优先使用项目模块target/classes，启动前必须一起编译。
            & $maven -Pdevtools -pl yudao-server,yudao-module-project/yudao-module-project-biz -am '-Dmaven.test.skip=true' compile
            if ($LASTEXITCODE -ne 0) { throw '后端启动失败：项目模块编译失败，未启动服务。' }
            [IO.File]::WriteAllText($trigger, [DateTime]::UtcNow.ToString('O'))
            $dependencyFile = Join-Path $repoRoot 'yudao-server/target/dev-dependencies.txt'
            & $maven -Pdevtools -pl yudao-server '-Dmaven.test.skip=true' dependency:build-classpath `
                '-Dmdep.includeScope=runtime' "-Dmdep.outputFile=$dependencyFile"
            if ($LASTEXITCODE -ne 0) { throw '后端启动失败：编译或运行依赖解析失败。' }
            . (Join-Path $PSScriptRoot 'backend-dev-classpath.ps1')
            $classpathJar = New-BackendDevClasspathJar -RepoRoot $repoRoot -DependencyFile $dependencyFile
            & "$jdkRoot/bin/java.exe" '-Dfile.encoding=UTF-8' '-Dspring.devtools.restart.enabled=true' `
                '-Dspring.devtools.restart.trigger-file=.reloadtrigger' -cp $classpathJar `
                cn.iocoder.yudao.server.YudaoServerApplication '--spring.profiles.active=local,hostdev'
        }
    }
    if ($LASTEXITCODE -ne 0) {
        throw "后端开发操作失败：$Action，Maven退出码为$LASTEXITCODE。"
    }
    if ($Action -eq 'Refresh') {
        [IO.File]::WriteAllText((Join-Path $repoRoot 'yudao-server/target/classes/.reloadtrigger'),
            [DateTime]::UtcNow.ToString('O'))
        Write-Host '编译完成，已通知DevTools重启。请在启动终端确认重启结果。'
    }
} finally {
    Pop-Location
    $env:JAVA_HOME = $previousJava
    $env:Path = $previousPath
}
