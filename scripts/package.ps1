[CmdletBinding()]
param([string]$Destination, [string]$JdkPath, [switch]$IncludeCoursework)
. "$PSScriptRoot/build-support.ps1"

if (!$Destination) {
    $Destination = Join-Path $ProjectRoot ("dist/" + (Get-Date -Format "yyyyMMdd-HHmmss-fff"))
}
if (!$JdkPath) { $JdkPath = Get-ProjectJdk }
$JdkPath = [IO.Path]::GetFullPath($JdkPath)
$Destination = [IO.Path]::GetFullPath($Destination)
$ProjectVersion = ([xml](Get-Content -Raw "$ProjectRoot/pom.xml")).project.version
$FxVersion = ([xml](Get-Content -Raw "$ProjectRoot/pom.xml")).project.properties.'javafx.version'
$cache = "$ProjectRoot/.cache"
$mods = "$cache/javafx-jmods-$FxVersion"
$arch = $env:PROCESSOR_ARCHITECTURE
if ($arch -ne "AMD64") { throw "Windows x64 is required for this distribution." }
if (Test-Path -LiteralPath $Destination) {
    if (@(Get-ChildItem -Force -LiteralPath $Destination).Count) { throw "Choose an empty destination: $Destination" }
}
New-Item -ItemType Directory -Force "$Destination","$cache" | Out-Null
Invoke-ProjectMaven -Goals @("verify") -JdkPath $JdkPath

if (!(Test-Path -LiteralPath "$mods/javafx.controls.jmod")) {
    $archive = "$cache/openjfx-$FxVersion-windows-x64-jmods.zip"
    $url = "https://download2.gluonhq.com/openjfx/$FxVersion/openjfx-${FxVersion}_windows-x64_bin-jmods.zip"
    if (!(Test-Path -LiteralPath $archive)) { Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $archive }
    $expected = "41c0361e1183852a3693c5d505ed4aa914bb4190e0adc51ae4db28812a48d2ae"
    if ((Get-FileHash $archive -Algorithm SHA256).Hash -ne $expected) { throw "OpenJFX jmods checksum mismatch: $archive" }
    Expand-Archive -LiteralPath $archive -DestinationPath $cache -Force
}

$jdkIdentity = (Get-FileHash -LiteralPath "$JdkPath/release" -Algorithm SHA256).Hash.Substring(0, 16).ToLowerInvariant()
$work = "$ProjectRoot/target/package-cache/$FxVersion-$jdkIdentity"
$inputRoot = "$work/input"
New-Item -ItemType Directory -Force "$inputRoot" | Out-Null
$jarName = "calculator-studio-$ProjectVersion.jar"
$gson = Get-ChildItem -LiteralPath "$ProjectRoot/target/portable-libs" -Filter "gson-*.jar" |
    Select-Object -First 1
if (!$gson) { throw "Gson was not copied to target/portable-libs." }
$inputSignature = (Get-FileHash -LiteralPath "$ProjectRoot/target/$jarName").Hash + $gson.Name + (Get-FileHash -LiteralPath $gson.FullName).Hash
$sha256 = [Security.Cryptography.SHA256]::Create()
try {
    $appHash = $sha256.ComputeHash([Text.Encoding]::UTF8.GetBytes($inputSignature))
    $appIdentity = [BitConverter]::ToString($appHash).Replace("-", "").Substring(0, 16).ToLowerInvariant()
} finally {
    $sha256.Dispose()
}
$inputDir = "$inputRoot/$appIdentity"
New-Item -ItemType Directory -Force "$inputDir" | Out-Null
Copy-Item -LiteralPath "$ProjectRoot/target/$jarName" -Destination $inputDir -Force
Copy-Item -LiteralPath $gson.FullName -Destination $inputDir -Force

