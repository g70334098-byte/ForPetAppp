import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var store: BaldongAppStore

    @State private var showNoticeSheet: Bool = false
    @State private var showBookingNoticeSheet: Bool = false
    @State private var pendingBookingTrim: ServiceTrim? = nil
    @State private var showPricingDetailSheet: Bool = false
    @State private var showHospitalListSheet: Bool = false
    @State private var pendingHospitalBooking: (HospitalInfo, ServiceTrim)? = nil
    @State private var showFaqSheet: Bool = false
    @State private var showReviewWriteSheet: Bool = false
    @State private var showAllReviewsSheet: Bool = false
    @State private var pendingOpenReviewWrite: Bool = false
    @State private var showHomeAddPetSheet: Bool = false

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                // 1. 📢 공지사항 한줄 카드 (맨 위 배치, 브라운 테두리 — Android 동일)
                noticeCard

                // 2. 🐾 우리 아이 선택 (다견·다묘 케어 — Android 동일)
                petSelectorCard

                // 3. 핵심 서비스 카드 2종 (병원 진료 동행 / 장례식장 패키지 — Android 동일)
                serviceCardsRow

                // 3-2. 🔁 지난 동행 1초 재예약 퀵 카드 (최근 이용 내역이 있을 때 홈에서 바로 원터치 예약)
                if !store.isGuestMode,
                   let recentOrder = store.myOrders.first(where: { !$0.isCancelled && !$0.hospitalName.isEmpty }) {
                    homeOneSecondRebookCard(recentOrder)
                }

                // 3-3. 🧮 2-2 10초 예상 요금 계산기 (출발 지역 + 제휴병원 선택 → 왕복 거리 & 총 요금 즉시 산출)
                HomeQuickFareEstimatorCard()

                // 4. 🏷️ 서비스 표준 요금표 카드 (4개 요금 박스 — Android 동일)
                standardPricingCard

                // 5. 동물병원 리스트 & 자주 묻는 질문 2분할 카드 (Android 동일)
                hospitalAndFaqRow

                // 6. ⭐ 발자국동행 생생 이용 후기 섹션 (Android 동일)
                reviewsSection

                // 7. 메인 하단 사업자 푸터 (Android 동일)
                homeFooterCard
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .background(BaldongTheme.background)
        .sheet(isPresented: $showNoticeSheet) { NoticeDetailSheet() }
        .sheet(isPresented: $showBookingNoticeSheet, onDismiss: {
            if let trim = pendingBookingTrim {
                pendingBookingTrim = nil
                store.openBooking(trim: trim)
            }
        }) {
            BookingTrimSelectSheet { chosenTrim in
                pendingBookingTrim = chosenTrim
                showBookingNoticeSheet = false
            }
        }
        .sheet(isPresented: $showPricingDetailSheet) { PricingDetailSheet() }
        .sheet(isPresented: $showHospitalListSheet, onDismiss: {
            if let pending = pendingHospitalBooking {
                pendingHospitalBooking = nil
                store.openBooking(hospital: pending.0, trim: pending.1)
            }
        }) {
            HospitalMapView(
                isPresentedAsSheet: true,
                onSelectForBooking: { hospital, trim in
                    pendingHospitalBooking = (hospital, trim)
                    showHospitalListSheet = false
                }
            )
            .environmentObject(store)
        }
        .sheet(isPresented: $showFaqSheet) { FaqGuideSheet() }
        .sheet(isPresented: $showReviewWriteSheet) {
            ReviewWriteSheet().environmentObject(store)
        }
        .sheet(isPresented: $showAllReviewsSheet, onDismiss: {
            if pendingOpenReviewWrite {
                pendingOpenReviewWrite = false
                if store.isGuestMode {
                    store.requireLoginForAction("로그인 후 이용 후기를 작성하실 수 있습니다.")
                } else {
                    showReviewWriteSheet = true
                }
            }
        }) {
            AllReviewsSheet(onOpenWrite: {
                pendingOpenReviewWrite = true
                showAllReviewsSheet = false
            }).environmentObject(store)
        }
        .sheet(isPresented: $showHomeAddPetSheet) {
            HomeQuickAddPetSheet { name, species, type, gender, weight, note in
                let created = store.addPet(name: name, species: species, type: type, gender: gender, weight: weight, symptoms: note)
                store.showToast("[\(created.name)] 아이 프로필이 등록되었습니다!")
            }
        }
        .onChange(of: showBookingNoticeSheet) { isPresented in
            if isPresented && store.isGuestMode {
                showBookingNoticeSheet = false
                store.requireLoginForAction("로그인 후 동행 예약을 진행하실 수 있습니다.")
            }
        }
        .onChange(of: showReviewWriteSheet) { isPresented in
            if isPresented && store.isGuestMode {
                showReviewWriteSheet = false
                store.requireLoginForAction("로그인 후 이용 후기를 작성하실 수 있습니다.")
            }
        }
    }

    // MARK: - 1. 공지사항 한줄 카드
    private var noticeCard: some View {
        Button(action: { showNoticeSheet = true }) {
            HStack(spacing: 8) {
                Text("안내")
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 3)
                    .background(Color(hex: 0x475569))
                    .cornerRadius(4)

                Text("연중무휴 09:00~19:00 운영 · 긴급출동 지원")
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundColor(BaldongTheme.textPrimary)
                    .lineLimit(1)
                    .truncationMode(.tail)

                Spacer(minLength: 4)

                Text("더보기 ›")
                    .font(.system(size: 11))
                    .foregroundColor(BaldongTheme.textSecondary)
                    .fixedSize()
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 11)
            .background(Color.white)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.warmBrown, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    // MARK: - 2. 우리 아이 선택 카드 (신규 회원 빈 상태 안내 / 게스트 체험 예시 분리)
    private var petSelectorCard: some View {
        let displayed = store.displayedPets
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                HStack(spacing: 6) {
                    Text("우리 아이 선택")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                    if store.isShowingDemoPets {
                        Text("체험 예시")
                            .font(.system(size: 9.5, weight: .bold))
                            .foregroundColor(Color(hex: 0x92400E))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(Color(hex: 0xFEF3C7))
                            .cornerRadius(4)
                    }
                }
                Spacer()
                if !displayed.isEmpty {
                    Text("대표: \(store.activePet.name) (\(store.activePet.type.isEmpty ? store.activePet.species : store.activePet.type))")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(Color(hex: 0x7C5836))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(Color(hex: 0xF5EFE6))
                        .cornerRadius(4)
                } else {
                    Text("미등록")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(BaldongTheme.softSlateBg)
                        .cornerRadius(4)
                }
            }

            if displayed.isEmpty {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("등록된 반려동물이 아직 없어요")
                            .font(.system(size: 12.5, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("한 번만 등록해 두면 예약 시 아이 정보가 자동 입력돼요")
                            .font(.system(size: 10.5))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .lineLimit(2)
                    }
                    Spacer(minLength: 4)
                    Button(action: { showHomeAddPetSheet = true }) {
                        Text("+ 10초 등록")
                            .font(.system(size: 11.5, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 11)
                            .padding(.vertical, 8)
                            .background(Color(hex: 0x8D6748))
                            .cornerRadius(10)
                            .fixedSize()
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(Color(hex: 0xFAF6F0))
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xE5D8C5), lineWidth: 1))
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(displayed) { pet in
                            let isSelected = (pet.id == store.activePet.id)
                            Button(action: {
                                store.selectActivePet(pet)
                                store.showToast("대표 반려동물이 [\(pet.name)](으)로 변경되었습니다.")
                            }) {
                                HStack(spacing: 6) {
                                    if !pet.photoDataUri.isEmpty {
                                        BaldongCloudImageView(uri: pet.photoDataUri, contentMode: .fill, cornerRadius: 10)
                                            .frame(width: 20, height: 20)
                                            .clipShape(Circle())
                                            .overlay(
                                                Circle().stroke(
                                                    isSelected ? Color.white.opacity(0.9) : BaldongTheme.warmBrown.opacity(0.6),
                                                    lineWidth: 1
                                                )
                                            )
                                    } else {
                                        Text(pet.emoji).font(.system(size: 13))
                                    }
                                    Text("\(pet.name) (\(pet.type.isEmpty ? pet.species : pet.type))")
                                        .font(.system(size: 11.5, weight: isSelected ? .bold : .medium))
                                        .foregroundColor(isSelected ? .white : BaldongTheme.textBody)
                                }
                                .padding(.leading, 7)
                                .padding(.trailing, 11)
                                .padding(.vertical, 5)
                                .background(isSelected ? Color(hex: 0x8D6748) : Color.white)
                                .cornerRadius(20)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 20)
                                        .stroke(isSelected ? Color(hex: 0x8D6748) : Color(hex: 0xD6C7B2), lineWidth: 1)
                                )
                            }
                            .buttonStyle(.plain)
                        }
                        if !store.isGuestMode {
                            Button(action: { showHomeAddPetSheet = true }) {
                                Text("+ 추가")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundColor(Color(hex: 0x7C5836))
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(Color(hex: 0xFAF6F0))
                                    .cornerRadius(20)
                                    .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color(hex: 0xD6C7B2), lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 14, padding: 12)
    }

    // MARK: - 3. 핵심 서비스 히어로 카드 (병원 진료 동행 풀와이드 · 원형 병원 배지 + 워터마크) + 장례식장 오픈 예정 슬림 안내 (Android 1:1)
    private var serviceCardsRow: some View {
        VStack(spacing: 8) {
            Button(action: { showBookingNoticeSheet = true }) {
                ZStack(alignment: .topTrailing) {
                    // 배경 수직 틸 그라데이션
                    LinearGradient(
                        colors: [Color(hex: 0x0D9488), Color(hex: 0x0F766E)],
                        startPoint: .top,
                        endPoint: .bottom
                    )

                    // 우측 상단 은은한 대형 동물병원 워터마크
                    VetHospitalIllustrationView()
                        .frame(width: 124, height: 124)
                        .offset(x: 14, y: -8)

                    // 텍스트 가독성을 지켜주는 가로 그라데이션 스크림
                    LinearGradient(
                        colors: [
                            Color(hex: 0x0D9488),
                            Color(hex: 0x0D9488).opacity(0.88),
                            Color(hex: 0x0D9488).opacity(0.55)
                        ],
                        startPoint: .leading,
                        endPoint: .trailing
                    )

                    VStack(alignment: .leading, spacing: 10) {
                        HStack(spacing: 12) {
                            ZStack {
                                Circle()
                                    .fill(Color.white.opacity(0.22))
                                    .frame(width: 50, height: 50)
                                VetHospitalIllustrationView()
                                    .frame(width: 38, height: 38)
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                Text("부산·양산 1:1 전담 케어")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundColor(Color(hex: 0xCCFBF1))
                                Text("병원 진료 동행")
                                    .font(.system(size: 21, weight: .heavy))
                                    .foregroundColor(.white)
                            }
                            Spacer()
                        }

                        VStack(alignment: .leading, spacing: 4) {
                            Text("• 병원 예약자 1:1 안심 케어")
                                .font(.system(size: 12))
                                .foregroundColor(.white.opacity(0.95))
                            Text("• 실시간 바디캠 라이브 연동")
                                .font(.system(size: 12))
                                .foregroundColor(.white.opacity(0.95))
                            Text("• 수의사 정밀 진료 리포트")
                                .font(.system(size: 12))
                                .foregroundColor(.white.opacity(0.95))
                        }

                        Text("진료 동행 예약하기 ➔")
                            .font(.system(size: 14, weight: .heavy))
                            .foregroundColor(BaldongTheme.accentTealDark)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(Color.white)
                            .cornerRadius(12)
                    }
                    .padding(16)
                }
                .cornerRadius(18)
                .shadow(color: Color.black.opacity(0.10), radius: 5, x: 0, y: 2)
            }
            .buttonStyle(.plain)

            // 장례식장 패키지 오픈 예정 슬림 배너
            Button(action: {
                store.showToast("반려동물 장례식장 패키지 서비스는 현재 정식 오픈 준비 중입니다.")
            }) {
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        Text("반려동물 장례식장 패키지")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.white)
                        Text("오픈 예정")
                            .font(.system(size: 9.5, weight: .bold))
                            .foregroundColor(Color(hex: 0xE2E8F0))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(Color(hex: 0x334155))
                            .cornerRadius(6)
                        Spacer()
                    }
                    Text("부산·경남 장례식장 연계 · 전용 추모 운구")
                        .font(.system(size: 10.5))
                        .foregroundColor(Color(hex: 0xCBD5E1))
                        .lineLimit(1)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 11)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BaldongTheme.accentSlate)
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0x334155), lineWidth: 1))
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - 3-2. 🔁 홈 화면 지난 동행 1초 재예약 퀵 카드
    private func homeOneSecondRebookCard(_ recent: BookingItem) -> some View {
        Button {
            store.openQuickRebook(from: recent)
        } label: {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        Text("🔁 1초 재예약")
                            .font(.system(size: 10, weight: .heavy))
                            .foregroundColor(.white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(BaldongTheme.accentAmber)
                            .cornerRadius(6)
                        Text("최근 이용 동행 바로 부르기")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(BaldongTheme.accentAmber)
                    }
                    Text("\(recent.petName) · \(recent.hospitalName)")
                        .font(.system(size: 14, weight: .heavy))
                        .foregroundColor(BaldongTheme.textPrimary)
                        .lineLimit(1)
                    Text("\(recent.serviceTrim) · 주소/병원 자동 입력")
                        .font(.system(size: 11))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .lineLimit(1)
                }
                Spacer(minLength: 6)
                Text("재예약")
                    .font(.system(size: 12, weight: .heavy))
                    .foregroundColor(.white)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(BaldongTheme.accentAmber)
                    .cornerRadius(10)
            }
            .padding(13)
            .background(BaldongTheme.softAmberBg)
            .cornerRadius(14)
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.softAmberBorder, lineWidth: 1.2))
        }
        .buttonStyle(.plain)
    }

    // MARK: - 4. 서비스 표준 요금표 카드 (항상 펼쳐진 정찰제 안내 · Android 1:1)
    private var standardPricingCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("발자국동행 서비스 표준 요금표")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Text("투명 정찰제")
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(BaldongTheme.accentTealDark)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(Color(hex: 0xF0FDFA))
                    .cornerRadius(5)
            }

            VStack(spacing: 8) {
                // 1) 예약 진료 동행 (35,000원)
                pricingBoxButton(
                    title: "예약 진료 동행 · 바로 예약 ›",
                    titleColor: BaldongTheme.accentTealDark,
                    subtitle: "사전 지정 일시 1:1 수석가드 안심 케어",
                    subtitleColor: BaldongTheme.textSecondary,
                    price: "35,000원",
                    priceColor: BaldongTheme.textPrimary,
                    bg: Color(hex: 0xF0FDFA),
                    border: Color(hex: 0x99F6E4)
                ) {
                    store.openBooking(trim: .reserved)
                }

                // 2) 당일 미예약 이동 (42,000원)
                pricingBoxButton(
                    title: "당일 미예약 이동 · 바로 예약 ›",
                    titleColor: Color(hex: 0xB45309),
                    subtitle: "당일 즉시 픽업 & 현장 수속 접수 동행",
                    subtitleColor: BaldongTheme.textSecondary,
                    price: "42,000원",
                    priceColor: BaldongTheme.textPrimary,
                    bg: BaldongTheme.softAmberBg,
                    border: BaldongTheme.softAmberBorder
                ) {
                    store.openBooking(trim: .walkIn)
                }

                // 3) 긴급출동 (59,000원)
                pricingBoxButton(
                    title: "긴급출동 · 즉시 출동 ›",
                    titleColor: BaldongTheme.accentRed,
                    subtitle: "09:00~19:00 운영 · 응급실 연계 최우선 배차",
                    subtitleColor: Color(hex: 0x991B1B),
                    price: "59,000원",
                    priceColor: BaldongTheme.accentRed,
                    bg: BaldongTheme.softRedBg,
                    border: BaldongTheme.softRedBorder
                ) {
                    store.openBooking(trim: .emergency)
                }

                // 4) 대기시간 & 상세보기
                Button(action: { showPricingDetailSheet = true }) {
                    HStack(spacing: 8) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("기본 대기 30분 무료 · 초과 10분 3,000원 / 30분 8,000원")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text("🚕 카카오내비 기준 왕복 10km 무료 · 초과 1km당 850원 (시내 통행료 0원)")
                                .font(.system(size: 10, weight: .semibold))
                                .foregroundColor(Color(hex: 0x92400E))
                        }
                        Spacer(minLength: 4)
                        Text("상세보기 ›")
                            .font(.system(size: 10.5, weight: .heavy))
                            .foregroundColor(BaldongTheme.textBody)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 5)
                            .background(Color(hex: 0xE2E8F0))
                            .cornerRadius(6)
                            .fixedSize()
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .frame(minHeight: 56)
                    .background(Color(hex: 0xF8FAFC))
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 14, padding: 14)
    }

    private func pricingBoxButton(
        title: String,
        titleColor: Color,
        subtitle: String,
        subtitleColor: Color,
        price: String,
        priceColor: Color,
        bg: Color,
        border: Color,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 12.5, weight: .bold))
                        .foregroundColor(titleColor)
                        .lineLimit(1)
                    Text(subtitle)
                        .font(.system(size: 10.5))
                        .foregroundColor(subtitleColor)
                        .lineLimit(1)
                }
                Spacer(minLength: 4)
                Text(price)
                    .font(.system(size: 14.5, weight: .heavy))
                    .foregroundColor(priceColor)
                    .fixedSize()
            }
            .padding(.horizontal, 14)
            .frame(height: 56)
            .background(bg)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(border, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    // MARK: - 5. 동물병원 리스트 & 자주 묻는 질문 2분할 카드
    private var hospitalAndFaqRow: some View {
        HStack(spacing: 12) {
            Button(action: { showHospitalListSheet = true }) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack {
                        Text("🏥").font(.system(size: 24))
                        Spacer()
                        Text("\(store.hospitals.count)곳")
                            .font(.system(size: 10.5, weight: .heavy))
                            .foregroundColor(BaldongTheme.accentTealDark)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 3)
                            .background(Color(hex: 0xF0FDFA))
                            .cornerRadius(6)
                    }
                    Spacer()
                    VStack(alignment: .leading, spacing: 2) {
                        Text("동물병원 리스트")
                            .font(.system(size: 15, weight: .heavy))
                            .foregroundColor(BaldongTheme.textPrimary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                        Text("부산·양산 주차가능 병원 ›")
                            .font(.system(size: 11))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.82)
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity)
                .frame(minHeight: 114)
                .background(
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(Color.white)
                        .shadow(color: Color.black.opacity(0.04), radius: 4, x: 0, y: 2)
                )
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(BaldongTheme.warmBrown, lineWidth: 1.2))
            }
            .buttonStyle(.plain)

            Button(action: { showFaqSheet = true }) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack {
                        Text("❓").font(.system(size: 24))
                        Spacer()
                        Text("이용 안내")
                            .font(.system(size: 10.5, weight: .heavy))
                            .foregroundColor(Color(hex: 0x92400E))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 3)
                            .background(Color(hex: 0xFEF3C7))
                            .cornerRadius(6)
                    }
                    Spacer()
                    VStack(alignment: .leading, spacing: 2) {
                        Text("자주 묻는 질문")
                            .font(.system(size: 15, weight: .heavy))
                            .foregroundColor(BaldongTheme.textPrimary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                        Text("이용 비용 & 바디캠 안내 ›")
                            .font(.system(size: 11))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.82)
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity)
                .frame(minHeight: 114)
                .background(
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(Color.white)
                        .shadow(color: Color.black.opacity(0.04), radius: 4, x: 0, y: 2)
                )
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(BaldongTheme.warmBrown, lineWidth: 1.2))
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - 6. 생생 이용 후기
    private var reviewsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("생생 이용 후기 (\(store.reviews.count))")
                    .font(.system(size: 15.5, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
                    .lineLimit(1)
                Spacer()
                HStack(spacing: 10) {
                    Button("후기작성") { showReviewWriteSheet = true }
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(BaldongTheme.accentTealDark)
                    Button("전체보기 ›") { showAllReviewsSheet = true }
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(BaldongTheme.accentTealDark)
                }
            }
            .padding(.top, 4)

            // 홈 화면에는 최신 후기 3건만 간결하게 표시 (전체보기로 모든 후기 확인)
            ForEach(Array(store.reviews.prefix(3))) { review in
                ReviewCardView(
                    review: review,
                    isAdmin: store.isAdminUser,
                    onDelete: {
                        store.deleteReview(review)
                        store.showToast("관리자 권한으로 후기가 삭제되었습니다.")
                    }
                )
            }

            Button(action: { showAllReviewsSheet = true }) {
                Text("이용 후기 전체보기 (\(store.reviews.count)개) & 작성하기 ›")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(BaldongTheme.accentTealDark)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(Color.white.opacity(0.6))
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0x99F6E4), lineWidth: 1))
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - 7. 메인 하단 푸터
    private var homeFooterCard: some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack {
                Text("발자국동행 안심 이동 케어 서비스")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                Spacer()
                Text("대표: 최지훈, 이선하")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)
            }
            Divider()
            HStack {
                Text("사업자등록번호: 등록 준비 중")
                    .font(.system(size: 10))
                    .foregroundColor(.gray)
                Spacer()
                Button {
                    if let url = URL(string: "tel://01037865394") {
                        UIApplication.shared.open(url)
                    }
                } label: {
                    Text("📞 고객센터: 010-3786-5394")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSky)
                }
                .buttonStyle(.plain)
            }
            Text("Copyright © 2026 (주)위드파우 발자국동행. All rights reserved.")
                .font(.system(size: 9))
                .foregroundColor(BaldongTheme.textSecondary)
        }
        .padding(12)
        .background(BaldongTheme.softSlateBg)
        .cornerRadius(12)
        .padding(.top, 6)
    }
}

