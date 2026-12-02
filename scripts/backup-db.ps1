<#
.SYNOPSIS
    Sao lưu cơ sở dữ liệu PostgreSQL của dự án Library bằng pg_dump (--format=custom).
.DESCRIPTION
    Hỗ trợ 2 chế độ:
      1. Local Docker (mặc định): dùng `docker exec library-postgres pg_dump` (không cần cài pg_dump trên Windows).
      2. Remote / Neon (-ConnectionUrl hoặc biến môi trường PG_BACKUP_URL): dùng `pg_dump` cài sẵn trên máy.
    File backup mặc định lưu trong thư mục `backups/` (đã nằm trong .gitignore).
.EXAMPLE
    .\scripts\backup-db.ps1
.EXAMPLE
    .\scripts\backup-db.ps1 -OutputPath "backups\pre-deploy.dump" -ConnectionUrl $env:PG_BACKUP_URL
#>
[CmdletBinding()]
param(
    [string]$OutputPath = "",
    [string]$ContainerName = "library-postgres",
    [string]$Database = "library",
    [string]$Username = "library_user",
    [string]$ConnectionUrl = ""
)

$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($OutputPath)) {
    $timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
    $backupDir = Join-Path $repoRoot "backups"
    New-Item -ItemType Directory -Force -Path $backupDir | Out-Null
    $OutputPath = Join-Path $backupDir "library-$timestamp.dump"
} else {
    $parentDir = Split-Path -Parent $OutputPath
    if (-not [string]::IsNullOrWhiteSpace($parentDir)) {
        New-Item -ItemType Directory -Force -Path $parentDir | Out-Null
    }
}

$resolvedOut = [System.IO.Path]::GetFullPath($OutputPath)
$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()

if (-not [string]::IsNullOrWhiteSpace($ConnectionUrl)) {
    Write-Host "[backup-db] Running local pg_dump against remote ConnectionUrl..."
    & pg_dump --format=custom --no-owner --no-privileges --file=$resolvedOut $ConnectionUrl
    if ($LASTEXITCODE -ne 0) {
        throw "pg_dump failed with exit code $LASTEXITCODE"
    }
} else {
    Write-Host "[backup-db] Running pg_dump inside Docker container '$ContainerName' (db='$Database', user='$Username')..."
    $tmpInside = "/tmp/library-backup-$(Get-Date -Format 'yyyyMMddHHmmss').dump"
    & docker exec $ContainerName pg_dump -U $Username -d $Database --format=custom --no-owner --no-privileges -f $tmpInside
    if ($LASTEXITCODE -ne 0) {
        throw "docker exec pg_dump failed with exit code $LASTEXITCODE"
    }
    try {
        & docker cp "${ContainerName}:${tmpInside}" $resolvedOut
        if ($LASTEXITCODE -ne 0) {
            throw "docker cp failed with exit code $LASTEXITCODE"
        }
    } finally {
        & docker exec $ContainerName rm -f $tmpInside | Out-Null
    }
}

$stopwatch.Stop()
$sizeBytes = (Get-Item $resolvedOut).Length
if ($sizeBytes -le 0) {
    throw "Backup file is empty: $resolvedOut"
}

Write-Host ("[backup-db] SUCCESS: {0} ({1:N0} bytes, {2:N2}s)" -f $resolvedOut, $sizeBytes, $stopwatch.Elapsed.TotalSeconds)
Write-Output $resolvedOut
