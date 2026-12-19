param(
    [Parameter(Mandatory)]
    [ValidateSet('demo','accounts')]
    [string]$Edition
)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (!(Test-Path 'target/documind-*.jar')) {
        throw 'Build the application with .\mvnw.cmd clean verify first.'
    }
    $config = ".env.$Edition.local"
    if (!(Test-Path -LiteralPath $config)) {
        $bytes = New-Object byte[] 32
        $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
        $settings = @("DEMO_DB_PASSWORD=$([BitConverter]::ToString($bytes).Replace('-',''))")
        if ($Edition -eq 'accounts') {
            $settings += 'DEMO_PORT=8081', 'DEMO_PROFILE=ollama'
        }
        $settings | Set-Content -LiteralPath $config -Encoding ascii
    }
    docker compose -p "documind-$Edition" --env-file $config -f compose.demo.yaml up -d --build --wait
    if ($LASTEXITCODE -ne 0) { throw "Failed to start $Edition. Check Docker Compose logs." }
} finally {
    Pop-Location
}
