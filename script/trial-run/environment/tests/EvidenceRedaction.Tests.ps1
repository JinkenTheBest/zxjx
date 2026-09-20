[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$environmentRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $environmentRoot 'EvidenceRedaction.ps1')
$failures = [System.Collections.Generic.List[string]]::new()
$samples = @(
    @{ Label = 'json-api-key'; Input = '{"apiKey":"O13_UNIT_JSON_API_KEY"}';
        Expected = '{"apiKey":"[REDACTED]"}'; Value = 'O13_UNIT_JSON_API_KEY' },
    @{ Label = 'json-password'; Input = '{"password":"O13_UNIT_JSON_PASSWORD"}';
        Expected = '{"password":"[REDACTED]"}'; Value = 'O13_UNIT_JSON_PASSWORD' },
    @{ Label = 'authorization-equals'; Input = 'Authorization=Bearer O13_UNIT_AUTH_EQUALS';
        Expected = 'Authorization=Bearer [REDACTED]'; Value = 'O13_UNIT_AUTH_EQUALS' },
    @{ Label = 'authorization-colon'; Input = 'authorization: bearer O13_UNIT_AUTH_COLON';
        Expected = 'authorization: bearer [REDACTED]'; Value = 'O13_UNIT_AUTH_COLON' },
    @{ Label = 'camel-secret-key'; Input = '{"SecretKey":"O13_UNIT_CAMEL_SECRET_KEY"}';
        Expected = '{"SecretKey":"[REDACTED]"}'; Value = 'O13_UNIT_CAMEL_SECRET_KEY' },
    @{ Label = 'camel-access-token'; Input = '{"accessToken":"O13_UNIT_CAMEL_ACCESS_TOKEN"}';
        Expected = '{"accessToken":"[REDACTED]"}'; Value = 'O13_UNIT_CAMEL_ACCESS_TOKEN' },
    @{ Label = 'upper-api-key'; Input = 'APIKEY=O13_UNIT_UPPER_API_KEY';
        Expected = 'APIKEY=[REDACTED]'; Value = 'O13_UNIT_UPPER_API_KEY' },
    @{ Label = 'snake-secret-key'; Input = 'secret_key: O13_UNIT_SNAKE_SECRET_KEY';
        Expected = 'secret_key: [REDACTED]'; Value = 'O13_UNIT_SNAKE_SECRET_KEY' },
    @{ Label = 'quoted-bearer'; Input = 'Authorization="Bearer O13_UNIT_QUOTED_BEARER"';
        Expected = 'Authorization="Bearer [REDACTED]"'; Value = 'O13_UNIT_QUOTED_BEARER' },
    @{ Label = 'quoted-token'; Input = 'Authorization=Bearer "O13_UNIT_QUOTED_TOKEN"';
        Expected = 'Authorization=Bearer "[REDACTED]"'; Value = 'O13_UNIT_QUOTED_TOKEN' }
)

foreach ($sample in $samples) {
    try {
        $protected = @(Protect-O13SensitiveText $sample.Input)
        Assert-NoO13SensitiveLiteral -Lines $protected -OutputFile 'unit-test'
        if (($protected -join "`n") -ne $sample.Expected -or
            ($protected -join "`n") -match [regex]::Escape($sample.Value)) {
            throw 'redacted structure mismatch'
        }
        $detected = $false
        try {
            Assert-NoO13SensitiveLiteral -Lines $sample.Input -OutputFile 'unit-test'
        }
        catch {
            $detected = $true
        }
        if (-not $detected) { throw 'raw sample was not detected' }
    }
    catch {
        $failures.Add("$($sample.Label): $($_.Exception.Message)")
    }
}

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Error $_ -ErrorAction Continue }
    throw "Evidence redaction tests failed: $($failures.Count) of $($samples.Count) cases failed."
}
Write-Host "Evidence redaction tests passed: $($samples.Count) cases."
