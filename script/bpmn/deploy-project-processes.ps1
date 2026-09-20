[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string] $BaseUrl,

    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string] $Token,

    [ValidateRange(1, [long]::MaxValue)]
    [long] $TenantId = 1
)

$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$apiBaseUrl = $BaseUrl.TrimEnd('/')
$headers = @{
    Authorization = "Bearer $Token"
    'tenant-id' = [string] $TenantId
}
$processes = @(
    @{
        Key = 'project_cost_apply'
        Name = '项目费用申请审批'
        File = 'project_cost_apply.bpmn20.xml'
        Route = '/project/cost-apply'
    },
    @{
        Key = 'project_material_requisition'
        Name = '项目领料申请审批'
        File = 'project_material_requisition.bpmn20.xml'
        Route = '/project/material-requisition'
    },
    @{
        Key = 'project_plan_approval'
        Name = '项目计划审批'
        File = 'project_plan_approval.bpmn20.xml'
        Route = '/project/plan-approval'
    }
)
$roleTokens = [ordered]@{
    project_prod_admin = '__PROJECT_ROLE_PROJECT_PROD_ADMIN__'
    project_purchase = '__PROJECT_ROLE_PROJECT_PURCHASE__'
    project_finance = '__PROJECT_ROLE_PROJECT_FINANCE__'
}

function Invoke-YudaoApi {
    param(
        [Parameter(Mandatory = $true)]
        [ValidateSet('GET', 'POST', 'PUT')]
        [string] $Method,

        [Parameter(Mandatory = $true)]
        [string] $Path,

        [object] $Body
    )

    $uri = "$apiBaseUrl$Path"
    $request = @{
        Uri = $uri
        Method = $Method
        Headers = $headers
        ContentType = 'application/json; charset=utf-8'
    }
    if ($null -ne $Body) {
        $request.Body = $Body | ConvertTo-Json -Depth 20 -Compress
    }
    try {
        $response = Invoke-RestMethod @request
    } catch {
        throw "$Method $Path HTTP request failed: $($_.Exception.Message)"
    }
    if ($null -eq $response) {
        throw "$Method $Path returned an empty response"
    }
    if ([int] $response.code -ne 0) {
        throw "$Method $Path failed with code $($response.code): $($response.msg)"
    }
    return $response.data
}

function Resolve-RoleId {
    param(
        [Parameter(Mandatory = $true)]
        [string] $RoleCode
    )

    $escapedCode = [Uri]::EscapeDataString($RoleCode)
    $page = Invoke-YudaoApi -Method GET -Path "/system/role/page?code=$escapedCode&pageNo=1&pageSize=100"
    $matches = @($page.list | Where-Object { $_.code -eq $RoleCode })
    if ($matches.Count -ne 1) {
        throw "Required enabled role must resolve exactly once: $RoleCode (matches=$($matches.Count))"
    }
    if ([int] $matches[0].status -ne 0) {
        throw "Required role is disabled: $RoleCode"
    }
    if ($null -eq $matches[0].id) {
        throw "Required role has no id: $RoleCode"
    }
    return [long] $matches[0].id
}

function Write-Summary {
    param(
        [int] $Requested,
        [int] $Successful,
        [string[]] $Failures
    )

    Write-Host "[deploy-project-processes] requested=$Requested successful=$Successful failed=$($Failures.Count)"
    foreach ($failure in $Failures) {
        Write-Host "[deploy-project-processes] failure: $failure"
    }
}

$failures = @()
$roleIds = @{}
$managerUserId = $null
$modelList = @()
$preflightError = $null

try {
    foreach ($process in $processes) {
        $resourcePath = Join-Path $repoRoot "docs\bpmn\$($process.File)"
        if (-not (Test-Path -LiteralPath $resourcePath -PathType Leaf)) {
            throw "BPMN resource not found: $resourcePath"
        }
    }

    $profile = Invoke-YudaoApi -Method GET -Path '/system/user/profile/get'
    if ($null -eq $profile.id) {
        throw 'Authenticated profile has no user id'
    }
    $managerUserId = [long] $profile.id

    foreach ($roleCode in $roleTokens.Keys) {
        $roleIds[$roleCode] = Resolve-RoleId -RoleCode $roleCode
    }

    $modelList = @(Invoke-YudaoApi -Method GET -Path '/bpm/model/list')
} catch {
    $preflightError = $_.Exception.Message
}

if ($null -ne $preflightError) {
    foreach ($process in $processes) {
        $failures += "$($process.Key): preflight failed: $preflightError"
    }
    Write-Summary -Requested $processes.Count -Successful 0 -Failures $failures
    exit 1
}

$successful = 0
foreach ($process in $processes) {
    try {
        $resourcePath = Join-Path $repoRoot "docs\bpmn\$($process.File)"
        $bpmnXml = Get-Content -LiteralPath $resourcePath -Raw -Encoding UTF8
        foreach ($roleCode in $roleTokens.Keys) {
            $bpmnXml = $bpmnXml.Replace($roleTokens[$roleCode], [string] $roleIds[$roleCode])
        }
        if ($bpmnXml -match '__PROJECT_ROLE_') {
            throw 'BPMN still contains an unresolved project role token'
        }

        $payload = [ordered]@{
            key = $process.Key
            name = $process.Name
            type = 10
            formType = 20
            formCustomCreatePath = $process.Route
            formCustomViewPath = $process.Route
            visible = $true
            managerUserIds = @($managerUserId)
            allowCancelRunningProcess = $true
            allowWithdrawTask = $false
            bpmnXml = $bpmnXml
        }

        $existingModels = @($modelList | Where-Object { $_.key -eq $process.Key })
        if ($existingModels.Count -gt 1) {
            throw "Multiple models found for canonical key (count=$($existingModels.Count))"
        }
        if ($existingModels.Count -eq 0) {
            $modelId = Invoke-YudaoApi -Method POST -Path '/bpm/model/create' -Body $payload
            if ([string]::IsNullOrWhiteSpace([string] $modelId)) {
                throw 'Model creation returned an empty id'
            }
            $modelList += [pscustomobject]@{ id = [string] $modelId; key = $process.Key }
        } else {
            $modelId = [string] $existingModels[0].id
            if ([string]::IsNullOrWhiteSpace($modelId)) {
                throw 'Existing model has an empty id'
            }
            $payload.id = $modelId
            $null = Invoke-YudaoApi -Method PUT -Path '/bpm/model/update' -Body $payload
        }

        $escapedModelId = [Uri]::EscapeDataString([string] $modelId)
        $null = Invoke-YudaoApi -Method POST -Path "/bpm/model/deploy?id=$escapedModelId"

        $escapedKey = [Uri]::EscapeDataString($process.Key)
        $definition = Invoke-YudaoApi -Method GET -Path "/bpm/process-definition/get?key=$escapedKey"
        if ($null -eq $definition -or $definition.key -ne $process.Key) {
            throw 'Deployed process definition could not be resolved by canonical key'
        }
        if ($null -eq $definition.version -or [int] $definition.version -lt 1) {
            throw "Deployed process definition has an invalid version: $($definition.version)"
        }

        $successful++
        Write-Host "[deploy-project-processes] deployed key=$($process.Key) version=$($definition.version) modelId=$modelId"
    } catch {
        $failures += "$($process.Key): $($_.Exception.Message)"
    }
}

Write-Summary -Requested $processes.Count -Successful $successful -Failures $failures
if ($failures.Count -gt 0) {
    exit 1
}
exit 0
