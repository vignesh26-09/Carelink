param([Parameter(Mandatory=$true)][string]$Archive,[switch]$E2E)
$ErrorActionPreference='Stop'
$source=(Resolve-Path -LiteralPath $Archive).Path
$checksum="$source.sha256"
if(Test-Path -LiteralPath $checksum){
    $expected=(Get-Content -LiteralPath $checksum -Raw).Trim().Split(' ')[0]
    if((Get-FileHash -LiteralPath $source -Algorithm SHA256).Hash -ne $expected){throw 'Backup checksum mismatch.'}
}
Set-Location (Split-Path -Parent (Split-Path -Parent $PSScriptRoot))
$project='carelink-dev'; $envFile='deploy/.env.compose.local'; $files=@('-f','deploy/compose.yml')
if($E2E){$project='carelink-e2e'; $envFile='deploy/.env.compose.e2e'; $files+=@('-f','deploy/compose.e2e.yml')}
$compose=@('compose','--env-file',$envFile,'-p',$project)+$files
$id=[Guid]::NewGuid().ToString('N'); $database="restore_$id"; $temporary="/tmp/carelink-$id.dump"; $created=$false
try {
    & docker @compose cp $source "db:$temporary"
    if($LASTEXITCODE){throw 'Backup copy failed.'}
    & docker @compose exec -T db createdb -U carelink $database
    if($LASTEXITCODE){throw 'Scratch database creation failed.'}; $created=$true
    & docker @compose exec -T db pg_restore -U carelink --exit-on-error --no-owner --no-privileges -d $database $temporary
    if($LASTEXITCODE){throw 'Restore failed.'}
    & docker @compose exec -T db psql -v ON_ERROR_STOP=1 -U carelink -d $database -c 'SELECT count(*) AS applied_migrations FROM flyway_schema_history WHERE success; SELECT count(*) AS account_rows FROM accounts;'
    if($LASTEXITCODE){throw 'Restored schema verification failed.'}
    Write-Output 'Scratch restore verified.'
} finally {
    if($created){& docker @compose exec -T db dropdb -U carelink $database | Out-Null}
    & docker @compose exec -T db rm -f -- $temporary | Out-Null
}
