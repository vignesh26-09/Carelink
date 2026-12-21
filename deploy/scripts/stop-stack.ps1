param([switch]$E2E)
$ErrorActionPreference='Stop'
Set-Location (Split-Path -Parent (Split-Path -Parent $PSScriptRoot))
$project='carelink-dev'; $file='deploy/.env.compose.local'; $compose=@('-f','deploy/compose.yml')
if($E2E){$project='carelink-e2e'; $file='deploy/.env.compose.e2e'; $compose+=@('-f','deploy/compose.e2e.yml')}
& docker compose --env-file $file -p $project @compose stop
if($LASTEXITCODE){throw 'CareLink stop failed.'}
