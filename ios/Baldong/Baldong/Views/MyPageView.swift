import SwiftUI

struct MyPageView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var savedNotice: Bool = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    // 전담 가드 모드 전환 배너 (아이폰 SE2 2대 중 1대를 가드 업무폰으로 즉시 테스트!)
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("🚘 전담 케어가드 업무 모드")
                                .font(.headline)
                                .foregroundColor(.white)
                            Spacer()
                            Text("1·2·3호차 GPS")
                                .font(.caption2.bold())
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(Color.white.opacity(0.2))
                                .foregroundColor(.white)
                                .cornerRadius(8)
                        }
                        Text("실시간 배차 수락 · 진행 상태 변경 · 아이폰 GPS 송출 · 현장 응급 SOS를 바로 테스트할 수 있습니다.")
                            .font(.caption)
                            .foregroundColor(Color.white.opacity(0.88))
                        Button(action: { store.isGuardModePresented = true }) {
                            Text("전담 가드 관제 화면 열기 →")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(BaldongTheme.accentOrange)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                    }
                    .padding(14)
                    .background(BaldongTheme.textPrimary)
                    .cornerRadius(16)

                    // 보호자 / 반려동물 기본 프로필
                    VStack(alignment: .leading, spacing: 10) {
                        Text("🐾 내 정보 · 반려동물 기본 프로필")
                            .font(.headline)
                        TextField("보호자 성함", text: $store.profile.ownerName)
                            .textFieldStyle(.roundedBorder)
                        TextField("연락처 (010-0000-0000)", text: $store.profile.ownerPhone)
                            .keyboardType(.phonePad)
                            .textFieldStyle(.roundedBorder)
                        TextField("기본 픽업 주소", text: $store.profile.pickupAddress)
                            .textFieldStyle(.roundedBorder)
                        TextField("반려동물 이름", text: $store.profile.petName)
                            .textFieldStyle(.roundedBorder)
                        Button(action: {
                            store.saveProfile()
                            savedNotice = true
                        }) {
                            Text("프로필 저장")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                    }
                    .baldongCard()

                    // Firebase 실시간 연동 상태 안내
                    VStack(alignment: .leading, spacing: 8) {
                        Text("☁️ Firebase · gate96 실시간 연동 상태")
                            .font(.headline)
                        HStack {
                            Image(systemName: store.isCloudConnected ? "checkmark.seal.fill" : "exclamationmark.triangle.fill")
                                .foregroundColor(store.isCloudConnected ? BaldongTheme.accentGreen : BaldongTheme.accentOrange)
                            Text(store.cloudStatusText)
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                        }
                        if !store.isCloudConnected {
                            Text("• Firebase 콘솔(forpetapp-c603e)에서 iOS 앱(Bundle ID: com.baldong.app)을 추가하고 내려받은 GoogleService-Info.plist 파일을 Xcode 프로젝트 Baldong 폴더에 끌어다 놓으면 안드로이드·gate96과 즉시 실시간 동기화됩니다.")
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                        Divider()
                        Text("앱 버전: iOS v1.0.0 (부산·양산 등록병원 \(store.hospitals.count)곳 탑재)")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .baldongCard()
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("👤 마이페이지")
            .navigationBarTitleDisplayMode(.inline)
            .alert("저장 완료", isPresented: $savedNotice) {
                Button("확인", role: .cancel) {}
            } message: {
                Text("보호자 및 반려동물 기본 정보가 저장되었습니다.")
            }
        }
    }
}
