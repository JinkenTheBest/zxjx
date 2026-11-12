$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
. (Join-Path $repoRoot 'script/backend-dev-classpath.ps1')
$dependencyFile = Join-Path $repoRoot 'yudao-server/target/dev-dependencies.txt'
$jar = New-BackendDevClasspathJar -RepoRoot $repoRoot -DependencyFile $dependencyFile
$probeRoot = Join-Path $repoRoot 'yudao-server/target/dev-classpath-check'
New-Item -ItemType Directory -Path $probeRoot -Force | Out-Null
$source = @'
import java.net.URL;
public class DevClasspathProbe {
    public static void main(String[] args) throws Exception {
        if (System.getProperty("java.class.path").length() > 1024) {
            throw new AssertionError("JVM command still contains a long classpath");
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        String[] names = {
            "cn.iocoder.yudao.server.YudaoServerApplication",
            "cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO",
            "org.springframework.boot.devtools.restart.Restarter"
        };
        for (String name : names) {
            Class<?> type = Class.forName(name, false, loader);
            URL location = type.getProtectionDomain().getCodeSource().getLocation();
            if (name.contains("ProjectCostLedgerDO") && !location.toString().endsWith("/target/classes/")) {
                throw new AssertionError("Project classes loaded from stale jar: " + location);
            }
            System.out.println("Loaded " + name + " from " + location);
        }
        if (loader.getResource("application-hostdev.yaml") == null) {
            throw new AssertionError("Host configuration missing");
        }
        System.out.println("Short command, project classes, DevTools and host configuration verified.");
    }
}
'@
$sourceFile = Join-Path $probeRoot 'DevClasspathProbe.java'
[IO.File]::WriteAllText($sourceFile, $source, [Text.UTF8Encoding]::new($false))
$jdk = Join-Path $repoRoot '.local-tools/jdk8/jdk8u504-b01/bin'
& "$jdk/javac.exe" -encoding UTF-8 -d $probeRoot $sourceFile
if ($LASTEXITCODE -ne 0) { throw '启动类路径回归测试编译失败。' }
& "$jdk/java.exe" -cp "$probeRoot;$jar" DevClasspathProbe
if ($LASTEXITCODE -ne 0) { throw '启动类路径回归验证失败。' }
