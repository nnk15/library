<#
.SYNOPSIS
    Phục hồi cơ sở dữ liệu PostgreSQL từ file backup custom (.dump) bằng pg_restore (--exit-on-error)
    và thu hồi toàn bộ phiên đăng nhập cũ (DELETE FROM spring_session) theo Kiến trúc v1.3 §6.
.DESCRIPTION
    Mặc định khôi phục vào database mục tiêu riêng (`library_restore`) trong container `library-postgres`
    để kiểm chứng an toàn mà không ghi đè database `library` chính.
    Cần truyền -RecreateDatabase nếu muốn tạo mới sạch database đích trước khi restore.
.EXAMPLE
    .\scripts\restore-db.ps1 -BackupPath "backups\library-20261202.dump" -TargetDatabase "library_restore" -RecreateDatabase
.EXAMPLE
    .\scripts\restore-db.ps1 -BackupPath "backups\library-20261202.dump" -ConnectionUrl $env:PG_RESTORE_URL
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$BackupPath,
    [string]$ContainerName = "library-postgres",
    [string]$TargetDatabase = "library_restore",
    [string]$Username = "library_user",
    [string]$ConnectionUrl = "",
    [switch]$RecreateDatabase
)

$ErrorActionPreference = "Stop"

$resolvedBackup = [System.IO.Path]::GetFullPath($BackupPath)
if (-not (Test-Path $resolvedBackup)) {
    throw "Backup file not found: $resolvedBackup"
}

$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()

if (-not [string]::IsNullOrWhiteSpace($ConnectionUrl)) {
    Write-Host "[restore-db] Running local pg_restore against remote ConnectionUrl..."
    & pg_restore --exit-on-error --clean --if-exists --no-owner --no-privileges --dbname=$ConnectionUrl $resolvedBackup
    if ($LASTEXITCODE -ne 0) {
        throw "pg_restore failed with exit code $LASTEXITCODE"
    }
    Write-Host "[restore-db] Revoking restored sessions (DELETE FROM spring_session)..."
    & psql $ConnectionUrl -v ON_ERROR_STOP=1 -c "DELETE FROM spring_session;"
    if ($LASTEXITCODE -ne 0) {
        throw "Session revocation SQL failed with exit code $LASTEXITCODE"
    }
} else {
    if ($TargetDatabase -notmatch '^[a-zA-Z0-9_]+$') {
        throw "Invalid target database name: $TargetDatabase"
    }

    if ($RecreateDatabase) {
        Write-Host "[restore-db] Recreating database '$TargetDatabase' in container '$ContainerName'..."
        $terminateSql = "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '$TargetDatabase' AND pid <> pg_backend_pid();"
        & docker exec $ContainerName psql -U $Username -d postgres -v ON_ERROR_STOP=1 -c $terminateSql | Out-Null
        & docker exec $ContainerName psql -U $Username -d postgres -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS `"$TargetDatabase`";"
        if ($LASTEXITCODE -ne 0) { throw "DROP DATABASE failed" }
        & docker exec $ContainerName psql -U $Username -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE `"$TargetDatabase`" OWNER `"$Username`";"
        if ($LASTEXITCODE -ne 0) { throw "CREATE DATABASE failed" }
    }

    $tmpInside = "/tmp/library-restore-$(Get-Date -Format 'yyyyMMddHHmmss').dump"
    & docker cp $resolvedBackup "${ContainerName}:${tmpInside}"
    if ($LASTEXITCODE -ne 0) {
        throw "docker cp to container failed with exit code $LASTEXITCODE"
    }

    try {
        Write-Host "[restore-db] Running pg_restore --exit-on-error into '$TargetDatabase'..."
        & docker exec $ContainerName pg_restore -U $Username -d $TargetDatabase --exit-on-error --no-owner --no-privileges $tmpInside
        if ($LASTEXITCODE -ne 0) {
            throw "docker exec pg_restore failed with exit code $LASTEXITCODE"
        }

        Write-Host "[restore-db] Revoking restored sessions (DELETE FROM spring_session)..."
        & docker exec $ContainerName psql -U $Username -d $TargetDatabase -v ON_ERROR_STOP=1 -c "DELETE FROM spring_session;" | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw "Session revocation SQL failed with exit code $LASTEXITCODE"
        }

        Write-Host "[restore-db] Verifying restored row counts..."
        $verifySql = @"
SELECT 'users' AS tbl, COUNT(*) FROM users
UNION ALL SELECT 'categories', COUNT(*) FROM categories
UNION ALL SELECT 'books', COUNT(*) FROM books
UNION ALL SELECT 'chapters', COUNT(*) FROM chapters
UNION ALL SELECT 'bookmarks', COUNT(*) FROM bookmarks
UNION ALL SELECT 'reading_histories', COUNT(*) FROM reading_histories
UNION ALL SELECT 'spring_session', COUNT(*) FROM spring_session
ORDER BY tbl;
"@
        & docker exec $ContainerName psql -U $Username -d $TargetDatabase -v ON_ERROR_STOP=1 -c $verifySql
    } finally {
        & docker exec $ContainerName rm -f $tmpInside | Out-Null
    }
}

$stopwatch.Stop()
Write-Host ("[restore-db] SUCCESS: Restored '{0}' in {1:N2}s (target < 15m per NFR-11)." -f $TargetDatabase, $stopwatch.Elapsed.TotalSeconds)
