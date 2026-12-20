param([switch]$BackendWorker, [switch]$TcpLoopback, [switch]$InMemory, [switch]$Docker, [switch]$ConfigureGmail)

if ($InMemory -and $Docker) { throw "Choose either -InMemory or -Docker." }
$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$backendRoot = Join-Path $projectRoot "backend"
$secretName = if ($Docker) { ".local-docker-secrets.xml" } else { ".local-secrets.xml" }
$secretFile = Join-Path $projectRoot $secretName

function Unprotect-Text($secret) {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
}

function New-LocalSecret {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return ($bytes | ForEach-Object { $_.ToString("x2") }) -join ""
}

if ($BackendWorker) {
    # Optional workaround for Windows AF_UNIX failures in Java's selector pipe.
    # An unavailable Unix socket directory makes Java fall back to TCP loopback.
    if ($TcpLoopback) { $env:JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Djdk.net.unixdomain.tmpdir=NUL" }
    $backendArguments = @()
    if ($InMemory) {
        $env:SPRING_PROFILES_ACTIVE = "test"
        $env:SERVER_ADDRESS = "127.0.0.1"
        $env:PORT = "1327"
        $env:CARELINK_JWT_SECRET = New-LocalSecret
        $backendArguments += "-Dspring-boot.run.useTestClasspath=true"
    } else {
        $settings = Import-Clixml -LiteralPath $secretFile
        $env:DB_PASSWORD = Unprotect-Text $settings.DatabasePassword
        $env:JWT_SECRET = Unprotect-Text $settings.JwtSecret
        $env:DB_URL = "jdbc:postgresql://localhost:5433/carelink_database"
        $env:DB_USERNAME = "carelink"
        $env:SPRING_PROFILES_ACTIVE = "dev"
        if ($Docker) {
            $env:DB_URL = "jdbc:postgresql://127.0.0.1:5433/carelink_database"
            $env:SERVER_ADDRESS = "127.0.0.1"
            $env:PORT = "1327"
            $env:SPRING_JPA_SHOW_SQL = "false"
            $env:SPRING_DEVTOOLS_LIVERELOAD_ENABLED = "false"
            if ([TimeZoneInfo]::Local.Id -in @("India Standard Time", "Asia/Calcutta")) {
                # The JVM can send the legacy Asia/Calcutta identifier, which the container does not have.
                $backendArguments += "-Dspring-boot.run.jvmArguments=-Duser.timezone=Asia/Kolkata"
            }
        }
    }
    Set-Location -LiteralPath $backendRoot
    $maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
    if (-not $maven) { $maven = Join-Path $backendRoot "mvnw.cmd" }
    & $maven "-Dmaven.repo.local=$env:USERPROFILE\.m2\repository" @backendArguments spring-boot:run
    exit $LASTEXITCODE
}

if ($Docker) {
    $dockerCli = (Get-Command docker.exe -ErrorAction SilentlyContinue).Source
    if (-not $dockerCli) { throw "Docker Desktop is required for -Docker." }
    $engine = & $dockerCli info --format '{{.OSType}}'
    if ($LASTEXITCODE -ne 0 -or $engine -ne "linux") {
        throw "Start Docker Desktop with the Linux engine before using -Docker."
    }

    if (-not (Test-Path -LiteralPath $secretFile)) {
        $volumes = & $dockerCli volume ls --format '{{.Name}}'
        if ($LASTEXITCODE -ne 0) { throw "Could not inspect Docker volumes." }
        if ($volumes -contains "carelink_pg18_data") {
            throw "The existing CareLink database volume needs its original .local-docker-secrets.xml file."
        }
        [pscustomobject]@{
            DatabasePassword = (ConvertTo-SecureString (New-LocalSecret) -AsPlainText -Force)
            JwtSecret = (ConvertTo-SecureString (New-LocalSecret) -AsPlainText -Force)
        } | Export-Clixml -LiteralPath $secretFile
    }

    $composeFile = Join-Path $projectRoot "deploy/compose.postgres.yaml"
    $settings = Import-Clixml -LiteralPath $secretFile
    $previousDockerPassword = $env:CARELINK_DOCKER_DB_PASSWORD
    try {
        $env:CARELINK_DOCKER_DB_PASSWORD = Unprotect-Text $settings.DatabasePassword
        & $dockerCli compose -f $composeFile up -d --wait db
        if ($LASTEXITCODE -ne 0) { throw "Docker PostgreSQL did not become healthy." }
    } finally {
        $env:CARELINK_DOCKER_DB_PASSWORD = $previousDockerPassword
    }
} elseif (-not $InMemory -and -not (Test-Path -LiteralPath $secretFile)) {
    Write-Host "Enter the existing CareLink database user password, not the PostgreSQL admin password."
    Write-Host "It will be saved encrypted for your Windows account. No database passwords will be changed."
    $password = Read-Host "CareLink database password" -AsSecureString
    $env:PGPASSWORD = Unprotect-Text $password
    try {
        & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -w -h localhost -p 5433 -U carelink -d carelink_database -tAc "SELECT 1" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "Database login failed. Nothing was changed; run this script again with the correct password." }
    } finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
    $jwt = New-LocalSecret
    [pscustomobject]@{
        DatabasePassword = $password
        JwtSecret = (ConvertTo-SecureString $jwt -AsPlainText -Force)
    } | Export-Clixml -LiteralPath $secretFile
}

