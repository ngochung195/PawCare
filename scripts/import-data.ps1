<#
.SYNOPSIS
    Safely imports PawCare backed-up SQL data from local-db/pawcare-db/data/ into a target MySQL 8 database
    (e.g., Render-connected MySQL or a local verification database).
.DESCRIPTION
    - Reads target DB connection strictly from environment variables (NO hardcoded secrets):
        TARGET_DB_HOST, TARGET_DB_PORT (default 3306), TARGET_DB_NAME, TARGET_DB_USERNAME, TARGET_DB_PASSWORD
        Optional: TARGET_DB_SSL_MODE (e.g., REQUIRED for cloud MySQL)
    - Preserves all primary key IDs and foreign keys exactly as backed up.
    - Idempotent: existing rows with identical ID AND identical data are safely skipped.
    - Conflict detection: if an ID already exists on target with DIFFERENT data, aborts immediately without overwriting.
    - Atomic: executes all inserts inside a single MySQL transaction (rolls back on any error).
    - Syncs AUTO_INCREMENT after import so newly created records never collide with imported or deleted IDs.
.PARAMETER DryRun
    Checks connection, schema readiness, and row-level conflicts without modifying target data.
#>
[CmdletBinding()]
param(
    [string]$BackupRoot = "",
    [switch]$DryRun
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path $PSScriptRoot -Parent
if (-not $BackupRoot) { $BackupRoot = Join-Path $repoRoot "local-db\pawcare-db" }
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)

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

$targetHost = $env:TARGET_DB_HOST
$targetPort = if ($env:TARGET_DB_PORT) { $env:TARGET_DB_PORT } else { "3306" }
$targetDb = $env:TARGET_DB_NAME
$targetUser = $env:TARGET_DB_USERNAME
$targetPass = $env:TARGET_DB_PASSWORD
$sslMode = $env:TARGET_DB_SSL_MODE

if (-not $targetHost -or -not $targetDb -or -not $targetUser -or $null -eq $targetPass) {
    throw @"
Thieu bien moi truong ket noi DB dich! Vui long thiet lap:
  `$env:TARGET_DB_HOST     = "..."
  `$env:TARGET_DB_PORT     = "3306"
  `$env:TARGET_DB_NAME     = "..."
  `$env:TARGET_DB_USERNAME = "..."
  `$env:TARGET_DB_PASSWORD = "..."
"@
}

$manifestPath = Join-Path $BackupRoot "manifest.json"
$dataDir = Join-Path $BackupRoot "data"
if (-not (Test-Path $manifestPath)) {
    throw "Khong tim thay manifest.json tai $manifestPath. Hay chay scripts/export-local-db.ps1 truoc."
}

$manifest = Get-Content $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
$mysqlExe = Find-MySqlExe

$baseArgs = @("-h", $targetHost, "-P", $targetPort, "-u", $targetUser, "-D", $targetDb, "--default-character-set=utf8mb4")
if ($sslMode) {
    $baseArgs += "--ssl-mode=$sslMode"
}

$env:MYSQL_PWD = $targetPass
$tempSqlFile = [System.IO.Path]::GetTempFileName()
try {
    $modeLabel = if ($DryRun) { "DRY-RUN (CHI KIEM TRA, KHONG GHI)" } else { "IMPORT THUC TE" }
    Write-Host "==> Bat dau [$modeLabel] vao MySQL '$targetDb' ($targetHost`:$targetPort)..." -ForegroundColor Cyan

    # 1. Verify target tables & collect non-generated column lists for NULL-safe conflict detection and INSERT
    $colsRaw = & $mysqlExe @baseArgs -N -B -e @"
SELECT TABLE_NAME, COLUMN_NAME
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND (EXTRA IS NULL OR EXTRA NOT LIKE '%GENERATED%')
ORDER BY TABLE_NAME, ORDINAL_POSITION;
"@
    if ($LASTEXITCODE -ne 0) {
        throw "Khong the ket noi den database dich '$targetDb'."
    }

    $targetColumns = @{}
    foreach ($line in $colsRaw) {
        if ($line -match '^([^\t]+)\t([^\t]+)$') {
            $tName = $matches[1]
            $cName = $matches[2]
            if (-not $targetColumns.ContainsKey($tName)) {
                $targetColumns[$tName] = New-Object System.Collections.Generic.List[string]
            }
            $targetColumns[$tName].Add($cName)
        }
    }

    # Discover PRIMARY KEY columns per table (supports both single 'id' PK and composite PKs like role_permissions)
    $pkRaw = & $mysqlExe @baseArgs -N -B -e @"
SELECT TABLE_NAME, COLUMN_NAME
FROM information_schema.KEY_COLUMN_USAGE
WHERE TABLE_SCHEMA = DATABASE()
  AND CONSTRAINT_NAME = 'PRIMARY'
