param([switch]$Demo, [string]$ToolchainDirectory)
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path -Parent $PSScriptRoot
$taskLocal = if ($ToolchainDirectory) { (Resolve-Path -LiteralPath $ToolchainDirectory).Path } else { Join-Path $taskRoot '.local' }
$taskLocalCargo = Join-Path $taskLocal 'cargo\bin\cargo.exe'
if (Test-Path -LiteralPath $taskLocalCargo) {
    $env:CARGO_HOME = Join-Path $taskLocal 'cargo'
    $env:RUSTUP_HOME = Join-Path $taskLocal 'rustup'
    $taskCargo = $taskLocalCargo
} elseif ($env:CARGO_HOME -and (Test-Path -LiteralPath (Join-Path $env:CARGO_HOME 'bin\cargo.exe'))) {
    $taskCargo = Join-Path $env:CARGO_HOME 'bin\cargo.exe'
} else {
    $taskCargo = (Get-Command cargo -ErrorAction Stop).Source
}
foreach ($taskManifest in @('core/Cargo.toml','simulator/Cargo.toml')) {
    & $taskCargo '+1.96.0' test --locked --manifest-path (Join-Path $taskRoot $taskManifest)
    if ($LASTEXITCODE -ne 0) { throw "Tests failed: $taskManifest" }
}
if ($Demo) {
    & $taskCargo '+1.96.0' run --locked --manifest-path (Join-Path $taskRoot 'simulator/Cargo.toml')
    if ($LASTEXITCODE -ne 0) { throw 'Simulator demo failed' }
}
