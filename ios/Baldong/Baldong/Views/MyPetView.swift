import SwiftUI

// MARK: - 탭 2: 내 반려동물 상세 & 건강 케어 허브 (Android MyPetDetailScreen 100% 동일)
struct MyPetView: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.scenePhase) private var scenePhase

    @State private var isTabActive: Bool = false
    @State private var editingPet: PetProfile = PetProfile()
    @State private var showAddPetSheet: Bool = false
    @State private var showHospitalPicker: Bool = false
    @State private var showBirthDateSheet: Bool = false
    @State private var birthDateDraft: Date = Date()
    @State private var showDeleteConfirm: Bool = false

    // 건강 케어 유틸 시트
    @State private var showMedicationSheet: Bool = false
    @State private var showExpenseSheet: Bool = false
    @State private var showEmergencySheet: Bool = false
    @State private var pendingEmergencyHospital: HospitalInfo? = nil
    @State private var shouldOpenEmergencyBooking: Bool = false

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                // 0. 다중 반려동물 프로필 스위처 (Android MyPetDetailScreen Card 1 1:1)
                petSwitcherCard

                // 1. 내 반려동물 상세 프로필 편집 카드 (Android MyPetDetailScreen Card 2 1:1)
                petEditFormCard

                // 2. 건강 관리 빠른 도구 (투약/예방접종 · 병원비 가계부 · 24시 응급 콜)
                healthCareToolsCard
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 28)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(BaldongTheme.background)
        .onAppear {
            isTabActive = (store.selectedTab == .myPet)
            loadActivePetIntoForm()
        }
        .onDisappear {
            isTabActive = false
            autoSavePetIfChanged()
        }
        .onChange(of: store.selectedTab) { newTab in
            let wasActive = isTabActive
            let nowActive = (newTab == .myPet)
            guard wasActive != nowActive else { return }
            isTabActive = nowActive
            if wasActive && !nowActive {
                DispatchQueue.main.async {
                    autoSavePetIfChanged()
                }
            } else if !wasActive && nowActive {
                loadActivePetIntoForm()
            }
        }
        .onChange(of: scenePhase) { newPhase in
            if newPhase != .active {
                autoSavePetIfChanged()
            }
        }
        .onChange(of: store.activePetId) { _ in
            loadActivePetIntoForm()
        }
        .onChange(of: store.pets) { _ in
            if editingPet.id == store.activePet.id {
                if editingPet.name.isEmpty {
                    loadActivePetIntoForm()
                } else if editingPet.photoDataUri.isEmpty && !store.activePet.photoDataUri.isEmpty {
                    editingPet.photoDataUri = store.activePet.photoDataUri
                }
            }
        }
        .sheet(isPresented: $showAddPetSheet) {
            AddPetSheet { name, species in
                let created = store.addPet(name: name, species: species)
                editingPet = created
                store.showToast("🐾 \(name) 프로필이 추가되었습니다!")
            }
        }
        .sheet(isPresented: $showHospitalPicker) {
            HospitalPickerSheet(
                hospitals: store.hospitals,
                selectedHospitalName: editingPet.hospital
            ) { selected in
                editingPet.hospital = selected.name
                store.savePet(editingPet)
                store.showToast("🏥 주 이용 병원: \(selected.name) 선택 완료")
            }
        }
        .sheet(isPresented: $showBirthDateSheet) {
            NavigationStack {
                ScrollView {
                    VStack(spacing: 16) {
                        DatePicker(
                            "생년월일 선택",
                            selection: $birthDateDraft,
                            in: ...Date(),
                            displayedComponents: .date
                        )
                        .datePickerStyle(.graphical)
                        .environment(\.locale, Locale(identifier: "ko_KR"))
                        .padding()

                        Button {
                            editingPet.birthMillis = Int64(birthDateDraft.timeIntervalSince1970 * 1000)
                            store.savePet(editingPet)
                            store.showToast("🎂 생년월일이 저장되었습니다.")
                            showBirthDateSheet = false
                        } label: {
                            Text("확인")
                                .font(.headline)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(12)
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 20)
                    }
                }
                .navigationTitle("🎂 생년월일 선택")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("취소") { showBirthDateSheet = false }
                    }
                }
            }
        }
        .sheet(isPresented: $showMedicationSheet) {
            MedicationVaccineSheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $showExpenseSheet) {
            MedicalExpenseSheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $showEmergencySheet, onDismiss: {
            if shouldOpenEmergencyBooking {
                let targetHospital = pendingEmergencyHospital
                shouldOpenEmergencyBooking = false
                pendingEmergencyHospital = nil
                store.openBooking(hospital: targetHospital, trim: .emergency)
            }
        }) {
            EmergencyHotlineSheet { hospital in
                pendingEmergencyHospital = hospital
                shouldOpenEmergencyBooking = true
                showEmergencySheet = false
            }
            .environmentObject(store)
        }
        .alert("반려동물 프로필 삭제", isPresented: $showDeleteConfirm) {
            Button("취소", role: .cancel) {}
            Button("삭제", role: .destructive) {
                store.deletePet(id: editingPet.id)
                loadActivePetIntoForm()
                store.showToast("🗑️ 프로필이 삭제되었습니다.")
            }
        } message: {
            Text("[\(editingPet.name)] 프로필을 삭제하시겠습니까?")
        }
    }

    private func loadActivePetIntoForm() {
        editingPet = store.activePet
        if let millis = editingPet.birthMillis {
            birthDateDraft = Date(timeIntervalSince1970: Double(millis) / 1000.0)
        } else {
            birthDateDraft = Date()
        }
    }

    private func autoSavePetIfChanged() {
        guard !store.isShowingDemoPets, !store.pets.isEmpty else { return }
        let trimmedName = editingPet.name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedName.isEmpty, editingPet.id == store.activePet.id, editingPet != store.activePet else { return }
        store.savePet(editingPet)
    }

    // MARK: - Card 1: 내 반려동물 프로필 (N마리) — Android 1:1
    private var petSwitcherCard: some View {
        let displayed = store.displayedPets
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                HStack(spacing: 6) {
                    Text("내 반려동물 프로필 (\(displayed.count)마리)")
                        .font(.system(size: 14, weight: .bold))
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
                HStack(spacing: 8) {
                    if store.pets.count > 1 {
                        Button {
                            showDeleteConfirm = true
                        } label: {
                            Text("삭제")
                                .font(.system(size: 11.5, weight: .bold))
                                .foregroundColor(BaldongTheme.accentRed)
                        }
                    }
                    Button {
                        showAddPetSheet = true
                    } label: {
                        Text("+ 아이 추가")
                            .font(.system(size: 11.5, weight: .bold))
                            .padding(.horizontal, 11)
                            .padding(.vertical, 6)
                            .background(BaldongTheme.accentTealDark)
                            .foregroundColor(.white)
                            .cornerRadius(20)
                    }
                }
            }

            if displayed.isEmpty {
                VStack(alignment: .leading, spacing: 8) {
                    Text("우리 아이를 등록해 주세요")
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text("이름·품종·체중을 한 번만 등록해 두면 병원 동행 예약과 건강 수첩에 자동으로 연동됩니다.")
                        .font(.system(size: 11.5))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                    Button {
                        showAddPetSheet = true
                    } label: {
                        Text("+ 우리 아이 등록하기")
                            .font(.system(size: 12.5, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(BaldongTheme.accentTealDark)
                            .foregroundColor(.white)
                            .cornerRadius(10)
                    }
                    .buttonStyle(.plain)
                }
                .padding(14)
                .background(Color(hex: 0xF0FDFA))
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: 0x99F6E4), lineWidth: 1))
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(displayed) { pet in
                            let isSelected = pet.id == store.activePet.id
                            let photoUri = isSelected ? editingPet.photoDataUri : pet.photoDataUri
                            Button {
                                if pet.id != store.activePet.id {
                                    autoSavePetIfChanged()
                                    store.selectActivePet(pet)
                                }
                            } label: {
                                HStack(spacing: 6) {
                                    if !photoUri.isEmpty {
                                        BaldongCloudImageView(uri: photoUri, contentMode: .fill, cornerRadius: 10)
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
                                    Text(pet.name.isEmpty ? "이름없음" : pet.name)
                                        .font(.system(size: 12, weight: .bold))
                                        .foregroundColor(isSelected ? .white : BaldongTheme.textPrimary)
                                }
                                .padding(.leading, 7)
                                .padding(.trailing, 12)
                                .padding(.vertical, 6)
                                .background(isSelected ? BaldongTheme.accentTealDark : BaldongTheme.softCardBg)
                                .cornerRadius(16)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 16)
                                        .stroke(isSelected ? BaldongTheme.accentTealDark : BaldongTheme.softSlateBorder, lineWidth: 1)
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 16, padding: 14)
    }

    // MARK: - Card 2: 🐾 내 반려동물 상세 프로필 (Android MyPetDetailScreen 1:1)
    private var petEditFormCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                if !editingPet.photoDataUri.isEmpty {
                    BaldongCloudImageView(uri: editingPet.photoDataUri, contentMode: .fill, cornerRadius: 32)
                        .frame(width: 64, height: 64)
                        .clipShape(Circle())
                        .overlay(Circle().stroke(BaldongTheme.accentSky, lineWidth: 2))
                } else {
                    ZStack {
                        Circle()
                            .fill(BaldongTheme.softAmberBg)
                            .frame(width: 64, height: 64)
                        Text(editingPet.emoji)
                            .font(.largeTitle)
                    }
                    .overlay(Circle().stroke(BaldongTheme.warmBrown, lineWidth: 1.5))
                }

                VStack(alignment: .leading, spacing: 5) {
                    Text("🐾 내 반려동물 상세 프로필")
                        .font(.system(size: 15.5, weight: .bold))
                        .foregroundColor(BaldongTheme.textPrimary)
                    HStack(spacing: 6) {
                        BaldongPhotoPickerButton(
                            title: editingPet.photoDataUri.isEmpty ? "프로필 사진 등록" : "사진 변경",
                            maxDimension: 640,
                            maxCharLength: 90_000,
                            showCameraButton: true,
                            tintColor: BaldongTheme.accentSky
                        ) { uri in
                            editingPet.photoDataUri = uri
                            store.savePet(editingPet)
                            store.showToast("📸 반려동물 프로필 사진이 정방향으로 저장되었습니다!")
                        }
                        if !editingPet.photoDataUri.isEmpty {
                            Button("삭제") {
                                editingPet.photoDataUri = ""
                                store.savePet(editingPet)
                                store.showToast("🗑️ 프로필 사진이 삭제되었습니다.")
                            }
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentRed)
                        }
                    }
                }
                Spacer()
            }

            // 반려동물 구분 (FilterChip 2개)
            VStack(alignment: .leading, spacing: 6) {
                Text("반려동물 구분")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(.gray)
                HStack(spacing: 8) {
                    ForEach(["강아지", "고양이"], id: \.self) { sp in
                        let sel = editingPet.species == sp
                        Button {
                            editingPet.species = sp
                            if sp == "강아지" && editingPet.type == "코리안 숏헤어" {
                                editingPet.type = "말티즈"
                            } else if sp == "고양이" && editingPet.type == "말티즈" {
                                editingPet.type = "코리안 숏헤어"
                            }
                        } label: {
                            Text(sp == "강아지" ? "🐶 강아지" : "🐱 고양이")
                                .font(.system(size: 13, weight: .bold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(sel ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
                                .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(10)
                                .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? BaldongTheme.accentSkyDark : BaldongTheme.softSlateBorder, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            formTextField("반려동물 이름", placeholder: "예: 초코", text: $editingPet.name)
            formTextField(
                "품종 (\(editingPet.species) 세부 종류)",
                placeholder: editingPet.species == "강아지" ? "예: 말티즈, 포메라니안" : "예: 코리안 숏헤어, 페르시안",
                text: $editingPet.type
            )

            // 성별 · 중성화 · 동물등록 여부 (Android 1:1)
            VStack(alignment: .leading, spacing: 6) {
                Text(editingPet.species == "강아지" ? "성별 · 중성화 · 동물등록 여부" : "성별 및 중성화 여부")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(.gray)
                HStack(spacing: 8) {
                    Menu {
                        Button("남아") { editingPet.gender = "남아" }
                        Button("여아") { editingPet.gender = "여아" }
                    } label: {
                        HStack {
                            Spacer()
                            Text("\(editingPet.gender) ▼")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(BaldongTheme.textPrimary)
                                .lineLimit(1)
                            Spacer()
                        }
                        .padding(.vertical, 10)
                        .background(Color.white)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                    }
                    .frame(maxWidth: .infinity)

                    Button {
                        editingPet.neutered.toggle()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: editingPet.neutered ? "checkmark.square.fill" : "square")
                                .font(.system(size: 17))
                                .foregroundColor(editingPet.neutered ? BaldongTheme.accentSky : .gray)
                            Text("중성화")
                                .font(.system(size: 12.5, weight: .medium))
                                .foregroundColor(BaldongTheme.textPrimary)
                                .lineLimit(1)
                        }
                        .padding(.horizontal, 4)
                    }
                    .buttonStyle(.plain)

                    if editingPet.species == "강아지" {
                        Button {
                            editingPet.isRegistered.toggle()
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: editingPet.isRegistered ? "checkmark.square.fill" : "square")
                                    .font(.system(size: 17))
                                    .foregroundColor(editingPet.isRegistered ? BaldongTheme.accentSky : .gray)
                                Text("등록여부")
                                    .font(.system(size: 12.5, weight: .medium))
                                    .foregroundColor(BaldongTheme.textPrimary)
                                    .lineLimit(1)
                            }
                            .padding(.horizontal, 4)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            // 생년월일 및 나이 (Android 1:1)
            HStack {
                let birth = editingPet.birthDateDisplay
                VStack(alignment: .leading, spacing: 4) {
                    Text("생년월일 및 나이")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(.gray)
                    Text("\(birth.dateText) (\(birth.ageText))")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(BaldongTheme.textPrimary)
                }
                Spacer()
                Button {
                    showBirthDateSheet = true
                } label: {
                    Text("날짜 선택")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(BaldongTheme.accentSky)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(Color.white)
                        .cornerRadius(8)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.accentSky, lineWidth: 1))
                }
            }

            // 몸무게 (kg)
            VStack(alignment: .leading, spacing: 5) {
                Text("몸무게 (kg)")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(.gray)
                TextField("예: 4.5", text: $editingPet.weight)
                    .font(.system(size: 14))
                    .keyboardType(.decimalPad)
                    .padding(11)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
            }

            // 주 이용 병원 (Android: 탭하면 병원 선택 ▾)
            VStack(alignment: .leading, spacing: 5) {
                Text("주 이용 병원")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(.gray)

                Button {
                    showHospitalPicker = true
                } label: {
                    HStack(spacing: 8) {
                        Text("🏥").font(.system(size: 16))
                        Text(editingPet.hospital.isEmpty ? "눌러서 동물병원을 선택해 주세요" : editingPet.hospital)
                            .font(.system(size: 14, weight: editingPet.hospital.isEmpty ? .regular : .semibold))
                            .foregroundColor(editingPet.hospital.isEmpty ? Color(hex: 0x94A3B8) : BaldongTheme.textPrimary)
                            .lineLimit(1)
                        Spacer()
                        Text("병원 선택 ▾")
                            .font(.system(size: 11.5, weight: .bold))
                            .foregroundColor(BaldongTheme.accentSky)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 5)
                            .background(Color(hex: 0xE0F2FE))
                            .cornerRadius(6)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 13)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(editingPet.hospital.isEmpty ? BaldongTheme.softSlateBorder : BaldongTheme.accentSky, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            // 특이사항 및 기저질환
            VStack(alignment: .leading, spacing: 5) {
                Text("특이사항 및 기저질환")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(.gray)
                TextEditor(text: $editingPet.symptoms)
                    .font(.system(size: 13.5))
                    .scrollContentBackground(.hidden)
                    .frame(minHeight: 74)
                    .padding(6)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
            }

            // 프로필 저장하기 버튼 (Android 1:1)
            Button {
                let trimmed = editingPet.name.trimmingCharacters(in: .whitespacesAndNewlines)
                if trimmed.isEmpty {
                    store.showToast("반려동물 이름을 입력해 주세요.")
                    return
                }
                editingPet.name = trimmed
                store.savePet(editingPet)
                editingPet = store.activePet
                store.showToast("반려동물('\(trimmed)') 프로필이 저장되었습니다!")
            } label: {
                Text("프로필 저장하기")
                    .font(.system(size: 14.5, weight: .bold))
                    .frame(maxWidth: .infinity)
                    .frame(height: 48)
                    .background(BaldongTheme.accentTealDark)
                    .foregroundColor(.white)
                    .cornerRadius(12)
            }
        }
        .baldongCard(borderColor: BaldongTheme.warmBrown, cornerRadius: 16, padding: 16)
    }

    // MARK: - 건강 케어 유틸 3종 (하단 보조 도구)
    private var healthCareToolsCard: some View {
        HStack(spacing: 8) {
            quickCareTile(
                emoji: "💊",
                title: "투약·접종",
                subtitle: "복약 \(store.medications.filter { !$0.isTaken }.count)건",
                tint: BaldongTheme.accentTeal
            ) {
                showMedicationSheet = true
            }

            quickCareTile(
                emoji: "🧾",
                title: "병원비 기록",
                subtitle: BaldongTheme.formatWon(store.expenses.reduce(0) { $0 + $1.amount }),
                tint: BaldongTheme.accentSky
            ) {
                showExpenseSheet = true
            }

            quickCareTile(
                emoji: "🚨",
                title: "24시 응급콜",
                subtitle: "부산 응급병원",
                tint: BaldongTheme.accentRed
            ) {
                showEmergencySheet = true
            }
        }
    }

    private func quickCareTile(emoji: String, title: String, subtitle: String, tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Text(emoji).font(.title3)
                Text(title)
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textPrimary)
                Text(subtitle)
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(tint)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 12)
            .background(BaldongTheme.surface)
            .cornerRadius(14)
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.warmBrown, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private func formTextField(_ label: String, placeholder: String, text: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label)
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(.gray)
            TextField(placeholder, text: text)
                .font(.system(size: 14))
                .padding(11)
                .background(BaldongTheme.softCardBg)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
        }
    }
}

// MARK: - 반려동물 추가 시트
private struct AddPetSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onAdd: (String, String) -> Void

    @State private var name: String = ""
    @State private var species: String = "강아지"

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                HStack(spacing: 10) {
                    ForEach(["강아지", "고양이"], id: \.self) { sp in
                        let sel = species == sp
                        Button { species = sp } label: {
                            Text(sp == "강아지" ? "🐶 강아지" : "🐱 고양이")
                                .font(.headline)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(sel ? BaldongTheme.accentSky : BaldongTheme.surface)
                                .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(12)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(sel ? BaldongTheme.accentSky : BaldongTheme.warmBrown, lineWidth: 1))
                        }
                    }
                }

                TextField("아이 이름을 입력해 주세요 (예: 보리)", text: $name)
                    .padding(12)
                    .background(BaldongTheme.surface)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.warmBrown, lineWidth: 1))

                Button {
                    let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !trimmed.isEmpty else { return }
                    onAdd(trimmed, species)
                    dismiss()
                } label: {
                    Text("🐾 프로필 추가하기")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Color.gray : BaldongTheme.accentTeal)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
                .disabled(name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

                Spacer()
            }
            .padding(16)
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🐾 새 반려동물 등록")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 투약 & 예방접종 관리 시트
struct MedicationVaccineSheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    @State private var tab: Int = 0
    @State private var newMedName: String = ""
    @State private var newMedTime: String = "아침 식후"
    @State private var newMedDosage: String = "1정"
    @State private var reminderStatusText: String = "알림 상태 확인 중..."

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("분류", selection: $tab) {
                    Text("💊 투약 체크 (\(store.medications.count))").tag(0)
                    Text("💉 예방접종 일정 (\(store.vaccines.count))").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 12)
                .padding(.top, 10)
                .padding(.bottom, 6)
                .background(BaldongTheme.background)

                // 🔔 실제 iPhone 로컬 푸시 알림 연동 배너 (CareReminderService)
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("🔔 iPhone 로컬 투약·접종 푸시 알림")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(reminderStatusText)
                            .font(.caption2)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    Spacer()
                    Button {
                        CareReminderService.scheduleTestNotification(petName: store.activePet.name) { ok in
                            if ok {
                                store.syncCareReminders()
                                reminderStatusText = "✅ 알림 허용됨 · 투약/접종 자동 예약 완료"
                                store.showToast("🔔 3초 뒤 아이폰 미리보기 알림이 울립니다!")
                            } else {
                                reminderStatusText = "⚠️ 설정 > 알림에서 발자국동행 알림을 허용해 주세요"
                                store.showToast("⚠️ 알림 권한이 거부되어 있습니다. 아이폰 설정에서 허용해 주세요.")
                            }
                        }
                    } label: {
                        Text("🔔 알림 미리보기")
                            .font(.caption2.bold())
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(8)
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(BaldongTheme.softSkyBg)
                .onAppear {
                    CareReminderService.checkAuthorizationStatus { status in
                        switch status {
                        case .authorized, .provisional, .ephemeral:
                            reminderStatusText = "✅ 알림 허용됨 · 매일 투약 & 접종 D-1/당일 자동 알림"
                            store.syncCareReminders()
                        case .denied:
                            reminderStatusText = "⚠️ 알림 차단됨 · 설정에서 허용 후 미리보기를 눌러주세요"
                        default:
                            reminderStatusText = "버튼을 눌러 투약·접종 푸시 알림을 활성화하세요"
                        }
                    }
                }

                ScrollView {
                    if tab == 0 {
                        VStack(spacing: 12) {
                            // 투약 추가 카드
                            VStack(alignment: .leading, spacing: 8) {
                                Text("+ 새 약 / 영양제 등록")
                                    .font(.caption.bold())
                                    .foregroundColor(BaldongTheme.textPrimary)
                                TextField("약 이름 (예: 심장약, 유산균)", text: $newMedName)
                                    .textFieldStyle(.roundedBorder)
                                HStack(spacing: 8) {
                                    TextField("복용 시간", text: $newMedTime)
                                        .textFieldStyle(.roundedBorder)
                                    TextField("용량", text: $newMedDosage)
                                        .textFieldStyle(.roundedBorder)
                                    Button {
                                        let n = newMedName.trimmingCharacters(in: .whitespacesAndNewlines)
                                        guard !n.isEmpty else { return }
                                        store.addMedication(name: n, time: newMedTime, dosage: newMedDosage, note: "")
                                        newMedName = ""
                                    } label: {
                                        Text("추가")
                                            .font(.caption.bold())
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 8)
                                            .background(BaldongTheme.accentTeal)
                                            .foregroundColor(.white)
                                            .cornerRadius(8)
                                    }
                                }
                            }
                            .baldongCard()

                            if store.medications.isEmpty {
                                Text("등록된 투약 알림이 없습니다.")
                                    .font(.caption)
                                    .foregroundColor(BaldongTheme.textSecondary)
                                    .padding(.top, 24)
                            } else {
                                ForEach(store.medications) { med in
                                    HStack(spacing: 12) {
                                        Button {
                                            store.toggleMedication(med)
                                        } label: {
                                            Image(systemName: med.isTaken ? "checkmark.circle.fill" : "circle")
                                                .font(.title2)
                                                .foregroundColor(med.isTaken ? BaldongTheme.accentGreen : BaldongTheme.border)
                                        }
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(med.name)
                                                .font(.subheadline.bold())
                                                .strikethrough(med.isTaken)
                                                .foregroundColor(BaldongTheme.textPrimary)
                                            Text("\(med.time) · \(med.dosage)")
                                                .font(.caption)
                                                .foregroundColor(BaldongTheme.textSecondary)
                                        }
                                        Spacer()
                                        Button {
                                            store.deleteMedication(id: med.id)
                                        } label: {
                                            Image(systemName: "trash")
                                                .font(.caption)
                                                .foregroundColor(BaldongTheme.accentRed)
                                        }
                                    }
                                    .baldongCard()
                                }
                            }
                        }
                        .padding(14)
                    } else {
                        VStack(spacing: 10) {
                            ForEach(store.vaccines) { vac in
                                HStack(spacing: 12) {
                                    Button {
                                        store.toggleVaccine(vac)
                                    } label: {
                                        Image(systemName: vac.isCompleted ? "checkmark.seal.fill" : "seal")
                                            .font(.title2)
                                            .foregroundColor(vac.isCompleted ? BaldongTheme.accentGreen : BaldongTheme.accentSky)
                                    }
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(vac.vaccineName)
                                            .font(.subheadline.bold())
                                            .foregroundColor(BaldongTheme.textPrimary)
                                        Text("\(vac.targetDate) · \(vac.cycle)")
                                            .font(.caption.bold())
                                            .foregroundColor(BaldongTheme.accentSkyDark)
                                        Text(vac.description)
                                            .font(.caption2)
                                            .foregroundColor(BaldongTheme.textSecondary)
                                    }
                                    Spacer()
                                    Text(vac.dDayBadgeText)
                                        .font(.caption.bold())
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 4)
                                        .background(vac.isCompleted ? BaldongTheme.softGreenBg : (vac.resolvedDDay < 0 ? BaldongTheme.softRedBg : BaldongTheme.softAmberBg))
                                        .foregroundColor(vac.isCompleted ? BaldongTheme.accentGreenDark : (vac.resolvedDDay < 0 ? BaldongTheme.accentRedDark : BaldongTheme.accentAmberDark))
                                        .cornerRadius(8)
                                }
                                .baldongCard()
                            }
                        }
                        .padding(14)
                    }
                }
                .background(BaldongTheme.background)
            }
            .navigationTitle("💊 투약 & 예방접종 관리")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 병원비 가계부 시트
