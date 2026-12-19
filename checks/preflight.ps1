# Read-only checks for the local accounts instance and the staging overlay.
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $config = '.env.accounts.local'
    if (!(Test-Path -LiteralPath $config)) { throw 'Start the accounts stack first.' }
    docker compose --env-file $config -p documind-staging -f compose.demo.yaml -f compose.staging.yaml config --quiet
    if ($LASTEXITCODE -ne 0) { throw 'Invalid staging configuration.' }
    $base = 'http://127.0.0.1:8081'
    $health = Invoke-RestMethod "$base/api/v1/health" -TimeoutSec 12
    if ($health.status -ne 'UP') { throw 'Accounts stack is not ready.' }
    $client = [System.Net.Http.HttpClientHandler]::new()
    $client.AllowAutoRedirect = $false
    $http = [System.Net.Http.HttpClient]::new($client)
    try {
        foreach ($path in '/api/v1/projects','/api/v1/operations','/api/v1/documents') {
            $result = $http.GetAsync("$base$path").GetAwaiter().GetResult()
            if ([int]$result.StatusCode -notin 302,401,403) { throw "Unexpected guest response at $path" }
            $result.Dispose()
        }
    } finally {
        $http.Dispose()
    }
    'Staging configuration validated. Local health and guest access checks passed.'
} finally {
    Pop-Location
}
