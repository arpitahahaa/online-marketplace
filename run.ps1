$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
$mavenLocal = Join-Path $PSScriptRoot '.tools\apache-maven-3.9.16\bin\mvn.cmd'
if (Test-Path -LiteralPath $mavenLocal) {
    & $mavenLocal '-Dmaven.repo.local=.m2repo' -q -DskipTests package
} elseif (Get-Command mvn -ErrorAction SilentlyContinue) {
    mvn '-Dmaven.repo.local=.m2repo' -q -DskipTests package
} else {
    throw 'Maven is required. Install Maven 3.9+ or place it in .tools\apache-maven-3.9.16.'
}
java -jar (Join-Path $PSScriptRoot 'target\marketplace-1.0.0.jar')
} finally {
    Pop-Location
}
