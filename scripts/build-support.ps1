$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $PSScriptRoot

function Get-ProjectJdk {
    if ($env:JAVA_HOME -and (Test-Path -LiteralPath "$env:JAVA_HOME/bin/jpackage.exe")) {
        return $env:JAVA_HOME
    }
    $java = (Get-Command java.exe -ErrorAction Stop).Source
    $savedPreference = $ErrorActionPreference
    try {
        # Java writes its property listing to stderr, including on success.
        $ErrorActionPreference = "Continue"
        $settings = & $java -XshowSettings:properties -version 2>&1 | Out-String
    } finally {
        $ErrorActionPreference = $savedPreference
    }
    if ($settings -match '(?m)^\s*java\.home\s*=\s*(.+?)\s*$') {
        $jdk = $Matches[1].Trim()
        if (Test-Path -LiteralPath "$jdk/bin/javac.exe") { return $jdk }
    }
    throw "Install a 64-bit JDK 25 and make java.exe available."
}

function Invoke-Checked([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program exited with code $LASTEXITCODE" }
}

function Invoke-ProjectMaven([string[]]$Goals, [string]$JdkPath) {
    $local = Join-Path $ProjectRoot "tools/apache-maven-3.9.11/bin/mvn.cmd"
    $exe = if (Test-Path -LiteralPath $local) { $local } else { Join-Path $ProjectRoot "mvnw.cmd" }
    $savedJdk = $env:JAVA_HOME
    $savedCache = $env:MAVEN_USER_HOME
    $previous = Get-Location
    try {
        Set-Location -LiteralPath $ProjectRoot
        $env:JAVA_HOME = if ($JdkPath) { [IO.Path]::GetFullPath($JdkPath) } else { Get-ProjectJdk }
        $env:MAVEN_USER_HOME = Join-Path $ProjectRoot ".cache"
        Invoke-Checked $exe (@("-B", "--no-transfer-progress") + $Goals)
    } finally {
        $env:JAVA_HOME = $savedJdk
        $env:MAVEN_USER_HOME = $savedCache
        Set-Location -LiteralPath $previous.Path
    }
}
