# Run the standalone Java tests without Gradle, Fabric or external mod JARs.
# Windows PowerShell 5.1+ / PowerShell 7+, JDK 21.
$ErrorActionPreference = 'Stop'
$javac = (Get-Command javac -CommandType Application -ErrorAction Stop).Source
$java = (Get-Command java -CommandType Application -ErrorAction Stop).Source
$version = (& $javac -version 2>&1 | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $version -notmatch 'javac\s+21(?:\.|\s|$)') {
    throw "JDK 21 required. Detected: $version"
}
$runtime = (& $java --version | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $runtime -notmatch '(?m)^(?:openjdk|java)\s+21(?:\.|\s|$)') {
    throw "Java 21 runtime required. Check PATH and JAVA_HOME."
}
$policies = @('TypeScore', 'RecoveryPolicy', 'RctAvailability', 'HealingPolicy', 'HuntPolicy', 'ProgressPolicy')
$tests = @('EngineTest') + @($policies | ForEach-Object { "${_}Test" })
$sources = @('tests/core/Engine.java')
$sources += @($tests | ForEach-Object { "tests/core/$_.java" })
$sources += @($policies | ForEach-Object { "src/main/java/autofarm/$_.java" })
$out = Join-Path ([System.IO.Path]::GetTempPath()) ('autofarm-tests-' + [Guid]::NewGuid().ToString('N'))
Push-Location -LiteralPath $PSScriptRoot
try {
    foreach ($source in $sources) {
        if (-not (Test-Path -LiteralPath $source -PathType Leaf)) {
            throw "Missing source: $source"
        }
    }
    New-Item -ItemType Directory -Path $out | Out-Null
    & $javac --release 21 -encoding UTF-8 -d $out @sources
    if ($LASTEXITCODE -ne 0) { throw "Test compilation failed ($LASTEXITCODE)." }
    foreach ($test in $tests) {
        Write-Host "`n--- $test ---"
        & $java -cp $out "autofarm.$test"
        if ($LASTEXITCODE -ne 0) { throw "$test failed ($LASTEXITCODE)." }
    }
    Write-Host "All $($tests.Count) standalone test suites passed."
    Write-Host 'This does not validate Fabric/Loom compilation or in-game behavior.'
} finally {
    Pop-Location
    if (Test-Path -LiteralPath $out) {
        Remove-Item -LiteralPath $out -Recurse -Force
    }
}
