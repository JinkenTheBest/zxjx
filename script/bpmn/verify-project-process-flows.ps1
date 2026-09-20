param(
    [Parameter(Mandatory = $true)]
    [string] $BaseUrl,
    [int] $TenantId = 1,
    [string] $Password = 'admin123',
    [Parameter(Mandatory = $true)]
    [string] $MySqlContainerName,
    [Parameter(Mandatory = $true)]
    [string] $MySqlRootPassword,
    [Parameter(Mandatory = $true)]
    [string] $MySqlDatabaseName,
    [switch] $VerifyMissingDefinitions
)

$ErrorActionPreference = 'Stop'
$requested = if ($VerifyMissingDefinitions) { 1 } else { 5 }
$successful = 0

function ConvertTo-MySqlStringLiteral {
    param([Parameter(Mandatory = $true)] [AllowEmptyString()] [string] $Value)

    $utf8Bytes = [System.Text.Encoding]::UTF8.GetBytes($Value)
    $hex = [Convert]::ToHexString($utf8Bytes)
    return "(CONVERT(X'$hex' USING utf8mb4) COLLATE utf8mb4_unicode_ci)"
}

function Invoke-MySqlQuery {
    param(
        [Parameter(Mandatory = $true)] [string] $Sql,
        [Parameter(Mandatory = $true)] [string] $Description
    )

    if ($null -eq (Get-Command docker -CommandType Application -ErrorAction SilentlyContinue)) {
        throw "Docker executable not found while trying to $Description"
    }

    $queryOutput = @()
    $queryExitCode = $null
    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $queryOutput = @(& docker exec --env "MYSQL_PWD=$MySqlRootPassword" $MySqlContainerName `
            mysql --default-character-set=utf8mb4 -uroot --batch --raw --skip-column-names `
            $MySqlDatabaseName -e $Sql 2>&1)
        $queryExitCode = $LASTEXITCODE
    } catch {
        throw "MySQL query command failed while trying to $Description`: $($_.Exception.Message)"
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }

    if ($queryExitCode -ne 0) {
        $details = if ($queryOutput.Count -gt 0) { $queryOutput -join ' | ' } else { 'no output' }
        throw "MySQL query failed while trying to $Description (exit=$queryExitCode): $details"
    }
    return @($queryOutput | ForEach-Object { [string] $_ })
}

function Assert-OperationLog {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)] [string] $ObjectCode,
        [Parameter(Mandatory = $true)] [long] $BizId,
        [Parameter(Mandatory = $true)] [string] $ActionType,
        [Parameter(Mandatory = $true)] [long] $OperatorUserId,
        [Parameter(Mandatory = $true)]
        [AllowNull()]
        [AllowEmptyString()]
        [object] $ExpectedReason,
        [Parameter(Mandatory = $true)]
        [AllowNull()]
        [AllowEmptyString()]
        [object] $ExpectedRemark
    )

    $objectCodeLiteral = ConvertTo-MySqlStringLiteral -Value $ObjectCode
    $actionTypeLiteral = ConvertTo-MySqlStringLiteral -Value $ActionType
    $whereClause = @"
tenant_id = $TenantId
  AND object_code = $objectCodeLiteral
  AND biz_id = $BizId
  AND action_type = $actionTypeLiteral
  AND deleted = b'0'
"@
    $sql = @"
SELECT COUNT(*)
FROM project_operation_log
WHERE $whereClause;
SELECT operator_user_id,
       CASE WHEN before_snapshot IS NOT NULL AND JSON_LENGTH(before_snapshot) > 0 THEN 1 ELSE 0 END,
       CASE WHEN after_snapshot IS NOT NULL AND JSON_LENGTH(after_snapshot) > 0 THEN 1 ELSE 0 END,
       CASE WHEN reason IS NULL THEN 1 ELSE 0 END,
       CASE WHEN reason IS NULL THEN '-' ELSE CONCAT('X', HEX(CONVERT(reason USING utf8mb4))) END,
       CASE WHEN remark IS NULL THEN 1 ELSE 0 END,
       CASE WHEN remark IS NULL THEN '-' ELSE CONCAT('X', HEX(CONVERT(remark USING utf8mb4))) END
