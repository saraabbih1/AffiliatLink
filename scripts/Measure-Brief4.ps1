param([string]$ProjectRoot = (Split-Path $PSScriptRoot -Parent))
$ErrorActionPreference = 'Stop'
$results = foreach ($engine in @('surefire', 'failsafe')) {
    $folder = Join-Path $ProjectRoot "target/$engine-reports"
    foreach ($file in Get-ChildItem -LiteralPath $folder -Filter 'TEST-*.xml') {
        [xml]$report = Get-Content -LiteralPath $file.FullName -Raw
        $suite = $report.testsuite
        [PSCustomObject]@{
            Engine = $engine
            Class = $suite.name
            Tests = [int]$suite.tests
            Failures = [int]$suite.failures
            Errors = [int]$suite.errors
            Skipped = [int]$suite.skipped
        }
    }
}
[xml]$coverage = Get-Content -LiteralPath (Join-Path $ProjectRoot 'target/site/jacoco/jacoco.xml') -Raw
$line = $coverage.report.counter | Where-Object type -EQ 'LINE'
$covered = [int]$line.covered
$missed = [int]$line.missed
$tests = ($results | Measure-Object Tests -Sum).Sum
$failures = ($results | Measure-Object Failures -Sum).Sum
$errors = ($results | Measure-Object Errors -Sum).Sum
$skipped = ($results | Measure-Object Skipped -Sum).Sum
$summary = [PSCustomObject]@{
    Tests = $tests
    Passed = $tests - $failures - $errors - $skipped
    Failures = $failures
    Errors = $errors
    Skipped = $skipped
    CoveredLines = $covered
    MissedLines = $missed
    LineCoveragePercent = [math]::Round(100 * $covered / ($covered + $missed), 2)
    Suites = @($results)
}
$summary | ConvertTo-Json -Depth 5
if ($failures -gt 0 -or $errors -gt 0 -or $skipped -gt 0 -or $summary.LineCoveragePercent -lt 60) {
    throw 'La validation du Brief 4 contient des tests en échec/ignorés ou une couverture insuffisante.'
}
