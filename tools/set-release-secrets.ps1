# Copies the release signing values from this PC into the repository's GitHub Actions secrets.
# Nothing is printed. Run it yourself from anywhere: powershell -File tools\set-release-secrets.ps1
$ErrorActionPreference = 'Stop'
$repo = 'Nandivex-Technologies/nandi-assistant'
$android = Join-Path $PSScriptRoot '..\android'

$props = @{}
foreach ($line in Get-Content (Join-Path $android 'local.properties')) {
    if ($line -match '^\s*(RELEASE_[A-Z_]+)\s*=(.*)$') { $props[$Matches[1]] = ($Matches[2].Trim() -replace '\\(.)', '$1') }
}

function Get-Base64 ($path) { [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path $path))) }

$secrets = [ordered]@{
    RELEASE_KEYSTORE_BASE64     = Get-Base64 (Join-Path $android 'keystore\nandi-release.jks')
    RELEASE_STORE_PASSWORD      = $props['RELEASE_STORE_PASSWORD']
    RELEASE_KEY_ALIAS           = $props['RELEASE_KEY_ALIAS']
    RELEASE_KEY_PASSWORD        = $props['RELEASE_KEY_PASSWORD']
    GOOGLE_SERVICES_JSON_BASE64 = Get-Base64 (Join-Path $android 'app\google-services.json')
}

foreach ($name in $secrets.Keys) {
    if (-not $secrets[$name]) { throw "$name is empty. Check android\local.properties." }
    gh secret set $name --repo $repo --body $secrets[$name]
    if ($LASTEXITCODE -ne 0) { throw "Could not set $name." }
}
gh secret list --repo $repo
