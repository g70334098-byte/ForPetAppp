import SwiftUI
import CoreLocation

/// Android HomeScreenContent의 2단계 예약/가결제 플로우 + 거리/요금 자동 산정 + 한국어 Leaflet 경로 지도 100% 포팅
struct BookingView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    // Step 1 <-> Step 2
    @State private var bookingStep: Int = 1

    // 1. 트림 & 반려동물
    @State private var selectedTrim: ServiceTrim = .reserved
    @State private var selectedPetIds: Set<String> = []
    @State private var species: String = "강아지"
    @State private var petName: String = ""
    @State private var petWeightKg: Double = 4.5
    @State private var selectedPetTags: Set<String> = []

    // 2. 보호자 & 픽업지 + 픽업 좌표(지오코딩/GPS)
    @State private var ownerName: String = ""
    @State private var ownerPhone: String = ""
    @State private var pickupAddress: String = ""
    @State private var detailAddress: String = ""
    @State private var pickupLat: Double = 35.1576
    @State private var pickupLng: Double = 129.0591
    @State private var hasPetInsurance: Bool = false

    // 3. 진료 목적 / 과목 / 수의사 사전 질문
    @State private var selectedPurposes: Set<String> = ["정기 검진"]
    @State private var selectedDepartment: String = "내과/일반진료"
    @State private var symptomNote: String = ""
    @State private var vetQuestion: String = ""

    // 4. 병원 & 날짜/시각 & 대기 패키지
    @State private var selectedHospital: HospitalInfo? = nil
    @State private var bookingDate: Date = Date().addingTimeInterval(3600)
    @State private var waitingHours: Int = 0
    @State private var doorlockGuide: String = ""

    // 5. 포인트 & 위임장 & 결제 수단
    @State private var usePointsInput: Int = 0
    @State private var proxyConsentAgreed: Bool = true
    @State private var vetFeeApprovalLimit: String = "15만원 이하 사전 승인 (초과 시 보호자 통화)"
    @State private var selectedPaymentMethod: String = "💙 토스페이"

    // 모달 상태
    @State private var showHospitalPicker: Bool = false
    @State private var showAddressSearch: Bool = false
    @State private var showExpandedRouteMap: Bool = false
    @State private var errorAlert: String? = nil

    private let geocoder = CLGeocoder()
    private let petCareTagOptions = ["입질 주의", "분리불안", "차 멀미 있음", "낯가림 심함", "노령견/묘", "안아주기 선호"]
    private let purposeOptions = ["정기 검진", "예방접종", "피부/귀 질환", "소화기/구토", "안과/치과", "수술/재진", "응급 처치"]
    private let departmentOptions = ["내과/일반진료", "외과/정형외과", "피부과", "안과", "치과", "영상진단/검진", "응급의학과"]
    private let vetLimitOptions = [
        "10만원 이하 사전 승인 (초과 시 보호자 통화)",
        "15만원 이하 사전 승인 (초과 시 보호자 통화)",
        "30만원 이하 사전 승인 (초과 시 보호자 통화)",
        "금액 무관 진료 전 반드시 보호자 통화 후 진행"
    ]
    private let paymentMethods = ["💚 네이버페이", "💛 카카오페이", "💙 토스페이", "💳 일반 신용/체크카드"]

    private var petCount: Int { max(1, selectedPetIds.count) }

    private var distanceEstimate: DistanceEstimate? {
        guard let h = selectedHospital else { return nil }
        return HospitalDistanceEngine.estimateRoundTrip(
            fromLat: pickupLat,
            fromLng: pickupLng,
            toHospital: h
        )
    }

    private var breakdown: PriceBreakdown {
        BookingPricingEngine.calculate(
            trim: selectedTrim,
            petCount: petCount,
            waitingPackageHours: waitingHours,
            petWeightKg: petWeightKg,
            distanceSurcharge: distanceEstimate?.surchargeWon ?? 0,
            couponDiscount: 0,
            requestedPoints: usePointsInput,
            availablePoints: store.profile.points
        )
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if let banner = store.quickBookingPrefill?.bannerMessage, !banner.isEmpty {
                        Text(banner)
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentAmberDark)
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(BaldongTheme.softAmberBg)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))
                    }

                    if bookingStep == 1 {
                        step1Content
                    } else {
                        step2PaymentContent
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle(bookingStep == 1 ? "🏥 병원 진료 동행 예약 (1/2)" : "💳 최종 확인 및 가결제 (2/2)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    if bookingStep == 2 {
                        Button("← 이전 단계") { withAnimation { bookingStep = 1 } }
                    } else {
                        Button("닫기") { dismiss() }
                    }
                }
            }
            .sheet(isPresented: $showHospitalPicker) {
                HospitalPickerSheet(
                    hospitals: store.hospitals,
                    selectedHospitalName: selectedHospital?.name ?? ""
                ) { picked in
                    selectedHospital = picked
                }
            }
            .sheet(isPresented: $showAddressSearch) {
                KakaoAddressSearchSheet { zip, road in
                    pickupAddress = zip.isEmpty ? road : "[\(zip)] \(road)"
                    geocodePickupAddress(road)
                }
            }
            .sheet(isPresented: $showExpandedRouteMap) {
                if let h = selectedHospital {
                    NavigationStack {
                        BaldongLeafletMapView(
                            bookedHospitalName: h.name,
                            homeLat: pickupLat,
                            homeLng: pickupLng,
                            homeAddress: pickupAddress.isEmpty ? "자택 픽업지" : pickupAddress,
                            centerLat: (pickupLat + h.lat) / 2.0,
                            centerLng: (pickupLng + h.lng) / 2.0,
                            zoomLevel: 12,
                            filterMode: .hospitalOnly,
                            showFilterBar: true
                        )
                        .ignoresSafeArea(edges: .bottom)
                        .navigationTitle("🗺️ 픽업지 ➔ \(h.name)")
                        .navigationBarTitleDisplayMode(.inline)
                        .toolbar {
                            ToolbarItem(placement: .navigationBarTrailing) {
                                Button("닫기") { showExpandedRouteMap = false }
                            }
                        }
                    }
                }
            }
            .alert("확인 필요", isPresented: Binding(get: { errorAlert != nil }, set: { if !$0 { errorAlert = nil } })) {
                Button("확인", role: .cancel) {}
            } message: {
                Text(errorAlert ?? "")
            }
            .onAppear(perform: prefillFromStore)
        }
    }

    // MARK: - Step 1: 상세 예약 입력 (Android BookingDialog 1단계 100% 동일)
    private var step1Content: some View {
        VStack(alignment: .leading, spacing: 14) {
            // 1. 서비스 트림
            VStack(alignment: .leading, spacing: 8) {
                Text("1. 케어 서비스 트림 선택").font(.headline)
                Picker("트림", selection: $selectedTrim) {
                    ForEach(ServiceTrim.allCases) { t in
                        Text(t.shortTitle).tag(t)
                    }
                }
                .pickerStyle(.segmented)
                Text("\(selectedTrim.subtitle) · 기본 \(BaldongTheme.formatWon(selectedTrim.basePrice))")
                    .font(.caption)
                    .foregroundColor(selectedTrim == .emergency ? BaldongTheme.accentRed : BaldongTheme.accentSky)
            }
            .baldongCard()

            // 2. 등록된 우리 아이 원터치 다견·다묘 선택
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("2. 우리 아이 선택 (다견·다묘 콤보 가능)").font(.headline)
                    Spacer()
                    Text("\(petCount)마리 선택")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentSky)
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(store.pets) { pet in
                            let chosen = selectedPetIds.contains(pet.id)
                            Button(action: {
                                if chosen && selectedPetIds.count > 1 {
                                    selectedPetIds.remove(pet.id)
                                } else {
                                    selectedPetIds.insert(pet.id)
                                }
                                syncSelectedPetsInfo()
                            }) {
                                HStack(spacing: 4) {
                                    Text(chosen ? "✓" : pet.emoji)
                                    Text("\(pet.name) (\(pet.type.isEmpty ? pet.species : pet.type))")
                                        .font(.caption.bold())
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(chosen ? BaldongTheme.accentSky : Color.white)
                                .foregroundColor(chosen ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(18)
                                .overlay(RoundedRectangle(cornerRadius: 18).stroke(BaldongTheme.accentSky, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                Picker("반려동물 구분", selection: $species) {
                    Text("🐶 강아지").tag("강아지")
                    Text("🐱 고양이").tag("고양이")
                }
                .pickerStyle(.segmented)

                TextField("반려동물 이름 (예: 초코)", text: $petName)
                    .textFieldStyle(.roundedBorder)

                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text("체중: \(String(format: "%.1f", petWeightKg))kg").font(.subheadline)
                        Spacer()
                        Text(BookingPricingEngine.weightSurchargeLabel(for: petWeightKg))
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentAmber)
                    }
                    Slider(value: $petWeightKg, in: 1.0...25.0, step: 0.5)
                        .tint(BaldongTheme.accentSky)
                }

                Text("🐾 아이 성격 & 케어 주의 태그 (가드 맞춤 케어)")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textBody)
                tagWrapGrid(items: petCareTagOptions, selected: $selectedPetTags)
            }
            .baldongCard()

            // 3. 보호자 & 픽업 주소
            VStack(alignment: .leading, spacing: 10) {
                Text("3. 보호자 정보 & 자택 픽업 주소").font(.headline)
                TextField("보호자 실명", text: $ownerName).textFieldStyle(.roundedBorder)
                TextField("연락처 (010-0000-0000)", text: $ownerPhone)
                    .keyboardType(.phonePad)
                    .textFieldStyle(.roundedBorder)

                HStack {
                    Text("📍 자택 도로명 주소").font(.caption.bold()).foregroundColor(BaldongTheme.textBody)
                    Spacer()
                    Button("🔍 우편번호 · 주소 검색") { showAddressSearch = true }
                        .font(.caption.bold())
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }
                TextField("부산광역시 ...", text: $pickupAddress)
                    .textFieldStyle(.roundedBorder)
                    .onSubmit { geocodePickupAddress(pickupAddress) }
                TextField("상세 주소 (동/호수)", text: $detailAddress).textFieldStyle(.roundedBorder)

                Toggle("🐾 펫보험 가입 (진단서/영수증 서류 수령 요청)", isOn: $hasPetInsurance)
                    .font(.caption.bold())
                    .tint(BaldongTheme.accentSky)
            }
            .baldongCard()

            // 4. 목적지 동물병원 (부산·양산 186곳) + 거리/요금 자동 계산 + 한국어 Leaflet 지도 미리보기
            VStack(alignment: .leading, spacing: 10) {
                Text("4. 목적지 동물병원 & 픽업 시각").font(.headline)
                Button(action: { showHospitalPicker = true }) {
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(selectedHospital?.name ?? "눌러서 동물병원 선택하기 (부산·양산 \(store.hospitals.count)곳)")
                                .font(.subheadline.bold())
                                .foregroundColor(selectedHospital == nil ? BaldongTheme.textSecondary : BaldongTheme.textPrimary)
                            if let h = selectedHospital {
                                Text("\(h.region) · \(h.address)")
                                    .font(.caption)
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                        }
                        Spacer()
                        Text("병원 선택 ▾")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentSky)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(Color(hex: 0xE0F2FE))
                            .cornerRadius(6)
                    }
                    .padding(12)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.accentSky, lineWidth: 1))
                }
                .buttonStyle(.plain)

                // ✅ Android 동일: 거리 자동 계산 & 왕복 추가 요금 안내 카드 + 실시간 한국어 지도 미리보기
                if let h = selectedHospital, let dist = distanceEstimate {
                    distanceFarePreviewCard(hospital: h, dist: dist)
                }

                DatePicker("픽업 예약 일시", selection: $bookingDate, displayedComponents: [.date, .hourAndMinute])
                    .environment(\.locale, Locale(identifier: "ko_KR"))

                VStack(alignment: .leading, spacing: 6) {
                    Text("⏱️ 병원 대기시간 안심 패키지").font(.caption.bold())
                    Picker("대기 패키지", selection: $waitingHours) {
                        Text("미선택").tag(0)
                        Text("2시간 (+28,000원)").tag(2)
                        Text("3시간 (+40,000원)").tag(3)
                    }
                    .pickerStyle(.segmented)
                }
            }
            .baldongCard()

            // 5. 진료 목적 / 과목 / 수의사 사전 질문 / 출입 안내
            VStack(alignment: .leading, spacing: 10) {
                Text("5. 진료 목적 & 수의사 1:1 사전 질문함").font(.headline)
                tagWrapGrid(items: purposeOptions, selected: $selectedPurposes)

                HStack {
                    Text("진료 과목:").font(.caption.bold())
                    Spacer()
                    Picker("진료 과목", selection: $selectedDepartment) {
                        ForEach(departmentOptions, id: \.self) { dept in
                            Text(dept).tag(dept)
                        }
                    }
                    .pickerStyle(.menu)
                }

                TextField("증상 및 가드 전달 메모", text: $symptomNote)
                    .textFieldStyle(.roundedBorder)
                TextField("📝 수의사 선생님께 꼭 여쭤봐 주세요 (선택)", text: $vetQuestion)
                    .textFieldStyle(.roundedBorder)
                TextField("🔐 부재 시 자택 출입 안내 (예: 현관 비번·경비실·보호자 직접 인계)", text: $doorlockGuide)
                    .textFieldStyle(.roundedBorder)
            }
            .baldongCard()

            // 6. 보유 포인트 차감 & 예상 금액 미리보기
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("6. 💰 보유 포인트 차감 사용").font(.headline)
                    Spacer()
                    Text("보유: \(BaldongTheme.formatPoints(store.profile.points))")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentAmber)
                }

                HStack(spacing: 8) {
                    Button("미사용") { usePointsInput = 0 }
                        .font(.caption.bold())
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(usePointsInput == 0 ? BaldongTheme.accentSky : BaldongTheme.softSlateBg)
                        .foregroundColor(usePointsInput == 0 ? .white : BaldongTheme.textPrimary)
                        .cornerRadius(8)

                    Button("전액 사용 (\(BaldongTheme.formatPoints(min(store.profile.points, breakdown.grossTotal))))") {
                        usePointsInput = min(store.profile.points, breakdown.grossTotal)
                    }
                    .font(.caption.bold())
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(usePointsInput > 0 ? BaldongTheme.accentAmber : BaldongTheme.softSlateBg)
                    .foregroundColor(usePointsInput > 0 ? .white : BaldongTheme.textPrimary)
                    .cornerRadius(8)
                    .disabled(store.profile.points <= 0)
                }

                Divider()
                priceSummaryRows
            }
            .baldongCard(borderColor: BaldongTheme.accentAmber)

            // 다음 단계 버튼
            Button(action: goToStep2) {
                Text("다음: 최종 확인 및 결제 수단 선택 (\(BaldongTheme.formatWon(breakdown.finalPayableAmount))) ➔")
                    .font(.subheadline.bold())
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 15)
                    .background(BaldongTheme.accentSky)
                    .cornerRadius(14)
            }
        }
    }

    // MARK: - 거리 자동 계산 + 한국어 Leaflet 경로 지도 미리보기 (Android DistanceFarePreviewCard 동일)
    private func distanceFarePreviewCard(hospital: HospitalInfo, dist: DistanceEstimate) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("🛣️ 픽업지 ➔ 병원 예상 거리 & 지도")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.accentSkyDark)
                Spacer()
                Button("🗺️ 크게 보기") { showExpandedRouteMap = true }
                    .font(.caption2.bold())
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(BaldongTheme.accentSky)
                    .foregroundColor(.white)
                    .cornerRadius(6)
            }

            // 한국어 Google 타일 Leaflet 지도 미리보기
            BaldongLeafletMapView(
                bookedHospitalName: hospital.name,
                homeLat: pickupLat,
                homeLng: pickupLng,
                homeAddress: pickupAddress.isEmpty ? "자택 픽업지" : pickupAddress,
                centerLat: (pickupLat + hospital.lat) / 2.0,
                centerLng: (pickupLng + hospital.lng) / 2.0,
                zoomLevel: 12,
                filterMode: .hospitalOnly,
                showFilterBar: false
            )
            .frame(height: 185)
            .cornerRadius(10)
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))

            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("편도 예상: 약 \(String(format: "%.1f", dist.oneWayKm))km")
                        .font(.caption2)
                        .foregroundColor(BaldongTheme.textSecondary)
                    Text("왕복 총 거리: 약 \(String(format: "%.1f", dist.roundTripKm))km")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                }
                Spacer()
                if dist.surchargeWon > 0 {
                    VStack(alignment: .trailing, spacing: 2) {
                        Text("10km 초과 \(String(format: "%.1f", dist.excessKm))km")
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentOrange)
                        Text("+\(BaldongTheme.formatWon(dist.surchargeWon))")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.accentOrange)
                    }
                } else {
                    Text("✅ 왕복 10km 무료 구간")
                        .font(.caption.bold())
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(BaldongTheme.softGreenBg)
                        .foregroundColor(BaldongTheme.accentGreenDark)
                        .cornerRadius(6)
                }
            }
            Text("※ 왕복 10km까지 기본요금 포함 무료, 초과 시 1km당 +400원 정찰제 자동 산정")
                .font(.system(size: 10))
                .foregroundColor(BaldongTheme.textSecondary)
        }
        .padding(11)
        .background(BaldongTheme.softSkyBg)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
    }

    // MARK: - Step 2: 최종 확인 & 위임장 & 간편결제 (Android BookingDialog 2단계 100% 동일)
    private var step2PaymentContent: some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 6) {
                Text("1. 📋 예약 상세 내역 확인").font(.headline)
                Divider()
                summaryRow("서비스 트림", selectedTrim.rawValue)
                summaryRow("반려동물", "\(species == "고양이" ? "🐱" : "🐶") \(petName) (\(petCount)마리 · \(String(format: "%.1f", petWeightKg))kg)")
                summaryRow("목적지 병원", selectedHospital?.name ?? "-")
                if let dist = distanceEstimate {
                    summaryRow("왕복 예상 거리", "약 \(String(format: "%.1f", dist.roundTripKm))km")
                }
                summaryRow("픽업 일시", formattedBookingDate)
                summaryRow("픽업 주소", "\(pickupAddress) \(detailAddress)".trimmingCharacters(in: .whitespaces))
                summaryRow("보호자", "\(ownerName) (\(ownerPhone))")
            }
            .baldongCard()

            VStack(alignment: .leading, spacing: 8) {
                Text("2. 💰 최종 결제 금액 산정").font(.headline)
                Divider()
                priceSummaryRows
            }
            .baldongCard(borderColor: BaldongTheme.accentAmber)

            // 병원 진료비 수납 원칙 & 위임장 동의
            VStack(alignment: .leading, spacing: 8) {
                Text("📋 동물병원 대리 수속 위임장 · 진료비 사전 승인")
                    .font(.subheadline.bold())
                    .foregroundColor(Color(hex: 0x3730A3))
                Text("• 병원 진료비·약제비는 보호자님 직접 수납(병원 계좌이체/카드결제 링크) 원칙이며 가드 사비 대납은 진행하지 않습니다.")
                    .font(.caption)
                    .foregroundColor(BaldongTheme.textBody)
                Picker("진료비 승인 상한", selection: $vetFeeApprovalLimit) {
                    ForEach(vetLimitOptions, id: \.self) { opt in
                        Text(opt).tag(opt)
                    }
                }
                .pickerStyle(.menu)

                Toggle("위임장 및 진료비 수납 원칙에 동의합니다 (필수)", isOn: $proxyConsentAgreed)
                    .font(.caption.bold())
                    .tint(BaldongTheme.accentSky)
            }
            .padding(14)
            .background(Color(hex: 0xEEF2FF))
            .cornerRadius(14)
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color(hex: 0x4338CA), lineWidth: 1))

            // 간편결제 수단 선택
            VStack(alignment: .leading, spacing: 8) {
                Text("3. ⚡ 간편결제 수단 선택 (사전 가승인)").font(.headline)
                ForEach(paymentMethods, id: \.self) { method in
                    let isSel = (selectedPaymentMethod == method)
                    Button(action: { selectedPaymentMethod = method }) {
                        HStack {
                            Text(method).font(.subheadline.bold())
                            Spacer()
                            Image(systemName: isSel ? "checkmark.circle.fill" : "circle")
                                .foregroundColor(isSel ? BaldongTheme.accentSky : .gray)
                        }
                        .padding(11)
                        .background(isSel ? BaldongTheme.softSkyBg : BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(isSel ? BaldongTheme.accentSky : BaldongTheme.softSlateBorder, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
            }
            .baldongCard()

            // 무료 취소 정책 안내
            VStack(alignment: .leading, spacing: 4) {
                Text("🛡️ 안심 가결제 & 100% 무료 취소 정책")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.accentGreenDark)
                Text("• 가드 배차 수락 전까지 언제든 100% 무료 취소가 가능하며, 차감된 포인트도 즉시 전액 환원됩니다.")
                    .font(.caption2)
                    .foregroundColor(BaldongTheme.textBody)
            }
            .padding(12)
            .background(BaldongTheme.softGreenBg)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softGreenBorder, lineWidth: 1))

            Button(action: confirmAndSubmitOrder) {
                Text("🐾 \(BaldongTheme.formatWon(breakdown.finalPayableAmount)) 가결제 및 예약 확정하기")
                    .font(.headline)
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 15)
                    .background(proxyConsentAgreed ? BaldongTheme.accentSky : Color.gray)
                    .cornerRadius(14)
            }
            .disabled(!proxyConsentAgreed)
        }
    }

    private var priceSummaryRows: some View {
        VStack(spacing: 5) {
            summaryRow("기본 운임 (\(selectedTrim.shortTitle))", BaldongTheme.formatWon(breakdown.basePrice))
            if breakdown.multiPetAddOn > 0 {
                summaryRow("다견·다묘 추가 (\(petCount - 1)마리)", "+\(BaldongTheme.formatWon(breakdown.multiPetAddOn))")
            }
            if breakdown.waitingPackagePrice > 0 {
                summaryRow("대기시간 \(waitingHours)시간 패키지", "+\(BaldongTheme.formatWon(breakdown.waitingPackagePrice))")
            }
            if breakdown.weightSurcharge > 0 {
                summaryRow("체중 구간 추가 요금", "+\(BaldongTheme.formatWon(breakdown.weightSurcharge))")
            }
            if breakdown.distanceSurcharge > 0 {
                summaryRow("왕복 10km 초과 거리 할증", "+\(BaldongTheme.formatWon(breakdown.distanceSurcharge))")
            }
            if breakdown.appliedPoints > 0 {
                summaryRow("보유 포인트 차감", "-\(BaldongTheme.formatWon(breakdown.appliedPoints))")
            }
            Divider()
            HStack {
                Text("최종 예상 결제 금액").font(.subheadline.bold())
                Spacer()
                Text(BaldongTheme.formatWon(breakdown.finalPayableAmount))
                    .font(.title3.bold())
                    .foregroundColor(BaldongTheme.accentOrange)
            }
        }
    }

    private func summaryRow(_ k: String, _ v: String) -> some View {
        HStack(alignment: .top) {
            Text(k).font(.caption).foregroundColor(BaldongTheme.textSecondary)
            Spacer()
            Text(v).font(.caption.bold()).foregroundColor(BaldongTheme.textPrimary).multilineTextAlignment(.trailing)
        }
    }

    private func tagWrapGrid(items: [String], selected: Binding<Set<String>>) -> some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 90), spacing: 6)], spacing: 6) {
            ForEach(items, id: \.self) { tag in
                let isSel = selected.wrappedValue.contains(tag)
                Button(action: {
                    if isSel { selected.wrappedValue.remove(tag) } else { selected.wrappedValue.insert(tag) }
                }) {
                    Text(tag)
                        .font(.caption2.bold())
                        .padding(.horizontal, 8)
                        .padding(.vertical, 6)
                        .frame(maxWidth: .infinity)
                        .background(isSel ? BaldongTheme.accentSky : BaldongTheme.softSlateBg)
                        .foregroundColor(isSel ? .white : BaldongTheme.textBody)
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var formattedBookingDate: String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "ko_KR")
        f.dateFormat = "yyyy-MM-dd (E) HH:mm"
        return f.string(from: bookingDate)
    }

    private func geocodePickupAddress(_ raw: String) {
        let cleaned = raw
            .replacingOccurrences(of: #"\[[^\]]+\]"#, with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard cleaned.count >= 4 else { return }
        geocoder.cancelGeocode()
        geocoder.geocodeAddressString(cleaned, in: nil, preferredLocale: Locale(identifier: "ko_KR")) { placemarks, _ in
            if let coord = placemarks?.first?.location?.coordinate, coord.latitude > 30.0 {
                DispatchQueue.main.async {
                    self.pickupLat = coord.latitude
                    self.pickupLng = coord.longitude
                }
            }
        }
    }

    private func prefillFromStore() {
        selectedTrim = store.selectedTrimForBooking
        let active = store.activePet
        selectedPetIds = [active.id]
        species = active.species.isEmpty ? "강아지" : active.species
        petName = active.name
        petWeightKg = active.weightDouble
        ownerName = store.profile.ownerName
        ownerPhone = store.profile.ownerPhone
        pickupAddress = store.profile.pickupAddress
        detailAddress = store.profile.detailAddress
        pickupLat = store.currentUserLat
        pickupLng = store.currentUserLng

        if let h = store.selectedHospitalForBooking {
            selectedHospital = h
        } else if !active.hospital.isEmpty {
            selectedHospital = store.hospitals.first(where: { $0.name == active.hospital })
        }

        if let pre = store.quickBookingPrefill {
            selectedTrim = pre.trim
            if !pre.hospitalName.isEmpty {
                selectedHospital = store.hospitals.first(where: { $0.name == pre.hospitalName }) ?? selectedHospital
            }
            if !pre.pickupAddress.isEmpty { pickupAddress = pre.pickupAddress }
            if !pre.pickupDetailAddress.isEmpty { detailAddress = pre.pickupDetailAddress }
            if !pre.symptomNote.isEmpty { symptomNote = pre.symptomNote }
        }

        if !pickupAddress.isEmpty {
            geocodePickupAddress(pickupAddress)
        }
    }

    private func syncSelectedPetsInfo() {
        let chosenPets = store.pets.filter { selectedPetIds.contains($0.id) }
        if let first = chosenPets.first {
            species = first.species
            petName = chosenPets.map { $0.name }.joined(separator: ", ")
            petWeightKg = chosenPets.map { $0.weightDouble }.max() ?? 4.5
        }
    }

    private func goToStep2() {
        guard selectedHospital != nil else { errorAlert = "목적지 동물병원을 먼저 선택해 주세요."; return }
        guard !petName.trimmingCharacters(in: .whitespaces).isEmpty else { errorAlert = "반려동물 이름을 입력해 주세요."; return }
        guard !ownerName.trimmingCharacters(in: .whitespaces).isEmpty else { errorAlert = "보호자 성함을 입력해 주세요."; return }
        guard !ownerPhone.trimmingCharacters(in: .whitespaces).isEmpty else { errorAlert = "보호자 연락처를 입력해 주세요."; return }
        guard !pickupAddress.trimmingCharacters(in: .whitespaces).isEmpty else { errorAlert = "자택 픽업 주소를 입력해 주세요."; return }
        withAnimation { bookingStep = 2 }
    }

    private func confirmAndSubmitOrder() {
        guard let hospital = selectedHospital else { return }
        let orderId = BookingItem.generateOrderId()
        let fullAddr = "\(pickupAddress) \(detailAddress)".trimmingCharacters(in: .whitespacesAndNewlines)

        var noteParts: [String] = []
        if !selectedPurposes.isEmpty { noteParts.append("[목적: \(selectedPurposes.sorted().joined(separator: ", "))]") }
        noteParts.append("[과목: \(selectedDepartment)]")
        if hasPetInsurance { noteParts.append("[펫보험 서류 요청]") }
        if !doorlockGuide.isEmpty { noteParts.append("[출입: \(doorlockGuide)]") }
        if !symptomNote.isEmpty { noteParts.append(symptomNote) }
        noteParts.append("[결제: \(selectedPaymentMethod)]")
        if breakdown.appliedPoints > 0 { noteParts.append("[포인트 \(BaldongTheme.formatPoints(breakdown.appliedPoints)) 사용]") }

        let newOrder = BookingItem(
            id: orderId,
            userId: store.profile.userId,
            userEmail: store.profile.userEmail,
            serviceTrim: selectedTrim.rawValue,
            serviceType: selectedTrim == .emergency ? "긴급 응급 동행" : "병원 진료 동행",
            species: species,
            petName: petName.trimmingCharacters(in: .whitespaces),
            ownerName: ownerName.trimmingCharacters(in: .whitespaces),
            ownerPhone: ownerPhone.trimmingCharacters(in: .whitespaces),
            pickupAddress: fullAddr,
            hospitalName: hospital.name,
            time: formattedBookingDate,
            status: "예약 확정 (배차 대기)",
            dispatchStatus: "배차 대기",
            assignedGuardName: "",
            vehicleInfo: "발동 케어카 (펫전용차)",
            symptomNote: noteParts.joined(separator: " "),
            estimatedPrice: "\(BaldongTheme.formatWon(breakdown.finalPayableAmount)) (가결제)",
            waitingPackageHours: waitingHours,
            isCompleted: false,
            usedPoints: breakdown.appliedPoints,
            selectedPetList: petName,
            petTags: selectedPetTags.sorted().joined(separator: ", "),
            vetQuestions: vetQuestion.trimmingCharacters(in: .whitespaces),
            trackingToken: "TRK_\(orderId.filter { $0.isLetter || $0.isNumber })_BALDONG",
            estimatedRoundTripKm: distanceEstimate?.roundTripKm ?? 0.0,
            distanceSurcharge: breakdown.distanceSurcharge,
            proxyConsentAgreed: proxyConsentAgreed,
            vetFeeApprovalLimit: vetFeeApprovalLimit
        )

        store.profile.ownerName = ownerName.trimmingCharacters(in: .whitespaces)
        store.profile.ownerPhone = ownerPhone.trimmingCharacters(in: .whitespaces)
        store.profile.pickupAddress = pickupAddress.trimmingCharacters(in: .whitespaces)
        store.profile.detailAddress = detailAddress.trimmingCharacters(in: .whitespaces)
        store.saveProfile(syncCloud: true)
        store.quickBookingPrefill = nil

        store.submitOrder(newOrder, usedPoints: breakdown.appliedPoints) { synced in
            store.selectedTab = .orders
            store.showToast(
                synced
                    ? "✅ 예약 확정 완료! 안드로이드·가드·관제실(gate96)에 실시간 전송되었습니다."
                    : "✅ 예약 접수 완료! 실시간 지도에서 위치를 확인하실 수 있습니다."
            )
            dismiss()
        }
    }
}
