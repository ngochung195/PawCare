<#
.SYNOPSIS
    Exports PawCare local MySQL database (schema snapshot + per-table data SQL + AUTO_INCREMENT sync)
    into local-db/pawcare-db/ without altering any IDs or foreign keys.
.DESCRIPTION
    Reads local DB credentials from .env (never prints secrets).
    Files under local-db/ are excluded from Git via .gitignore.
#>
[CmdletBinding()]
param(
    [string]$EnvFile = "",
    [string]$OutputRoot = ""
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path $PSScriptRoot -Parent
if (-not $EnvFile) { $EnvFile = Join-Path $repoRoot ".env" }
if (-not $OutputRoot) { $OutputRoot = Join-Path $repoRoot "local-db\pawcare-db" }
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)

function Find-MySqlTool {
    param([string]$ToolName)
    $cmd = Get-Command $ToolName -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $found = Get-ChildItem "C:\Program Files\MySQL\*\bin\$ToolName.exe" -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
    if (-not $found) {
        throw "Khong tim thay $ToolName.exe. Hay cai MySQL Client hoac them vao PATH."
    }
    return $found
}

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

$mysqlExe = Find-MySqlTool "mysql"
$mysqldumpExe = Find-MySqlTool "mysqldump"

$schemaDir = Join-Path $OutputRoot "schema"
$dataDir = Join-Path $OutputRoot "data"
New-Item -ItemType Directory -Force -Path $schemaDir | Out-Null
New-Item -ItemType Directory -Force -Path $dataDir | Out-Null

# Strict foreign-key topological order (parent -> child, updated through Prompt 12 / V17)
$orderedTables = @(
    @{ Order = "01"; Name = "users" },
    @{ Order = "02"; Name = "organizations" },
    @{ Order = "03"; Name = "households" },
    @{ Order = "04"; Name = "household_members" },
    @{ Order = "05"; Name = "household_invitations" },
    @{ Order = "06"; Name = "organization_members" },
    @{ Order = "07"; Name = "roles" },
    @{ Order = "08"; Name = "permissions" },
    @{ Order = "09"; Name = "role_permissions" },
    @{ Order = "10"; Name = "organization_member_roles" },
    @{ Order = "11"; Name = "org_invite_codes" },
    @{ Order = "12"; Name = "org_join_requests" },
    @{ Order = "13"; Name = "org_ownership_transfers" },
    @{ Order = "14"; Name = "customers" },
    @{ Order = "15"; Name = "customer_deactivation_requests" },
    @{ Order = "16"; Name = "pets" },
    @{ Order = "17"; Name = "pet_ownerships" },
    @{ Order = "18"; Name = "organization_pet_links" },
    @{ Order = "19"; Name = "employee_profiles" },
    @{ Order = "20"; Name = "work_shifts" },
    @{ Order = "21"; Name = "shift_assignments" },
    @{ Order = "22"; Name = "care_task_catalog" },
    @{ Order = "23"; Name = "care_task_step_templates" },
    @{ Order = "24"; Name = "appointments" },
    @{ Order = "25"; Name = "appointment_tasks" },
    @{ Order = "26"; Name = "appointment_staff" },
    @{ Order = "27"; Name = "care_step_instances" },
    @{ Order = "28"; Name = "care_photos" },
    @{ Order = "29"; Name = "health_records" },
    @{ Order = "30"; Name = "vaccinations" },
    @{ Order = "31"; Name = "care_tasks" },
    @{ Order = "32"; Name = "care_task_items" },
    @{ Order = "33"; Name = "care_logs" },
    @{ Order = "34"; Name = "care_task_steps" },
    @{ Order = "35"; Name = "care_task_photos" },
    @{ Order = "36"; Name = "reminders" },
    @{ Order = "37"; Name = "notifications" },
    @{ Order = "38"; Name = "expenses" },
    @{ Order = "39"; Name = "admin_audit_logs" }
)

