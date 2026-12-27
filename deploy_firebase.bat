@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

echo ============================================================
echo   Baldong (forpetapp-c603e) Firebase Rules ^& Functions Deploy
echo ============================================================
echo.

where node >nul 2>&1
if errorlevel 1 (
    echo [1/5] Node.js가 설치되어 있지 않아 winget으로 Node.js LTS를 자동 설치합니다...
    winget install --id OpenJS.NodeJS.LTS -e --accept-source-agreements --accept-package-agreements
    if errorlevel 1 (
        echo [오류] Node.js 자동 설치에 실패했습니다.
        echo https://nodejs.org 에서 Node.js 20 LTS 설치 후 이 파일을 다시 실행해 주세요.
        pause
        exit /b 1
    )
    set "PATH=%ProgramFiles%\nodejs;%APPDATA%\npm;%PATH%"
)

echo [1/5] Firebase CLI 버전 확인...
call npx -y firebase-tools@latest --version
if errorlevel 1 (
    echo [오류] npx firebase-tools 실행 실패. 새 터미널을 열거나 Node.js 설치를 확인해 주세요.
    pause
    exit /b 1
)

echo.
echo [2/5] Firebase 로그인 상태 확인...
call npx -y firebase-tools@latest login:list | findstr /i "@" >nul
if errorlevel 1 (
    echo 로그인된 계정이 없어 브라우저 로그인을 진행합니다...
    call npx -y firebase-tools@latest login
    if errorlevel 1 (
        echo [오류] Firebase 로그인에 실패했습니다.
        pause
        exit /b 1
    )
)

echo.
echo [3/5] Cloud Functions 의존성 패키지 설치 중 (firebase-functions)...
call npm install --prefix firebase-functions
if errorlevel 1 (
    echo [오류] firebase-functions npm install 실패.
    pause
    exit /b 1
)

echo.
echo [4/5] Firestore 보안 규칙 및 Cloud Functions 배포 중...
call npx -y firebase-tools@latest deploy --project forpetapp-c603e --only firestore:rules,functions
if errorlevel 1 (
    echo [오류] Firestore 규칙 또는 Cloud Functions 배포에 실패했습니다.
    pause
    exit /b 1
)

echo.
echo [5/5] Firebase Storage 보안 규칙 배포 중...
call npx -y firebase-tools@latest deploy --project forpetapp-c603e --only storage
if errorlevel 1 (
    echo.
    echo [안내] Firebase Storage가 아직 콘솔에서 시작되지 않아 Storage 규칙은 건너뛰었습니다.
    echo   (Firestore 규칙과 Cloud Functions는 정상 배포되었습니다.)
    echo   Storage 활성화: https://console.firebase.google.com/project/forpetapp-c603e/storage
)

echo.
echo ============================================================
echo   배포 작업이 완료되었습니다! (forpetapp-c603e)
echo ============================================================
pause
