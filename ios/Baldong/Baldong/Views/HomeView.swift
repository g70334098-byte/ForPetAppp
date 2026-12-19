import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var store: BaldongAppStore

    private var activeOrder: BookingItem? {
        store.orders.first { !$0.isCompleted && !$0.isCancelled }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // 브랜드 히어로 카드
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("🐾 발자국동행")
                                    .font(.title2.bold())
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Text("부산·양산 반려동물 1:1 안심 병원 동행 케어")
                                    .font(.subheadline)
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                            Spacer()
                            Button(action: { store.isGuardModePresented = true }) {
                                Text("🚘 가드모드")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(BaldongTheme.textPrimary)
                                    .foregroundColor(.white)
                                    .cornerRadius(10)
                            }
                        }

                        // Cloud DB 상태 배지
                        HStack(spacing: 6) {
                            Circle()
                                .fill(store.isCloudConnected ? BaldongTheme.accentGreen : BaldongTheme.accentOrange)
                                .frame(width: 8, height: 8)
                            Text(store.cloudStatusText)
                                .font(.caption2.bold())
                                .foregroundColor(store.isCloudConnected ? BaldongTheme.accentGreen : BaldongTheme.accentOrange)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(store.isCloudConnected ? Color.green.opacity(0.08) : BaldongTheme.softOrangeBg)
                        .cornerRadius(8)

                        HStack(spacing: 6) {
                            Image(systemName: "clock.fill")
                                .foregroundColor(BaldongTheme.accentOrange)
                            Text("운영시간: 연중무휴 09:00 ~ 19:00 (긴급출동 운영시간 내)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.warmBrown)

                    // 진행 중인 실시간 동행 카드
                    if let active = activeOrder {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                Text("🚗 현재 진행 중인 안심 동행")
                                    .font(.subheadline.bold())
                                    .foregroundColor(BaldongTheme.accentSky)
                                Spacer()
                                Text(active.status)
                                    .font(.caption.bold())
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(BaldongTheme.softSkyBg)
                                    .foregroundColor(BaldongTheme.accentSky)
                                    .cornerRadius(8)
                            }
                            Text("\(active.petName) · \(active.hospitalName)")
                                .font(.headline)
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text("예약 시각: \(active.time) | 담당: \(active.assignedGuardName.isEmpty ? "배정 대기 중" : active.assignedGuardName)")
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)

                            Button(action: { store.selectedTab = .orders }) {
                                Text("실시간 진행 현황 · 안심톡 열기 →")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(BaldongTheme.accentSky)
                                    .foregroundColor(.white)
                                    .cornerRadius(10)
                            }
                        }
                        .baldongCard(borderColor: BaldongTheme.accentSky.opacity(0.5))
                    }

                    // 3가지 동행 트림 카드
                    VStack(alignment: .leading, spacing: 10) {
                        Text("원터치 병원 동행 예약")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)

                        ForEach(ServiceTrim.allCases) { trim in
                            Button(action: { store.startBooking(trim: trim) }) {
                                HStack {
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(trim.rawValue)
                                            .font(.subheadline.bold())
                                            .foregroundColor(BaldongTheme.textPrimary)
                                        Text(trim.subtitle)
                                            .font(.caption)
                                            .foregroundColor(BaldongTheme.textSecondary)
                                    }
                                    Spacer()
                                    VStack(alignment: .trailing, spacing: 2) {
                                        Text(BaldongTheme.formatWon(trim.basePrice))
                                            .font(.headline.bold())
                                            .foregroundColor(trim == .emergency ? BaldongTheme.accentRed : BaldongTheme.accentOrange)
                                        Text("선택 →")
                                            .font(.caption2.bold())
                                            .foregroundColor(BaldongTheme.textSecondary)
                                    }
                                }
                                .baldongCard(borderColor: trim == .emergency ? BaldongTheme.accentRed.opacity(0.4) : BaldongTheme.border)
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    // 부산·양산 16개 구/시 186개 제휴 병원 빠른 탐색
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("🏥 지역별 주차가능 병원 (\(store.hospitals.count)곳)")
                                .font(.headline)
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            Button("전체 지도 →") {
                                store.browseDistrict("전체")
                            }
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentSky)
                        }

                        let districts = store.allDistricts.filter { $0 != "전체" }
                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                            ForEach(districts, id: \.self) { district in
                                let count = store.hospitals.filter { $0.region == district }.count
                                Button(action: { store.browseDistrict(district) }) {
                                    VStack(spacing: 3) {
                                        Text(district.replacingOccurrences(of: "부산 ", with: ""))
                                            .font(.caption.bold())
                                            .foregroundColor(BaldongTheme.textPrimary)
                                        Text("\(count)곳")
                                            .font(.caption2)
                                            .foregroundColor(BaldongTheme.accentOrange)
                                    }
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(BaldongTheme.surface)
                                    .cornerRadius(12)
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.border, lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationBarHidden(true)
        }
    }
}
