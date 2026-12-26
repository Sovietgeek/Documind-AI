param([switch]$Independent, [switch]$Blind, [switch]$Transfer, [switch]$Holdback,
      [switch]$Spatial, [switch]$Unseen, [switch]$Reserve)
$suite = "company"
foreach ($name in "reserve", "unseen", "spatial", "holdback", "transfer", "blind", "independent") {
    if ($PSBoundParameters[$name]) {
        $suite = $name
        break
    }
}
$folder = if ($suite -eq "company") { "m12" } else { "m14" }
$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot "../target/$folder"
New-Item -ItemType Directory -Path $root -Force | Out-Null
foreach ($source in Import-Csv (Join-Path $PSScriptRoot "$suite-sources.tsv") -Delimiter "`t") {
    $path = Join-Path $root ($source.file + '.pdf')
    if (!(Test-Path -LiteralPath $path)) {
        Invoke-WebRequest -Uri $source.url -OutFile $path
    }
    if ([Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($path), 0, 5) -ne "%PDF-") { throw "Unexpected file format for $path" }
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $source.sha256) {
        throw "Different PDF bytes for $($source.file). Review the source before changing the test."
    }
}
