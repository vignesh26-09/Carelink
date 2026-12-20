param(
    [uri]$BaseUrl = 'http://127.0.0.1:10000',
    [switch]$ExpectDemoDoctors
)

$ErrorActionPreference = 'Stop'
$base = $BaseUrl.AbsoluteUri.TrimEnd('/')

function Assert-RequiresSignIn([string]$Path) {
    try {
        Invoke-WebRequest -UseBasicParsing -Uri "$base$Path" -TimeoutSec 15 | Out-Null
        throw "$Path accepted an unauthenticated request."
    } catch {
        if ($null -eq $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 401) {
            throw
        }
    }
}

$homepage = Invoke-WebRequest -UseBasicParsing -Uri "$base/" -TimeoutSec 15
if ($homepage.StatusCode -ne 200 -or $homepage.Content -notmatch 'id=["'']root["'']') {
    throw 'The frontend shell did not load.'
}
Write-Output 'PASS Frontend shell'

$impact = Invoke-RestMethod -Uri "$base/api/public/impact" -TimeoutSec 15
if ($null -eq $impact.patientsConsulted) {
    throw 'Public activity did not return the patientsConsulted field.'
}
Write-Output 'PASS Public activity API'

$directory = Invoke-RestMethod -Uri "$base/api/doctors" -TimeoutSec 15
$demoDoctors = @($directory | Where-Object { $_.demo -eq $true })
Write-Output "PASS Doctor directory ($($directory.Count) listed)"

Assert-RequiresSignIn '/api/auth/me'
Write-Output 'PASS Protected profile requires authentication (HTTP 401)'

$doctorId = if ($directory.Count -gt 0) { $directory[0].id } else { 1 }
Assert-RequiresSignIn "/api/schedule/slots/$doctorId"
Write-Output 'PASS Available slots require patient sign-in (HTTP 401 for visitors)'

if ($ExpectDemoDoctors) {
    if ($demoDoctors.Count -ne 3) {
        throw "Expected three demo doctors, found $($demoDoctors.Count)."
    }
    Write-Output "PASS Demo directory ($($demoDoctors.Count) doctors)"
}
