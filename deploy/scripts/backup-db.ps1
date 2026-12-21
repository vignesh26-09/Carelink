param([string]$OutputDirectory='deploy/backups',[switch]$E2E)
$ErrorActionPreference='Stop'
Set-Location (Split-Path -Parent (Split-Path -Parent $PSScriptRoot))
$project='carelink-dev'; $envFile='deploy/.env.compose.local'; $files=@('-f','deploy/compose.yml')
if($E2E){$project='carelink-e2e'; $envFile='deploy/.env.compose.e2e'; $files+=@('-f','deploy/compose.e2e.yml')}
$compose=@('compose','--env-file',$envFile,'-p',$project)+$files
$directory=(New-Item -ItemType Directory -Force -Path $OutputDirectory).FullName
$id=[Guid]::NewGuid().ToString('N'); $temporary="/tmp/carelink-$id.dump"
$destination=Join-Path $directory ("carelink-{0}-{1}.dump" -f (Get-Date -Format 'yyyyMMdd-HHmmss'),$id.Substring(0,8))
try {
    & docker @compose exec -T db pg_dump -U carelink -d carelink -Fc --no-owner --no-privileges -f $temporary
    if($LASTEXITCODE){throw 'pg_dump failed.'}
    & docker @compose exec -T db pg_restore --list $temporary | Out-Null
    if($LASTEXITCODE){throw 'Backup archive validation failed.'}
    & docker @compose cp "db:$temporary" $destination
    if($LASTEXITCODE){throw 'Backup copy failed.'}
    $hash=(Get-FileHash -Algorithm SHA256 -LiteralPath $destination).Hash.ToLowerInvariant()
    [IO.File]::WriteAllText("$destination.sha256","$hash  $([IO.Path]::GetFileName($destination))`n")
    Write-Output "Verified archive: $destination"
} finally { & docker @compose exec -T db rm -f -- $temporary | Out-Null }
