$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $ProjectRoot

if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = [Environment]::GetEnvironmentVariable("JAVA_HOME", "User")
}
if (-not $env:MAVEN_HOME) {
    $env:MAVEN_HOME = [Environment]::GetEnvironmentVariable("MAVEN_HOME", "User")
}
$env:PATH = "$env:JAVA_HOME\bin;$env:MAVEN_HOME\bin;$([Environment]::GetEnvironmentVariable('Path', 'User'));$([Environment]::GetEnvironmentVariable('Path', 'Machine'))"

Write-Host "=== 1. Running mvn clean package ==="
mvn clean package
if ($LASTEXITCODE -ne 0) { throw "mvn clean package failed." }

$ShadedJar = Join-Path $ProjectRoot "target\tibeb-desktop-1.0.0.jar"
if (-not (Test-Path $ShadedJar)) { throw "Missing shaded JAR: $ShadedJar" }

$FxModsDir = Join-Path $ProjectRoot "target\javafx-mods"
if (Test-Path $FxModsDir) { Remove-Item $FxModsDir -Recurse -Force }
mvn -q dependency:copy-dependencies "-DincludeGroupIds=org.openjfx" "-Dclassifier=win" "-DoutputDirectory=$FxModsDir"
if ($LASTEXITCODE -ne 0) { throw "Failed to resolve Windows OpenJFX runtime modules." }

Write-Host "=== 2. Discovering minimal JDK 24 runtime modules via jdeps ==="
$jdepsOut = & "$env:JAVA_HOME\bin\jdeps.exe" --multi-release 24 --module-path $FxModsDir --ignore-missing-deps --print-module-deps $ShadedJar
if ($LASTEXITCODE -ne 0) { throw "jdeps failed." }
$DetectedModules = ($jdepsOut | Select-Object -Last 1).Trim()
if (-not $DetectedModules) { throw "jdeps returned empty module list." }
$AllModules = ($DetectedModules.Split(",") + @("javafx.swing", "javafx.media", "javafx.controls", "javafx.graphics", "javafx.base")) |
    ForEach-Object { $_.Trim() } | Where-Object { $_ } | Select-Object -Unique
$Modules = $AllModules -join ","
Write-Host "Detected + JavaFX runtime modules: $Modules"

Write-Host "=== 3. Generating Windows icon (installer\tibeb.ico) ==="
$IcoPath = Join-Path $ProjectRoot "installer\tibeb.ico"
$jshellInput = "com.tibeb.ui.TibebBrandIcon.exportWindowsIco(java.nio.file.Path.of(`"$($IcoPath.Replace('\','\\'))`"));`n/exit"
$jshellInput | & "$env:JAVA_HOME\bin\jshell.exe" --class-path $ShadedJar -q
if (-not (Test-Path $IcoPath)) { throw "Failed to generate $IcoPath" }

Write-Host "=== 4. Building Windows jpackage app-image (TIBEB.exe) ==="
$InputDir = Join-Path $ProjectRoot "target\jpackage-input"
$AppImageDir = Join-Path $ProjectRoot "target\app-image"
$InstallerDir = Join-Path $ProjectRoot "target\installer"
if (Test-Path $InputDir) { Remove-Item $InputDir -Recurse -Force }
if (Test-Path $AppImageDir) { Remove-Item $AppImageDir -Recurse -Force }
if (Test-Path $InstallerDir) { Remove-Item $InstallerDir -Recurse -Force }
New-Item -ItemType Directory -Path $InputDir | Out-Null
New-Item -ItemType Directory -Path $AppImageDir | Out-Null
New-Item -ItemType Directory -Path $InstallerDir | Out-Null
Copy-Item $ShadedJar (Join-Path $InputDir "tibeb-desktop-1.0.0.jar")

& "$env:JAVA_HOME\bin\jpackage.exe" `
    --type app-image `
    --name TIBEB `
    --app-version 1.0.0 `
    --vendor TIBEB `
    --description "TIBEB - Ethiopian Artisan Digital Identity and Craft Storytelling Platform" `
    --input $InputDir `
    --main-jar tibeb-desktop-1.0.0.jar `
    --main-class com.tibeb.app.Main `
    --icon $IcoPath `
    --module-path $FxModsDir `
    --add-modules $Modules `
    --java-options "--enable-native-access=ALL-UNNAMED,javafx.graphics,javafx.media" `
    --java-options "--illegal-native-access=deny" `
    --java-options "-Dflatlaf.useNativeLibrary=false" `
    --dest $AppImageDir
if ($LASTEXITCODE -ne 0) { throw "jpackage failed." }

Write-Host "=== 5. Compiling Inno Setup 6 installer ==="
$Iscc = $null
$IsccCmd = Get-Command iscc.exe -ErrorAction SilentlyContinue
if ($IsccCmd) {
    $Iscc = $IsccCmd.Source
} else {
    $CandidateIsccPaths = @(
        (Join-Path $env:LOCALAPPDATA "Programs\Inno Setup 6\ISCC.exe"),
        (Join-Path ${env:ProgramFiles(x86)} "Inno Setup 6\ISCC.exe"),
        (Join-Path $env:ProgramFiles "Inno Setup 6\ISCC.exe")
    ) | Where-Object { $_ }
    $Iscc = $CandidateIsccPaths | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $Iscc -or -not (Test-Path $Iscc)) {
    throw "Missing Inno Setup 6 compiler (ISCC.exe). Install Inno Setup 6 or ensure iscc.exe is on PATH."
}
& $Iscc (Join-Path $ProjectRoot "installer\tibeb-installer.iss")
if ($LASTEXITCODE -ne 0) { throw "ISCC failed." }

Write-Host "=== Build Complete ==="
Get-Item (Join-Path $AppImageDir "TIBEB\TIBEB.exe"), (Join-Path $InstallerDir "TIBEB-Setup-1.0.0.exe") | Select-Object FullName, Length
