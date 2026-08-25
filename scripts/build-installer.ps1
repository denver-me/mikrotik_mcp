$ErrorActionPreference = "Stop"

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw "Maven is required on PATH."
}
if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) {
    throw "JDK 17+ with jpackage is required on PATH."
}

mvn clean package

$jar = Join-Path $PSScriptRoot "..\target\mikrotik-mcp-0.1.0-SNAPSHOT-all.jar"
$output = Join-Path $PSScriptRoot "..\target\installer"
New-Item -ItemType Directory -Force -Path $output | Out-Null

jpackage `
    --type exe `
    --name "MikroTik MCP Credential Manager" `
    --app-version "0.1.0" `
    --input (Split-Path $jar) `
    --main-jar (Split-Path $jar -Leaf) `
    --main-class com.mikrotikmcp.credentials.CredentialManagerApplication `
    --dest $output `
    --win-menu `
    --win-shortcut `
    --win-dir-chooser

Write-Host "Installer created in $output"