function Is-Listening([int]$Port) {
    $client = New-Object Net.Sockets.TcpClient
    try { $client.Connect("127.0.0.1", $Port); return $true }
    catch { return $false }
    finally { $client.Dispose() }
}

if (-not (Is-Listening 1327)) {
    $workerArguments = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", ('"' + $PSCommandPath + '"'), "-BackendWorker")
    if ($TcpLoopback) { $workerArguments += "-TcpLoopback" }
    if ($InMemory) { $workerArguments += "-InMemory" }
    if ($Docker) { $workerArguments += "-Docker" }
    $priorGmailUser = $env:GMAIL_USER
    $priorGmailPassword = $env:GMAIL_APP_PASSWORD
    try {
        if ($ConfigureGmail) {
            $gmailUser = if ($env:GMAIL_USER) { $env:GMAIL_USER } else { $env:MAIL_USERNAME }
            if ([string]::IsNullOrWhiteSpace($gmailUser)) { $gmailUser = Read-Host "Gmail sender address" }
            try { $env:GMAIL_USER = [Net.Mail.MailAddress]::new($gmailUser.Trim()).Address }
            catch { throw "Enter the Gmail address that generated the App Password." }

            $gmailPassword = if ($env:GMAIL_APP_PASSWORD) { $env:GMAIL_APP_PASSWORD } else { $env:MAIL_PASSWORD }
            if ([string]::IsNullOrWhiteSpace($gmailPassword)) {
                $gmailSecret = Read-Host "Google App Password" -AsSecureString
                try { $gmailPassword = Unprotect-Text $gmailSecret }
                finally { $gmailSecret.Dispose() }
            }
            $env:GMAIL_APP_PASSWORD = $gmailPassword -replace '\s', ''
            if (!$env:GMAIL_APP_PASSWORD) { throw "A Google App Password is required." }
        } elseif ((!$env:GMAIL_USER -and !$env:MAIL_USERNAME) -or (!$env:GMAIL_APP_PASSWORD -and !$env:MAIL_PASSWORD)) {
            Write-Host "Gmail registration is unavailable without sender settings. Use -ConfigureGmail to enter them privately."
        }

        Start-Process -FilePath "powershell.exe" -WindowStyle Hidden -WorkingDirectory $projectRoot `
            -ArgumentList $workerArguments `
            -RedirectStandardOutput (Join-Path $projectRoot "backend-out.log") `
            -RedirectStandardError (Join-Path $projectRoot "backend-err.log")
    } finally {
        if ($ConfigureGmail) {
            $env:GMAIL_USER = $priorGmailUser
            $env:GMAIL_APP_PASSWORD = $priorGmailPassword
            Remove-Variable gmailPassword -ErrorAction SilentlyContinue
        }
    }
} elseif ($ConfigureGmail) {
    throw "CareLink's backend port is already in use. Stop the running backend before configuring Gmail."
}
if (-not (Is-Listening 5173)) {
    Start-Process -FilePath "cmd.exe" -WindowStyle Hidden -WorkingDirectory (Join-Path $projectRoot "frontend") `
        -ArgumentList "/c", "npm run dev -- --host 127.0.0.1" `
        -RedirectStandardOutput (Join-Path $projectRoot "frontend\frontend-out.log") `
        -RedirectStandardError (Join-Path $projectRoot "frontend\frontend-err.log")
}
Write-Host "Startup requested. Open http://127.0.0.1:5173 after the backend finishes starting."
