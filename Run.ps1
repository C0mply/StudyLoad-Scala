[CmdletBinding()]
param(
    [string]$InputFile = '',
    [string]$StartDate = '2026-12-07',
    [string]$EndDate = '2026-12-20',
    [string]$WeeklyLimit = '16',
    [switch]$Check
)
$ErrorActionPreference = 'Stop'
if (-not $InputFile) { $InputFile = Join-Path $PSScriptRoot 'examples/tasks.csv' }
$java21 = 'D:/Scala-Lab2-Variant2/tools/jdk-21.0.13.0.2+1/bin/java.exe'
$java = if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/java.exe'))) {
    Join-Path $env:JAVA_HOME 'bin/java.exe'
} elseif (Test-Path -LiteralPath $java21) { $java21 } else { 'java.exe' }
$jarDirectory = if ($env:SCALA_JARS) { $env:SCALA_JARS } else {
    'D:/HomeWork/Functional programming/H3/tools'
}
$jarNames = 'scala-compiler-2.13.16.jar','scala-library-2.13.16.jar','scala-reflect-2.13.16.jar'
$jars = $jarNames | ForEach-Object { Join-Path $jarDirectory $_ }
if ($jars | Where-Object { -not (Test-Path -LiteralPath $_) }) {
    throw 'Set SCALA_JARS to the Scala 2.13.16 JAR directory or use the sbt commands in README.md.'
}
$classes = Join-Path $PSScriptRoot 'target/local-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src/main/scala/studyload') -Filter '*.scala' | ForEach-Object FullName)
if ($Check) { $sources += Join-Path $PSScriptRoot 'src/test/scala/studyload/Checks.scala' }
& $java -cp ($jars -join ';') scala.tools.nsc.Main -usejavacp -encoding UTF-8 -deprecation -feature -unchecked -Werror -d $classes @sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$runtime = "$classes;$($jars[1])"
if ($Check) { & $java -cp $runtime studyload.Checks } else {
    & $java -cp $runtime studyload.Main $InputFile $StartDate $EndDate $WeeklyLimit
}
exit $LASTEXITCODE
