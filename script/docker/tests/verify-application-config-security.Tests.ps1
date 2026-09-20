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

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$configPath = Join-Path $repoRoot 'yudao-server\src\main\resources\application.yaml'
$expectedSources = [ordered]@{
    'mybatis-plus.encryptor.password' = 'MYBATIS_PLUS_ENCRYPTOR_PASSWORD'
    'spring.ai.qianfan.api-key' = 'QIANFAN_API_KEY'
    'spring.ai.qianfan.secret-key' = 'QIANFAN_SECRET_KEY'
    'spring.ai.zhipuai.api-key' = 'ZHIPUAI_API_KEY'
    'spring.ai.openai.api-key' = 'OPENAI_API_KEY'
    'spring.ai.anthropic.api-key' = 'ANTHROPIC_API_KEY'
    'spring.ai.stabilityai.api-key' = 'STABILITYAI_API_KEY'
    'spring.ai.dashscope.api-key' = 'DASHSCOPE_API_KEY'
    'spring.ai.minimax.api-key' = 'MINIMAX_API_KEY'
    'spring.ai.moonshot.api-key' = 'MOONSHOT_API_KEY'
    'spring.ai.deepseek.api-key' = 'DEEPSEEK_API_KEY'
    'yudao.ai.gemini.api-key' = 'GEMINI_API_KEY'
    'yudao.ai.doubao.api-key' = 'DOUBAO_API_KEY'
    'yudao.ai.hunyuan.api-key' = 'HUNYUAN_API_KEY'
    'yudao.ai.siliconflow.api-key' = 'SILICONFLOW_API_KEY'
    'yudao.ai.xinghuo.appKey' = 'XINGHUO_APP_KEY'
    'yudao.ai.xinghuo.secretKey' = 'XINGHUO_SECRET_KEY'
    'yudao.ai.baichuan.api-key' = 'BAICHUAN_API_KEY'
    'yudao.ai.midjourney.api-key' = 'MIDJOURNEY_API_KEY'
    'yudao.ai.web-search.api-key' = 'WEB_SEARCH_API_KEY'
    'yudao.project.ai.qwen.api-key' = 'DASHSCOPE_API_KEY'
    'yudao.trade.express.kd-niao.api-key' = 'KD_NIAO_API_KEY'
    'yudao.trade.express.kd100.key' = 'KD100_KEY'
    'yudao.trade.express.kd100.customer' = 'KD100_CUSTOMER'
}
$credentialNames = @('api-key', 'secret-key', 'appKey', 'secretKey', 'key', 'customer', 'password')
$credentialPrefixes = @('mybatis-plus.encryptor.', 'spring.ai.', 'yudao.ai.', 'yudao.project.ai.',
    'yudao.trade.express.')
$expectedEnableSources = [ordered]@{
    'yudao.ai.gemini.enable' = 'GEMINI_ENABLED'
    'yudao.ai.doubao.enable' = 'DOUBAO_ENABLED'
    'yudao.ai.hunyuan.enable' = 'HUNYUAN_ENABLED'
    'yudao.ai.siliconflow.enable' = 'SILICONFLOW_ENABLED'
    'yudao.ai.xinghuo.enable' = 'XINGHUO_ENABLED'
    'yudao.ai.baichuan.enable' = 'BAICHUAN_ENABLED'
    'yudao.ai.midjourney.enable' = 'MIDJOURNEY_ENABLED'
    'yudao.ai.web-search.enable' = 'WEB_SEARCH_ENABLED'
}
$expectedModelSources = [ordered]@{
    'spring.ai.model.chat' = 'SPRING_AI_MODEL_CHAT'
    'spring.ai.model.embedding' = 'SPRING_AI_MODEL_EMBEDDING'
}

Assert-True (Test-Path -LiteralPath $configPath -PathType Leaf) "Missing configuration file: $configPath"
$aiModulePomPath = Join-Path $repoRoot 'yudao-module-ai\pom.xml'
Assert-True (Test-Path -LiteralPath $aiModulePomPath -PathType Leaf) "Missing AI module POM: $aiModulePomPath"
$autoConfigurationPath = Join-Path $repoRoot `
    'yudao-module-ai\src\main\java\cn\iocoder\yudao\module\ai\framework\ai\config\AiAutoConfiguration.java'
Assert-True (Test-Path -LiteralPath $autoConfigurationPath -PathType Leaf) `
    "Missing AI auto-configuration file: $autoConfigurationPath"