FROM project_operation_log
WHERE $whereClause
ORDER BY id;
"@
    $description = "query operation log object=$ObjectCode bizId=$BizId action=$ActionType tenant=$TenantId"
    $output = @(Invoke-MySqlQuery -Sql $sql -Description $description)
    if ($output.Count -eq 0) {
        throw "Operation log query returned no count for $description"
    }

    [long] $count = 0
    if (-not [long]::TryParse(([string] $output[0]).Trim(), [ref] $count)) {
        throw "Operation log query returned an invalid count for $description`: $($output[0])"
    }
    if ($count -ne 1) {
        throw "Expected exactly one operation log for $description, got $count"
    }
    if ($output.Count -ne 2) {
        throw "Expected one operation log detail row for $description, got $($output.Count - 1)"
    }

    $fields = @(([string] $output[1]) -split "`t", 7)
    if ($fields.Count -ne 7) {
        throw "Operation log detail row has $($fields.Count) fields for $description`: $($output[1])"
    }

    [long] $actualOperatorUserId = 0
    if (-not [long]::TryParse($fields[0], [ref] $actualOperatorUserId)) {
        throw "Operation log operator_user_id is invalid for $description`: $($fields[0])"
    }
    if ($actualOperatorUserId -ne $OperatorUserId) {
        throw "Unexpected operation log operator for $description`: expected=$OperatorUserId actual=$actualOperatorUserId"
    }
    if ($fields[1] -ne '1' -or $fields[2] -ne '1') {
        throw "Operation log snapshots are empty for $description`: before=$($fields[1]) after=$($fields[2])"
    }

    $expectedReasonIsNull = $null -eq $ExpectedReason
    $actualReasonIsNull = $fields[3] -eq '1'
    if ($actualReasonIsNull -ne $expectedReasonIsNull) {
        throw "Unexpected operation log reason null state for $description`: expected=$expectedReasonIsNull actual=$actualReasonIsNull"
    }
    $expectedReasonValue = if ($expectedReasonIsNull) {
        '-'
    } else {
        $reasonBytes = [System.Text.Encoding]::UTF8.GetBytes([string] $ExpectedReason)
        'X' + [Convert]::ToHexString($reasonBytes)
    }
    if ($fields[4] -cne $expectedReasonValue) {
        throw "Unexpected operation log reason value for $description`: expected=$expectedReasonValue actual=$($fields[4])"
    }

    $expectedRemarkIsNull = $null -eq $ExpectedRemark
    $actualRemarkIsNull = $fields[5] -eq '1'
    if ($actualRemarkIsNull -ne $expectedRemarkIsNull) {
        throw "Unexpected operation log remark null state for $description`: expected=$expectedRemarkIsNull actual=$actualRemarkIsNull"
    }
    $expectedRemarkValue = if ($expectedRemarkIsNull) {
        '-'
    } else {
        $remarkBytes = [System.Text.Encoding]::UTF8.GetBytes([string] $ExpectedRemark)
        'X' + [Convert]::ToHexString($remarkBytes)
    }
    if ($fields[6] -cne $expectedRemarkValue) {
        throw "Unexpected operation log remark value for $description`: expected=$expectedRemarkValue actual=$($fields[6])"
    }

    Write-Host "[verify-project-process-flows] verified operation log action=$ActionType bizId=$BizId operator=$OperatorUserId"
}

function Invoke-YudaoApi {
    param(
        [Parameter(Mandatory = $true)] [string] $Method,
        [Parameter(Mandatory = $true)] [string] $Path,
        [string] $Token,
        [object] $Body,
        [switch] $AllowFailure
    )

    $headers = @{ 'tenant-id' = [string] $TenantId }
    if (-not [string]::IsNullOrWhiteSpace($Token)) {
        $headers.Authorization = "Bearer $Token"
    }
    $parameters = @{
        Method = $Method
        Uri = "$($BaseUrl.TrimEnd('/'))$Path"
        Headers = $headers
    }
    if ($null -ne $Body) {
        $parameters.ContentType = 'application/json; charset=utf-8'
        $parameters.Body = ($Body | ConvertTo-Json -Depth 12 -Compress)
    }
    $response = Invoke-RestMethod @parameters
    if (-not $AllowFailure -and [int] $response.code -ne 0) {
        throw "$Method $Path failed with code $($response.code): $($response.msg)"
    }
    return $response
}

