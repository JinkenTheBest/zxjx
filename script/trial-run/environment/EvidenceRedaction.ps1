$script:O13SensitiveKeyPattern = '(?<![A-Za-z0-9_])["'']?(?:[A-Za-z0-9_.-]*(?:api[-_.]?key|secret[-_.]?key|access[-_.]?key|client[-_.]?secret|access[-_.]?token)|password|token)["'']?(?![A-Za-z0-9_])'
$script:O13AuthorizationKeyPattern = '(?<![A-Za-z0-9_])["'']?Authorization["'']?(?![A-Za-z0-9_])'
$script:O13AuthorizationQuotedPattern = '(?i)(?<prefix>' + $script:O13AuthorizationKeyPattern + '\s*[:=]\s*)(?<quote>["''])(?<value>Bearer\s+.*?)\k<quote>'
$script:O13AuthorizationTokenQuotedPattern = '(?i)(?<prefix>' + $script:O13AuthorizationKeyPattern + '\s*[:=]\s*Bearer\s+)(?<quote>["''])(?<value>.*?)\k<quote>'
$script:O13AuthorizationBarePattern = '(?i)(?<prefix>' + $script:O13AuthorizationKeyPattern + '\s*[:=]\s*Bearer\s+)(?!["''])(?<value>\[REDACTED\]|[^\s,;}\]]+)'
$script:O13SensitiveQuotedPattern = '(?i)(?<prefix>' + $script:O13SensitiveKeyPattern + '\s*[:=]\s*)(?<quote>["''])(?<value>.*?)\k<quote>'
$script:O13SensitiveBarePattern = '(?i)(?<prefix>' + $script:O13SensitiveKeyPattern + '\s*[:=]\s*)(?!["''])(?<value>\[REDACTED\]|[^\s,;}\]]+)'

function Protect-O13SensitiveText {
    param([Parameter()] [AllowNull()] [object[]] $Lines)

    foreach ($line in @($Lines)) {
        $protected = "$line"
        $protected = [regex]::Replace($protected, $script:O13AuthorizationQuotedPattern, {
            param($match)
            $prefix = $match.Groups['prefix'].Value
            $quote = $match.Groups['quote'].Value
            $scheme = $match.Groups['value'].Value -replace '(?i)^Bearer\s+.*$', 'Bearer '
            return "$prefix$quote$scheme[REDACTED]$quote"
        })
        $protected = [regex]::Replace($protected, $script:O13AuthorizationTokenQuotedPattern, {
            param($match)
            $prefix = $match.Groups['prefix'].Value
            $quote = $match.Groups['quote'].Value
            return "$prefix$quote[REDACTED]$quote"
        })
        $protected = [regex]::Replace($protected, $script:O13AuthorizationBarePattern,
            '${prefix}[REDACTED]')
        $protected = [regex]::Replace($protected, $script:O13SensitiveQuotedPattern,
            '${prefix}${quote}[REDACTED]${quote}')
        $protected = [regex]::Replace($protected, $script:O13SensitiveBarePattern,
            '${prefix}[REDACTED]')
        $protected
    }
}

function Assert-NoO13SensitiveLiteral {
    param(
        [Parameter()] [AllowNull()] [object[]] $Lines,
        [Parameter(Mandatory)] [string] $OutputFile
    )

    $text = @($Lines) -join "`n"
    foreach ($match in [regex]::Matches($text, $script:O13AuthorizationQuotedPattern)) {
        if ($match.Groups['value'].Value -notmatch '(?i)^Bearer\s+\[REDACTED\]$') {
            throw "Sensitive literal remained after redaction: category=authorization output=$OutputFile"
        }
    }
    foreach ($pattern in @(
            $script:O13AuthorizationTokenQuotedPattern,
            $script:O13AuthorizationBarePattern,
            $script:O13SensitiveQuotedPattern,
            $script:O13SensitiveBarePattern)) {
        foreach ($match in [regex]::Matches($text, $pattern)) {
            if ($match.Groups['value'].Value -ne '[REDACTED]') {
                throw "Sensitive literal remained after redaction: category=key-value output=$OutputFile"
            }
        }
    }
}