$encryptTypeHandlerPath = Join-Path $repoRoot `
    'yudao-framework\yudao-spring-boot-starter-mybatis\src\main\java\cn\iocoder\yudao\framework\mybatis\core\type\EncryptTypeHandler.java'
Assert-True (Test-Path -LiteralPath $encryptTypeHandlerPath -PathType Leaf) `
    "Missing MyBatis encrypt type handler: $encryptTypeHandlerPath"

$pathAtIndent = @{}
$mappingLineByPath = @{}
$duplicateMappings = [System.Collections.Generic.List[object]]::new()
$modelMappingOccurrences = [System.Collections.Generic.List[object]]::new()
$documentNumber = 1
$findings = [System.Collections.Generic.List[object]]::new()
$enableFindings = [System.Collections.Generic.List[object]]::new()
$modelFindings = [System.Collections.Generic.List[object]]::new()
$lines = Get-Content -LiteralPath $configPath

for ($index = 0; $index -lt $lines.Count; $index++) {
    $line = $lines[$index]
    if ($line -match '^\s*---(?:\s|$)') {
        $documentNumber++
        $pathAtIndent = @{}
        $mappingLineByPath = @{}
        continue
    }
    if ($line -notmatch '^(?<spaces>\s*)(?<name>[A-Za-z0-9_-]+):(?<tail>.*)$') {
        continue
    }

    $indent = $Matches.spaces.Length
    foreach ($existingIndent in @($pathAtIndent.Keys)) {
        if ([int] $existingIndent -ge $indent) {
            $pathAtIndent.Remove($existingIndent)
        }
    }

    $name = $Matches.name
    $parentNames = @($pathAtIndent.Keys | Sort-Object | ForEach-Object { $pathAtIndent[$_] })
    $keyPath = (@($parentNames) + $name) -join '.'
    $pathAtIndent[$indent] = $name

    if ($mappingLineByPath.ContainsKey($keyPath)) {
        $duplicateMappings.Add(@{
            line = $index + 1
            key = $keyPath
            source = "duplicate-document-$documentNumber-first-$($mappingLineByPath[$keyPath])"
        })
    } else {
        $mappingLineByPath[$keyPath] = $index + 1
    }
    if ($keyPath -eq 'spring.ai.model') {
        $modelMappingOccurrences.Add(@{
            line = $index + 1
            key = $keyPath
            source = "document-$documentNumber"
        })
    }

    $tail = $Matches.tail.Trim()
    if ($expectedEnableSources.Contains($keyPath)) {
        $source = 'literal'
        if ($tail -match '^\$\{(?<environment>[A-Z][A-Z0-9_]*):false\}(?:\s+#.*)?$') {
            $source = $Matches.environment
        }
        $enableFindings.Add(@{
            line = $index + 1
            key = $keyPath
            source = $source
        })
    }
    if ($expectedModelSources.Contains($keyPath)) {
        $source = 'literal'
        if ($tail -match '^\$\{(?<environment>[A-Z][A-Z0-9_]*):none\}(?:\s+#.*)?$') {
            $source = $Matches.environment
        }
        $modelFindings.Add(@{
            line = $index + 1
            key = $keyPath
            source = $source
        })
    }

    $isThirdPartyCredential = $name -cin $credentialNames -and @($credentialPrefixes | Where-Object {
        $keyPath.StartsWith($_, [System.StringComparison]::Ordinal)
    }).Count -gt 0
    if (-not $isThirdPartyCredential) {
        continue
    }

    $source = 'literal'
    if ($tail -match '^\$\{(?<environment>[A-Z][A-Z0-9_]*):\}(?:\s+#.*)?$') {
        $source = $Matches.environment
    }
    $findings.Add(@{
        line = $index + 1
        key = $keyPath
        source = $source
    })
}

