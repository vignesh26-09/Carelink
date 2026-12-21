param([switch]$ConfigureGoogle, [System.Net.IPAddress]$LanAddress)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$application = 'carelink-app'
$image = 'carelink:local'
$baseUrl = 'http://127.0.0.1:10000'
$publishPorts = @('--publish', '127.0.0.1:10000:10000')
$allowedOrigins = $baseUrl
$signInUrl = "$baseUrl/"
if ($LanAddress) {
    if ($LanAddress.AddressFamily -ne [System.Net.Sockets.AddressFamily]::InterNetwork -or $LanAddress.ToString() -eq '0.0.0.0') {
        throw 'Specify the laptop Wi-Fi IPv4 address.'
    }
    $lanUrl = "http://${LanAddress}:10000"
    $publishPorts += @('--publish', "${LanAddress}:10000:10000")
    $allowedOrigins = "$baseUrl,$lanUrl"
    $signInUrl = "$lanUrl/"
}

function Get-LocalSetting([string]$name, [string]$aliasName) {
    foreach ($scope in 'Process', 'User') {
        foreach ($setting in $name, $aliasName) {
            if (!$setting) { continue }
            $value = [Environment]::GetEnvironmentVariable($setting, $scope)
            if (![string]::IsNullOrWhiteSpace($value)) { return $value }
        }
    }
}

$gmailUser = Get-LocalSetting 'GMAIL_USER' 'MAIL_USERNAME'
$gmailPassword = Get-LocalSetting 'GMAIL_APP_PASSWORD' 'MAIL_PASSWORD'
if ([string]::IsNullOrWhiteSpace($gmailUser) -or [string]::IsNullOrWhiteSpace($gmailPassword)) {
    throw 'Run this from the PowerShell window with your Gmail environment variables. The existing container is unchanged.'
}
try { $gmailUser = [Net.Mail.MailAddress]::new($gmailUser.Trim()).Address }
catch { throw 'The Gmail sender setting must be an email address.' }

$secretFile = Join-Path $projectRoot '.local-docker-secrets.xml'
$settings = Import-Clixml -LiteralPath $secretFile
if (!$settings.DataEncryptionKey) {
    $key = [byte[]]::new(32)
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($key) } finally { $rng.Dispose() }
    $settings | Add-Member -NotePropertyName DataEncryptionKey -NotePropertyValue (ConvertTo-SecureString ([Convert]::ToBase64String($key)) -AsPlainText -Force)
    $settings | Export-Clixml -LiteralPath "$secretFile.new"
    [IO.File]::Replace("$secretFile.new", $secretFile, $null)
}
docker image inspect $image --format '{{.Id}}' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'The local CareLink image is missing. Build it before launching.' }
$databaseHealth = docker inspect --format '{{.State.Health.Status}}' carelink-local-db-1
if ($LASTEXITCODE -ne 0 -or $databaseHealth -ne 'healthy') { throw 'The CareLink PostgreSQL container is not healthy.' }

$existing = docker ps -a --filter "name=^/$application$" --format '{{.Names}}'
if ($LASTEXITCODE -ne 0) { throw 'Could not list Docker containers.' }
if ($existing) {
    $existing = docker inspect --format '{{.Config.Image}} {{.State.Status}}' $application
    if ($LASTEXITCODE -ne 0) { throw 'Could not verify the existing CareLink container.' }
}
if ($existing -and $existing -notmatch '^carelink:local (running|exited|created)$') {
    throw 'The existing carelink-app container does not match this local launcher.'
}

$googleId = Get-LocalSetting 'GOOGLE_CLIENT_ID'
$googleSecret = Get-LocalSetting 'GOOGLE_CLIENT_SECRET'
if ($ConfigureGoogle) {
    $googleId = Read-Host 'Google OAuth Web application Client ID'
    $privateSecret = Read-Host 'Google OAuth Client secret' -AsSecureString
    $googleSecret = [Net.NetworkCredential]::new('', $privateSecret).Password
    if ([string]::IsNullOrWhiteSpace($googleId) -or [string]::IsNullOrWhiteSpace($googleSecret)) {
        throw 'Enter both Google OAuth credentials before starting CareLink.'
    }
} elseif ([bool]$googleId -ne [bool]$googleSecret) {
    throw 'Set both Google OAuth environment variables or run this launcher with -ConfigureGoogle.'
}

