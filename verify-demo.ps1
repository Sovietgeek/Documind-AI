param([int]$Port = 8080)
$ErrorActionPreference = 'Stop'
$api = "http://127.0.0.1:$Port/api/v1"
if ((Invoke-RestMethod "$api/health").status -ne 'UP') { throw 'Application unavailable' }
if ((Invoke-RestMethod "$api/capabilities").embedding -ne 'local') { throw 'Run against the offline demo only' }
$page = 0
do {
    $rows = Invoke-RestMethod "$api/documents?page=$page"
    $sample = $rows.content | Where-Object originalFilename -eq 'DocuMind sample.pdf' | Select-Object -First 1
    $page++
} while (!$sample -and $page -lt $rows.totalPages)
if (!$sample) { throw 'Choose Try a sample PDF in the empty workspace first.' }
$document = "$api/documents/$($sample.id)"
$index = Invoke-RestMethod "$document/index-status"
if (!$index.consistent -or $index.pointCount -ne 3) { throw 'Expected three indexed sample chunks' }
$query = [Uri]::EscapeDataString('Uploads are validated by extension, content type, size, and PDF header.')
$result = Invoke-RestMethod "$document/search?query=$query"
if ($result.results[0].pageNumber -ne 2) { throw 'Unexpected top result' }
"Verified sample document $($sample.id), $($index.pointCount) vectors, top match on page 2."
