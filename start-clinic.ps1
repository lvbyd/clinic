param(
    [string]$MysqlUser = "",
    [string]$MysqlPassword = "",
    [switch]$InitDbOnly
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($MysqlUser)) {
    $MysqlUser = if ([string]::IsNullOrWhiteSpace($env:MYSQL_USER)) { "root" } else { $env:MYSQL_USER }
}
if ([string]::IsNullOrWhiteSpace($MysqlPassword)) {
    $MysqlPassword = $env:MYSQL_PASSWORD
}
if ([string]::IsNullOrWhiteSpace($MysqlPassword)) {
    throw "缺少数据库密码。请先设置 `$env:MYSQL_PASSWORD，或通过 -MysqlPassword 传入；仓库不保存真实密码。"
}
$root = $PSScriptRoot
$migrations = @(
    "m1_schema.sql", "m2_schema.sql", "m3_schema.sql", "m4_schema.sql",
    "m5_schema.sql", "m6_schema.sql", "m7_patient_schema.sql",
    "m8_operations_schema.sql", "m9_refund_review_schema.sql",
    "m10_hospital_content_schema.sql", "m11_schema.sql", "m12_seed_enrich.sql",
    "m13_huayitong.sql", "m14_fix.sql", "m15_ai.sql", "m16_visit_decoupling.sql",
    "m19_role_permissions.sql", "m20_review_fixes.sql", "m21_appointment_validity.sql",
    "m22_p2_integrity.sql", "m23_seed_departments_doctors.sql", "m24_merge_registrar_cashier.sql",
    "m25_payment_policy_and_accounts.sql",
    "m26_seed_portal_articles.sql",
    "m27_article_covers.sql",
    "m28_mojibake_fix.sql",
    "m29_doctor_accounts.sql",
    "m30_admin_user_provisioning.sql",
    "m30_schedule_allday.sql",
    "m31_account_unique_keys.sql",
    "m32_medicine_seed_expansion.sql",
    "m33_role_permission_self_heal.sql",
    "m34_fee_integrity_and_demo_expansion.sql",
    "m35_prescription_exam_integrity.sql",
    "m36_patient_portal_consistency.sql",
    "m37_hospital_demo_identity.sql",
    "m38_hospital_name.sql",
    "m39_service_hours_wording.sql"
)

$previousMysqlPassword = $env:MYSQL_PWD
$env:MYSQL_PWD = $MysqlPassword
try {
    foreach ($file in $migrations) {
        Write-Host "Applying sql/$file"
        # 让 mysql 客户端直接按 UTF-8 读取脚本文件。PowerShell 5 的管道会把中文种子
        # 按控制台代码页转码，可能写成问号，影响角色名和演示数据。
        $sqlPath = (Join-Path $root "sql\$file").Replace('\', '/')
        mysql -u $MysqlUser --default-character-set=utf8mb4 --execute="source $sqlPath"
        if ($LASTEXITCODE -ne 0) {
            Write-Error "Migration failed: sql/$file。请根据上方 MySQL 报错定位具体行；后续迁移和应用启动已停止。"
            throw "Migration failed: sql/$file"
        }
    }
} finally {
    if ($null -eq $previousMysqlPassword) {
        Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
    } else {
        $env:MYSQL_PWD = $previousMysqlPassword
    }
}

if ($InitDbOnly) {
    Write-Host "Database initialization completed."
    exit 0
}

Push-Location $root
try {
    if ([string]::IsNullOrWhiteSpace($env:SPRING_DATASOURCE_USERNAME)) {
        $env:SPRING_DATASOURCE_USERNAME = $MysqlUser
    }
    if ([string]::IsNullOrWhiteSpace($env:SPRING_DATASOURCE_PASSWORD)) {
        $env:SPRING_DATASOURCE_PASSWORD = $MysqlPassword
    }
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
