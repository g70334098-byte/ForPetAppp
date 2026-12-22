# 발자국동행(Baldong) iOS 작업 인수인계 & 대화 요약

> **용도**: 사무실 PC(Android Studio) 및 맥북(Xcode)에서 `git pull origin main` 후 바로 이전 대화 맥락과 작업 상태를 이어받기 위한 공식 핸드오프 문서입니다.
> **저장소**: `https://github.com/g70334098-byte/ForPetAppp.git` (`main` 브랜치)

---

## 1. 절대 원칙
- **Android 앱(`app/`)은 건드리지 않고**, iOS 관련 수정은 `ios/Baldong/` 폴더에서만 작업합니다.
- iOS 최소 지원 버전은 **iOS 16.0+** 기준이며, iOS 17+ 전용 SwiftUI API는 사용하지 않습니다.
- Firestore 읽기/쓰기는 프로젝트 루트 `firestore.rules`의 필드 길이·인증 규칙을 100% 준수합니다.

---

## 2. 지금까지 구현 및 수정 완료된 내용 (GitHub 반영 완료)

| 커밋 | 요약 |
|---|---|
| `618c8fe` | Android 한국어 Leaflet 지도 엔진(`guard_map.html`) 번들링 및 기본 UI 1:1 패리티 |
| `27777f3` | 예약(`BookingView`), 마이페이지(`MyPageView`), 이용내역(`OrdersView`), 내 반려동물(`MyPetView`), 로그인(`AuthFlowViews`) 화면 Android 1:1 재구축 |
| `6730353` | 4대 결제수단(`PaymentGatewaySheet`: 토스페이먼츠 v2 WebView + 네이버페이·카카오페이·신용카드), 발동 로고 5회 탭 가드/관제실 진입, 아이폰 가드 대시보드(`DriverDashboardView`) 완전 이식 |
| `d2c608a` | iOS 로그인 정책 적용: **구글 로그인 제거 → 카카오 로그인 + 네이티브 Apple 로그인(`Sign in with Apple`) 2종** 및 회원가입 연동 |
| `e2ff83e` | Apple/Kakao 신규 가입 웰컴 포인트 Firestore 동기화 및 관리자 웹 포털(`gate96`) Apple 가입자 배지·회원 연동 |
| `8f791b0` | 아이폰 가드 모드 컴파일 오류 해결, 고객 주문 격리, 아이폰 가드 전체 워크플로우(배차·GPS·채팅·리포트·SOS) 점검 |
| `71c1b5a` | iOS 전수 1차 점검 버그 14건 일괄 수정 (시트 중첩, 서명 패드, 결제 `orderId` 일관성, 계정 전환 격리, GPS/지도, Firestore 규칙) |
| `6e0e567` | iOS 전수 2차 심층 점검 버그 6건 수정 (로그아웃→재로그인 리스너 생명주기, 즐겨찾기/건강데이터 초기화, 관리자 취소 시 포인트 환불 가드, FNV-1a 결정적 추천코드, `guard_live` 중복 제거·`ray_care_car` 폴백·규칙 길이 클램핑, 예약 수정 공백 가드) |

---

## 3. 정적 검증 상태 (Windows PC 기준)
- 전체 Swift 파일 17개 + `guard_map.html` JS 문법: **오류 0건**
- `project.pbxproj`, `Baldong.xcscheme`, `Assets.xcassets`, `hospitals_busan.json`(186개 병원): **누락/깨진 참조 0건**
- `firestore.rules` 대비 `FirebaseSyncService.swift` 모든 쓰기/배치/길이 제한 대조 완료

---

## 4. 다음 할 일 — 맥북 Xcode 실빌드 & 최종 확인 체크리스트

맥북에서 아래 순서대로 확인 및 빌드하면 됩니다:

1. 최신 코드 받기:
   ```bash
   git pull origin main
   ```
2. `ios/Baldong/Baldong.xcodeproj` 열기 → Swift Package Manager(`FirebaseCore`, `FirebaseAuth`, `FirebaseFirestore`) 패키지 리졸브 확인.
3. `ios/Baldong/Baldong/GoogleService-Info.plist` 배치 여부 확인 (없으면 Firebase 콘솔 `forpetapp-c603e`에서 iOS 앱 설정 파일을 다운로드해 `ios/Baldong/Baldong/` 경로에 추가 후 타겟 포함).
   - *참고*: 파일이 없어도 로컬 미리보기 모드로 정상 빌드/실행되도록 방어 코드가 적용되어 있습니다.
4. Xcode Signing & Capabilities 확인:
   - Team 선택 및 Bundle ID 설정
   - `Sign in with Apple` Capability 및 `Baldong.entitlements` 연결 확인
   - `Info.plist` URL Scheme 및 위치 권한 문구 확인
5. iOS 16+ 시뮬레이터(예: iPhone 16)로 `xcodebuild` 또는 Xcode `⌘ + R` 빌드 실행 → 컴파일 에러·경고 0건 확인.
6. 시뮬레이터 동작 확인:
   - 로그인 화면(카카오 로그인 + 애플 로그인) & 로고 5회 탭(가드/관리자 진입)
   - 홈 / 예약(병원 검색·선택 → 요금 계산 → 토스·카카오·네이버페이 결제창)
   - 내 반려동물(프로필 저장, 투약·접종, 병원비 가계부, 24시 응급콜)
   - 마이페이지(포인트, 리뷰, 로그아웃 후 재로그인 실시간 동기화)
   - 가드 화면(배차 수락, 실시간 GPS 송출, 채팅, 진료 리포트, SOS) & 관제실

---

## 5. 다른 PC / 맥북에서 AI에게 이어서 지시하는 초간단 문장
채팅창 붙여넣기가 안 되거나 내일 사무실 PC에서 바로 이어서 작업할 때 아래 한 줄만 입력하면 됩니다:

- **맥북 Xcode AI용**:
  `git pull origin main 하고 ios/Baldong/IOS_HANDOFF_SUMMARY.md 읽고 시뮬레이터 빌드해서 에러 있으면 다 고쳐줘.`
- **사무실 PC 안드로이드 스튜디오 AI용**:
  `git pull origin main 하고 ios/Baldong/IOS_HANDOFF_SUMMARY.md 읽어서 어제 작업 이어가자.`