$previousValues = @{}
foreach ($variable in 'DB_PASSWORD', 'JWT_SECRET', 'DATA_ENCRYPTION_KEY', 'GMAIL_USER', 'GMAIL_APP_PASSWORD', 'GOOGLE_CLIENT_ID', 'GOOGLE_CLIENT_SECRET') {
    $previousValues[$variable] = [Environment]::GetEnvironmentVariable($variable, 'Process')
}

$backup = $null
$started = $false
$launchId = [Guid]::NewGuid().ToString('N')
try {
    $env:DB_PASSWORD = [Net.NetworkCredential]::new('', $settings.DatabasePassword).Password
    $env:JWT_SECRET = [Net.NetworkCredential]::new('', $settings.JwtSecret).Password
    $env:DATA_ENCRYPTION_KEY = [Net.NetworkCredential]::new('', $settings.DataEncryptionKey).Password
    $env:GMAIL_USER = $gmailUser
    $env:GMAIL_APP_PASSWORD = $gmailPassword -replace '\s', ''
    $env:GOOGLE_CLIENT_ID = if ($googleId) { $googleId.Trim() }
    $env:GOOGLE_CLIENT_SECRET = if ($googleSecret) { $googleSecret.Trim() }

    if ($existing) {
        $backupName = "$application-previous-$([Guid]::NewGuid().ToString('N').Substring(0,8))"
        docker rename $application $backupName
        if ($LASTEXITCODE -ne 0) { throw 'Could not set aside the current CareLink container.' }
        $backup = $backupName
        if ($existing -match ' running$') {
            docker stop $backup | Out-Null
            if ($LASTEXITCODE -ne 0) { throw 'Could not stop the previous CareLink container.' }
        }
    }

    docker run --detach --name $application --label "local.carelink.launch=$launchId" --network carelink-local_default @publishPorts --mount type=volume,source=carelink-local_carelink_uploads,target=/app/data/uploads `
        --env SPRING_PROFILES_ACTIVE=local --env CARELINK_ADOPT_LEGACY_SCHEMA --env DATA_ENCRYPTION_KEY --env DB_URL=jdbc:postgresql://db:5432/carelink_database --env DB_USERNAME=carelink --env DB_PASSWORD --env JWT_SECRET `
        --env GMAIL_USER --env GMAIL_APP_PASSWORD --env CARELINK_MASTER_ADMIN_EMAIL --env CARELINK_DEMO_DOCTORS_ENABLED `
        --env GOOGLE_CLIENT_ID --env GOOGLE_CLIENT_SECRET `
        --env "CORS_ALLOWED_ORIGINS=$allowedOrigins" --env "APP_BASE_URL=$signInUrl" $image | Out-Null
    $started = $LASTEXITCODE -eq 0
    if (!$started) { throw 'Docker could not start the new CareLink container.' }

    $ready = $false
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        try {
            $response = Invoke-RestMethod "$baseUrl/api/public/impact" -TimeoutSec 2
            if ($null -ne $response.patientsConsulted) { $ready = $true; break }
        } catch { Start-Sleep -Seconds 1 }
    }
    if (!$ready) { throw 'The new CareLink container did not become ready.' }
} catch {
    if ($started -or $backup) {
        $failedContainer = docker ps -a --filter "name=^/$application$" --filter "label=local.carelink.launch=$launchId" --format '{{.Names}}'
        if ($failedContainer -eq $application) { docker rm --force $application | Out-Null }
    }
    if ($backup) {
        docker rename $backup $application
        if ($LASTEXITCODE -eq 0 -and $existing -match ' running$') { docker start $application | Out-Null }
    }
    throw
} finally {
    foreach ($variable in $previousValues.Keys) {
        [Environment]::SetEnvironmentVariable($variable, $previousValues[$variable], 'Process')
    }
}

if ($backup) { docker rm $backup | Out-Null }
Write-Host "CareLink is running at $baseUrl with Gmail configured. Use Create account to test delivery."
if ($LanAddress) { Write-Host "Wi-Fi URL: $lanUrl" }
