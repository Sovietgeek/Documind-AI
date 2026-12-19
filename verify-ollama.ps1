# Run once per fresh test workspace. Creates a synthetic account and an indexed sample.
param([int]$Port = 8081, [switch]$Regression)
$ErrorActionPreference = 'Stop'
$base = "http://127.0.0.1:$Port"
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession

function Get-FormHeaders {
    $info = Invoke-RestMethod "$base/api/v1/session" -WebSession $session
    return @{'X-CSRF-TOKEN' = $info.csrf}
}

$email = "smoke-$([guid]::NewGuid())@example.invalid"
$password = [guid]::NewGuid().ToString()
$registration = @{email=$email; password=$password} | ConvertTo-Json
Invoke-RestMethod "$base/api/v1/register" -Method Post -WebSession $session -Headers (Get-FormHeaders) -ContentType 'application/json' -Body $registration
$login = @{username=$email; password=$password}
$null = Invoke-WebRequest "$base/login" -Method Post -WebSession $session -Headers (Get-FormHeaders) -Body $login
$capabilities = Invoke-RestMethod "$base/api/v1/capabilities" -WebSession $session
if ($capabilities.embedding -ne 'ollama' -or !$capabilities.chat) { throw 'Ollama profile is required.' }
$form = [System.Net.Http.MultipartFormDataContent]::new()
$pdf = [System.Net.Http.ByteArrayContent]::new([IO.File]::ReadAllBytes("$PSScriptRoot/samples/documind-sample.pdf"))
$pdf.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::new('application/pdf')
$form.Add($pdf, 'file', 'sample.pdf')
$doc = Invoke-RestMethod "$base/api/v1/documents" -Method Post -WebSession $session -Headers (Get-FormHeaders) -Body $form
$form.Dispose()
if ($doc.status -ne 'INDEXED') { throw 'Indexing did not complete.' }

function Test-DocumentAnswer([int]$TopK, [bool]$ExpectAnswer) {
    $body = @{question='Where is the extracted page text stored?'; topK=$TopK} | ConvertTo-Json
    $result = Invoke-RestMethod "$base/api/v1/documents/$($doc.id)/ask" -Method Post -WebSession $session `
        -Headers (Get-FormHeaders) -ContentType 'application/json' -Body $body
    $history = Invoke-RestMethod "$base/api/v1/conversations/$($result.conversationId)/messages" -WebSession $session
    $pages = @($history.content[1].citations | Where-Object cited | Select-Object -ExpandProperty pageNumber)
    $offered = @($result.citations | Select-Object -ExpandProperty pageNumber)
    [pscustomobject]@{
        topK = $TopK
        offeredPages = $offered
        citedPages = $pages
        answer = $result.answer
        model = $result.model
        latencyMs = $result.usage.latencyMs
    } | ConvertTo-Json -Compress
    if (!$result.model) { throw 'Expected a real model call.' }
    if ($ExpectAnswer -or $offered -contains 2) {
        if (!$result.answered -or $result.answer -notmatch 'mysql' -or $pages -notcontains 2) {
            throw 'Expected a MySQL answer citing page 2.'
        }
    } elseif ($result.answered -or $pages.Count) {
        throw 'Expected abstention when page 2 was absent.'
    }
}

try {
    Test-DocumentAnswer 3 $true
    if ($Regression) {
        foreach ($k in 3,3,1,1,1) { Test-DocumentAnswer $k ($k -eq 3) }
    }
} finally {
    $null = Invoke-WebRequest "$base/logout" -Method Post -WebSession $session -Headers (Get-FormHeaders)
}
'Verified real model output and saved page 2 citation.'
