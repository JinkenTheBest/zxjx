[CmdletBinding()]
param(
    [string] $MavenCacheVolume,
    [switch] $ReuseCompiled,
    [ValidateRange(60, 7200)]
    [int] $TimeoutSeconds = 1200
)

$ErrorActionPreference = 'Stop'
if (Test-Path -LiteralPath 'Variable:\PSNativeCommandUseErrorActionPreference') {
    $PSNativeCommandUseErrorActionPreference = $false
}

$scriptName = 'verify-project-outsourcing-flow'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$projectModuleRoot = Join-Path $repoRoot 'yudao-module-project'
$runner = Join-Path $PSScriptRoot 'run-project-outsourcing-mysql-tests.ps1'
$testClasses = 'ProjectOutsourcingFlowMySqlIT,ProjectOutsourcingConcurrencyMySqlIT'
$expectedMethods = [ordered]@{
    ProjectOutsourcingFlowMySqlIT = @(
        'testProcessingFlowAndFullReversal',
        'testRepairPartialReturn',
        'testRejectCrossProject',
        'testRejectUnapprovedOrWrongPlanType',
        'testRejectInsufficientStock',
        'testRejectOverReceipt',
        'testRejectUnbalancedLoss',
        'testRejectDifferentPayloadForSameRequest',
        'testRejectUnauthorizedProject',
        'testRejectUnauthorizedRoleAction',
        'testRejectWrongReversalOrder',
        'testRejectReversalAfterTargetConsumption'
    )
    ProjectOutsourcingConcurrencyMySqlIT = @(
        'testSameRequestRaceCreatesOneFactSet',
        'testIssueRaceCannotOverspendStock',
        'testReceiptAndReconciliationSerialize',
        'testConfirmAndReverseSerialize',
        'testVendorDisableAndReleaseSerialize'
    )
}

function Assert-ExactTestMethods {
    param(
        [Parameter(Mandatory = $true)]
        [string] $ClassName,
        [Parameter(Mandatory = $true)]
        [string[]] $Expected
    )

    $reports = @(Get-ChildItem -LiteralPath $projectModuleRoot -Recurse -File `
            -Filter "TEST-*${ClassName}.xml" -ErrorAction SilentlyContinue |
        Where-Object { $_.Directory.Name -eq 'surefire-reports' })
    if ($reports.Count -eq 0) {
        throw "No Surefire report found for exact method self-check: $ClassName"
    }

    $actual = @(
        foreach ($reportFile in $reports) {
            [xml] $report = Get-Content -LiteralPath $reportFile.FullName -Raw
            foreach ($testcase in @($report.testsuite.testcase)) {
                $reportedClass = [string] $testcase.classname
                if ($reportedClass -ceq $ClassName -or
                        $reportedClass.EndsWith(".$ClassName", [System.StringComparison]::Ordinal)) {
                    [string] $testcase.name
                }
            }
        }
    )
    $differences = @(Compare-Object -ReferenceObject $Expected -DifferenceObject $actual)
    if ($actual.Count -ne $Expected.Count -or $differences.Count -ne 0) {
        $differenceText = ($differences | ForEach-Object { "$($_.SideIndicator)$($_.InputObject)" }) -join ','
        throw "Exact method self-check failed for ${ClassName}: expected=$($Expected.Count) " +
            "actual=$($actual.Count) differences=$differenceText"
    }
    Write-Host "[$scriptName] method-self-check class=$ClassName expected=$($Expected.Count) actual=$($actual.Count)"
}

if (-not (Test-Path -LiteralPath $runner -PathType Leaf)) {
    throw "Missing isolated MySQL runner: $runner"
}

$arguments = @(
    '-NoProfile',
    '-File', $runner,
    '-Focused',
    '-TestClasses', $testClasses,
    '-TimeoutSeconds', $TimeoutSeconds
)
if (-not [string]::IsNullOrWhiteSpace($MavenCacheVolume)) {
    $arguments += @('-MavenCacheVolume', $MavenCacheVolume.Trim())
}
if ($ReuseCompiled) {
    $arguments += '-ReuseCompiled'
}
$compileMode = if ($ReuseCompiled) { 'reuse' } else { 'incremental' }
Write-Host "[$scriptName] repo='$repoRoot' classes='$testClasses' compile=$compileMode timeout=${TimeoutSeconds}s"
Write-Host "[$scriptName] method-contract Flow expected=12 Concurrency expected=5"
& pwsh @arguments
$exitCode = $LASTEXITCODE
Write-Host "[$scriptName] runner-exit=$exitCode"
if ($exitCode -ne 0) {
    throw "Outsourcing flow verification failed with exit code $exitCode"
}

Assert-ExactTestMethods 'ProjectOutsourcingFlowMySqlIT' $expectedMethods.ProjectOutsourcingFlowMySqlIT
Assert-ExactTestMethods 'ProjectOutsourcingConcurrencyMySqlIT' $expectedMethods.ProjectOutsourcingConcurrencyMySqlIT

Write-Host "[$scriptName] DONE verification=PASS expected=12+5 methods=17"
