$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot/.."
try {
    & ./mvnw.cmd -f railway/pom.xml clean package
    if ($LASTEXITCODE) { throw 'Railway build failed.' }
    $bundle = New-Item -ItemType Directory -Force railway/target/bundle
    Copy-Item railway/target/review.jar, railway/Dockerfile, railway/railway.toml -Destination $bundle
} finally {
    Pop-Location
}
