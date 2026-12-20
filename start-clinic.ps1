param(
    [string]$MysqlUser = "root",
    [string]$MysqlPassword = "123456",
    [switch]$InitDbOnly
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$migrations = @(
    "m1_schema.sql", "m2_schema.sql", "m3_schema.sql", "m4_schema.sql",
    "m5_schema.sql", "m6_schema.sql", "m7_patient_schema.sql",
    "m8_operations_schema.sql", "m9_refund_review_schema.sql",
    "m10_hospital_content_schema.sql", "m11_schema.sql", "m12_seed_enrich.sql",
    "m13_huayitong.sql", "m14_fix.sql", "m15_ai.sql", "m16_visit_decoupling.sql",
    "m19_role_permissions.sql", "m20_review_fixes.sql", "m21_appointment_validity.sql",
    "m22_p2_integrity.sql", "m23_seed_departments_doctors.sql", "m24_merge_registrar_cashier.sql"
)

foreach ($file in $migrations) {
    Write-Host "Applying sql/$file"
    Get-Content -LiteralPath (Join-Path $root "sql\$file") -Raw |
        mysql -u $MysqlUser "-p$MysqlPassword" --default-character-set=utf8mb4
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Migration failed: sql/$file。请根据上方 MySQL 报错定位具体行；后续迁移和应用启动已停止。"
        throw "Migration failed: sql/$file"
    }
}

if ($InitDbOnly) {
    Write-Host "Database initialization completed."
    exit 0
}

Push-Location $root
try {
    & .\mvnw.cmd -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw "Backend build failed" }
    Start-Process java -ArgumentList "-jar", "target\clinic-1.0.0.jar" -WorkingDirectory $root
    Push-Location (Join-Path $root "clinic-web")
    try {
        if (-not (Test-Path "node_modules")) { npm install }
        npm run dev
    } finally {
        Pop-Location
    }
} finally {
    Pop-Location
}
