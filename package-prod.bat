@echo off
chcp 65001 >nul
setlocal

rem ============================================================
rem  神秘访客管理系统 生产环境(prod)打包脚本
rem  显式激活 prod profile，确保 @profiles.active@ 等占位符
rem  被替换为 prod 配置（logging.level=warn, profiles.active=prod）
rem ============================================================

rem 切换到脚本所在目录（即项目根目录）
cd /d "%~dp0"

echo.
echo ============================================================
echo  开始打包: mvn clean package -P prod
echo ============================================================
echo.

call mvn clean package -P prod

if errorlevel 1 (
    echo.
    echo ============================================================
    echo  [失败] 打包失败，请查看上方 Maven 输出的错误信息。
    echo ============================================================
    pause
    exit /b 1
)

echo.
echo ============================================================
echo  [成功] 打包完成！
echo  产物位置: sparkone-admin\target\sparkone-admin.jar
echo  启动示例: java -jar sparkone-admin\target\sparkone-admin.jar
echo ============================================================
echo.
pause
endlocal