if ($duplicateMappings.Count -gt 0) {
    $duplicate = $duplicateMappings[0]
    Assert-True $false "line=$($duplicate.line) key=$($duplicate.key) source=$($duplicate.source)"
}
Assert-True ($modelMappingOccurrences.Count -eq 1) `
    "line=count key=spring.ai.model source=expected-one-actual-$($modelMappingOccurrences.Count)"

$autoConfiguration = Get-Content -LiteralPath $autoConfigurationPath -Raw
$aiModulePom = Get-Content -LiteralPath $aiModulePomPath -Raw
Assert-True ($aiModulePom.Contains('<spring-ai.version>1.1.5</spring-ai.version>')) `
    'line=pom key=spring-ai.version source=expected-1.1.5'
Assert-True ($aiModulePom.Contains('<artifactId>spring-ai-starter-model-openai</artifactId>')) `
    'line=pom key=spring-ai-starter-model-openai source=missing'
foreach ($property in $expectedEnableSources.Keys) {
    $escapedProperty = [regex]::Escape($property)
    Assert-True ($autoConfiguration -match `
        "@ConditionalOnProperty\(value\s*=\s*`"$escapedProperty`",\s*havingValue\s*=\s*`"true`"\)") `
        "line=AiAutoConfiguration key=$property source=missing-explicit-true-condition"
}
$encryptTypeHandler = Get-Content -LiteralPath $encryptTypeHandlerPath -Raw
Assert-True ($encryptTypeHandler.Contains(
    'private static final String ENCRYPTOR_PROPERTY_NAME = "mybatis-plus.encryptor.password"')) `
    'line=EncryptTypeHandler key=mybatis-plus.encryptor.password source=missing-property-binding'
Assert-True ($encryptTypeHandler.Contains('private static AES getEncryptor()')) `
    'line=EncryptTypeHandler key=mybatis-plus.encryptor.password source=missing-lazy-initializer'
Assert-True ($encryptTypeHandler.Contains('Assert.notEmpty(password')) `
    'line=EncryptTypeHandler key=mybatis-plus.encryptor.password source=missing-fail-loud-check'

$actualKeys = @($findings | ForEach-Object { $_.key })
foreach ($expectedKey in $expectedSources.Keys) {
    Assert-True ($actualKeys -contains $expectedKey) "line=missing key=$expectedKey source=missing"
}
Assert-True ($findings.Count -eq $expectedSources.Count) `
    "line=count key=api-key|secret-key source=unexpected-count"

foreach ($finding in $findings) {
    $expectedSource = $expectedSources[$finding.key]
    Assert-True ($null -ne $expectedSource) `
        "line=$($finding.line) key=$($finding.key) source=unexpected-key"
    Assert-True ($finding.source -eq $expectedSource) `
        "line=$($finding.line) key=$($finding.key) source=$($finding.source)"
    Write-Host "line=$($finding.line) key=$($finding.key) source=$($finding.source)"
}

$actualEnableKeys = @($enableFindings | ForEach-Object { $_.key })
foreach ($expectedKey in $expectedEnableSources.Keys) {
    Assert-True ($actualEnableKeys -contains $expectedKey) "line=missing key=$expectedKey source=missing"
}
Assert-True ($enableFindings.Count -eq $expectedEnableSources.Count) `
    'line=count key=yudao.ai.*.enable source=unexpected-count'

foreach ($finding in $enableFindings) {
    $expectedSource = $expectedEnableSources[$finding.key]
    Assert-True ($finding.source -eq $expectedSource) `
        "line=$($finding.line) key=$($finding.key) source=$($finding.source)"
    Write-Host "line=$($finding.line) key=$($finding.key) source=$($finding.source)"
}

$actualModelKeys = @($modelFindings | ForEach-Object { $_.key })
foreach ($expectedKey in $expectedModelSources.Keys) {
    Assert-True ($actualModelKeys -contains $expectedKey) "line=missing key=$expectedKey source=missing"
}
Assert-True ($modelFindings.Count -eq $expectedModelSources.Count) `
    'line=count key=spring.ai.model.* source=unexpected-count'

foreach ($finding in $modelFindings) {
    $expectedSource = $expectedModelSources[$finding.key]
    Assert-True ($finding.source -eq $expectedSource) `
        "line=$($finding.line) key=$($finding.key) source=$($finding.source)"
    Write-Host "line=$($finding.line) key=$($finding.key) source=$($finding.source)"
}

Write-Host '[verify-application-config-security] PASS'