function Get-Token {
    param([Parameter(Mandatory = $true)] [string] $Username)

    $response = Invoke-YudaoApi -Method POST -Path '/system/auth/login' `
        -Body @{ username = $Username; password = $Password }
    if ([string]::IsNullOrWhiteSpace($response.data.accessToken)) {
        throw "Login returned no access token for $Username"
    }
    return [string] $response.data.accessToken
}

function New-PlanAndSubmit {
    param(
        [Parameter(Mandatory = $true)] [string] $AdminToken,
        [Parameter(Mandatory = $true)] [string] $PlanNo,
        [string] $PlanType = 'purchase'
    )

    $create = Invoke-YudaoApi -Method POST -Path '/project/plan-approval/create' -Token $AdminToken -Body @{
        planNo = $PlanNo
        projectId = 910000
        planType = $PlanType
        content = 'Flowable real path verification'
    }
    $id = [long] $create.data
    Invoke-YudaoApi -Method POST -Path '/project/plan-approval/submit' -Token $AdminToken `
        -Body @{ id = $id } | Out-Null
    return $id
}

function Get-TodoTask {
    param(
        [Parameter(Mandatory = $true)] [string] $Token,
        [Parameter(Mandatory = $true)] [string] $ApplicationType,
        [Parameter(Mandatory = $true)] [long] $ApplicationId,
        [Parameter(Mandatory = $true)] [string] $TaskDefinitionKey
    )

    $path = "/project/approval/task/todo-page?applicationType=$ApplicationType&pageNo=1&pageSize=100"
    $response = Invoke-YudaoApi -Method GET -Path $path -Token $Token
    $task = @($response.data.list) | Where-Object {
        [long] $_.applicationId -eq $ApplicationId -and $_.taskDefinitionKey -eq $TaskDefinitionKey
    } | Select-Object -First 1
    if ($null -eq $task) {
        throw "Todo task not found: type=$ApplicationType applicationId=$ApplicationId key=$TaskDefinitionKey"
    }
    return $task
}

function Approve-Task {
    param(
        [Parameter(Mandatory = $true)] [string] $Token,
        [Parameter(Mandatory = $true)] [string] $ApplicationType,
        [Parameter(Mandatory = $true)] [long] $ApplicationId,
        [Parameter(Mandatory = $true)] [string] $TaskDefinitionKey,
        [Parameter(Mandatory = $true)] [string] $Reason
    )

    $task = Get-TodoTask -Token $Token -ApplicationType $ApplicationType `
        -ApplicationId $ApplicationId -TaskDefinitionKey $TaskDefinitionKey
    Invoke-YudaoApi -Method PUT -Path '/project/approval/task/approve' -Token $Token `
        -Body @{ id = $task.taskId; reason = $Reason } | Out-Null
    return [string] $task.taskId
}

function Assert-Status {
    param(
        [Parameter(Mandatory = $true)] [string] $Token,
        [Parameter(Mandatory = $true)] [string] $Path,
        [Parameter(Mandatory = $true)] [string] $Property,
        [Parameter(Mandatory = $true)] [string] $Expected
    )

    $response = Invoke-YudaoApi -Method GET -Path $Path -Token $Token
    $actual = [string] $response.data.$Property
    if ($actual -ne $Expected) {
        throw "Unexpected status for $Path`: expected=$Expected actual=$actual"
    }
    return $response.data
}

function Assert-PageTotal {
    param(
        [Parameter(Mandatory = $true)] [string] $Token,
        [Parameter(Mandatory = $true)] [string] $Path,
        [Parameter(Mandatory = $true)] [long] $Expected
    )

    $response = Invoke-YudaoApi -Method GET -Path $Path -Token $Token
    $actual = [long] $response.data.total
    if ($actual -ne $Expected) {
        throw "Unexpected page total for $Path`: expected=$Expected actual=$actual"
    }
}