$runtime = "$work/runtime"
if (!(Test-Path -LiteralPath "$runtime/bin/java.exe") -or !(Test-Path -LiteralPath "$runtime/lib/modules")) {
    if (Test-Path -LiteralPath $runtime) {
        $runtime = "$work/runtime-$([Guid]::NewGuid().ToString('N'))"
    }
    New-Item -ItemType Directory -Force $work | Out-Null
    Invoke-Checked "$JdkPath/bin/jlink.exe" @(
        "--module-path","$JdkPath/jmods;$mods","--add-modules","javafx.controls,java.desktop,java.logging,jdk.unsupported,jdk.charsets,jdk.localedata,jdk.accessibility",
        "--include-locales=en,zh","--strip-debug","--no-header-files","--no-man-pages","--compress=zip-6","--output",$runtime
    )
}
Invoke-Checked "$JdkPath/bin/jpackage.exe" @(
    "--type","app-image","--dest",$Destination,"--name","CalculatorStudio",
    "--app-version",$ProjectVersion,"--vendor","Calculator Studio","--description","Scientific calculator",
    "--main-class","studio.calc.Launcher","--main-jar",$jarName,"--input",$inputDir,"--runtime-image",$runtime,
    "--java-options","--add-modules=javafx.controls,jdk.unsupported","--java-options","--enable-native-access=javafx.graphics",
    "--icon","$ProjectRoot/packaging/CalculatorStudio.ico"
)
$appDir = Join-Path $Destination "CalculatorStudio"
Copy-Item -LiteralPath "$ProjectRoot/third-party" -Destination "$appDir/third-party" -Recurse
Copy-Item -LiteralPath "$ProjectRoot/LICENSE","$ProjectRoot/README.md" -Destination $appDir

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
function Add-ZipFile([IO.Compression.ZipArchive]$Archive, [string]$Source, [string]$Entry) {
    [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $Archive, $Source, $Entry, [IO.Compression.CompressionLevel]::Optimal
    )
}
function Add-ZipTree([IO.Compression.ZipArchive]$Archive, [string]$Folder, [string]$Prefix) {
    $base = [IO.Path]::GetFullPath($Folder).TrimEnd([IO.Path]::DirectorySeparatorChar, [IO.Path]::AltDirectorySeparatorChar) + [IO.Path]::DirectorySeparatorChar
    foreach ($file in Get-ChildItem -LiteralPath $Folder -File -Recurse) {
        $relative = $file.FullName.Substring($base.Length).Replace([IO.Path]::DirectorySeparatorChar, '/')
        Add-ZipFile $Archive $file.FullName "$Prefix/$relative"
    }
}
function Write-SelectedZip([string]$File, [string[]]$Paths) {
    $archive = [IO.Compression.ZipFile]::Open($File, [IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($name in $Paths) {
            $path = "$ProjectRoot/$name"
            if ((Get-Item -LiteralPath $path).PSIsContainer) {
                Add-ZipTree $archive $path "CalculatorStudio/$name"
            } else {
                Add-ZipFile $archive $path "CalculatorStudio/$name"
            }
        }
    } finally {
        $archive.Dispose()
    }
}
$binaryZip = "$Destination/CalculatorStudio-$ProjectVersion-Windows-x64.zip"
[IO.Compression.ZipFile]::CreateFromDirectory($appDir, $binaryZip, [IO.Compression.CompressionLevel]::Optimal, $true)
$sourceZip = "$Destination/CalculatorStudio-$ProjectVersion-source.zip"
Write-SelectedZip $sourceZip @(".mvn",".gitignore","pom.xml","mvnw","mvnw.cmd","src","scripts","packaging","README.md","LICENSE","third-party")
Write-Output $appDir
Write-Output $binaryZip
Write-Output $sourceZip
if ($IncludeCoursework) {
$courseZip = "$Destination/CalculatorStudio-$ProjectVersion-coursework.zip"
    $archive = [IO.Compression.ZipFile]::Open($courseZip, [IO.Compression.ZipArchiveMode]::Create)
    try {
        Add-ZipFile $archive $binaryZip "CalculatorStudio-Coursework/$(Split-Path -Leaf $binaryZip)"
        Add-ZipFile $archive $sourceZip "CalculatorStudio-Coursework/$(Split-Path -Leaf $sourceZip)"
        Add-ZipFile $archive "$ProjectRoot/README.md" "CalculatorStudio-Coursework/README.md"
        foreach ($folder in @("docs", "records")) {
            $folderPath = "$ProjectRoot/$folder"
            if (Test-Path -LiteralPath $folderPath) {
                Add-ZipTree $archive $folderPath "CalculatorStudio-Coursework/$folder"
            }
        }
    } finally {
        $archive.Dispose()
    }
    Write-Output $courseZip
}
