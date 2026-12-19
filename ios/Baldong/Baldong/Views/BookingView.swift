import SwiftUI

struct BookingView: View {
    @EnvironmentObject private var store: BaldongAppStore

    @State private var petName: String = ""
    @State private var species: String = "🐶 강아지"
    @State private var petCount: Int = 1
    @State private var petWeightKg: Double = 4.5
    @State private var waitingHours: Int = 0
    @State private var ownerName: String = ""
    @State private var ownerPhone: String = ""
    @State private var pickupAddress: String = ""
    @State private var bookingDate: Date = Date().addingTimeInterval(3600)
    @State private var symptomNote: String = ""
    @State private var showHospitalPicker: Bool = false
    @State private var alertMessage: String? = nil

    private var breakdown: PriceBreakdown {
        BookingPricingEngine.calculate(
            trim: store.selectedTrimForBooking,
            petCount: petCount,
            waitingPackageHours: waitingHours,
            petWeightKg: petWeightKg
        )
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    // 1. 서비스 트림 선택
                    VStack(alignment: .leading, spacing: 8) {
                        Text("1. 동행 서비스 트림")
                            .font(.headline)
                        Picker("트림", selection: $store.selectedTrimForBooking) {
                            ForEach(ServiceTrim.allCases) { t in
                                Text(t.shortTitle).tag(t)
                            }
                        }
                        .pickerStyle(.segmented)
                        Text(store.selectedTrimForBooking.subtitle)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .baldongCard()

                    // 2. 목적지 동물병원 선택 (186곳)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("2. 목적지 동물병원")
                            .font(.headline)
                        Button(action: { showHospitalPicker = true }) {
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(store.selectedHospitalForBooking?.name ?? "병원 선택하기 (부산·양산 \(store.hospitals.count)곳)")
                                        .font(.subheadline.bold())
                                        .foregroundColor(store.selectedHospitalForBooking == nil ? BaldongTheme.textSecondary : BaldongTheme.textPrimary)
                                    if let h = store.selectedHospitalForBooking {
                                        Text("\(h.region) · \(h.address)")
                                            .font(.caption)
                                            .foregroundColor(BaldongTheme.textSecondary)
                                    }
                                }
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .foregroundColor(BaldongTheme.accentOrange)
                            }
                            .padding(12)
                            .background(BaldongTheme.softOrangeBg)
                            .cornerRadius(12)
                        }
                        .buttonStyle(.plain)
                    }
                    .baldongCard()

                    // 3. 반려동물 & 체중 / 다견 / 대기 패키지
                    VStack(alignment: .leading, spacing: 10) {
                        Text("3. 반려동물 정보 & 옵션")
                            .font(.headline)

                        Picker("종류", selection: $species) {
                            Text("🐶 강아지").tag("🐶 강아지")
                            Text("🐱 고양이").tag("🐱 고양이")
                        }
                        .pickerStyle(.segmented)

                        TextField("반려동물 이름 (예: 초코)", text: $petName)
                            .textFieldStyle(.roundedBorder)

                        Stepper("동행 마릿수: \(petCount)마리", value: $petCount, in: 1...4)
                            .font(.subheadline)

                        VStack(alignment: .leading, spacing: 4) {
                            HStack {
                                Text("체중: \(String(format: "%.1f", petWeightKg))kg")
                                    .font(.subheadline)
                                Spacer()
                                Text(BookingPricingEngine.weightSurchargeLabel(for: petWeightKg))
                                    .font(.caption.bold())
                                    .foregroundColor(BaldongTheme.accentOrange)
                            }
                            Slider(value: $petWeightKg, in: 1.0...25.0, step: 0.5)
                                .tint(BaldongTheme.accentOrange)
                        }

                        Picker("병원 대기 패키지", selection: $waitingHours) {
                            Text("기본").tag(0)
                            Text("2시간 (+28,000원)").tag(2)
                            Text("3시간 (+40,000원)").tag(3)
                        }
                        .pickerStyle(.segmented)
                    }
                    .baldongCard()

                    // 4. 보호자 & 픽업 주소 / 예약 일시
                    VStack(alignment: .leading, spacing: 10) {
                        Text("4. 보호자 연락처 & 픽업 정보")
                            .font(.headline)

                        TextField("보호자 성함", text: $ownerName)
                            .textFieldStyle(.roundedBorder)
                        TextField("연락처 (예: 010-1234-5678)", text: $ownerPhone)
                            .keyboardType(.phonePad)
                            .textFieldStyle(.roundedBorder)
                        TextField("픽업 주소 (예: 부산 연제구 연산동 ...)", text: $pickupAddress)
                            .textFieldStyle(.roundedBorder)

                        DatePicker("희망 픽업 일시", selection: $bookingDate, displayedComponents: [.date, .hourAndMinute])
                            .environment(\.locale, Locale(identifier: "ko_KR"))

                        TextField("증상 / 주의사항 / 도어락 안내 메모", text: $symptomNote, axis: .vertical)
                            .lineLimit(3...5)
                            .textFieldStyle(.roundedBorder)
                    }
                    .baldongCard()

                    // 5. 실시간 예상 요금 영수증
                    VStack(alignment: .leading, spacing: 8) {
                        Text("💳 예상 동행 요금 (가결제)")
                            .font(.headline)
                        priceRow("기본 요금 (\(store.selectedTrimForBooking.shortTitle))", breakdown.basePrice)
                        if breakdown.multiPetAddOn > 0 {
                            priceRow("다견/다묘 추가 (\(petCount - 1)마리)", breakdown.multiPetAddOn)
                        }
                        if breakdown.weightSurcharge > 0 {
                            priceRow("체중 구간 추가", breakdown.weightSurcharge)
                        }
                        if breakdown.waitingPackagePrice > 0 {
                            priceRow("병원 대기 \(waitingHours)시간 패키지", breakdown.waitingPackagePrice)
                        }
                        Divider()
                        HStack {
                            Text("최종 예상 금액")
                                .font(.headline)
                            Spacer()
                            Text(BaldongTheme.formatWon(breakdown.finalPayableAmount))
                                .font(.title3.bold())
                                .foregroundColor(BaldongTheme.accentOrange)
                        }
                        Text("※ 사업자 등록 후 토스페이먼츠 실결제가 연동됩니다. 현재는 테스트/관제 예약 접수 모드로 즉시 등록됩니다.")
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .baldongCard(borderColor: BaldongTheme.accentOrange.opacity(0.5))

                    Button(action: submitBooking) {
                        Text("🐾 안심 동행 예약 접수하기 (\(BaldongTheme.formatWon(breakdown.finalPayableAmount)))")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 15)
                            .background(BaldongTheme.accentOrange)
                            .foregroundColor(.white)
                            .cornerRadius(14)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("📅 병원 동행 예약")
            .navigationBarTitleDisplayMode(.inline)
            .onAppear {
                if ownerName.isEmpty { ownerName = store.profile.ownerName }
                if ownerPhone.isEmpty { ownerPhone = store.profile.ownerPhone }
                if pickupAddress.isEmpty { pickupAddress = store.profile.pickupAddress }
                if petName.isEmpty { petName = store.profile.petName }
            }
            .sheet(isPresented: $showHospitalPicker) {
                HospitalPickerSheet(hospitals: store.hospitals) { picked in
                    store.selectedHospitalForBooking = picked
                    showHospitalPicker = false
                }
            }
            .alert("예약 안내", isPresented: Binding(get: { alertMessage != nil }, set: { if !$0 { alertMessage = nil } })) {
                Button("확인") { alertMessage = nil }
            } message: {
                Text(alertMessage ?? "")
            }
        }
    }

    private func priceRow(_ label: String, _ amount: Int) -> some View {
        HStack {
            Text(label)
                .font(.subheadline)
                .foregroundColor(BaldongTheme.textSecondary)
            Spacer()
            Text(BaldongTheme.formatWon(amount))
                .font(.subheadline.bold())
                .foregroundColor(BaldongTheme.textPrimary)
        }
    }

    private func submitBooking() {
        guard let hospital = store.selectedHospitalForBooking else {
            alertMessage = "목적지 동물병원을 먼저 선택해 주세요."
            return
        }
        let cleanPet = petName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanOwner = ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanAddr = pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanPet.isEmpty, !cleanOwner.isEmpty, cleanAddr.count >= 4 else {
            alertMessage = "반려동물 이름, 보호자 성함, 픽업 주소를 모두 입력해 주세요."
            return
        }

        let df = DateFormatter()
        df.dateFormat = "MM/dd HH:mm"
        df.locale = Locale(identifier: "ko_KR")

        let orderId = BookingItem.generateOrderId()
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        var order = BookingItem(
            id: orderId,
            userEmail: store.profile.userEmail,
            serviceTrim: store.selectedTrimForBooking.rawValue,
            species: species,
            petName: cleanPet,
            ownerName: cleanOwner,
            ownerPhone: ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines),
            pickupAddress: cleanAddr,
            hospitalName: hospital.name,
            time: df.string(from: bookingDate),
            status: "1. 배차 대기 중",
            dispatchStatus: "배차 대기",
            symptomNote: symptomNote.trimmingCharacters(in: .whitespacesAndNewlines),
            estimatedPrice: "\(BaldongTheme.formatWon(breakdown.finalPayableAmount)) (가결제)",
            waitingPackageHours: waitingHours,
            createdAt: now,
            updatedAt: now
        )
        order.trackingToken = order.resolvedTrackingToken

        // 프로필 자동 기억
        store.profile.ownerName = cleanOwner
        store.profile.ownerPhone = order.ownerPhone
        store.profile.pickupAddress = cleanAddr
        store.profile.petName = cleanPet
        store.profile.species = species
        store.profile.petWeightKg = petWeightKg
        store.saveProfile()

        store.submitOrder(order) { synced in
            alertMessage = synced
                ? "✅ 예약 [\(orderId)] 이(가) Cloud DB에 실시간 접수되었습니다!\ngate96 관리자 페이지 및 가드 앱에서 즉시 확인됩니다."
                : "✅ 예약 [\(orderId)] 이(가) 로컬에 접수되었습니다.\n(GoogleService-Info.plist 추가 시 Cloud DB·gate96에 자동 실시간 전송됩니다.)"
            store.selectedTab = .orders
        }
    }
}

struct HospitalPickerSheet: View {
    let hospitals: [HospitalInfo]
    let onPick: (HospitalInfo) -> Void
    @State private var query: String = ""
    @Environment(\.dismiss) private var dismiss

    private var filtered: [HospitalInfo] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if q.isEmpty { return hospitals }
        return hospitals.filter {
            $0.name.localizedCaseInsensitiveContains(q)
                || $0.region.localizedCaseInsensitiveContains(q)
                || $0.address.localizedCaseInsensitiveContains(q)
        }
    }

    var body: some View {
        NavigationStack {
            List(filtered) { h in
                Button(action: { onPick(h) }) {
                    VStack(alignment: .leading, spacing: 3) {
                        HStack {
                            Text(h.name)
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Spacer()
                            Text(h.region.replacingOccurrences(of: "부산 ", with: ""))
                                .font(.caption2.bold())
                                .foregroundColor(BaldongTheme.accentSky)
                        }
                        Text(h.address)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                }
            }
            .searchable(text: $query, prompt: "병원명 또는 구/동 검색")
            .navigationTitle("동물병원 선택 (\(filtered.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}
