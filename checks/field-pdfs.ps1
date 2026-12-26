# Download public originals only. Refuse a changed edition because the gold page numbers can move.
$ErrorActionPreference = "Stop"
$directory = Join-Path $PSScriptRoot "../target/m9"
New-Item -ItemType Directory -Force -Path $directory | Out-Null
$base = "https://www.dol.gov/sites/dolgov/files/WHD/legacy/files"
$files = @(
    @("fw4r", "https://www.irs.gov/pub/irs-pdf/fw4r.pdf", "5712f722c5f4f83d8de902ed54d45c5bdc9586e058b52b7f561e447f922ac048"),
    @("fw4v", "https://www.irs.gov/pub/irs-pdf/fw4v.pdf", "59a5efd8e791e5c23ce6a2514a87dd2eacd89364ce165c9b1e46d06cb750e6bd"),
    @("f8863", "https://www.irs.gov/pub/irs-pdf/f8863.pdf", "290771de5dbbbede2de9e7cb2ba8a7d51a08aa10e89b4ed74cfdbdb631af167f"),
    @("f8880", "https://www.irs.gov/pub/irs-pdf/f8880.pdf", "a85be44f0743eb3c4df9cb7523b452553275fc6725e6cf9ad28b63c7354a4802"),
    @("f4506t", "https://www.irs.gov/pub/irs-pdf/f4506t.pdf", "4de7303eee766f31deb9afbb66aa538e8e04909d31307c494b328e69fbbe634e"),
    @("f843", "https://www.irs.gov/pub/irs-pdf/f843.pdf", "03ca49bde54cbde77b927968f632f459eb83506de5dde29e874fb59d4dd95bfc"),
    @("irs", "https://www.irs.gov/pub/irs-pdf/fw9.pdf", "2d420cbb4123dcf1fb82595b2359cfbb5d81f00b9df9d359fcc7af361d093f53"),
    @("irssp", "https://www.irs.gov/pub/irs-pdf/fw9sp.pdf", "ee086e2aa83fb662723b5e2641d9487162a7a9fdc153a84df7c88aa5e1ab9d6c"),
    @("0", "$base/employeeguide.pdf", "911C8C2635A739E2255DAF91FDA3F703272B6E20352E39D4153BE1A360F1463E"),
    @("fmlasp", "$base/fmlasp.pdf", "5E971429F20A8FD476F0D7B2F165105F9B4D7AE1E0A3B42D6AF6748B99E47017"),
    @("minwagesp", "$base/minwagesp.pdf", "631E03B3300F34C430477A63989AAE43D6A0439AED931A589B10A441D2B8BD8E"),
    @("3", "$base/minwagep.pdf", "2942FD7D91BC0C6380CE937F55D2F042DB4B162CB9B10E20C22536272BCE1B89"),
    @("hindi", "https://dol.ny.gov/system/files/documents/2026/02/p750e-s-12-25_en-hi.pdf", "12985592AFB0069BD4FF8260566319EF22161B6C9FA1E441B13C9C18674EE2F3")
)
foreach ($entry in $files) {
    $name, $url, $expected = $entry
    $path = Join-Path $directory "$name.pdf"
    if (!(Test-Path -LiteralPath $path)) {
        Invoke-WebRequest -Uri $url -OutFile $path
    }
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $expected) {
        throw "Unexpected edition of $name.pdf. Verify the labels before changing the manifest."
    }
    Write-Output "Verified $name.pdf"
}
