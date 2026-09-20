[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string] $TestClasses,

    [string] $MavenCacheVolume,

    [switch] $Focused,

    [switch] $ReuseCompiled,

    [ValidateRange(60, 7200)]
    [int] $TimeoutSeconds = 1200
)

$ErrorActionPreference = 'Stop'
if (Test-Path -LiteralPath 'Variable:\PSNativeCommandUseErrorActionPreference') {
    $PSNativeCommandUseErrorActionPreference = $false
}

$scriptName = 'run-project-outsourcing-mysql-tests'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$projectModuleRoot = Join-Path $repoRoot 'yudao-module-project'
$schemaPath = Join-Path $repoRoot 'db\schema.sql'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$networkName = "zxjx-outsourcing-network-$suffix"
$mysqlContainerName = "zxjx-outsourcing-mysql-$suffix"
$mavenContainerName = "zxjx-outsourcing-maven-$suffix"
$mysqlVolumeName = "zxjx-outsourcing-mysql-$suffix"
$databaseName = 'ruoyi-vue-pro'
$waitAttempts = 60
$waitIntervalSeconds = 2

$requestedClasses = @($TestClasses.Split(',') | ForEach-Object { $_.Trim() })
if ($requestedClasses.Count -eq 0 -or ($requestedClasses | Where-Object { [string]::IsNullOrWhiteSpace($_) }).Count -gt 0) {
    throw 'TestClasses must contain one or more comma-separated test class names'
}
foreach ($testClass in $requestedClasses) {
    if ($testClass -notmatch '^[A-Za-z_$][A-Za-z0-9_$.]*$') {
        throw "Invalid test class name '$testClass'; wildcards and method selectors are not supported"
    }
}
$normalizedTestClasses = $requestedClasses -join ','

$passwordBytes = New-Object byte[] 32
$randomNumberGenerator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $randomNumberGenerator.GetBytes($passwordBytes)
} finally {
    $randomNumberGenerator.Dispose()
}
$rootPassword = 'O12-Aa9!' + ([Convert]::ToBase64String($passwordBytes).TrimEnd('=').Replace('+', 'A').Replace('/', 'b'))

$temporaryMavenCache = [string]::IsNullOrWhiteSpace($MavenCacheVolume)
if ($temporaryMavenCache) {
    $mavenCacheVolumeName = "zxjx-outsourcing-m2-$suffix"
} else {
    $mavenCacheVolumeName = $MavenCacheVolume.Trim()
}

$networkCreated = $false
$mysqlVolumeCreated = $false
$temporaryMavenCacheCreated = $false
$dockerCommandsStarted = $false
$reportCount = 0
$resultCode = 1
$selfCheckPassed = $false

function Write-StepExitCode {
    param(
        [Parameter(Mandatory = $true)]
        [string] $Step,
        [Parameter(Mandatory = $true)]
        [int] $ExitCode
    )

    Write-Host "[$scriptName] step='$Step' exit=$ExitCode"
}

function Get-SurefireReportsForClass {
    param(
        [Parameter(Mandatory = $true)]
        [string] $ClassName
    )

    $reports = @(Get-ChildItem -LiteralPath $projectModuleRoot -Recurse -File -Filter 'TEST-*.xml' -ErrorAction SilentlyContinue |
        Where-Object { $_.Directory.Name -eq 'surefire-reports' })
    return @($reports | Where-Object {
        $reportedClass = $_.BaseName.Substring('TEST-'.Length)
        $reportedClass -ceq $ClassName -or $reportedClass.EndsWith(".$ClassName", [System.StringComparison]::Ordinal)
    })
}

function Get-SurefireCount {
    param(
        [Parameter(Mandatory = $true)]
        [System.Xml.XmlElement] $Suite,
        [Parameter(Mandatory = $true)]
        [string] $Attribute,
        [Parameter(Mandatory = $true)]
        [string] $ReportPath
    )

    $value = 0
    $rawValue = $Suite.GetAttribute($Attribute)
    if ([string]::IsNullOrWhiteSpace($rawValue) -or -not [int]::TryParse($rawValue, [ref] $value) -or $value -lt 0) {
        throw "Surefire report has invalid '$Attribute' value: $ReportPath"
    }
    return $value
}

