# 为本项目的 Windows 独立测试实例配置迁移连接，不更改业务账号权限。
# 前置：本地数据库及仓库外 dev.properties / postgresql-17-admin.properties 已创建。
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$privateDir = Join-Path ([Environment]::GetFolderPath('UserProfile')) '.mystery'
$devPath = Join-Path $privateDir 'dev.properties'
$adminPath = Join-Path $privateDir 'postgresql-17-admin.properties'

function Read-LocalProperties([string]$Path) {
    $values = @{}
    foreach ($line in [IO.File]::ReadAllLines($Path)) {
        if ($line.TrimStart().StartsWith('#') -or [string]::IsNullOrWhiteSpace($line)) { continue }
        $pair = $line -split '=', 2
        if ($pair.Count -eq 2) { $values[$pair[0].Trim()] = $pair[1] }
    }
    return $values
}

$admin = Read-LocalProperties $adminPath
$dev = Read-LocalProperties $devPath
if ($admin['PGHOST'] -ne '127.0.0.1' -or $admin['PGPORT'] -ne '5434' -or
    $admin['PGUSER'] -ne 'postgres' -or [string]::IsNullOrWhiteSpace($admin['PGPASSWORD'])) {
    throw '管理员配置不是本项目的本机 127.0.0.1:5434 独立实例。'
}
if ([string]::IsNullOrWhiteSpace($dev['DB_PASSWORD'])) {
    throw 'dev.properties 中缺少已创建的 sparkone_test 账号密码。'
}

$utf8 = [Text.UTF8Encoding]::new($false)
$callbackDir = Join-Path $privateDir 'flyway'
[IO.Directory]::CreateDirectory($callbackDir) | Out-Null
# 迁移创建的对象由迁移账号拥有，每轮迁移后给业务账号授予数据访问权限。
# 不修改已有 V 脚本，回调可重复执行，也涵盖今后新增表和序列。
$callback = @'
GRANT USAGE ON SCHEMA public TO sparkone_test;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO sparkone_test;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO sparkone_test;
'@
[IO.File]::WriteAllText((Join-Path $callbackDir 'afterMigrate.sql'), $callback + "`n", $utf8)

$ownedKeys = @('FLYWAY_URL', 'FLYWAY_USER', 'FLYWAY_PASSWORD', 'spring.flyway.locations')
$kept = @([IO.File]::ReadAllLines($devPath) | Where-Object {
    $key = ($_ -split '=', 2)[0].Trim()
    $key -notin $ownedKeys
})
$settings = @(
    'FLYWAY_URL=jdbc:postgresql://127.0.0.1:5434/mystery_it_local?reWriteBatchedInserts=true&stringtype=unspecified'
    'FLYWAY_USER=postgres'
    ('FLYWAY_PASSWORD=' + $admin['PGPASSWORD'])
    ('spring.flyway.locations=classpath:db/migration,filesystem:' + $callbackDir.Replace('\', '/'))
)
[IO.File]::WriteAllLines($devPath, [string[]]($kept + $settings), $utf8)
Write-Output '已配置本机 Flyway 迁移连接及 afterMigrate 数据权限回调；密码保留在仓库外。'
