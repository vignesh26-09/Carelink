param([switch]$E2E,[switch]$NoBuild)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
Set-Location $root
$project='carelink-dev'; $file='deploy/.env.compose.local'; $compose=@('-f','deploy/compose.yml')
if($E2E){$project='carelink-e2e'; $file='deploy/.env.compose.e2e'; $compose+=@('-f','deploy/compose.e2e.yml')}
if(!(Test-Path -LiteralPath $file)){
    $random=[System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $lines=foreach($key in @('DB_PASSWORD','JWT_SECRET','DATA_ENCRYPTION_KEY','METRICS_TOKEN','CARELINK_SEED_DOCTOR_PASSWORD','CARELINK_SEED_ADMIN_PASSWORD')){
            $bytes=New-Object byte[] 32; $random.GetBytes($bytes)
            "$key=$(([BitConverter]::ToString($bytes)).Replace('-','').ToLowerInvariant())"
        }
        if($E2E){$lines+=@('CARELINK_PORT=10001','MAILPIT_UI_PORT=8026')}
        [IO.File]::WriteAllLines((Join-Path $root $file),$lines,(New-Object Text.UTF8Encoding($false)))
    } finally {$random.Dispose()}
}
$build=@(); if(!$NoBuild){$build=@('--build')}
& docker compose --env-file $file -p $project @compose up -d @build --wait --wait-timeout 120
if($LASTEXITCODE){throw 'CareLink startup failed.'}
Write-Output "CareLink is ready. Local credentials are in $file (gitignored)."