ORDER BY TABLE_NAME, ORDINAL_POSITION;
"@
    if ($LASTEXITCODE -ne 0) {
        throw "Khong the truy van khoa chinh tu database dich '$targetDb'."
    }
    $targetPkColumns = @{}
    foreach ($line in $pkRaw) {
        if ($line -match '^([^\t]+)\t([^\t]+)$') {
            $tName = $matches[1]
            $cName = $matches[2]
            if (-not $targetPkColumns.ContainsKey($tName)) {
                $targetPkColumns[$tName] = New-Object System.Collections.Generic.List[string]
            }
            $targetPkColumns[$tName].Add($cName)
        }
    }

    $tablesWithData = @()
    foreach ($entry in $manifest.tables) {
        if ([int]$entry.row_count -le 0) { continue }
        $tbl = $entry.table
        if (-not $targetColumns.ContainsKey($tbl)) {
            throw "Bang '$tbl' chua ton tai tren DB dich! Hay chay Flyway migration V1..V30 truoc khi import."
        }
        $sqlPath = Join-Path $dataDir $entry.file
        if (-not (Test-Path $sqlPath)) {
            throw "Thieu file du lieu: $sqlPath"
        }
        $tablesWithData += $entry
    }

    if ($tablesWithData.Count -eq 0) {
        Write-Host "Khong co bang nao co du lieu can import." -ForegroundColor Yellow
        return
    }

    # 2. Build single-session atomic SQL script:
    #    - Creates TEMPORARY staging tables mirroring each real table
    #    - Loads backup INSERT statements into staging tables
    #    - Checks NULL-safe (<=>) column equality for all matching IDs
    #    - Fails loudly via SIGNAL SQLSTATE '45000' if ANY conflict exists (never overwrites!)
    #    - If not DryRun: inserts only non-existing IDs in FK order inside START TRANSACTION ... COMMIT
    #    - Syncs AUTO_INCREMENT to GREATEST(MAX(id) + 1, local_auto_increment)
    $sql = New-Object System.Collections.Generic.List[string]
    $sql.Add("SET NAMES utf8mb4;")
    $sql.Add("SET time_zone = '+07:00';")
    $sql.Add("SET @total_conflicts = 0;")
    $sql.Add("DROP TEMPORARY TABLE IF EXISTS tmp_import_report;")
    $sql.Add("CREATE TEMPORARY TABLE tmp_import_report (tbl_name VARCHAR(64) PRIMARY KEY, source_rows INT, existing_matching INT, conflicts INT, to_insert INT, final_rows INT, next_auto_inc BIGINT);")

    foreach ($entry in $tablesWithData) {
        $tbl = $entry.table
        $tmpTbl = "tmp_stage_$tbl"
        $sqlPath = Join-Path $dataDir $entry.file
        $cols = $targetColumns[$tbl]
        [string[]]$pkCols = if ($targetPkColumns.ContainsKey($tbl) -and $targetPkColumns[$tbl].Count -gt 0) { $targetPkColumns[$tbl].ToArray() } else { @("id") }
        $joinPredicates = ($pkCols | ForEach-Object { "t.``$_`` = s.``$_``" }) -join " AND "
        $firstPk = $pkCols[0]
        $nonPkCols = $cols | Where-Object { $pkCols -notcontains $_ }
        $diffPredicates = ($nonPkCols | ForEach-Object { "NOT (t.``$_`` <=> s.``$_``)" }) -join " OR "
        if (-not $diffPredicates) { $diffPredicates = "0=1" }

        $sql.Add("DROP TEMPORARY TABLE IF EXISTS ``$tmpTbl``;")
        $sql.Add("CREATE TEMPORARY TABLE ``$tmpTbl`` LIKE ``$tbl``;")

        $insertLines = Get-Content $sqlPath -Encoding UTF8 | Where-Object { $_ -match '^\s*INSERT INTO ' }
        foreach ($ins in $insertLines) {
            # Redirect INSERT into temporary staging table
            $stagedIns = $ins -replace "INSERT INTO ``$tbl``", "INSERT INTO ``$tmpTbl``"
            $sql.Add($stagedIns)
        }

        $sql.Add("SET @src_cnt = (SELECT COUNT(*) FROM ``$tmpTbl``);")
        $sql.Add("SET @conf_cnt = (SELECT COUNT(*) FROM ``$tmpTbl`` s INNER JOIN ``$tbl`` t ON ($joinPredicates) WHERE ($diffPredicates));")
        $sql.Add("SET @match_cnt = (SELECT COUNT(*) FROM ``$tmpTbl`` s INNER JOIN ``$tbl`` t ON ($joinPredicates) WHERE NOT ($diffPredicates));")
        $sql.Add("SET @ins_cnt = (SELECT COUNT(*) FROM ``$tmpTbl`` s LEFT JOIN ``$tbl`` t ON ($joinPredicates) WHERE t.``$firstPk`` IS NULL);")
        $sql.Add("SET @total_conflicts = @total_conflicts + @conf_cnt;")
        $sql.Add("INSERT INTO tmp_import_report VALUES ('$tbl', @src_cnt, @match_cnt, @conf_cnt, @ins_cnt, 0, 0);")
    }

    # Output pre-check report before aborting or committing
    $sql.Add("SELECT tbl_name AS 'Bang', source_rows AS 'Nguon', existing_matching AS 'DaKhop_BoQua', conflicts AS 'XungDot', to_insert AS 'SeThem' FROM tmp_import_report;")

    # Pure SQL guard (works without CREATE PROCEDURE privilege): if @total_conflicts > 0, force a subquery error to abort batch before START TRANSACTION
    $sql.Add("SELECT CASE WHEN @total_conflicts > 0 THEN (SELECT 1 UNION ALL SELECT 2) ELSE 0 END INTO @conflict_guard;")

    if (-not $DryRun) {
        $sql.Add("START TRANSACTION;")
        foreach ($entry in $tablesWithData) {
            $tbl = $entry.table
            $tmpTbl = "tmp_stage_$tbl"
            [string[]]$pkCols = if ($targetPkColumns.ContainsKey($tbl) -and $targetPkColumns[$tbl].Count -gt 0) { $targetPkColumns[$tbl].ToArray() } else { @("id") }
            $joinPredicates = ($pkCols | ForEach-Object { "t.``$_`` = s.``$_``" }) -join " AND "
            $firstPk = $pkCols[0]
            $orderByCols = ($pkCols | ForEach-Object { "s.``$_`` ASC" }) -join ", "
            $colList = ($targetColumns[$tbl] | ForEach-Object { "s.``$_``" }) -join ", "
            $targetColList = ($targetColumns[$tbl] | ForEach-Object { "``$_``" }) -join ", "
            $sql.Add("INSERT INTO ``$tbl`` ($targetColList) SELECT $colList FROM ``$tmpTbl`` s LEFT JOIN ``$tbl`` t ON ($joinPredicates) WHERE t.``$firstPk`` IS NULL ORDER BY $orderByCols;")
        }
        $sql.Add("COMMIT;")

        # Sync AUTO_INCREMENT safely for tables with single 'id' column
        foreach ($entry in $manifest.tables) {
            $tbl = $entry.table
            if (-not $targetColumns.ContainsKey($tbl)) { continue }
            $hasIdCol = ($targetColumns[$tbl] -contains "id")
            if ($hasIdCol) {
                $localNext = if ($null -ne $entry.auto_increment) { [long]$entry.auto_increment } else { 1 }
                $sql.Add("SET @max_id = (SELECT IFNULL(MAX(id), 0) FROM ``$tbl``);")
                $sql.Add("SET @next_ai = GREATEST(@max_id + 1, $localNext);")
                $sql.Add("SET @alter_sql = CONCAT('ALTER TABLE ``$tbl`` AUTO_INCREMENT = ', @next_ai);")
                $sql.Add("PREPARE stmt_ai FROM @alter_sql; EXECUTE stmt_ai; DEALLOCATE PREPARE stmt_ai;")
                $sql.Add("UPDATE tmp_import_report SET final_rows = (SELECT COUNT(*) FROM ``$tbl``), next_auto_inc = @next_ai WHERE tbl_name = '$tbl';")
            }
            else {
                $sql.Add("UPDATE tmp_import_report SET final_rows = (SELECT COUNT(*) FROM ``$tbl``), next_auto_inc = 0 WHERE tbl_name = '$tbl';")
            }
        }

        $sql.Add("SELECT tbl_name AS 'Bang', to_insert AS 'DaThemMoi', existing_matching AS 'DaTonTai_BoQua', final_rows AS 'TongSauImport', next_auto_inc AS 'AUTO_INCREMENT_KeTiep' FROM tmp_import_report;")
    }

    [System.IO.File]::WriteAllLines($tempSqlFile, $sql, $utf8NoBom)

    # Execute SQL file directly via mysql SOURCE (bypasses PowerShell 5.1 ASCII pipe encoding!)
    $sqlSourcePath = $tempSqlFile -replace '\\', '/'
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $result = & $mysqlExe @baseArgs --table -e "SOURCE $sqlSourcePath" 2>&1
    $exitCode = $LASTEXITCODE
    $ErrorActionPreference = $prevPref
    $result | ForEach-Object { Write-Host $_ }

    if ($exitCode -ne 0) {
        $resultText = ($result | Out-String)
        if ($resultText -match "Subquery returns more than 1 row") {
            throw "PHAT HIEN XUNG DOT DU LIEU (cung ID nhung khac noi dung - xem cot XungDot o bang tren). Da dung import, KHONG ghi de du lieu dich!"
        }
        throw "Import dung lai voi ma loi $exitCode. Khong co du lieu nao bi ghi de."
    }

    if ($DryRun) {
        Write-Host "==> DRY-RUN THANH CONG: Khong phat hien xung dot, san sang import!" -ForegroundColor Green
    }
    else {
        Write-Host "==> IMPORT THANH CONG: Da dong bo du lieu va AUTO_INCREMENT an toan!" -ForegroundColor Green
    }
}
finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
    Remove-Item $tempSqlFile -Force -ErrorAction SilentlyContinue
}