// MARK: - DetailedServiceCard (Android 100% 동일)
struct DetailedServiceCardView: View {
    let badgeText: String
    let title: String
    let features: [String]
    let buttonText: String
    let cardBgColor: Color
    let badgeBgColor: Color
    let buttonTextColor: Color
    let enabled: Bool
    let onButtonTap: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 8) {
                Text(badgeText)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(badgeBgColor)
                    .cornerRadius(20)

                Text(title)
                    .font(.system(size: 16.5, weight: .bold))
                    .foregroundColor(.white)
                    .fixedSize(horizontal: false, vertical: true)

                VStack(alignment: .leading, spacing: 4) {
                    ForEach(features, id: \.self) { f in
                        Text(f)
                            .font(.system(size: 11, weight: .medium))
                            .foregroundColor(.white.opacity(0.95))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .padding(.top, 2)
            }

            Spacer(minLength: 8)

            Button(action: onButtonTap) {
                Text(buttonText)
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(enabled ? buttonTextColor : .white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 40)
                    .background(enabled ? Color.white : Color(hex: 0x64748B))
                    .cornerRadius(12)
            }
            .buttonStyle(.plain)
        }
        .padding(14)
        .frame(maxWidth: .infinity, minHeight: 256, maxHeight: .infinity, alignment: .topLeading)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(cardBgColor)
                .shadow(color: Color.black.opacity(0.12), radius: 5, x: 0, y: 3)
        )
    }
}

