@echo off
chcp 65001 >nul
setlocal

echo ============================================================
echo   Baldong (forpetapp-c603e) Firebase Rules & Functions Deploy
echo ============================================================
echo.

where node >nul 2>&1
if errorlevel 1 (
    echo [1/4] Node.js가 설치되어 있지 않아 winget으로 Node.js LTS를 자동 설치합니다...
    winget install --id OpenJS.NodeJS.LTS -e --accept-source-agreements --accept-package-agreements
    if errorlevel 1 (
        echo [오류] Node.js 자동 설치에 실패했습니다.
        echo https://nodejs.org 에서 Node.js 20 LTS 설치 후 이 파일을 다시 실행해 주세요.
        pause
        exit /b 1
    )
    set "PATH=%ProgramFiles%\nodejs;%APPDATA%\npm;%PATH%"
)

echo [1/4] Firebase CLI 버전 확인...
call npx -y firebase-tools@latest --version
if errorlevel 1 (
    echo [오류] npx firebase-tools 실행 실패. 새 터미널을 열거나 Node.js 설치를 확인해 주세요.
    pause
    exit /b 1
)

echo.
echo [2/4] Firebase 구글 계정 로그인 확인 (브라우저 창이 열리면 g70334098@gmail.com 으로 승인해 주세요)...
call npx -y firebase-tools@latest login --reauth

echo.
echo [3/4] Cloud Functions 의존성 패키지 설치 중 (firebase-functions)...
call npm install --prefix firebase-functions
if errorlevel 1 (
    echo [오류] firebase-functions npm install 실패.
    pause
    exit /b 1
)

echo.
echo [4/4] Firestore 보안 규칙 + Storage 보안 규칙 + Cloud Functions 실서버 배포 중...
call npx -y firebase-tools@latest deploy --project forpetapp-c603e --only firestore:rules,storage,functions
if errorlevel 1 (
    echo.
    echo [안내] 만약 Functions 배포에서 Blaze 요금제 오류가 났다면:
    echo   1) 보안 규칙만 먼저 배포: npx -y firebase-tools@latest deploy --project forpetapp-c603e --only firestore:rules,storage
    echo   2) Firebase 콘솔에서 Blaze(종량제) 업그레이드 후 다시 실행해 주세요.
    pause
    exit /b 1
)

echo.
echo ============================================================
echo   배포가 성공적으로 완료되었습니다! (forpetapp-c603e)
echo ============================================================
pause
