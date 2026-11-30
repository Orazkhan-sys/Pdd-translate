# Run on the owner's Windows computer with a JDK and an authenticated GitHub CLI.
[CmdletBinding()]
param(
    [string]$Repository = 'Orazkhan-sys/Pdd-translate',
    [string]$Keystore = (Join-Path $env:USERPROFILE '.pdd-signing\pdd-upload.p12'),
    [string]$Alias = 'pdd-upload'
)
$ErrorActionPreference = 'Stop'
Get-Command gh,keytool -ErrorAction Stop | Out-Null
function Assert-Exit($step) { if ($LASTEXITCODE -ne 0) { throw "$step failed." } }
$variables = gh variable list --repo $Repository --json name,value | ConvertFrom-Json
Assert-Exit 'Reading project variables'
$pin = ($variables | Where-Object name -eq 'PDD_SIGNER_SHA256').value
$names = @(gh secret list --repo $Repository --json name --jq '.[].name')
Assert-Exit 'Reading signing-secret names'
$exists = Test-Path -LiteralPath $Keystore -PathType Leaf
if (!$exists -and ($pin -or ($names -contains 'PDD_UPLOAD_KEYSTORE_B64'))) {
    throw 'This project already has a signing identity. Supply its original keystore.'
}
if ($exists -and !$pin -and ($names -contains 'PDD_UPLOAD_KEYSTORE_B64')) {
    throw 'Signing credentials already exist without a certificate pin. Verify the existing certificate first.'
}
$secure = Read-Host 'Keystore and private key password (use at least 12 characters for a new key)' -AsSecureString
$credential = New-Object System.Net.NetworkCredential('', $secure)
$env:PDD_SIGN_SETUP_PASS = $credential.Password
if ($env:PDD_SIGN_SETUP_PASS.Length -lt 12 -and !$exists) { Remove-Item Env:PDD_SIGN_SETUP_PASS; throw 'Use at least 12 characters.' }
$certFile = [System.IO.Path]::GetTempFileName()
try {
    if (!$exists) {
        $parent = Split-Path -Parent ([IO.Path]::GetFullPath($Keystore))
        [IO.Directory]::CreateDirectory($parent) | Out-Null
        keytool -genkeypair -keystore $Keystore -storetype PKCS12 -alias $Alias -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=PDD Translator Android Upload' -storepass:env PDD_SIGN_SETUP_PASS -keypass:env PDD_SIGN_SETUP_PASS
        Assert-Exit 'Creating the signing key'
    }
    keytool -exportcert -keystore $Keystore -alias $Alias -storepass:env PDD_SIGN_SETUP_PASS -file $certFile
    Assert-Exit 'Reading the signing certificate'
    $digest = (Get-FileHash -Algorithm SHA256 -LiteralPath $certFile).Hash.ToLowerInvariant()
    if ($pin -and (($pin -replace ':','').ToLowerInvariant() -ne $digest)) { throw 'Certificate differs from the existing signer.' }
    # Standard input keeps private values out of process arguments and terminal output.
    [Convert]::ToBase64String([IO.File]::ReadAllBytes($Keystore)) | gh secret set PDD_UPLOAD_KEYSTORE_B64 --repo $Repository
    Assert-Exit 'Saving the keystore'
    $env:PDD_SIGN_SETUP_PASS | gh secret set PDD_STORE_PASSWORD --repo $Repository
    Assert-Exit 'Saving the store password'
    $env:PDD_SIGN_SETUP_PASS | gh secret set PDD_KEY_PASSWORD --repo $Repository
    Assert-Exit 'Saving the key password'
    $Alias | gh secret set PDD_KEY_ALIAS --repo $Repository
    Assert-Exit 'Saving the alias'
    gh variable set PDD_SIGNER_SHA256 --body $digest --repo $Repository
    Assert-Exit 'Saving the public certificate digest'
    Write-Host "Configured certificate SHA-256 $digest. Back up the keystore and password separately."
    gh workflow run build-apk.yml --repo $Repository --ref main
    Assert-Exit 'Starting the signed build'
} finally {
    Remove-Item Env:PDD_SIGN_SETUP_PASS -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $certFile -ErrorAction SilentlyContinue
    $secure.Dispose()
}