/// ScrollView 내부에서도 비유한(non-finite) 프레임 오류 없이 동일 너비·동일 높이 카드를 배치하는 레이아웃
private struct EqualHeightHStackLayout: Layout {
    var spacing: CGFloat = 12

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard !subviews.isEmpty else { return .zero }
        let count = CGFloat(subviews.count)
        let totalSpacing = spacing * max(0, count - 1)
        let childWidth: CGFloat? = {
            guard let w = proposal.width, w.isFinite, w > 0 else { return nil }
            return max(0, (w - totalSpacing) / count)
        }()
        let childProposal = ProposedViewSize(width: childWidth, height: nil)
        let sizes = subviews.map { $0.sizeThatFits(childProposal) }
        let maxHeight = sizes.map(\.height).filter { $0.isFinite && $0 >= 0 }.max() ?? 0
        let totalWidth: CGFloat
        if let w = proposal.width, w.isFinite, w >= 0 {
            totalWidth = w
        } else {
            let sumW = sizes.map(\.width).filter { $0.isFinite && $0 >= 0 }.reduce(0, +)
            totalWidth = sumW + totalSpacing
        }
        return CGSize(width: max(0, totalWidth), height: max(0, maxHeight))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard !subviews.isEmpty, bounds.width.isFinite, bounds.height.isFinite else { return }
        let count = CGFloat(subviews.count)
        let totalSpacing = spacing * max(0, count - 1)
        let itemWidth = max(0, (bounds.width - totalSpacing) / count)
        let itemHeight = max(0, bounds.height)
        let itemProposal = ProposedViewSize(width: itemWidth, height: itemHeight)
        var x = bounds.minX
        for subview in subviews {
            subview.place(at: CGPoint(x: x, y: bounds.minY), anchor: .topLeading, proposal: itemProposal)
            x += itemWidth + spacing
        }
    }
}

