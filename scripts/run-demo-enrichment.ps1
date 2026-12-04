<#
.SYNOPSIS
    Runs all idempotent incremental PawCare demo data seed scripts (scripts/seed/demo-enrichment-*.sql)
    in sorted order against Local MySQL (reading .env) without deleting or overwriting existing records.
.DESCRIPTION
    - Safe to re-run multiple times (100% idempotent via natural keys).
    - Reads DB credentials from .env (never prints secrets).
    - Optionally runs a single seed file via -SeedFile (e.g. -SeedFile demo-enrichment-v12.sql).
    - Does NOT touch Render/Production unless explicitly invoked with -UseTargetEnv and TARGET_DB_* env vars.
#>
[CmdletBinding()]
param(
    [string]$EnvFile = "",
    [string]$SeedFile = "",
    [switch]$UseTargetEnv
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path $PSScriptRoot -Parent
$seedDir = Join-Path $repoRoot "scripts\seed"
if (-not (Test-Path $seedDir)) {
    throw "Khong tim thay thu muc seed tai: $seedDir"
}

if ($SeedFile) {
    $singlePath = Join-Path $seedDir $SeedFile
    if (-not (Test-Path $singlePath)) {
        throw "Khong tim thay file seed tai: $singlePath"
    }
    $seedFiles = @(Get-Item $singlePath)
} else {
    $seedFiles = Get-ChildItem -Path $seedDir -Filter "demo-enrichment-*.sql" | Sort-Object Name
    if ($seedFiles.Count -eq 0) {
        throw "Khong tim thay file demo-enrichment-*.sql nao trong $seedDir"
    }
}

function Find-MySqlExe {
    $cmd = Get-Command "mysql" -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $found = Get-ChildItem "C:\Program Files\MySQL\*\bin\mysql.exe" -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
    if (-not $found) {
        throw "Khong tim thay mysql.exe. Hay cai MySQL Client hoac them vao PATH."
    }
    return $found
}

$mysqlExe = Find-MySqlExe
$baseArgs = @()

if ($UseTargetEnv) {
    $dbHost = $env:TARGET_DB_HOST
    $dbPort = if ($env:TARGET_DB_PORT) { $env:TARGET_DB_PORT } else { "3306" }
    $dbName = $env:TARGET_DB_NAME
    $dbUser = $env:TARGET_DB_USERNAME
    $dbPass = $env:TARGET_DB_PASSWORD
    $sslMode = $env:TARGET_DB_SSL_MODE
    if (-not $dbHost -or -not $dbName -or -not $dbUser -or $null -eq $dbPass) {
        throw "Thieu bien moi truong TARGET_DB_* khi dung -UseTargetEnv."
    }
    $baseArgs = @("-h", $dbHost, "-P", $dbPort, "-u", $dbUser, "-D", $dbName, "--default-character-set=utf8mb4")
    if ($sslMode) { $baseArgs += "--ssl-mode=$sslMode" }
} else {
    if (-not $EnvFile) { $EnvFile = Join-Path $repoRoot ".env" }
    if (-not (Test-Path $EnvFile)) {
        throw "Khong tim thay file .env tai: $EnvFile"
    }
    $envMap = @{}
    Get-Content $EnvFile | ForEach-Object {
        if ($_ -match '^\s*([^#=]+?)\s*=\s*(.*)\s*$') {
            $envMap[$matches[1].Trim()] = $matches[2].Trim()
        }
    }
    $dbUrl = $envMap['DB_URL']
    if ($dbUrl -notmatch 'jdbc:mysql://([^:/]+):?(\d*)/([^?]+)') {
        throw "DB_URL trong .env khong dung dinh dang jdbc:mysql://host:port/database"
    }
    $dbHost = $matches[1]
    $dbPort = if ($matches[2]) { $matches[2] } else { "3306" }
    $dbName = $matches[3]
    $dbUser = $envMap['DB_USERNAME']
    $dbPass = $envMap['DB_PASSWORD']
    $baseArgs = @("-h", $dbHost, "-P", $dbPort, "-u", $dbUser, "-D", $dbName, "--default-character-set=utf8mb4")
}

$env:MYSQL_PWD = $dbPass
try {
    foreach ($sf in $seedFiles) {
        Write-Host "==> Dang chay seed idempotent '$($sf.Name)' tren MySQL '$dbName' ($dbHost`:$dbPort)..." -ForegroundColor Cyan
        $sourcePath = $sf.FullName -replace '\\', '/'
        & $mysqlExe @baseArgs -e "SOURCE $sourcePath"
        if ($LASTEXITCODE -ne 0) {
            throw "Loi khi chay seed '$($sf.Name)' (exit code $LASTEXITCODE)."
        }
        Write-Host "==> Hoan tat '$($sf.Name)'!" -ForegroundColor Green
    }
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