$env:MYSQL_PWD = $dbPass
try {
    Write-Host "==> Dang sao luu database Local '$dbName' ($dbHost`:$dbPort)..." -ForegroundColor Cyan

    # 1. Schema snapshot (reference only; Flyway remains the schema authority)
    $schemaPath = Join-Path $schemaDir "schema-snapshot.sql"
    $schemaArgs = @(
        "-h", $dbHost, "-P", $dbPort, "-u", $dbUser,
        "--no-data", "--routines", "--triggers", "--skip-comments",
        "--default-character-set=utf8mb4",
        $dbName
    )
    $schemaOutput = & $mysqldumpExe @schemaArgs
    if ($LASTEXITCODE -ne 0) { throw "Loi khi chay mysqldump schema snapshot." }
    [System.IO.File]::WriteAllLines($schemaPath, $schemaOutput, $utf8NoBom)

    # 2. Discover existing tables and AUTO_INCREMENT values
    $existingTablesRaw = & $mysqlExe -h $dbHost -P $dbPort -u $dbUser -D $dbName --default-character-set=utf8mb4 -N -B -e `
        "SELECT TABLE_NAME, IFNULL(AUTO_INCREMENT, 0) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE();"
    if ($LASTEXITCODE -ne 0) { throw "Khong the truy van danh sach bang tu MySQL." }

    $tableAutoInc = @{}
    foreach ($line in $existingTablesRaw) {
        if ($line -match '^([^\t]+)\t(\d+)$') {
            $tableAutoInc[$matches[1]] = [long]$matches[2]
        }
    }

    $syncLines = New-Object System.Collections.Generic.List[string]
    $syncLines.Add("-- Dong bo AUTO_INCREMENT theo dung bo dem tu tang cua Local MySQL")
    $syncLines.Add("-- Khong danh lai ID tu 1 va khong tai su dung ID da bi xoa.")
    $syncLines.Add("")

    $manifestTables = New-Object System.Collections.Generic.List[object]

    foreach ($t in $orderedTables) {
        $tbl = $t.Name
        $fileName = "$($t.Order)_$tbl.sql"
        $filePath = Join-Path $dataDir $fileName

        if (-not $tableAutoInc.ContainsKey($tbl)) {
            $emptyNote = @(
                "-- Bang '$tbl' chua ton tai tren Local DB (se duoc Flyway tao khi khoi dong).",
                "-- Khong co du lieu de import."
            )
            [System.IO.File]::WriteAllLines($filePath, $emptyNote, $utf8NoBom)
            $manifestTables.Add([ordered]@{
                order          = $t.Order
                table          = $tbl
                file           = $fileName
                exists_local   = $false
                row_count      = 0
                min_id         = $null
                max_id         = $null
                auto_increment = $null
            })
            Write-Host ("  [{0}] {1,-24} : chua tao tren Local (bo qua)" -f $t.Order, $tbl) -ForegroundColor DarkGray
            continue
        }

        $statsLine = & $mysqlExe -h $dbHost -P $dbPort -u $dbUser -D $dbName --default-character-set=utf8mb4 -N -B -e `
            "SELECT COUNT(*), IFNULL(MIN(id), 'NULL'), IFNULL(MAX(id), 'NULL') FROM ``$tbl``;"
        $parts = $statsLine -split "`t"
        $rowCount = [int]$parts[0]
        $minId = if ($parts[1] -eq "NULL") { $null } else { [long]$parts[1] }
        $maxId = if ($parts[2] -eq "NULL") { $null } else { [long]$parts[2] }
        $localAutoInc = $tableAutoInc[$tbl]
        $targetAutoInc = if ($maxId -ne $null) { [Math]::Max($localAutoInc, $maxId + 1) } else { [Math]::Max($localAutoInc, 1) }

        if ($rowCount -gt 0) {
            $tmpDump = [System.IO.Path]::GetTempFileName()
            try {
                $dumpArgs = @(
                    "-h", $dbHost, "-P", $dbPort, "-u", $dbUser,
                    "--no-create-info", "--skip-triggers", "--skip-add-locks", "--skip-disable-keys",
                    "--complete-insert", "--skip-extended-insert", "--skip-comments", "--compact",
                    "--default-character-set=utf8mb4",
                    "--result-file=$tmpDump",
                    $dbName, $tbl
                )
                & $mysqldumpExe @dumpArgs
                if ($LASTEXITCODE -ne 0) { throw "Loi khi export du lieu bang $tbl." }

                $dumpLines = [System.IO.File]::ReadAllLines($tmpDump, $utf8NoBom)
                $content = New-Object System.Collections.Generic.List[string]
                $content.Add("-- PawCare Local Backup: table $tbl ($rowCount rows, ID $minId..$maxId, next AUTO_INCREMENT=$targetAutoInc)")
                $content.Add("SET NAMES utf8mb4;")
                foreach ($dl in $dumpLines) {
                    if ($dl -match '^\s*INSERT INTO ') {
                        $content.Add($dl)
                    }
                }
            } finally {
                Remove-Item $tmpDump -Force -ErrorAction SilentlyContinue
            }
            [System.IO.File]::WriteAllLines($filePath, $content, $utf8NoBom)
        } else {
            $emptyContent = @(
                "-- PawCare Local Backup: table `$tbl` (0 rows, next AUTO_INCREMENT=$targetAutoInc)",
                "-- Khong co ban ghi nao de import."
            )
            [System.IO.File]::WriteAllLines($filePath, $emptyContent, $utf8NoBom)
        }

        if ($targetAutoInc -gt 1) {
            $syncLines.Add("ALTER TABLE ``$tbl`` AUTO_INCREMENT = $targetAutoInc;")
        }

        $manifestTables.Add([ordered]@{
            order          = $t.Order
            table          = $tbl
            file           = $fileName
            exists_local   = $true
            row_count      = $rowCount
            min_id         = $minId
            max_id         = $maxId
            auto_increment = $targetAutoInc
        })

        $minDisplay = if ($null -ne $minId) { $minId } else { "-" }
        $maxDisplay = if ($null -ne $maxId) { $maxId } else { "-" }
        Write-Host ("  [{0}] {1,-24} : {2,4} rows | ID: {3}..{4} | AUTO_INCREMENT -> {5}" -f `
            $t.Order, $tbl, $rowCount, $minDisplay, $maxDisplay, $targetAutoInc) -ForegroundColor Green
    }

    $syncPath = Join-Path $dataDir "99_sync_auto_increment.sql"
    [System.IO.File]::WriteAllLines($syncPath, $syncLines, $utf8NoBom)

    # Also write a combined human-readable single-file data backup at local-db/pawcare-db.sql
    $combinedPath = Join-Path (Split-Path $OutputRoot -Parent) "pawcare-db.sql"
    $combinedLines = New-Object System.Collections.Generic.List[string]
    $combinedLines.Add("-- ============================================================================")
    $combinedLines.Add("-- PawCare Local Database Combined Data Backup (Generated by export-local-db.ps1)")
    $combinedLines.Add("-- Source DB: $dbName | Exported UTC: $((Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ'))")
    $combinedLines.Add("-- Luu y: De import an toan len Render (co chong trung & kiem tra xung dot),")
    $combinedLines.Add("-- hay dung .\scripts\import-data.ps1 doc tu local-db/pawcare-db/data/")
    $combinedLines.Add("-- ============================================================================")
    $combinedLines.Add("SET NAMES utf8mb4;")
    $combinedLines.Add("SET time_zone = '+07:00';")
    $combinedLines.Add("")
    foreach ($t in $orderedTables) {
        $fPath = Join-Path $dataDir "$($t.Order)_$($t.Name).sql"
        if (Test-Path $fPath) {
            foreach ($line in (Get-Content $fPath -Encoding UTF8)) {
                if ($line -ne "SET NAMES utf8mb4;") {
                    $combinedLines.Add($line)
                }
            }
            $combinedLines.Add("")
        }
    }
    foreach ($sLine in $syncLines) {
        $combinedLines.Add($sLine)
    }
    [System.IO.File]::WriteAllLines($combinedPath, $combinedLines, $utf8NoBom)

    $manifest = [ordered]@{
        exported_at_utc = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
        source_db_name  = $dbName
        dbms            = "MySQL 8.0"
        tables          = $manifestTables
    }
    $manifestPath = Join-Path $OutputRoot "manifest.json"
    [System.IO.File]::WriteAllText($manifestPath, ($manifest | ConvertTo-Json -Depth 5), $utf8NoBom)

    Write-Host "==> Hoan tat sao luu tai: $OutputRoot" -ForegroundColor Cyan
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