// MARK: - 후기 카드 컴포넌트
struct ReviewCardView: View {
    let review: ReviewItem
    let isAdmin: Bool
    let onDelete: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                HStack(spacing: 8) {
                    ZStack {
                        Circle().fill(Color(hex: 0xFEF3C7)).frame(width: 36, height: 36)
                        Text("🐶").font(.system(size: 18))
                    }
                    VStack(alignment: .leading, spacing: 1) {
                        Text(review.authorName)
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(review.petInfo)
                            .font(.system(size: 11))
                            .foregroundColor(.gray)
                    }
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text(String(repeating: "⭐", count: max(1, min(5, review.rating))))
                        .font(.system(size: 10))
                    Text(review.dateText)
                        .font(.system(size: 10))
                        .foregroundColor(.gray)
                }
            }

            HStack {
                Text(review.serviceType)
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(BaldongTheme.accentTealDark)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 3)
                    .background(Color(hex: 0xF0FDFA))
                    .cornerRadius(6)
                Spacer()
                if isAdmin {
                    Button("삭제 (관리자)", action: onDelete)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(BaldongTheme.accentRed)
                }
            }

            if !review.photoDataUri.isEmpty {
                BaldongCloudImageView(uri: review.photoDataUri, contentMode: .fill, cornerRadius: 10)
                    .frame(maxWidth: .infinity)
                    .frame(height: 170)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
            }

            Text(review.content)
                .font(.system(size: 12))
                .foregroundColor(BaldongTheme.textBody)
                .lineSpacing(3)
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 16, padding: 14)
    }
}

// MARK: - 공지사항 / 트림선택 / 요금표 상세 / FAQ / 후기작성 / 전체후기 시트들
struct NoticeDetailSheet: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("📢 발자국동행 공식 운영시간 및 긴급출동 안내")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.accentRedDark)
                        Divider()
                        Text("• 공식 운영시간: 월~일 연중무휴 09:00 ~ 19:00")
                            .font(.subheadline.bold())
                        Text("• 🚨 긴급출동 서비스 역시 운영시간(09:00~19:00) 내에서만 최우선 배차 및 출동이 지원됩니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textBody)
                        Text("• 19:00 이후 심야 시간대에는 안전 관제 및 현장 출동이 불가하오니 이용에 참고 부탁드립니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textBody)
                        Text("• 문의 및 긴급 상담: 010-3786-5394")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentSky)
                    }
                    .baldongCard(borderColor: BaldongTheme.softRedBorder)
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("📢 공지사항")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) { Button("확인") { dismiss() } }
            }
        }
    }
}

struct BookingTrimSelectSheet: View {
    let onSelect: (ServiceTrim) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    Text("보호자님, 원하시는 서비스 유형(트림)을 선택해 주세요.")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                        .frame(maxWidth: .infinity, alignment: .leading)

                    trimCard(
                        emoji: "📅",
                        title: "예약 진료 동행 (35,000원)",
                        desc: "지정 일시 자택 픽업 & 수석 가드 1:1 진료 동행",
                        titleColor: BaldongTheme.accentSky,
                        bg: BaldongTheme.softSkyBg,
                        border: BaldongTheme.accentSky
                    ) { onSelect(.reserved) }

                    trimCard(
                        emoji: "🚗",
                        title: "당일 미예약 이동 (42,000원)",
                        desc: "당일 현장 접수, 인근 추천 병원 동행 및 이동 케어",
                        titleColor: BaldongTheme.accentAmber,
                        bg: BaldongTheme.softAmberBg,
                        border: Color(hex: 0xF59E0B)
                    ) { onSelect(.walkIn) }

                    trimCard(
                        emoji: "🚨",
                        title: "긴급출동 (59,000원 | 09:00~19:00)",
                        desc: "운영시간 내 최우선 케어카 즉시 배차 (※ 19시 이후 심야 출동 불가)",
                        titleColor: BaldongTheme.accentRed,
                        bg: BaldongTheme.softRedBg,
                        border: Color(hex: 0xEF4444)
                    ) { onSelect(.emergency) }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🐾 서비스 트림 선택")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) { Button("취소") { dismiss() } }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func trimCard(
        emoji: String,
        title: String,
        desc: String,
        titleColor: Color,
        bg: Color,
        border: Color,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(emoji).font(.title3)
                    Text(title).font(.subheadline.bold()).foregroundColor(titleColor)
                }
                Text(desc).font(.caption).foregroundColor(BaldongTheme.textBody)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(bg)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(border, lineWidth: 1.5))
        }
        .buttonStyle(.plain)
    }
}

struct PricingDetailSheet: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    // 🚕 공식 거리 측정 기준 배너 (카카오내비 추천 경로 · 다크 차콜 + 카카오 옐로우)
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 6) {
                            Text("🚕 발자국동행 공식 거리 측정 기준")
                                .font(.system(size: 11, weight: .heavy))
                                .foregroundColor(Color(hex: 0xFEE500))
                            Spacer()
                            Text("사전 확정 정찰제")
                                .font(.system(size: 9.5, weight: .heavy))
                                .foregroundColor(Color(hex: 0x191919))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2.5)
                                .background(Color(hex: 0xFEE500))
                                .clipShape(Capsule())
                        }
                        Text("카카오내비 추천 경로 기준")
                            .font(.system(size: 15.5, weight: .heavy))
                            .foregroundColor(.white)
                        Text("예약 시점 카카오모빌리티 실도로 경로로 왕복 거리를 사전 확정하며, 운행 중 교통체증·우회로 인한 추가 거리요금은 0원입니다.")
                            .font(.system(size: 11))
                            .foregroundColor(Color(hex: 0xE2E8F0))
                            .lineSpacing(2)
                        HStack(spacing: 6) {
                            VStack(spacing: 2) {
                                Text("왕복 기본 무료")
                                    .font(.system(size: 9.5))
                                    .foregroundColor(Color(hex: 0xCBD5E1))
                                Text("10.0 km")
                                    .font(.system(size: 12.5, weight: .heavy))
                                    .foregroundColor(Color(hex: 0xFEE500))
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(Color.white.opacity(0.08))
                            .cornerRadius(8)

                            VStack(spacing: 2) {
                                Text("초과 1km당")
                                    .font(.system(size: 9.5))
                                    .foregroundColor(Color(hex: 0xCBD5E1))
                                Text("850원")
                                    .font(.system(size: 12.5, weight: .heavy))
                                    .foregroundColor(Color(hex: 0xFEE500))
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(Color.white.opacity(0.08))
                            .cornerRadius(8)

                            VStack(spacing: 2) {
                                Text("시내 통행료")
                                    .font(.system(size: 9.5))
                                    .foregroundColor(Color(hex: 0xCBD5E1))
                                Text("0원 (회사부담)")
                                    .font(.system(size: 11.5, weight: .heavy))
                                    .foregroundColor(Color(hex: 0x4ADE80))
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(Color.white.opacity(0.08))
                            .cornerRadius(8)
                        }
                    }
                    .padding(13)
                    .background(Color(hex: 0x191919))
                    .cornerRadius(13)
                    .overlay(RoundedRectangle(cornerRadius: 13).stroke(Color(hex: 0xFEE500).opacity(0.7), lineWidth: 1.2))

                    VStack(alignment: .leading, spacing: 6) {
                        Text("⏱️ 병원 진료 대기시간 요금 규정")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.accentAmberDark)
                        Divider()
                        HStack {
                            Text("• 기본 병원 대기:").font(.caption)
                            Spacer()
                            Text("30분 무료 기본 포함 (+0원)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentGreenDark)
                        }
                        HStack {
                            Text("• 30분 초과 요금:").font(.caption)
                            Spacer()
                            Text("10분당 3,000원 / 30분당 8,000원")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentAmber)
                        }
                        Text("※ 병원 도착 후 접수부터 진료/처방 수납 완료 시점까지의 실제 가드 대기시간 기준 (기본 30분 무료 초과분부터 투명하게 정산됩니다).")
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.accentAmberDark)
                    }
                    .padding(12)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))

                    VStack(alignment: .leading, spacing: 8) {
                        Text("🚗 기본 서비스 트림 운임").font(.subheadline.bold())
                        Divider()
                        priceRow("📅 예약 진료 (사전 예약)", "35,000원", BaldongTheme.accentSky)
                        priceRow("🚗 당일 이동 (미예약 이동)", "42,000원", BaldongTheme.accentAmber)
                        priceRow("🚨 긴급출동 (운영시간 내)", "59,000원", BaldongTheme.accentRed)
                        Divider()
                        Text("📏 이동 거리 요금: 왕복 총 10km 무료 (편도 약 5km 이내)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentSky)
                        Text("※ 픽업지→병원→픽업지 왕복 카카오내비 추천경로 기준 사전 확정 · 10km 초과 시 1km당 850원 추가 (운행 중 추가요금·시내 통행료 0원)")
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.textSecondary)
                        Text("🐾 다둥이 동행 추가: 일반 +15,000원/마리 · 긴급 +25,000원/마리").font(.caption)
                        Text("⏱️ 대기시간 패키지: 총 2시간 +20,000원 / 총 3시간 +35,000원 (기본 30분 포함 · 선결제)").font(.caption)
                    }
                    .baldongCard(borderColor: BaldongTheme.softSlateBorder)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("⚖️ 반려동물 몸무게별 구간 추가 요금 규정")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.accentAmberDark)
                        Divider()
                        Text("• 5.0kg 이하: 기본 정찰 요금 포함 (+0원)").font(.caption)
                        Text("• 5.1kg ~ 8.0kg: +3,000원 추가").font(.caption)
                        Text("• 8.1kg ~ 12.0kg: +5,000원 추가").font(.caption)
                        Text("• 12.1kg 이상: +10,000원 추가 (중·대형견 세이프티 가드 배차)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentAmber)
                    }
                    .padding(12)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))

                    VStack(alignment: .leading, spacing: 5) {
                        Text("✨ 전 요금 기본 포함 안심 케어")
                            .font(.subheadline.bold())
                            .foregroundColor(Color(hex: 0x166534))
                        Text("• 1:1 수석 가드 전담 안심 동행 (보호자 부재 케어 가능)").font(.caption)
                        Text("• 부산·양산 유료도로 통행료 100% 회사 부담 (고객 추가금 0원)").font(.caption.bold()).foregroundColor(Color(hex: 0x15803D))
                        Text("• 실시간 안심 바디캠 모니터링 시청").font(.caption)
                        Text("• 수의사 진료 소견 리포트 & 영수증/처방전 사진 전송").font(.caption)
                        Divider()
                        Text("📋 취소·환불 기준: 출동 전 100% 무료 · 출동 후 기본료 30% · 현장도착/노쇼 50% 공제")
                            .font(.caption2)
                            .foregroundColor(Color(hex: 0x166534))
                    }
                    .padding(12)
                    .background(BaldongTheme.softGreenBg)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🏷️ 발자국동행 투명 안심 요금표")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) { Button("확인 닫기") { dismiss() } }
            }
        }
    }

    private func priceRow(_ label: String, _ price: String, _ color: Color) -> some View {
        HStack {
            Text(label).font(.caption.bold()).foregroundColor(color)
            Spacer()
            Text(price).font(.subheadline.bold()).foregroundColor(BaldongTheme.textPrimary)
        }
    }
}

