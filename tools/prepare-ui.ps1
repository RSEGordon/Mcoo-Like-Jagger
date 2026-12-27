$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$source = Join-Path $root '.sandbox/hiore2/HiOre-26.70.98'
$modules = Join-Path $root '.sandbox/vue'
$revision = 'ec1f6805f405f7685b65546910b036f1a34178e9'

# Use the compiler from the same release as the client. Never update or
# reset a pre-existing source checkout.
if (-not (Test-Path -LiteralPath $source)) {
    git clone --quiet --depth 1 --branch 'v26.70.98+26.2' 'https://github.com/McooServers/HiOre.git' $source
    if ($LASTEXITCODE) { throw 'Could not download the HiOre Vue compiler.' }
}
$head = git -C $source rev-parse HEAD
if ($LASTEXITCODE -or $head -ne $revision) {
    throw "Expected HiOre v26.70.98+26.2 at $source. Existing checkout left untouched."
}

New-Item -ItemType Directory -Force -Path $modules | Out-Null
foreach ($manifest in 'package.json', 'package-lock.json') {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot "vue/$manifest") -Destination $modules
}
npm.cmd ci --prefix $modules --ignore-scripts --no-audit --no-fund --prefer-offline
if ($LASTEXITCODE) { throw 'Could not install the pinned Vue build dependencies.' }
