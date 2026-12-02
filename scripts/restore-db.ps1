<#
.SYNOPSIS
    Phục hồi cơ sở dữ liệu PostgreSQL từ file backup custom (.dump) vào một DATABASE MỚI (trống),
    dùng --single-transaction --exit-on-error, thu hồi toàn bộ phiên (DELETE FROM spring_session)
    và kiểm tra số dòng trước khi chuyển ứng dụng sang DB mới (Kiến trúc v1.3 §6).
.DESCRIPTION
    An toàn dữ liệu:
      - Không bao giờ chạy `pg_restore --clean` đè trực tiếp lên DB đang chạy sản phẩm để tránh trạng thái
        phục hồi dở dang nếu xảy ra lỗi giữa chừng.
      - Kiểm tra DB đích phải hoàn toàn trống (0 bảng trong schema public) trước khi nạp.
      - Dùng `--single-transaction --exit-on-error` để PostgreSQL rollback nguyên khối nếu bất kỳ câu lệnh nào lỗi.
      - Kiểm tra nghiêm ngặt $LASTEXITCODE ở MỌI bước, bao gồm bước đếm dòng xác minh cuối cùng.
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

$emptyCheckSql = "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE';"
$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()

if (-not [string]::IsNullOrWhiteSpace($ConnectionUrl)) {
    Write-Host "[restore-db] Checking target remote database is empty (fresh DB required for safe cutover)..."
    $existingTablesRaw = & psql $ConnectionUrl -t -A -v ON_ERROR_STOP=1 -c $emptyCheckSql
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to inspect target remote database (exit code $LASTEXITCODE)."
    }
    $existingTables = [int](($existingTablesRaw | Out-String).Trim())
    if ($existingTables -gt 0) {
        throw "Refusing to restore into non-empty remote database ($existingTables tables in public schema). Create a fresh empty database, restore & verify it first, then cut over SPRING_DATASOURCE_URL."
    }

    Write-Host "[restore-db] Running atomic pg_restore (--single-transaction --exit-on-error) against fresh remote DB..."
    & pg_restore --single-transaction --exit-on-error --no-owner --no-privileges --dbname=$ConnectionUrl $resolvedBackup
    if ($LASTEXITCODE -ne 0) {
        throw "pg_restore failed with exit code $LASTEXITCODE (transaction rolled back cleanly)."
    }

    Write-Host "[restore-db] Revoking restored sessions (DELETE FROM spring_session)..."
    & psql $ConnectionUrl -v ON_ERROR_STOP=1 -c "DELETE FROM spring_session;"
    if ($LASTEXITCODE -ne 0) {
        throw "Session revocation SQL failed with exit code $LASTEXITCODE."
    }

    Write-Host "[restore-db] Verifying restored row counts on remote DB..."
    & psql $ConnectionUrl -v ON_ERROR_STOP=1 -c $verifySql
    if ($LASTEXITCODE -ne 0) {
        throw "Row-count verification query failed with exit code $LASTEXITCODE."
    }

    $sessionCountRaw = & psql $ConnectionUrl -t -A -v ON_ERROR_STOP=1 -c "SELECT COUNT(*) FROM spring_session;"
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to verify spring_session count (exit code $LASTEXITCODE)."
    }
    if ([int](($sessionCountRaw | Out-String).Trim()) -ne 0) {
        throw "Post-restore check failed: spring_session is not empty."
    }

    $stopwatch.Stop()
    Write-Host ("[restore-db] SUCCESS: Restored and verified fresh remote DB in {0:N2}s (target < 15m per NFR-11). Next step: cut over SPRING_DATASOURCE_URL after confirming row counts above." -f $stopwatch.Elapsed.TotalSeconds)
} else {
    if ($TargetDatabase -notmatch '^[a-zA-Z0-9_]+$') {
        throw "Invalid target database name: $TargetDatabase"
    }

    if ($RecreateDatabase) {
        Write-Host "[restore-db] Recreating database '$TargetDatabase' in container '$ContainerName'..."
        $terminateSql = "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '$TargetDatabase' AND pid <> pg_backend_pid();"
        & docker exec $ContainerName psql -U $Username -d postgres -v ON_ERROR_STOP=1 -c $terminateSql | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "Failed to terminate active connections on '$TargetDatabase' (exit code $LASTEXITCODE)." }
        & docker exec $ContainerName psql -U $Username -d postgres -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS `"$TargetDatabase`";"
        if ($LASTEXITCODE -ne 0) { throw "DROP DATABASE failed (exit code $LASTEXITCODE)." }
        & docker exec $ContainerName psql -U $Username -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE `"$TargetDatabase`" OWNER `"$Username`";"
        if ($LASTEXITCODE -ne 0) { throw "CREATE DATABASE failed (exit code $LASTEXITCODE)." }
    } else {
        Write-Host "[restore-db] Checking target database '$TargetDatabase' is empty..."
        $existingTablesRaw = & docker exec $ContainerName psql -U $Username -d $TargetDatabase -t -A -v ON_ERROR_STOP=1 -c $emptyCheckSql
        if ($LASTEXITCODE -ne 0) {
            throw "Failed to inspect target database '$TargetDatabase' (exit code $LASTEXITCODE)."
        }
        $existingTables = [int](($existingTablesRaw | Out-String).Trim())
        if ($existingTables -gt 0) {
            throw "Refusing to restore into non-empty database '$TargetDatabase' ($existingTables tables in public schema). Pass -RecreateDatabase for a clean local target or choose a fresh database."
        }
    }

    $tmpInside = "/tmp/library-restore-$(Get-Date -Format 'yyyyMMddHHmmss').dump"
    & docker cp $resolvedBackup "${ContainerName}:${tmpInside}"
    if ($LASTEXITCODE -ne 0) {
        throw "docker cp to container failed with exit code $LASTEXITCODE."
    }

    try {
        Write-Host "[restore-db] Running atomic pg_restore (--single-transaction --exit-on-error) into '$TargetDatabase'..."
        & docker exec $ContainerName pg_restore -U $Username -d $TargetDatabase --single-transaction --exit-on-error --no-owner --no-privileges $tmpInside
        if ($LASTEXITCODE -ne 0) {
            throw "docker exec pg_restore failed with exit code $LASTEXITCODE (transaction rolled back cleanly)."
        }

        Write-Host "[restore-db] Revoking restored sessions (DELETE FROM spring_session)..."
        & docker exec $ContainerName psql -U $Username -d $TargetDatabase -v ON_ERROR_STOP=1 -c "DELETE FROM spring_session;" | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw "Session revocation SQL failed with exit code $LASTEXITCODE."
        }

        Write-Host "[restore-db] Verifying restored row counts..."
        & docker exec $ContainerName psql -U $Username -d $TargetDatabase -v ON_ERROR_STOP=1 -c $verifySql
        if ($LASTEXITCODE -ne 0) {
            throw "Row-count verification query failed with exit code $LASTEXITCODE."
        }

        $sessionCountRaw = & docker exec $ContainerName psql -U $Username -d $TargetDatabase -t -A -v ON_ERROR_STOP=1 -c "SELECT COUNT(*) FROM spring_session;"
        if ($LASTEXITCODE -ne 0) {
            throw "Failed to verify spring_session count (exit code $LASTEXITCODE)."
        }
        if ([int](($sessionCountRaw | Out-String).Trim()) -ne 0) {
            throw "Post-restore check failed: spring_session is not empty."
        }
    } finally {
        & docker exec $ContainerName rm -f $tmpInside | Out-Null
    }

    $stopwatch.Stop()
    Write-Host ("[restore-db] SUCCESS: Restored and verified '{0}' in {1:N2}s (target < 15m per NFR-11)." -f $TargetDatabase, $stopwatch.Elapsed.TotalSeconds)
}