struct FaqGuideSheet: View {
    @Environment(\.dismiss) private var dismiss

    private let faqs: [(String, String)] = [
        ("Q. 발자국동행 운영시간과 긴급출동은 24시간 가능한가요?",
         "아닙니다! 발자국동행의 공식 운영시간은 [연중무휴 09:00 ~ 19:00]입니다. 긴급출동 서비스 역시 운영시간(09:00~19:00) 내에서만 즉시 배차 및 현장 출동이 지원됩니다."),
        ("Q1. 이용 요금은 언제 결제되나요?",
         "예약 접수 시 선택하신 케어 서비스 트림 정찰 요금이 가결제되며, 진료 동행 완료 후 선택 옵션에 맞춰 투명하게 정산됩니다."),
        ("Q2. 실시간 바디캠 라이브 스트리밍은 무료인가요?",
         "네! 발자국동행의 모든 안심 이동 케어 및 진료 동행 서비스에는 아이의 안전을 위한 실시간 바디캠 모니터링이 기본(무료)으로 제공됩니다."),
        ("Q3. 예약 취소·환불 및 통행료 규정이 궁금합니다.",
         "• 취소 기준: 가드 출동 개시 전 100% 무료 환불(포인트·쿠폰 복원) / 출동 개시 후 취소 시 기본료 30% 공제 / 현장 도착 후 취소·15분 이상 노쇼 시 기본료 50% 공제\n• 통행료: 부산·양산 관내 터널·대교 통행료는 전액 발자국동행이 부담합니다. (거가대교·타 시·도 고속도로만 사전 협의)"),
        ("Q4. 보호자가 동승하지 않아도 되나요?",
         "네! 전문 케어 가드가 보호자 대신 아이를 동반하여 진료를 받고 상세 진료 리포트와 영수증/처방전을 전달해 드립니다.")
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("💰 발자국동행 투명 정찰 요금 안내 (부산 전 지역 기준)")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.accentSkyDark)
                        Divider()
                        Text("• 🚨 긴급출동 (운영시간 내): 59,000원").font(.caption.bold()).foregroundColor(BaldongTheme.accentRed)
                        Text("• 🚗 미예약 당일 이동: 42,000원").font(.caption.bold()).foregroundColor(BaldongTheme.accentAmber)
                        Text("• 📅 예약 진료 (예약 O): 35,000원").font(.caption.bold()).foregroundColor(BaldongTheme.accentSky)
                        Text("• 🚕 이동 거리: 왕복 총 10km 무료 (초과 1km당 850원 · 카카오내비 추천경로 사전 확정)").font(.caption).foregroundColor(BaldongTheme.textBody)
                        Text("• 🛣️ 유료도로 통행료: 부산·양산 터널/대교 전액 무료 (회사 부담)").font(.caption.bold()).foregroundColor(Color(hex: 0x15803D))
                        Text("• ⏳ 병원 대기: 기본 30분 무료 (종료 5분 전 푸시 안내 · 초과 10분당 3,000원)").font(.caption).foregroundColor(BaldongTheme.textBody)
                    }
                    .padding(14)
                    .background(BaldongTheme.softSkyBg)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))

                    ForEach(faqs, id: \.0) { q, a in
                        VStack(alignment: .leading, spacing: 6) {
                            Text(q).font(.subheadline.bold()).foregroundColor(BaldongTheme.textPrimary)
                            Text(a).font(.caption).foregroundColor(BaldongTheme.textBody).lineSpacing(3)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .baldongCard()
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("❓ 자주 묻는 질문 & 요금 가이드")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) { Button("확인") { dismiss() } }
            }
        }
    }
}

struct ReviewWriteSheet: View {
    @EnvironmentObject private var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    @State private var rating: Int = 5
    @State private var serviceType: String = "📅 예약 진료 동행"
    @State private var content: String = ""
    @State private var photoDataUri: String = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("만족도 별점").font(.subheadline.bold())
                        HStack(spacing: 8) {
                            ForEach(1...5, id: \.self) { star in
                                Button(action: { rating = star }) {
                                    Text(star <= rating ? "⭐" : "☆")
                                        .font(.title2)
                                }
                            }
                        }

                        Text("이용 서비스").font(.subheadline.bold())
                        Picker("서비스", selection: $serviceType) {
                            Text("📅 예약 진료 동행").tag("📅 예약 진료 동행")
                            Text("🚗 당일 미예약 이동").tag("🚗 당일 미예약 이동")
                            Text("🚨 긴급 출동").tag("🚨 긴급 출동")
                        }
                        .pickerStyle(.segmented)

                        Text("이용 후기 내용").font(.subheadline.bold())
                        TextEditor(text: $content)
                            .frame(minHeight: 120)
                            .padding(6)
                            .background(BaldongTheme.softCardBg)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))

                        HStack {
                            Text("포토 후기 사진 (선택)").font(.subheadline.bold())
                            Spacer()
                            BaldongPhotoPickerButton(
                                title: photoDataUri.isEmpty ? "사진 추가" : "사진 변경",
                                maxDimension: 800,
                                maxCharLength: 100_000,
                                showCameraButton: true,
                                tintColor: BaldongTheme.accentOrange
                            ) { uri in
                                photoDataUri = uri
                            }
                        }
                        if !photoDataUri.isEmpty {
                            ZStack(alignment: .topTrailing) {
                                BaldongCloudImageView(uri: photoDataUri, contentMode: .fill, cornerRadius: 10)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 150)
                                Button {
                                    photoDataUri = ""
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                        .font(.title3)
                                        .foregroundColor(BaldongTheme.accentRed)
                                        .background(Circle().fill(Color.white))
                                }
                                .padding(6)
                            }
                        }

                        Button(action: {
                            let trimmed = content.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !trimmed.isEmpty else { return }
                            store.addReview(
                                authorName: store.profile.ownerName.isEmpty ? "발자국 보호자님" : "\(store.profile.ownerName) 보호자님",
                                petInfo: "\(store.activePet.name) (\(store.activePet.type))",
                                rating: rating,
                                serviceType: serviceType,
                                content: trimmed,
                                photoDataUri: photoDataUri
                            )
                            store.showToast("⭐ 소중한 이용 후기가 등록되었습니다!")
                            dismiss()
                        }) {
                            Text("✍️ 후기 등록하기")
                                .font(.subheadline.bold())
                                .foregroundColor(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 13)
                                .background(content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Color.gray : BaldongTheme.accentSky)
                                .cornerRadius(12)
                        }
                        .disabled(content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                    .baldongCard()
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("✍️ 생생 이용 후기 작성")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) { Button("취소") { dismiss() } }
            }
        }
    }
}

