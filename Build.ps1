param([string]$CobblemonJar)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$dest = Join-Path $PSScriptRoot 'libs\Cobblemon-fabric-1.8.4+1.21.1.jar'
if ($CobblemonJar) { Copy-Item -LiteralPath $CobblemonJar -Destination $dest -Force }
if (-not (Test-Path -LiteralPath $dest -PathType Leaf)) { throw 'Copie o JAR original do Cobblemon para libs ou use -CobblemonJar com o caminho completo.' }
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Instale um JDK 21 e configure JAVA_HOME e PATH.' }
if (-not (Get-Command javac -ErrorAction SilentlyContinue)) { throw 'O compilador javac nao foi localizado. Use um JDK 21.' }
$version = '8.12.1'
$gradleDir = Join-Path $PSScriptRoot '.build-tools'
$gradle = Join-Path $gradleDir "gradle-$version\bin\gradle.bat"
if (-not (Test-Path -LiteralPath $gradle)) {
    New-Item -ItemType Directory -Path $gradleDir -Force | Out-Null
    $zip = Join-Path $gradleDir "gradle-$version-bin.zip"
    $url = "https://services.gradle.org/distributions/gradle-$version-bin.zip"
    $checksumFile = Join-Path $gradleDir "gradle-$version-bin.zip.sha256"
    Write-Host 'Consultando checksum SHA-256 oficial do Gradle...'
    Invoke-WebRequest -UseBasicParsing -Uri "$url.sha256" -OutFile $checksumFile
    $expected = (Get-Content -LiteralPath $checksumFile -Raw).Trim()
    if ($expected -notmatch '^[a-fA-F0-9]{64}$') { throw 'Checksum oficial invalido.' }
    $download = $true
    if (Test-Path -LiteralPath $zip -PathType Leaf) {
        if ((Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash -eq $expected) {
            Write-Host 'Download anterior valido. Reutilizando ZIP do Gradle.'
            $download = $false
        } else {
            Write-Host 'Download anterior incompleto ou invalido. Baixando novamente...'
        }
    }
    if ($download) {
        Write-Host 'Baixando Gradle da distribuicao oficial...'
        Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zip
    }
    if ((Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash -ne $expected) { throw 'Checksum Gradle divergente.' }
    Write-Host 'Checksum validado. Extraindo Gradle...'
    Expand-Archive -LiteralPath $zip -DestinationPath $gradleDir -Force
}
if (-not (Test-Path -LiteralPath (Join-Path $PSScriptRoot 'gradlew.bat'))) {
    & $gradle wrapper --gradle-version $version --distribution-type bin
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao gerar Gradle Wrapper.' }
}
& (Join-Path $PSScriptRoot 'gradlew.bat') --no-daemon build --stacktrace
if ($LASTEXITCODE -ne 0) { throw 'Falha na compilacao. Envie o log de erro.' }
Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'build\libs') -Filter '*.jar' | Select-Object Name, Length, FullName