struct MedicalExpenseSheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    @State private var title: String = ""
    @State private var amountText: String = ""
    @State private var hospitalName: String = ""

    private var totalAmount: Int {
        store.expenses.reduce(0) { $0 + $1.amount }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("누적 의료/케어 지출액")
                                .font(.caption.bold())
                                .foregroundColor(.white.opacity(0.9))
                            Text(BaldongTheme.formatWon(totalAmount))
                                .font(.title2.bold())
                                .foregroundColor(.white)
                        }
                        Spacer()
                        Text("🧾 \(store.expenses.count)건")
                            .font(.subheadline.bold())
                            .foregroundColor(.white)
                    }
                    .padding(16)
                    .background(BaldongTheme.accentSky)
                    .cornerRadius(16)

                    VStack(alignment: .leading, spacing: 8) {
                        Text("+ 진료비 / 동행비 지출 기록")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        TextField("항목 (예: 정기검진 + 혈액검사)", text: $title)
                            .textFieldStyle(.roundedBorder)
                        HStack(spacing: 8) {
                            TextField("금액 (원)", text: $amountText)
                                .keyboardType(.numberPad)
                                .textFieldStyle(.roundedBorder)
                            TextField("병원명 (선택)", text: $hospitalName)
                                .textFieldStyle(.roundedBorder)
                        }
                        Button {
                            let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
                            let amt = Int(amountText.filter { $0.isNumber }) ?? 0
                            guard !cleanTitle.isEmpty, amt > 0 else { return }
                            store.addExpense(
                                title: cleanTitle,
                                category: "🏥 병원 진료비",
                                amount: amt,
                                hospitalOrStore: hospitalName.isEmpty ? store.activePet.hospital : hospitalName,
                                note: ""
                            )
                            title = ""
                            amountText = ""
                            hospitalName = ""
                        } label: {
                            Text("기록 추가")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(BaldongTheme.accentTeal)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                    }
                    .baldongCard()

                    if store.expenses.isEmpty {
                        Text("기록된 병원비 지출 내역이 없습니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                            .padding(.top, 20)
                    } else {
                        ForEach(store.expenses) { exp in
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(exp.title)
                                        .font(.subheadline.bold())
                                        .foregroundColor(BaldongTheme.textPrimary)
                                    Text("\(exp.dateText) · \(exp.hospitalOrStore.isEmpty ? "동물병원" : exp.hospitalOrStore)")
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                                Spacer()
                                Text(BaldongTheme.formatWon(exp.amount))
                                    .font(.subheadline.bold())
                                    .foregroundColor(BaldongTheme.accentSkyDark)
                                Button {
                                    store.deleteExpense(id: exp.id)
                                } label: {
                                    Image(systemName: "trash")
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.accentRed)
                                }
                            }
                            .baldongCard()
                        }
                    }
                }
                .padding(14)
            }
            .scrollDismissesKeyboard(.interactively)
            .baldongKeyboardDoneToolbar()
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🧾 병원비 가계부")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 24시 응급 콜 핫라인 시트
struct EmergencyHotlineSheet: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss
    var onRequestEmergencyBooking: ((HospitalInfo?) -> Void)? = nil

    private var emergencyHospitals: [HospitalInfo] {
        store.hospitals.filter { $0.is24Hour }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("🚨 발자국동행 긴급 출동 센터")
                            .font(.headline)
                            .foregroundColor(.white)
                        Text("운영시간(09:00~19:00) 내 긴급 상황 시 최우선 배차로 부산 24시 응급 동물병원까지 안전하게 이송합니다.")
                            .font(.caption)
                            .foregroundColor(.white.opacity(0.92))
                        HStack(spacing: 8) {
                            Button {
                                PhoneDialHelper.dial(AuthSecurityHelper.officialSupportPhone)
                            } label: {
                                Text("📞 긴급 전화 (\(AuthSecurityHelper.officialSupportPhone))")
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(Color.white)
                                    .foregroundColor(BaldongTheme.accentRed)
                                    .cornerRadius(10)
                            }
                            Button {
                                if let onRequestEmergencyBooking = onRequestEmergencyBooking {
                                    onRequestEmergencyBooking(emergencyHospitals.first)
                                } else {
                                    dismiss()
                                    store.openBooking(hospital: emergencyHospitals.first, trim: .emergency)
                                }
                            } label: {
                                Text("🚨 긴급 출동 접수")
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(Color.black.opacity(0.25))
                                    .foregroundColor(.white)
                                    .cornerRadius(10)
                            }
                        }
                    }
                    .padding(16)
                    .background(BaldongTheme.accentRed)
                    .cornerRadius(16)

                    Text("부산·양산 24시 응급 동물병원 (\(emergencyHospitals.count)곳)")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                        .frame(maxWidth: .infinity, alignment: .leading)

                    ForEach(emergencyHospitals) { h in
                        HStack {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(h.name)
                                    .font(.subheadline.bold())
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Text("\(h.region) · \(h.address)")
                                    .font(.caption)
                                    .foregroundColor(BaldongTheme.textSecondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Button {
                                PhoneDialHelper.dial(h.phone)
                            } label: {
                                Text("📞 전화")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .background(BaldongTheme.accentRed)
                                    .foregroundColor(.white)
                                    .cornerRadius(8)
                            }
                        }
                        .baldongCard()
                    }
                }
                .padding(14)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🚨 24시 응급 콜 핫라인")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}