struct AllReviewsSheet: View {
    @EnvironmentObject private var store: BaldongAppStore
    let onOpenWrite: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 12) {
                    ForEach(store.reviews) { review in
                        ReviewCardView(
                            review: review,
                            isAdmin: store.isAdminUser,
                            onDelete: { store.deleteReview(review) }
                        )
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("⭐ 전체 이용 후기 (\(store.reviews.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) { Button("닫기") { dismiss() } }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("✍️ 작성", action: onOpenWrite)
                        .fontWeight(.bold)
                }
            }
        }
    }
}

// MARK: - 동물병원 + 반려동물 발바닥 커스텀 벡터 일러스트 (Android VetHospitalVectorIllustration 1:1)
private struct VetHospitalIllustrationView: View {
    var body: some View {
        Canvas { context, size in
            let w = size.width
            let h = size.height

            // 지붕
            var roofPath = Path()
            roofPath.move(to: CGPoint(x: w * 0.14, y: h * 0.30))
            roofPath.addLine(to: CGPoint(x: w * 0.50, y: h * 0.11))
            roofPath.addLine(to: CGPoint(x: w * 0.86, y: h * 0.30))
            roofPath.closeSubpath()
            context.fill(roofPath, with: .color(Color(hex: 0xCCFBF1)))

            // 병원 본체
            let bodyRect = CGRect(x: w * 0.18, y: h * 0.28, width: w * 0.64, height: h * 0.58)
            context.fill(Path(roundedRect: bodyRect, cornerRadius: w * 0.08), with: .color(.white))

            // 상단 중앙 의료 십자가 배지
            let crossBadge = CGRect(
                x: w * (0.50 - 0.145),
                y: h * (0.45 - 0.145),
                width: w * 0.29,
                height: h * 0.29
            )
            context.fill(Path(ellipseIn: crossBadge), with: .color(Color(hex: 0x0D9488)))
            context.fill(
                Path(roundedRect: CGRect(x: w * 0.465, y: h * 0.365, width: w * 0.07, height: h * 0.17), cornerRadius: 2),
                with: .color(.white)
            )
            context.fill(
                Path(roundedRect: CGRect(x: w * 0.415, y: h * 0.415, width: w * 0.17, height: h * 0.07), cornerRadius: 2),
                with: .color(.white)
            )

            // 좌우 창문
            context.fill(
                Path(roundedRect: CGRect(x: w * 0.24, y: h * 0.64, width: w * 0.12, height: h * 0.12), cornerRadius: 2.5),
                with: .color(Color(hex: 0x99F6E4))
            )
            context.fill(
                Path(roundedRect: CGRect(x: w * 0.64, y: h * 0.64, width: w * 0.12, height: h * 0.12), cornerRadius: 2.5),
                with: .color(Color(hex: 0x99F6E4))
            )

            // 병원 출입문
            context.fill(
                Path(roundedRect: CGRect(x: w * 0.42, y: h * 0.66, width: w * 0.16, height: h * 0.20), cornerRadius: 3),
                with: .color(Color(hex: 0x0F766E))
            )

            // 우하단 반려동물 발바닥 포인트 배지
            let pawBadge = CGRect(
                x: w * (0.80 - 0.14),
                y: h * (0.78 - 0.14),
                width: w * 0.28,
                height: h * 0.28
            )
            context.fill(Path(ellipseIn: pawBadge), with: .color(Color(hex: 0xF59E0B)))

            func drawDot(_ cx: CGFloat, _ cy: CGFloat, _ r: CGFloat) {
                let rect = CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2)
                context.fill(Path(ellipseIn: rect), with: .color(.white))
            }
            drawDot(w * 0.80, h * 0.805, w * 0.048)
            drawDot(w * 0.755, h * 0.75, w * 0.023)
            drawDot(w * 0.80, h * 0.732, w * 0.024)
            drawDot(w * 0.845, h * 0.75, w * 0.023)
        }
    }
}

// MARK: - 🧮 2-2. 홈 화면 10초 예상 요금 계산기 (Android QuickFareEstimatorCard 1:1)
private struct HomeQuickFareEstimatorCard: View {
    @EnvironmentObject private var store: BaldongAppStore

    private struct DistrictCoord: Identifiable, Hashable {
        let id: String
        let label: String
        let lat: Double
        let lng: Double
    }

    private let districts: [DistrictCoord] = [
        DistrictCoord(id: "해운대구", label: "해운대구", lat: 35.1631, lng: 129.1636),
        DistrictCoord(id: "수영구", label: "수영구", lat: 35.1532, lng: 129.1186),
        DistrictCoord(id: "부산진구", label: "부산진구", lat: 35.1629, lng: 129.0531),
        DistrictCoord(id: "동래구", label: "동래구", lat: 35.2048, lng: 129.0837),
        DistrictCoord(id: "남구", label: "남구", lat: 35.1366, lng: 129.0844),
        DistrictCoord(id: "연제구", label: "연제구", lat: 35.1763, lng: 129.0798),
        DistrictCoord(id: "금정구", label: "금정구", lat: 35.2430, lng: 129.0921),
        DistrictCoord(id: "사하구", label: "사하구", lat: 35.1045, lng: 128.9748),
        DistrictCoord(id: "북구", label: "북구", lat: 35.2116, lng: 129.0056),
        DistrictCoord(id: "사상구", label: "사상구", lat: 35.1526, lng: 128.9912),
        DistrictCoord(id: "강서구(명지)", label: "강서구(명지)", lat: 35.0942, lng: 128.9035),
        DistrictCoord(id: "기장군", label: "기장군", lat: 35.2446, lng: 129.2223),
        DistrictCoord(id: "서구", label: "서구", lat: 35.0979, lng: 129.0242),
        DistrictCoord(id: "동구", label: "동구", lat: 35.1293, lng: 129.0454),
        DistrictCoord(id: "중구", label: "중구", lat: 35.1060, lng: 129.0323),
        DistrictCoord(id: "영도구", label: "영도구", lat: 35.0912, lng: 129.0679),
        DistrictCoord(id: "양산시", label: "양산시", lat: 35.3350, lng: 129.0372)
    ]

    @State private var isExpanded: Bool = false
    @State private var selectedOriginKey: String = "해운대구"
    @State private var selectedTrim: ServiceTrim = .reserved
    @State private var selectedWaitingHours: Int = 0
    @State private var selectedHospital: HospitalInfo? = nil
    @State private var showHospitalPicker: Bool = false
    @State private var hospitalQuery: String = ""
    @State private var didInitDefaults: Bool = false
    @State private var realDistanceEstimate: DistanceEstimate? = nil
    @State private var realDistanceKey: String = ""

    private var originCoords: (Double, Double) {
        if selectedOriginKey == "__SAVED__" {
            let addr = store.profile.pickupAddress
            if let matched = districts.first(where: { addr.contains($0.id.replacingOccurrences(of: "(명지)", with: "")) }) {
                return (matched.lat, matched.lng)
            }
            return (35.1576, 129.0591)
        }
        if let found = districts.first(where: { $0.id == selectedOriginKey }) {
            return (found.lat, found.lng)
        }
        return (35.1631, 129.1636)
    }

    private var currentRouteKey: String {
        guard let h = selectedHospital else { return "" }
        return "\(selectedOriginKey)|\(store.profile.pickupAddress)|\(h.id)"
    }

    private var distanceEstimate: DistanceEstimate? {
        guard let h = selectedHospital else { return nil }
        if let real = realDistanceEstimate, realDistanceKey == currentRouteKey {
            return real
        }
        let coords = originCoords
        return HospitalDistanceEngine.estimateRoundTrip(fromLat: coords.0, fromLng: coords.1, toHospital: h)
    }

    private var petWeightKg: Double {
        let cleaned = store.activePet.weight
            .replacingOccurrences(of: "kg", with: "", options: .caseInsensitive)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return Double(cleaned) ?? 4.5
    }

