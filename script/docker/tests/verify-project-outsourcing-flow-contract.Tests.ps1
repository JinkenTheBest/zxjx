[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

function Assert-True {
    param(
        [Parameter(Mandatory = $true)]
        [bool] $Condition,
        [Parameter(Mandatory = $true)]
        [string] $Message
    )

    if (-not $Condition) {
        throw $Message
    }
}

function Get-ScriptAst {
    param([Parameter(Mandatory = $true)][string] $Path)

    $tokens = $null
    $errors = $null
    $ast = [System.Management.Automation.Language.Parser]::ParseFile(
        $Path, [ref] $tokens, [ref] $errors)
    Assert-True ($errors.Count -eq 0) "PowerShell syntax errors in ${Path}: $($errors -join '; ')"
    return $ast
}

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$wrapperPath = Join-Path $repoRoot 'script\docker\verify-project-outsourcing-flow.ps1'
$runnerPath = Join-Path $repoRoot 'script\docker\run-project-outsourcing-mysql-tests.ps1'
$focusedRunnerPath = Join-Path $repoRoot 'script\docker\run-project-outsourcing-focused-tests.sh'
$flowPath = Join-Path $repoRoot ('yudao-module-project\yudao-module-project-biz\src\test\java\cn\iocoder\' +
    'yudao\module\project\integration\ProjectOutsourcingFlowMySqlIT.java')
$helperPath = Join-Path $repoRoot ('yudao-module-project\yudao-module-project-biz\src\test\java\cn\iocoder\' +
    'yudao\module\project\integration\ProjectOutsourcingDatabaseIntegrityAssertions.java')

foreach ($path in @($wrapperPath, $runnerPath, $focusedRunnerPath, $flowPath)) {
    Assert-True (Test-Path -LiteralPath $path -PathType Leaf) "Missing required file: $path"
}

$wrapperAst = Get-ScriptAst $wrapperPath
$runnerAst = Get-ScriptAst $runnerPath
$null = $runnerAst
$cacheParameter = @($wrapperAst.ParamBlock.Parameters | Where-Object {
    $_.Name.VariablePath.UserPath -eq 'MavenCacheVolume'
})
Assert-True ($cacheParameter.Count -eq 1) 'Wrapper must declare MavenCacheVolume exactly once'
Assert-True ($null -eq $cacheParameter[0].DefaultValue) `
    'Wrapper must not default MavenCacheVolume; omission must select runner temporary cache cleanup'
$reuseParameter = @($wrapperAst.ParamBlock.Parameters | Where-Object {
    $_.Name.VariablePath.UserPath -eq 'ReuseCompiled'
})
Assert-True ($reuseParameter.Count -eq 1) 'Wrapper must declare ReuseCompiled exactly once'

$wrapper = Get-Content -LiteralPath $wrapperPath -Raw
$runner = Get-Content -LiteralPath $runnerPath -Raw
$focusedRunner = Get-Content -LiteralPath $focusedRunnerPath -Raw
$flow = Get-Content -LiteralPath $flowPath -Raw

$flowMethods = @(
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
$concurrencyMethods = @(
    'testSameRequestRaceCreatesOneFactSet',
    'testIssueRaceCannotOverspendStock',
    'testReceiptAndReconciliationSerialize',
    'testConfirmAndReverseSerialize',
    'testVendorDisableAndReleaseSerialize'
)

foreach ($method in $flowMethods + $concurrencyMethods) {
    Assert-True ($wrapper.Contains("'$method'")) "Wrapper exact method self-check is missing $method"
}
Assert-True ($wrapper.Contains('Compare-Object')) 'Wrapper must compare the exact expected and reported method sets'
Assert-True ($wrapper.Contains('testcase')) 'Wrapper must self-check Surefire testcase method names'
Assert-True ($wrapper.Contains('expected=12')) 'Wrapper must report the exact Flow method count'
Assert-True ($wrapper.Contains('expected=5')) 'Wrapper must report the exact Concurrency method count'

Assert-True ($runner.Contains('$temporaryMavenCache = [string]::IsNullOrWhiteSpace($MavenCacheVolume)')) `
    'Runner must select a temporary Maven cache when MavenCacheVolume is omitted'
Assert-True ($runner.Contains("Write-StepExitCode 'remove temporary Maven cache volume'")) `
    'Runner must remove its temporary Maven cache'
Assert-True ($runner.Contains("preserved explicit Maven cache volume")) `
    'Runner must preserve explicitly named Maven cache volumes'
Assert-True ($focusedRunner.Contains('-Dmaven.test.skip=true install')) `
    'Focused runner must incrementally install changed reactor modules before compiling selected tests'
Assert-True (-not $focusedRunner.Contains('-Dmaven.test.skip=true clean install')) `
    'Focused runner must not erase the whole reactor before every selected-test run'
Assert-True ($focusedRunner.Contains('ProjectOutsourcingDatabaseIntegrityAssertions.java')) `
    'Focused runner must compile the full-flow integrity assertion helper'
Assert-True ($wrapper.Contains("`$arguments += '-ReuseCompiled'")) `
    'Wrapper must forward the explicit ReuseCompiled switch to the isolated runner'

Assert-True ($flow.Contains('ATTACKER_TENANT_ID')) `
    'Unauthorized project test must name the caller/attacker tenant'
Assert-True ($flow.Contains('snapshot(TENANT_ID, ATTACKER_TENANT_ID)')) `
    'Unauthorized project test must snapshot both the data-owner and caller tenants'
Assert-True ($flow.Contains('ProjectOutsourcingDatabaseIntegrityAssertions.assertNoOrphans(jdbc(), TENANT_ID)')) `
    'Full reversal test must execute the complete orphan assertion helper'
Assert-True (Test-Path -LiteralPath $helperPath -PathType Leaf) "Missing integrity assertion helper: $helperPath"
$helper = Get-Content -LiteralPath $helperPath -Raw
foreach ($requiredFragment in @(
    'project_outsourcing_receipt_consumption_mapping',
    'project_outsourcing_virtual_outflow_allocation',
    'project_outsourcing_output_cost_allocation',
    'reverse_source_id',
    "va.outflow_type='OUTSOURCING_RECEIPT'",
    'va.outflow_id=ri.receipt_id'
)) {
    Assert-True ($helper.Contains($requiredFragment)) "Integrity helper is missing: $requiredFragment"
}
Assert-True (-not $helper.Contains('ri.order_item_id=ii.order_item_id')) `
    'Integrity helper must not require produced and consumed receipt items to use the same order item'

Write-Host '[verify-project-outsourcing-flow-contract] PASS'
