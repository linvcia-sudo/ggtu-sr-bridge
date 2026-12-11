param(
    [Parameter(Mandatory)][string]$Jdk,
    [Parameter(Mandatory)][string]$Ggtu,
    [Parameter(Mandatory)][string]$SuperResolution,
    [Parameter(Mandatory)][string]$MixinSquared,
    [Parameter(Mandatory)][string]$SpongeMixin,
    [Parameter(Mandatory)][string]$Minecraft
)
$ErrorActionPreference = 'Stop'
$stage = Join-Path ([IO.Path]::GetTempPath()) ("ggtu-sr-build-" + [guid]::NewGuid())
$nested = New-Item -Type Directory -Path "$stage/META-INF/jars" -Force
try {
    if ((Get-FileHash -LiteralPath $MixinSquared).Hash -ne '1ECDFA399549500542F0014535E16941EB0C73FC9DD78CE59464F02D20167E30') {
        throw 'Expected the original mixinsquared-fabric-0.3.7-beta.1.jar'
    }
    $sources = (Get-ChildItem "$PSScriptRoot/src/main/java" -Recurse -Filter '*.java').FullName
    $cp = $Ggtu, $SuperResolution, $MixinSquared, $SpongeMixin, $Minecraft -join [IO.Path]::PathSeparator
    & "$Jdk/bin/javac" --release 25 -proc:none -encoding UTF-8 -classpath $cp -d $stage $sources
    if ($LASTEXITCODE) { throw 'Compilation failed' }
    Copy-Item "$PSScriptRoot/src/main/resources/*" $stage -Recurse
    Copy-Item -LiteralPath $MixinSquared -Destination "$nested/mixinsquared-fabric-0.3.7-beta.1.jar"
    $version = (Get-Content "$stage/fabric.mod.json" -Raw | ConvertFrom-Json).version
    & "$Jdk/bin/jar" --create --file "$PSScriptRoot/ggtu-sr-bridge-$version+mc26.3.jar" -C $stage .
    if ($LASTEXITCODE) { throw 'Packaging failed' }
} finally {
    $resolved = (Resolve-Path -LiteralPath $stage).Path
    if ([IO.Path]::GetDirectoryName($resolved) -eq [IO.Path]::GetTempPath().TrimEnd('\') -and
        [IO.Path]::GetFileName($resolved) -match '^ggtu-sr-build-[0-9a-f-]{36}$') {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
