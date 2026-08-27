$ErrorActionPreference = "Stop"

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$wixVersion = "5.0.2"
$installerVersion = "0.4.0"

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw "Maven is required on PATH."
}
if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) {
    throw "JDK 17+ with jpackage is required on PATH."
}

# WiX 4/5 installs wix.exe but may not add its bin directory to PATH.
if (-not (Get-Command wix -ErrorAction SilentlyContinue)) {
    $wixCandidates = @(
        (Join-Path $env:ProgramFiles "WiX Toolset v5.0\bin"),
        (Join-Path $env:ProgramFiles "WiX Toolset v4.0\bin"),
        (Join-Path ${env:ProgramFiles(x86)} "WiX Toolset v3.11\bin")
    )
    foreach ($wixBin in $wixCandidates) {
        if (Test-Path (Join-Path $wixBin "wix.exe")) {
            $env:Path = "$wixBin;$env:Path"
            break
        }
    }
}

if (-not (Get-Command wix -ErrorAction SilentlyContinue) -and
    (-not (Get-Command candle -ErrorAction SilentlyContinue) -or
     -not (Get-Command light -ErrorAction SilentlyContinue))) {
    throw "WiX Toolset is required. WiX 5 should provide wix.exe; WiX 3 should provide candle.exe and light.exe."
}

if (Get-Command wix -ErrorAction SilentlyContinue) {
    # Remove only the damaged WiX 7 entries that conflict with jpackage's
    # unversioned UI/Util extension lookup. The valid WiX 5 entries remain.
    & wix extension remove --global "WixToolset.Util.wixext/7.0.0" *> $null
    & wix extension remove --global "WixToolset.UI.wixext/7.0.0" *> $null

    $installedExtensions = (& wix extension list --global 2>&1 | Out-String)
    foreach ($extension in @("WixToolset.Util.wixext", "WixToolset.UI.wixext")) {
        if ($installedExtensions -notmatch [regex]::Escape("$extension $wixVersion")) {
            & wix extension add --global "$extension/$wixVersion"
            if ($LASTEXITCODE -ne 0) {
                throw "Could not install $extension/$wixVersion into the global WiX extension cache."
            }
        }
    }
}

# Do not use `clean` here: Windows Explorer/Defender can briefly hold the
# previously generated installer directory open. Maven's compiler and shade
# phases still rebuild changed sources and replace the packaged JAR.
mvn package
if ($LASTEXITCODE -ne 0) {
    throw "Maven build failed with exit code $LASTEXITCODE. The installer was not attempted."
}

$jar = Get-ChildItem -LiteralPath (Join-Path $projectRoot "target") `
    -Filter "mikrotik-mcp-*-all.jar" -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if ($null -eq $jar) {
    throw "Maven completed without producing a shaded mikrotik-mcp JAR"
}
$output = Join-Path $projectRoot "target\installer"
$packageInput = Join-Path $projectRoot "target\jpackage-input-$installerVersion"
$mcpLauncher = Join-Path $projectRoot "scripts\mcp-server-launcher.properties"
New-Item -ItemType Directory -Force -Path $output | Out-Null
New-Item -ItemType Directory -Force -Path $packageInput | Out-Null
Copy-Item -LiteralPath $jar.FullName -Destination (Join-Path $packageInput $jar.Name) -Force

jpackage `
    --type exe `
    --name "MikroTik MCP Credential Manager" `
    --app-version $installerVersion `
    --input $packageInput `
    --main-jar $jar.Name `
    --main-class com.mikrotikmcp.credentials.CredentialManagerApplication `
    --add-launcher "MikroTik MCP Server=$mcpLauncher" `
    --dest $output `
    --verbose `
    --win-menu `
    --win-shortcut `
    --win-dir-chooser

if ($LASTEXITCODE -ne 0) {
    throw "jpackage failed with exit code $LASTEXITCODE. Install WiX Toolset and ensure wix.exe or candle.exe/light.exe is on PATH."
}

$installer = Get-ChildItem -LiteralPath $output `
    -Filter "MikroTik MCP Credential Manager-$installerVersion.exe" -File | Select-Object -First 1
if ($null -eq $installer) {
    throw "jpackage completed without producing an .exe in $output"
}

Write-Host "Installer created: $($installer.FullName)"