    private var breakdown: PriceBreakdown {
        BookingPricingEngine.calculate(
            trim: selectedTrim,
            petCount: 1,
            waitingPackageHours: selectedWaitingHours,
            petWeightKg: petWeightKg,
            distanceSurcharge: distanceEstimate?.surchargeWon ?? 0,
            couponDiscount: 0,
            requestedPoints: 0,
            availablePoints: 0
        )
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            // 접기/펼치기 헤더 (기본 접힘 상태 — Android 1:1)
            Button(action: {
                withAnimation(.easeInOut(duration: 0.22)) {
                    isExpanded.toggle()
                }
            }) {
                HStack(alignment: .center, spacing: 8) {
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text("10초 예상 요금 계산기")
                                .font(.system(size: 14.5, weight: .heavy))
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text("🚕 카카오내비 기준")
                                .font(.system(size: 9.5, weight: .heavy))
                                .foregroundColor(Color(hex: 0xFEE500))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2.5)
                                .background(Color(hex: 0x191919))
                                .cornerRadius(6)
                        }
                        Text(isExpanded
                             ? "카카오내비 추천경로 기준 왕복 10km 무료 · 초과 1km당 850원"
                             : "카카오내비 기준 출발지·병원별 왕복 거리와 요금을 미리 계산해 보세요")
                            .font(.system(size: 11))
                            .foregroundColor(BaldongTheme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 4)
                    Text(isExpanded ? "접기 ▴" : "계산기 열기 ▾")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(isExpanded ? BaldongTheme.textSecondary : Color(hex: 0x92400E))
                        .padding(.horizontal, 9)
                        .padding(.vertical, 6)
                        .background(isExpanded ? Color(hex: 0xF1F5F9) : Color(hex: 0xFFFBEB))
                        .cornerRadius(8)
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(isExpanded ? Color(hex: 0xCBD5E1) : Color(hex: 0xF59E0B), lineWidth: 1)
                        )
                        .fixedSize()
                }
            }
            .buttonStyle(.plain)

            if isExpanded {
                Divider()

                // 1. 출발 지역 선택
                VStack(alignment: .leading, spacing: 5) {
                    Text("1. 출발 지역")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            if !store.profile.pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                let isSaved = (selectedOriginKey == "__SAVED__")
                                Button(action: { selectedOriginKey = "__SAVED__" }) {
                                    Text("내 기본 주소")
                                        .font(.system(size: 11, weight: .bold))
                                        .foregroundColor(isSaved ? .white : BaldongTheme.textBody)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(isSaved ? BaldongTheme.accentTealDark : Color(hex: 0xF1F5F9))
                                        .cornerRadius(20)
                                        .overlay(RoundedRectangle(cornerRadius: 20).stroke(isSaved ? BaldongTheme.accentTealDark : Color(hex: 0xCBD5E1), lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                            ForEach(districts) { d in
                                let isSelected = (selectedOriginKey == d.id)
                                Button(action: { selectedOriginKey = d.id }) {
                                    Text(d.label)
                                        .font(.system(size: 11, weight: isSelected ? .bold : .medium))
                                        .foregroundColor(isSelected ? .white : BaldongTheme.textSecondary)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(isSelected ? BaldongTheme.accentTealDark : Color(hex: 0xF8FAFC))
                                        .cornerRadius(20)
                                        .overlay(RoundedRectangle(cornerRadius: 20).stroke(isSelected ? BaldongTheme.accentTealDark : Color(hex: 0xE2E8F0), lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                // 2. 방문할 동물병원 선택
                VStack(alignment: .leading, spacing: 5) {
                    Text("2. 방문할 동물병원")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    Button(action: { showHospitalPicker = true }) {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(selectedHospital?.name ?? "제휴 동물병원을 선택해 주세요 (부산·양산 \(store.hospitals.count)곳)")
                                    .font(.system(size: 12.5, weight: selectedHospital != nil ? .bold : .medium))
                                    .foregroundColor(selectedHospital != nil ? BaldongTheme.textPrimary : BaldongTheme.textSecondary)
                                    .lineLimit(1)
                                if let h = selectedHospital {
                                    Text("\(h.region) · \(h.address)")
                                        .font(.system(size: 10.5))
                                        .foregroundColor(BaldongTheme.textSecondary)
                                        .lineLimit(1)
                                }
                            }
                            Spacer(minLength: 6)
                            Text("선택 ›")
                                .font(.system(size: 11.5, weight: .bold))
                                .foregroundColor(BaldongTheme.accentTealDark)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(Color(hex: 0xF8FAFC))
                        .cornerRadius(10)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(selectedHospital != nil ? BaldongTheme.accentTealDark : Color(hex: 0xCBD5E1), lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)
                }

                // 3. 서비스 트림 3종
                HStack(spacing: 6) {
                    trimPill(.reserved, title: "예약 진료", price: "35,000원", color: BaldongTheme.accentTealDark)
                    trimPill(.walkIn, title: "미예약 당일", price: "42,000원", color: BaldongTheme.accentAmber)
                    trimPill(.emergency, title: "긴급출동", price: "59,000원", color: BaldongTheme.accentRed)
                }

                // 3-2. 병원 대기 패키지 옵션 (기본 30분 무료 / 총 2시간 +20,000원 / 총 3시간 +35,000원)
                VStack(alignment: .leading, spacing: 5) {
                    Text("3. 병원 대기 옵션")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textBody)
                    HStack(spacing: 6) {
                        waitingPill(0, title: "기본 30분", price: "무료 포함")
                        waitingPill(2, title: "총 2시간", price: "+20,000원")
                        waitingPill(3, title: "총 3시간", price: "+35,000원")
                    }
                }

                // 4. 실시간 계산 결과 요약
                VStack(alignment: .leading, spacing: 7) {
                    if let est = distanceEstimate, selectedHospital != nil {
                        HStack {
                            Text(String(format: "%@ 왕복 약 %.1fkm (편도 약 %d분)", est.isRealNavi ? "🚕 카카오내비" : "📏 예상", est.roundTripKm, est.estimatedOneWayMinutes))
                                .font(.system(size: 11.5, weight: .heavy))
                                .foregroundColor(est.surchargeWon > 0 ? Color(hex: 0x92400E) : BaldongTheme.accentTealDark)
                            Spacer()
                            Text(est.surchargeWon > 0 ? "거리 +\(BaldongTheme.formatWon(est.surchargeWon)) 확정" : "거리요금 무료")
                                .font(.system(size: 10.5, weight: .heavy))
                                .foregroundColor(est.surchargeWon > 0 ? Color(hex: 0xFEE500) : BaldongTheme.accentTealDark)
                                .padding(.horizontal, est.surchargeWon > 0 ? 7 : 0)
                                .padding(.vertical, est.surchargeWon > 0 ? 2.5 : 0)
                                .background(est.surchargeWon > 0 ? Color(hex: 0x191919) : Color.clear)
                                .clipShape(Capsule())
                        }
                        Text(est.surchargeWon > 0
                             ? String(format: "왕복 10km 무료 초과 %.1fkm × 850원 사전 확정 · 추가금·시내 통행료 0원", est.excessKm)
                             : "왕복 10km 이내 무료 구간 (초과 시 1km당 850원 · 카카오내비 기준 · 통행료 0원)")
                            .font(.system(size: 10))
                            .foregroundColor(est.surchargeWon > 0 ? Color(hex: 0x92400E) : BaldongTheme.accentTealDark)
                    } else {
                        Text("병원을 선택하시면 카카오내비 기준 왕복 거리(10km 무료 · 초과 1km당 850원 · 통행료 0원)까지 정확히 계산됩니다.")
                            .font(.system(size: 11))
                            .foregroundColor(Color(hex: 0x92400E))
                    }

                    Divider()

                    HStack(alignment: .center) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("예상 총 동행 요금")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                            let parts: [String] = [
                                "기본 \(BaldongTheme.formatWon(breakdown.basePrice))",
                                breakdown.waitingPackagePrice > 0 ? "대기 +\(BaldongTheme.formatWon(breakdown.waitingPackagePrice))" : nil,
                                breakdown.weightSurcharge > 0 ? "체중 +\(BaldongTheme.formatWon(breakdown.weightSurcharge))" : nil,
                                breakdown.distanceSurcharge > 0 ? "거리 +\(BaldongTheme.formatWon(breakdown.distanceSurcharge))" : nil
                            ].compactMap { $0 }
                            Text(parts.joined(separator: " · "))
                                .font(.system(size: 10))
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                        Spacer()
                        Text(BaldongTheme.formatWon(breakdown.grossTotal))
                            .font(.system(size: 20, weight: .heavy))
                            .foregroundColor(BaldongTheme.accentTealDark)
                    }

                    Button(action: {
                        if let h = selectedHospital {
                            let districtAddr = selectedOriginKey.contains("양산")
                                ? "경남 \(selectedOriginKey)"
                                : "부산 \(selectedOriginKey)"
                            let resolvedAddr = store.profile.pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                                ? (selectedOriginKey == "__SAVED__" ? "" : districtAddr)
                                : store.profile.pickupAddress
                            let prefill = QuickBookingPrefill(
                                hospitalName: h.name,
                                pickupAddress: resolvedAddr,
                                pickupDetailAddress: store.profile.detailAddress,
                                symptomNote: "",
                                trim: selectedTrim,
                                waitingPackageHours: selectedWaitingHours,
                                bannerMessage: "[\(h.name)] 예상 견적 조건이 자동으로 입력되었습니다!"
                            )
                            store.openBooking(hospital: h, trim: selectedTrim, prefill: prefill)
                        } else {
                            showHospitalPicker = true
                        }
                    }) {
                        Text(selectedHospital != nil ? "이 조건으로 바로 예약하기 ➔" : "동물병원 선택하고 견적 확인하기")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(BaldongTheme.accentTealDark)
                            .cornerRadius(10)
                    }
                    .buttonStyle(.plain)
                }
                .padding(12)
                .background(Color(hex: 0xFFFBEB))
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0xF59E0B), lineWidth: 1.2))
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 16, padding: 14)
        .onAppear {
            guard !didInitDefaults else { return }
            didInitDefaults = true
            if !store.profile.pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                selectedOriginKey = "__SAVED__"
            }
            let preferredHosp = store.lastBookedHospitalName.isEmpty ? store.activePet.hospital : store.lastBookedHospitalName
            if !preferredHosp.isEmpty {
                selectedHospital = store.hospitals.first(where: { $0.name.localizedCaseInsensitiveContains(preferredHosp) })
            }
        }
        .task(id: "\(isExpanded)|\(currentRouteKey)") {
            guard isExpanded, let h = selectedHospital else { return }
            let key = currentRouteKey
            let coords = originCoords
            let addr = selectedOriginKey == "__SAVED__"
                ? store.profile.pickupAddress
                : (selectedOriginKey.contains("양산") ? "경남 \(selectedOriginKey)" : "부산 \(selectedOriginKey)")
            let est = await HospitalDistanceEngine.fetchRealDrivingEstimate(
                pickupAddress: addr,
                pickupLat: coords.0,
                pickupLng: coords.1,
                toHospital: h,
                isExactAddress: selectedOriginKey == "__SAVED__" && !store.profile.pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            )
            guard !Task.isCancelled, currentRouteKey == key else { return }
            realDistanceEstimate = est
            realDistanceKey = key
        }
        .sheet(isPresented: $showHospitalPicker) {
            NavigationStack {
                VStack(spacing: 8) {
                    TextField("병원명 또는 구/동 검색 (예: 해운대, 24시)", text: $hospitalQuery)
                        .textFieldStyle(.roundedBorder)
                        .padding(.horizontal, 14)
                        .padding(.top, 10)

                    let q = hospitalQuery.trimmingCharacters(in: .whitespacesAndNewlines)
                    let filtered = q.isEmpty
                        ? store.hospitals
                        : store.hospitals.filter {
                            $0.name.localizedCaseInsensitiveContains(q) ||
                            $0.region.localizedCaseInsensitiveContains(q) ||
                            $0.address.localizedCaseInsensitiveContains(q)
                        }

                    List(filtered.prefix(80)) { h in
                        Button(action: {
                            selectedHospital = h
                            showHospitalPicker = false
                        }) {
                            VStack(alignment: .leading, spacing: 3) {
                                HStack {
                                    Text(h.name)
                                        .font(.system(size: 13.5, weight: .bold))
                                        .foregroundColor(BaldongTheme.textPrimary)
                                    if h.is24Hour {
                                        Text("24시")
                                            .font(.system(size: 9.5, weight: .bold))
                                            .foregroundColor(BaldongTheme.accentRed)
                                            .padding(.horizontal, 5)
                                            .padding(.vertical, 1.5)
                                            .background(BaldongTheme.softRedBg)
                                            .cornerRadius(4)
                                    }
                                }
                                Text("\(h.region) · \(h.address)")
                                    .font(.system(size: 11))
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                        }
                    }
                    .listStyle(.plain)
                }
                .navigationTitle("방문할 동물병원 선택")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("닫기") { showHospitalPicker = false }
                    }
                }
            }
        }
    }

    private func trimPill(_ trim: ServiceTrim, title: String, price: String, color: Color) -> some View {
        let isSelected = (selectedTrim == trim)
        return Button(action: { selectedTrim = trim }) {
            VStack(spacing: 1) {
                Text(title)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(isSelected ? .white : BaldongTheme.textBody)
                    .lineLimit(1)
                Text(price)
                    .font(.system(size: 10, weight: .heavy))
                    .foregroundColor(isSelected ? Color.white.opacity(0.95) : color)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 7)
            .background(isSelected ? color : Color(hex: 0xF1F5F9))
            .cornerRadius(10)
        }
        .buttonStyle(.plain)
    }

    private func waitingPill(_ hours: Int, title: String, price: String) -> some View {
        let isSelected = (selectedWaitingHours == hours)
        return Button(action: { selectedWaitingHours = hours }) {
            VStack(spacing: 1) {
                Text(title)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(isSelected ? .white : BaldongTheme.textBody)
                    .lineLimit(1)
                Text(price)
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(isSelected ? Color.white.opacity(0.92) : BaldongTheme.accentSky)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 6)
            .background(isSelected ? BaldongTheme.accentSky : Color(hex: 0xF8FAFC))
            .cornerRadius(10)
            .overlay(
                RoundedRectangle(cornerRadius: 10)
                    .stroke(isSelected ? BaldongTheme.accentSky : Color(hex: 0xE2E8F0), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 홈 화면 10초 반려동물 간편 등록 시트 (Android showAddPetModal 1:1)
private struct HomeQuickAddPetSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onSave: (String, String, String, String, String, String) -> Void

    @State private var name: String = ""
    @State private var species: String = "강아지"
    @State private var breed: String = ""
    @State private var gender: String = "남아"
    @State private var weight: String = "4.0"
    @State private var note: String = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("반려동물 구분")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.textSecondary)
                        HStack(spacing: 8) {
                            ForEach(["강아지", "고양이"], id: \.self) { sp in
                                let sel = species == sp
                                Button { species = sp } label: {
                                    Text(sp == "강아지" ? "🐶 강아지" : "🐱 고양이")
                                        .font(.system(size: 14, weight: .bold))
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 12)
                                        .background(sel ? Color(hex: 0x8D6748) : Color.white)
                                        .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                                        .cornerRadius(10)
                                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? Color(hex: 0x8D6748) : Color(hex: 0xD6C7B2), lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 5) {
                        Text("아이 이름 *")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("예: 보리", text: $name)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))
                    }

                    VStack(alignment: .leading, spacing: 5) {
                        Text("품종 (선택)")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("예: 말티즈, 코숏, 푸들", text: $breed)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                    }

                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 5) {
                            Text("성별")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(BaldongTheme.textSecondary)
                            HStack(spacing: 6) {
                                ForEach(["남아", "여아"], id: \.self) { g in
                                    let sel = gender == g
                                    Button { gender = g } label: {
                                        Text(g)
                                            .font(.system(size: 12.5, weight: .bold))
                                            .frame(maxWidth: .infinity)
                                            .padding(.vertical, 10)
                                            .background(sel ? Color(hex: 0x8D6748) : Color.white)
                                            .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                                            .cornerRadius(9)
                                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(sel ? Color(hex: 0x8D6748) : Color(hex: 0xD6C7B2), lineWidth: 1))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                        VStack(alignment: .leading, spacing: 5) {
                            Text("몸무게 (kg)")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(BaldongTheme.textSecondary)
                            TextField("4.0", text: $weight)
                                .keyboardType(.decimalPad)
                                .padding(10)
                                .background(Color.white)
                                .cornerRadius(9)
                                .overlay(RoundedRectangle(cornerRadius: 9).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                        }
                        .frame(width: 110)
                    }

                    VStack(alignment: .leading, spacing: 5) {
                        Text("특이사항 및 주의사항 (선택)")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("예: 슬개골 주의, 낯가림 있음", text: $note)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                    }

                    Button {
                        let trimmedName = name.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !trimmedName.isEmpty else { return }
                        onSave(trimmedName, species, breed, gender, weight, note)
                        dismiss()
                    } label: {
                        Text("등록 완료")
                            .font(.system(size: 15, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Color.gray : Color(hex: 0x8D6748))
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                    .disabled(name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    .padding(.top, 4)
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("우리 아이 등록")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("취소") { dismiss() }
                }
            }
        }
    }
}

