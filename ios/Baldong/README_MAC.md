# 🐾 발자국동행 iOS 실행 가이드 (맥북 에어 M1 + 아이폰 SE2)

## 1. GitHub에서 가져오기 (최초 1회)
1. Xcode 첫 화면에서 **Clone Git Repository...** 클릭
2. 주소 입력: `https://github.com/g70334098-byte/ForPetAppp.git` → **Clone**
3. 내려받은 폴더 안에서 `ios/Baldong/Baldong.xcodeproj` 더블클릭으로 열기
4. 오른쪽 상단에서 Firebase 패키지(`firebase-ios-sdk`) 다운로드가 끝날 때까지 1~2분 대기

## 2. 무료 Apple ID로 아이폰 SE2에 실행하기
1. Xcode 왼쪽 트리에서 맨 위 파란색 **`Baldong`** 클릭 → 가운데 **`Signing & Capabilities`** 탭 클릭
2. **`Team`** 드롭다운에서 본인 Apple ID(`Personal Team`) 선택
3. *(혹시 `Bundle Identifier` 중복 경고가 뜨면 `com.baldong.app`을 `com.baldong.app.dev` 등 임시 이름으로 바꾸면 무료 계정에서도 즉시 빌드됩니다)*
4. 아이폰 SE2 케이블 연결 → Xcode 맨 위 가운데에서 **아이폰 SE2** 선택 → **▶ (⌘ + R)** 클릭!
5. 처음 실행 시 아이폰 **`설정 → 일반 → VPN 및 기기 관리 → 본인 Apple ID → 신뢰`** 선택 후 다시 ▶ 실행

## 3. 안드로이드 · gate96 관리자 페이지와 실시간 연동 (2분)
1. [Firebase 콘솔 (`forpetapp-c603e`)](https://console.firebase.google.com/) 접속 → 프로젝트 설정 → **앱 추가 → iOS**
2. Apple 번들 ID에 Xcode와 동일한 Bundle Identifier 입력 (예: `com.baldong.app`)
3. **`GoogleService-Info.plist`** 다운로드
4. 내려받은 `GoogleService-Info.plist` 파일을 Xcode 왼쪽 **`Baldong`** 폴더 위로 드래그 (`Copy items if needed` 체크 + Target `Baldong` 체크)
5. 다시 ▶ 실행하면 **안드로이드 앱 · 아이폰 SE2 2대 · `baldong.com/gate96` 관리자 페이지**가 실시간으로 100% 연동됩니다!