function Assert-RepeatedApprovalFails {
    param(
        [Parameter(Mandatory = $true)] [string] $Token,
        [Parameter(Mandatory = $true)] [string] $TaskId
    )

    $response = Invoke-YudaoApi -Method PUT -Path '/project/approval/task/approve' -Token $Token `
        -Body @{ id = $TaskId; reason = 'repeated approval must fail' } -AllowFailure
    if ([int] $response.code -eq 0) {
        throw "Repeated approval unexpectedly succeeded for task $TaskId"
    }
}

try {
    $adminToken = Get-Token -Username 'admin'
    $stamp = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    if ($VerifyMissingDefinitions) {
        $create = Invoke-YudaoApi -Method POST -Path '/project/plan-approval/create' -Token $adminToken -Body @{
            planNo = "E2E-MISSING-DEFINITION-$stamp"
            projectId = 910000
            planType = 'purchase'
            content = 'Missing process definition verification'
            remark = 'O-T2-S5'
        }
        $planId = [long] $create.data
        $submit = Invoke-YudaoApi -Method POST -Path '/project/plan-approval/submit' -Token $adminToken `
            -Body @{ id = $planId } -AllowFailure
        if ([int] $submit.code -eq 0) {
            throw 'Plan submission unexpectedly succeeded without a deployed process definition'
        }
        $draft = Invoke-YudaoApi -Method GET -Path "/project/plan-approval/get?id=$planId" -Token $adminToken
        if ([string] $draft.data.status -ne 'draft') {
            throw "Missing-definition submission changed plan status to $($draft.data.status)"
        }
        if (-not [string]::IsNullOrWhiteSpace([string] $draft.data.processInstanceId)) {
            throw "Missing-definition submission persisted processInstanceId=$($draft.data.processInstanceId)"
        }
        $successful++
        Write-Host '[verify-project-process-flows] missing-definitions requested=1 successful=1 failed=0'
        exit 0
    }

    $leaderToken = Get-Token -Username 'bpmleader'
    $prodToken = Get-Token -Username 'bpmprod'
    $purchaseToken = Get-Token -Username 'bpmpurchase'
    $financeToken = Get-Token -Username 'bpmfinance'

    # Scenario 1: approve a purchase plan through its role branch.
    $approvedPlanId = New-PlanAndSubmit -AdminToken $adminToken -PlanNo "E2E-PLAN-APPROVE-$stamp"
    Assert-OperationLog -ObjectCode 'project_plan_approval' -BizId $approvedPlanId `
        -ActionType 'plan_submit' -OperatorUserId 1 -ExpectedReason $null -ExpectedRemark $null
    $planApproveReason = 'approved by plan_purchase'
    Approve-Task -Token $purchaseToken -ApplicationType 'plan_approval' -ApplicationId $approvedPlanId `
        -TaskDefinitionKey 'plan_purchase' -Reason $planApproveReason | Out-Null
    Assert-Status -Token $adminToken -Path "/project/plan-approval/get?id=$approvedPlanId" `
        -Property 'status' -Expected 'approved' | Out-Null
    Assert-OperationLog -ObjectCode 'project_plan_approval' -BizId $approvedPlanId `
        -ActionType 'plan_approve' -OperatorUserId 910003 `
        -ExpectedReason $null -ExpectedRemark $planApproveReason
    $successful++

    # Scenario 2: cost apply, leader -> production -> finance, with one idempotent cost ledger.
    $costCreate = Invoke-YudaoApi -Method POST -Path '/project/cost-apply/create' -Token $adminToken -Body @{
        applyNo = "E2E-COST-$stamp"
        projectId = 910000
        planApprovalId = $approvedPlanId
        applicantUserId = 1
        applicantDeptId = 103
        costType = 'transport'
        amount = 123.45
        occurDate = '2026-07-15'
        description = 'Flowable cost verification'
    }
    $costId = [long] $costCreate.data
    Invoke-YudaoApi -Method POST -Path '/project/cost-apply/submit' -Token $adminToken -Body @{ id = $costId } | Out-Null
    Assert-OperationLog -ObjectCode 'project_cost_apply' -BizId $costId `
        -ActionType 'cost_apply_submit' -OperatorUserId 1 -ExpectedReason $null -ExpectedRemark $null
    Approve-Task -Token $leaderToken -ApplicationType 'cost_apply' -ApplicationId $costId `
        -TaskDefinitionKey 'cost_dept_manager' -Reason 'approved by cost_dept_manager' | Out-Null
    Approve-Task -Token $prodToken -ApplicationType 'cost_apply' -ApplicationId $costId `
        -TaskDefinitionKey 'cost_prod_admin' -Reason 'approved by cost_prod_admin' | Out-Null
    $costApproveReason = 'approved by cost_finance'
    $costFinalTaskId = Approve-Task -Token $financeToken -ApplicationType 'cost_apply' -ApplicationId $costId `
        -TaskDefinitionKey 'cost_finance' -Reason $costApproveReason
    Assert-Status -Token $adminToken -Path "/project/cost-apply/get?id=$costId" `
        -Property 'approvalStatus' -Expected 'confirmed' | Out-Null
    Assert-OperationLog -ObjectCode 'project_cost_apply' -BizId $costId `
        -ActionType 'cost_apply_approve' -OperatorUserId 910004 `
        -ExpectedReason $costApproveReason -ExpectedRemark $null
    $costLedgerPath = "/project/cost-ledger/page?sourceType=cost_apply&sourceId=$costId&pageNo=1&pageSize=100"
    Assert-PageTotal -Token $adminToken -Path $costLedgerPath -Expected 1
    Assert-RepeatedApprovalFails -Token $financeToken -TaskId $costFinalTaskId
    Assert-OperationLog -ObjectCode 'project_cost_apply' -BizId $costId `
        -ActionType 'cost_apply_approve' -OperatorUserId 910004 `
        -ExpectedReason $costApproveReason -ExpectedRemark $null
    Assert-PageTotal -Token $adminToken -Path $costLedgerPath -Expected 1
    $successful++

    # Scenario 3: material requisition, leader -> production -> purchase, one stock and one cost effect.
    $materialCreate = Invoke-YudaoApi -Method POST -Path '/project/material-requisition/create' -Token $adminToken -Body @{
        requisitionNo = "E2E-MATERIAL-$stamp"
        projectId = 910000
        planApprovalId = $approvedPlanId
        applicantUserId = 1
        applicantDeptId = 103
        reason = 'Flowable material verification'
        items = @(@{ materialId = 910000; qty = 10; unitPrice = 5.00; remark = 'E2E' })
    }
    $materialRequisitionId = [long] $materialCreate.data
    Invoke-YudaoApi -Method POST -Path '/project/material-requisition/submit' -Token $adminToken `
        -Body @{ id = $materialRequisitionId } | Out-Null
    Assert-OperationLog -ObjectCode 'project_material_requisition' `
        -BizId $materialRequisitionId -ActionType 'material_requisition_submit' -OperatorUserId 1 `
        -ExpectedReason $null -ExpectedRemark $null
    Approve-Task -Token $leaderToken -ApplicationType 'material_requisition' `
        -ApplicationId $materialRequisitionId -TaskDefinitionKey 'material_dept_manager' `
        -Reason 'approved by material_dept_manager' | Out-Null
    Approve-Task -Token $prodToken -ApplicationType 'material_requisition' `
        -ApplicationId $materialRequisitionId -TaskDefinitionKey 'material_prod_admin' `
        -Reason 'approved by material_prod_admin' | Out-Null
    $materialApproveReason = 'approved by material_purchase'
    $materialFinalTaskId = Approve-Task -Token $purchaseToken -ApplicationType 'material_requisition' `
        -ApplicationId $materialRequisitionId -TaskDefinitionKey 'material_purchase' -Reason $materialApproveReason
    Assert-Status -Token $adminToken -Path "/project/material-requisition/get?id=$materialRequisitionId" `
        -Property 'approvalStatus' -Expected 'confirmed' | Out-Null
    Assert-OperationLog -ObjectCode 'project_material_requisition' `
        -BizId $materialRequisitionId -ActionType 'material_requisition_approve' `
        -OperatorUserId 910003 -ExpectedReason $materialApproveReason -ExpectedRemark $null
    $stockLedgerPath = "/project/stock-ledger/page?bizType=material_requisition&bizId=$materialRequisitionId&pageNo=1&pageSize=100"
    $materialCostPath = "/project/cost-ledger/page?sourceType=material_requisition&sourceId=$materialRequisitionId&pageNo=1&pageSize=100"
    Assert-PageTotal -Token $adminToken -Path $stockLedgerPath -Expected 1
    Assert-PageTotal -Token $adminToken -Path $materialCostPath -Expected 1
    $material = Invoke-YudaoApi -Method GET -Path '/project/material/get?id=910000' -Token $adminToken
    if ([decimal] $material.data.currentStock -ne [decimal] 90 -or [decimal] $material.data.availableStock -ne [decimal] 90) {
        throw "Unexpected material balance after approval: current=$($material.data.currentStock) available=$($material.data.availableStock)"
    }
    Assert-RepeatedApprovalFails -Token $purchaseToken -TaskId $materialFinalTaskId
    Assert-OperationLog -ObjectCode 'project_material_requisition' `
        -BizId $materialRequisitionId -ActionType 'material_requisition_approve' `
        -OperatorUserId 910003 -ExpectedReason $materialApproveReason -ExpectedRemark $null
    Assert-PageTotal -Token $adminToken -Path $stockLedgerPath -Expected 1
    Assert-PageTotal -Token $adminToken -Path $materialCostPath -Expected 1
    $materialAfterRepeat = Invoke-YudaoApi -Method GET -Path '/project/material/get?id=910000' -Token $adminToken
    if ([decimal] $materialAfterRepeat.data.currentStock -ne [decimal] 90) {
        throw "Repeated approval changed material stock to $($materialAfterRepeat.data.currentStock)"
    }
    $successful++

    # Scenario 4: reject a separate plan and observe the business listener status.
    $rejectedPlanId = New-PlanAndSubmit -AdminToken $adminToken -PlanNo "E2E-PLAN-REJECT-$stamp"
    $rejectTask = Get-TodoTask -Token $purchaseToken -ApplicationType 'plan_approval' `
        -ApplicationId $rejectedPlanId -TaskDefinitionKey 'plan_purchase'
    $rejectReason = 'E2E rejection'
    Invoke-YudaoApi -Method PUT -Path '/project/approval/task/reject' -Token $purchaseToken `
        -Body @{ id = $rejectTask.taskId; reason = $rejectReason } | Out-Null
    Assert-Status -Token $adminToken -Path "/project/plan-approval/get?id=$rejectedPlanId" `
        -Property 'status' -Expected 'rejected' | Out-Null
    Assert-OperationLog -ObjectCode 'project_plan_approval' -BizId $rejectedPlanId `
        -ActionType 'plan_reject' -OperatorUserId 910003 `
        -ExpectedReason $rejectReason -ExpectedRemark $null
    $successful++

    # Scenario 5: cancel a running plan through the business withdraw HTTP endpoint.
    $withdrawnPlanId = New-PlanAndSubmit -AdminToken $adminToken -PlanNo "E2E-PLAN-WITHDRAW-$stamp"
    $withdrawReason = 'E2E cancellation'
    $encodedWithdrawReason = [Uri]::EscapeDataString($withdrawReason)
    Invoke-YudaoApi -Method POST -Path "/project/plan-approval/withdraw?id=$withdrawnPlanId&reason=$encodedWithdrawReason" `
        -Token $adminToken | Out-Null
    Assert-Status -Token $adminToken -Path "/project/plan-approval/get?id=$withdrawnPlanId" `
        -Property 'status' -Expected 'withdrawn' | Out-Null
    Assert-OperationLog -ObjectCode 'project_plan_approval' -BizId $withdrawnPlanId `
        -ActionType 'plan_withdraw' -OperatorUserId 1 `
        -ExpectedReason $withdrawReason -ExpectedRemark $null
    $successful++

    Write-Host "[verify-project-process-flows] requested=5 successful=5 failed=0"
    exit 0
} catch {
    $failed = $requested - $successful
    Write-Host "[verify-project-process-flows] requested=$requested successful=$successful failed=$failed"
    Write-Host "[verify-project-process-flows] ERROR: $($_.Exception.Message)"
    exit 1
}
