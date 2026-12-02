. "$PSScriptRoot/build-support.ps1"
Invoke-ProjectMaven @("compile", "javafx:run")