function Remove-ExactContainer {
    param(
        [Parameter(Mandatory = $true)]
        [string] $ContainerName,
        [Parameter(Mandatory = $true)]
        [string] $Label
    )

    $containerIds = @(& docker ps -aq --filter "name=^/$ContainerName$")
    $scanExitCode = $LASTEXITCODE
    Write-StepExitCode "scan exact $Label container" $scanExitCode
    if ($scanExitCode -ne 0) {
        return 1
    }
    if ($containerIds.Count -eq 0) {
        return 0
    }
    $null = & docker rm -f $ContainerName
    $removeExitCode = $LASTEXITCODE
    Write-StepExitCode "remove exact $Label container" $removeExitCode
    return $removeExitCode
}

try {
    foreach ($requiredPath in @($schemaPath, $projectModuleRoot)) {
        if (-not (Test-Path -LiteralPath $requiredPath)) {
            throw "Required path not found: $requiredPath"
        }
    }

    $dockerCommandsStarted = $true
    & docker network create $networkName
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'create isolated network' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to create Docker network $networkName"
    }
    $networkCreated = $true

    & docker volume create $mysqlVolumeName
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'create isolated MySQL volume' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to create Docker volume $mysqlVolumeName"
    }
    $mysqlVolumeCreated = $true

    if ($temporaryMavenCache) {
        & docker volume create $mavenCacheVolumeName
        $stepExitCode = $LASTEXITCODE
        Write-StepExitCode 'create temporary Maven cache volume' $stepExitCode
        if ($stepExitCode -ne 0) {
            throw "Failed to create Docker volume $mavenCacheVolumeName"
        }
        $temporaryMavenCacheCreated = $true
    } else {
        & docker volume inspect $mavenCacheVolumeName *> $null
        $stepExitCode = $LASTEXITCODE
        if ($stepExitCode -ne 0) {
            & docker volume create $mavenCacheVolumeName
            $stepExitCode = $LASTEXITCODE
            Write-StepExitCode 'create explicitly named Maven cache volume' $stepExitCode
            if ($stepExitCode -ne 0) {
                throw "Failed to create Docker volume $mavenCacheVolumeName"
            }
        } else {
            Write-StepExitCode 'reuse explicitly named Maven cache volume' 0
        }
    }

    $mysqlDataMount = "type=volume,source=$mysqlVolumeName,target=/var/lib/mysql"
    $schemaMount = "type=bind,source=$schemaPath,target=/verify/schema.sql,readonly"
    & docker run -d `
        --name $mysqlContainerName `
        --network $networkName `
        --network-alias mysql `
        --env "MYSQL_ROOT_PASSWORD=$rootPassword" `
        --env "MYSQL_DATABASE=$databaseName" `
        --mount $mysqlDataMount `
        --mount $schemaMount `
        --health-cmd 'mysqladmin ping -h 127.0.0.1 -uroot -p"$MYSQL_ROOT_PASSWORD" --silent' `
        --health-interval 2s `
        --health-timeout 5s `
        --health-retries 60 `
        --health-start-period 10s `
        mysql:8.4 `
        --character-set-server=utf8mb4 `
        --collation-server=utf8mb4_unicode_ci
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'start isolated MySQL 8.4 container' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw "Failed to start Docker container $mysqlContainerName"
    }

    $healthy = $false
    $healthStatus = 'unknown'
    for ($attempt = 1; $attempt -le $waitAttempts; $attempt++) {
        $healthOutput = @(& docker inspect --format '{{.State.Health.Status}}' $mysqlContainerName 2>&1)
        $healthExitCode = $LASTEXITCODE
        if ($healthExitCode -ne 0) {
            throw "Failed to inspect MySQL health for $mysqlContainerName"
        }
        $healthStatus = ([string]($healthOutput | Select-Object -First 1)).Trim()
        if ($healthStatus -eq 'healthy') {
            $healthy = $true
            break
        }
        if ($healthStatus -eq 'unhealthy') {
            break
        }
        Start-Sleep -Seconds $waitIntervalSeconds
    }
    Write-StepExitCode "wait for MySQL health status=$healthStatus attempt=$attempt/$waitAttempts" $(if ($healthy) { 0 } else { 1 })
    if (-not $healthy) {
        & docker logs $mysqlContainerName
        throw "MySQL did not become healthy within $($waitAttempts * $waitIntervalSeconds) seconds; status=$healthStatus"
    }

    & docker exec `
        --env "MYSQL_PWD=$rootPassword" `
        $mysqlContainerName `
        sh -c 'mysql --default-character-set=utf8mb4 -uroot "$MYSQL_DATABASE" < /verify/schema.sql'
    $stepExitCode = $LASTEXITCODE
    Write-StepExitCode 'import db/schema.sql' $stepExitCode
    if ($stepExitCode -ne 0) {
        throw 'db/schema.sql import failed'
    }

    foreach ($testClass in $requestedClasses) {
        foreach ($oldReport in @(Get-SurefireReportsForClass $testClass)) {
            Remove-Item -LiteralPath $oldReport.FullName -Force
        }
    }

    $repoMount = "type=bind,source=$repoRoot,target=/workspace"
    $mavenCacheMount = "type=volume,source=$mavenCacheVolumeName,target=/root/.m2"
    $jdbcUrl = 'jdbc:mysql://mysql:3306/ruoyi-vue-pro?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai'
    if ($Focused) {
        $focusedCompileMode = if ($ReuseCompiled) { 'reuse' } else { 'compile' }
        & docker run `
            --name $mavenContainerName `
            --network $networkName `
            --env "HANDOVER_JDBC_URL=$jdbcUrl" `
            --env 'HANDOVER_DB_USERNAME=root' `
            --env "HANDOVER_DB_PASSWORD=$rootPassword" `
            --mount $repoMount `
            --mount $mavenCacheMount `
            --workdir /workspace `
            maven:3.9.9-eclipse-temurin-8 `
            timeout --signal=TERM --kill-after=30s "${TimeoutSeconds}s" `
            sh /workspace/script/docker/run-project-outsourcing-focused-tests.sh `
            $normalizedTestClasses $focusedCompileMode
    } else {
        & docker run `
            --name $mavenContainerName `
            --network $networkName `
            --env "HANDOVER_JDBC_URL=$jdbcUrl" `
            --env 'HANDOVER_DB_USERNAME=root' `
            --env "HANDOVER_DB_PASSWORD=$rootPassword" `
            --mount $repoMount `
            --mount $mavenCacheMount `
            --workdir /workspace `
            maven:3.9.9-eclipse-temurin-8 `
            timeout --signal=TERM --kill-after=30s "${TimeoutSeconds}s" `
            mvn -q `
            -pl 'yudao-module-project/yudao-module-project-biz' `
            -am `
            '-DskipTests=false' `
            '-Dmaven.test.skip=false' `
            "-Dtest=$normalizedTestClasses" `
            '-Dsurefire.failIfNoSpecifiedTests=false' `
            clean `
            test
    }
    $mavenExitCode = $LASTEXITCODE
    Write-StepExitCode "run project biz reactor tests=$normalizedTestClasses" $mavenExitCode
    $resultCode = $mavenExitCode
    if ($mavenExitCode -eq 124 -or $mavenExitCode -eq 137) {
        Write-Host "[$scriptName] ERROR: Maven verification exceeded ${TimeoutSeconds}s"
        & docker logs $mavenContainerName
    }

    $reportValidationError = $null
    try {
        foreach ($testClass in $requestedClasses) {
            $classReports = @(Get-SurefireReportsForClass $testClass)
            if ($classReports.Count -eq 0) {
                throw "No fresh Surefire XML report found for test class $testClass"
            }

            foreach ($reportFile in $classReports) {
                [xml] $report = Get-Content -LiteralPath $reportFile.FullName -Raw
                $suite = $report.testsuite
                if ($null -eq $suite) {
                    throw "Surefire report has no testsuite root: $($reportFile.FullName)"
                }
                $tests = Get-SurefireCount $suite 'tests' $reportFile.FullName
                $skipped = Get-SurefireCount $suite 'skipped' $reportFile.FullName
                $failures = Get-SurefireCount $suite 'failures' $reportFile.FullName
                $errors = Get-SurefireCount $suite 'errors' $reportFile.FullName
                Write-Host "[$scriptName] report class=$testClass tests=$tests skipped=$skipped failures=$failures errors=$errors path='$($reportFile.FullName)'"
                if ($tests -le 0 -or $skipped -ne 0 -or $failures -ne 0 -or $errors -ne 0) {
                    throw "Surefire report rejected for ${testClass}: tests=$tests skipped=$skipped failures=$failures errors=$errors"
                }
                $reportCount++
            }
        }
    } catch {
        $reportValidationError = $_.Exception.Message
        Write-Host "[$scriptName] ERROR: $reportValidationError"
    }

    if ($mavenExitCode -ne 0) {
        throw "Maven exited with code $mavenExitCode"
    }
    if ($null -ne $reportValidationError) {
        $resultCode = 1
        throw 'Surefire report validation failed'
    }

    $resultCode = 0
    $selfCheckPassed = $true
} catch {
    Write-Host "[$scriptName] ERROR: $($_.Exception.Message)"
    if ($resultCode -eq 0) {
        $resultCode = 1
    }
} finally {
    if ($dockerCommandsStarted) {
        $cleanupExitCode = Remove-ExactContainer $mavenContainerName 'Maven'
        if ($cleanupExitCode -ne 0 -and $resultCode -eq 0) {
            $resultCode = 1
        }

        $cleanupExitCode = Remove-ExactContainer $mysqlContainerName 'MySQL'
        if ($cleanupExitCode -ne 0 -and $resultCode -eq 0) {
            $resultCode = 1
        }

        if ($networkCreated) {
            & docker network rm $networkName
            $cleanupExitCode = $LASTEXITCODE
            Write-StepExitCode 'remove isolated network' $cleanupExitCode
            if ($cleanupExitCode -ne 0 -and $resultCode -eq 0) {
                $resultCode = 1
            }
        }

        if ($mysqlVolumeCreated) {
            & docker volume rm -f $mysqlVolumeName
            $cleanupExitCode = $LASTEXITCODE
            Write-StepExitCode 'remove isolated MySQL volume' $cleanupExitCode
            if ($cleanupExitCode -ne 0 -and $resultCode -eq 0) {
                $resultCode = 1
            }
        }

        if ($temporaryMavenCacheCreated) {
            & docker volume rm -f $mavenCacheVolumeName
            $cleanupExitCode = $LASTEXITCODE
            Write-StepExitCode 'remove temporary Maven cache volume' $cleanupExitCode
            if ($cleanupExitCode -ne 0 -and $resultCode -eq 0) {
                $resultCode = 1
            }
        } elseif (-not $temporaryMavenCache) {
            Write-Host "[$scriptName] preserved explicit Maven cache volume '$mavenCacheVolumeName'"
        }
    }
}

if ($resultCode -eq 0 -and $selfCheckPassed) {
    $cacheDisposition = if ($temporaryMavenCache) { 'temporary-removed' } else { 'explicit-preserved' }
    Write-Host "[$scriptName] SELF-CHECK PASS classes=$($requestedClasses.Count) reports=$reportCount cleanup=passed mavenCache=$cacheDisposition"
    Write-Host "[$scriptName] DONE"
} else {
    Write-Host "[$scriptName] SELF-CHECK FAIL exit=$resultCode classes=$($requestedClasses.Count) reports=$reportCount"
}

exit $resultCode
