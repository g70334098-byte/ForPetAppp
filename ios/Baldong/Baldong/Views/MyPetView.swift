import SwiftUI

// MARK: - 탭 2: 내 반려동물 상세 & 건강 케어 허브 (Android MyPetDetailScreen 100% 동일)
struct MyPetView: View {
    @EnvironmentObject var store: BaldongAppStore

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

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                // 1. 다중 반려동물 스위처
                petSwitcherCard

                // 2. 우리 아이 요약 히어로 카드
                petHeroCard

                // 3. 건강 관리 빠른 도구 (투약/예방접종 · 병원비 가계부 · 24시 응급 콜)
                healthCareToolsCard

                // 4. 우리 아이 상세 정보 편집 폼 (주 이용 병원 체크 리스트 선택 포함)
                petEditFormCard
            }
            .padding(.horizontal, 14)
            .padding(.top, 10)
            .padding(.bottom, 26)
        }
        .background(BaldongTheme.background)
        .onAppear {
            loadActivePetIntoForm()
        }
        .onChange(of: store.activePetId) { _ in
            loadActivePetIntoForm()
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
                        showBirthDateSheet = false
                    } label: {
                        Text("생년월일 적용하기")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                    .padding(.horizontal, 16)

                    Spacer()
                }
                .navigationTitle("🎂 생년월일 선택")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("닫기") { showBirthDateSheet = false }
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
        .sheet(isPresented: $showEmergencySheet) {
            EmergencyHotlineSheet()
                .environmentObject(store)
        }
        .alert("반려동물 프로필 삭제", isPresented: $showDeleteConfirm) {
            Button("취소", role: .cancel) {}
            Button("삭제", role: .destructive) {
                store.deletePet(id: editingPet.id)
                loadActivePetIntoForm()
                store.showToast("프로필이 삭제되었습니다.")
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

    // MARK: - 1. 다중 반려동물 스위처
    private var petSwitcherCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("🐾 등록된 우리 아이 (\(store.pets.count))")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                Button {
                    showAddPetSheet = true
                } label: {
                    Text("+ 아이 추가")
                        .font(.caption.bold())
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(store.pets) { pet in
                        let isSelected = pet.id == store.activePet.id
                        Button {
                            store.selectActivePet(pet)
                        } label: {
                            HStack(spacing: 5) {
                                Text(pet.emoji)
                                Text(pet.name.isEmpty ? "이름없음" : pet.name)
                                    .font(.caption.bold())
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(isSelected ? BaldongTheme.accentTeal : BaldongTheme.softCardBg)
                            .foregroundColor(isSelected ? .white : BaldongTheme.textPrimary)
                            .cornerRadius(16)
                            .overlay(
                                RoundedRectangle(cornerRadius: 16)
                                    .stroke(isSelected ? BaldongTheme.accentTeal : BaldongTheme.border, lineWidth: 1)
                            )
                        }
                    }
                }
            }
        }
        .baldongCard()
    }

    // MARK: - 2. 아이 요약 히어로 카드
    private var petHeroCard: some View {
        HStack(spacing: 14) {
            ZStack {
                Circle()
                    .fill(BaldongTheme.softOrangeBg)
                    .frame(width: 64, height: 64)
                    .overlay(Circle().stroke(BaldongTheme.accentOrange, lineWidth: 1.5))
                Text(editingPet.emoji)
                    .font(.system(size: 32))
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(editingPet.name.isEmpty ? "우리 아이" : editingPet.name)
                        .font(.title3.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                    Text("\(editingPet.gender) · \(editingPet.neutered ? "중성화 O" : "중성화 X")")
                        .font(.system(size: 11, weight: .bold))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(BaldongTheme.softSkyBg)
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .cornerRadius(8)
                }

                let birth = editingPet.birthDateDisplay
                Text("\(editingPet.type.isEmpty ? editingPet.species : editingPet.type) · \(birth.ageText) · \(editingPet.weight.isEmpty ? "체중 미입력" : "\(editingPet.weight)kg")")
                    .font(.caption)
                    .foregroundColor(BaldongTheme.textSecondary)

                Text(editingPet.hospital.isEmpty ? "🏥 주 이용 병원을 아래에서 선택해 주세요" : "🏥 주 이용 병원: \(editingPet.hospital)")
                    .font(.caption.bold())
                    .foregroundColor(editingPet.hospital.isEmpty ? BaldongTheme.accentOrange : BaldongTheme.accentTealDark)
                    .lineLimit(1)
            }
            Spacer()
        }
        .baldongCard(borderColor: BaldongTheme.accentOrange)
    }

    // MARK: - 3. 건강 케어 유틸 3종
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
    }

    // MARK: - 4. 상세 정보 편집 폼
    private var petEditFormCard: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("📝 우리 아이 상세 프로필")
                    .font(.headline)
                    .foregroundColor(BaldongTheme.textPrimary)
                Spacer()
                if store.pets.count > 1 {
                    Button {
                        showDeleteConfirm = true
                    } label: {
                        Text("삭제")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentRed)
                    }
                }
            }

            // 종 선택 (강아지 / 고양이)
            VStack(alignment: .leading, spacing: 6) {
                Text("반려동물 종류")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textSecondary)
                HStack(spacing: 10) {
                    ForEach(["강아지", "고양이"], id: \.self) { sp in
                        let sel = editingPet.species == sp
                        Button {
                            editingPet.species = sp
                        } label: {
                            Text(sp == "강아지" ? "🐶 강아지" : "🐱 고양이")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(sel ? BaldongTheme.accentSky : BaldongTheme.softCardBg)
                                .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(10)
                                .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? BaldongTheme.accentSky : BaldongTheme.border, lineWidth: 1))
                        }
                    }
                }
            }

            formTextField("아이 이름", placeholder: "예: 초코", text: $editingPet.name)
            formTextField("품종", placeholder: "예: 말티즈, 포메라니안, 코리안 숏헤어", text: $editingPet.type)
            formTextField("보호자 성함", placeholder: "예: 홍길동", text: $editingPet.ownerRealName)

            // 성별 & 중성화
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("성별")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    HStack(spacing: 6) {
                        ForEach(["남아", "여아"], id: \.self) { g in
                            let sel = editingPet.gender == g
                            Button {
                                editingPet.gender = g
                            } label: {
                                Text(g)
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 9)
                                    .background(sel ? BaldongTheme.accentTeal : BaldongTheme.softCardBg)
                                    .foregroundColor(sel ? .white : BaldongTheme.textPrimary)
                                    .cornerRadius(8)
                            }
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("중성화 여부")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    HStack(spacing: 6) {
                        Button { editingPet.neutered = true } label: {
                            Text("완료")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 9)
                                .background(editingPet.neutered ? BaldongTheme.accentGreen : BaldongTheme.softCardBg)
                                .foregroundColor(editingPet.neutered ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(8)
                        }
                        Button { editingPet.neutered = false } label: {
                            Text("미완료")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 9)
                                .background(!editingPet.neutered ? BaldongTheme.accentOrange : BaldongTheme.softCardBg)
                                .foregroundColor(!editingPet.neutered ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(8)
                        }
                    }
                }
            }

            // 생년월일 & 몸무게
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("생년월일")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    Button {
                        showBirthDateSheet = true
                    } label: {
                        let birth = editingPet.birthDateDisplay
                        HStack {
                            Text(birth.dateText)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                                .lineLimit(1)
                            Spacer()
                            Image(systemName: "calendar")
                                .foregroundColor(BaldongTheme.accentSky)
                        }
                        .padding(10)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                    }
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("몸무게 (kg)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.textSecondary)
                    TextField("예: 4.5", text: $editingPet.weight)
                        .keyboardType(.decimalPad)
                        .padding(10)
                        .background(BaldongTheme.softCardBg)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                }
                .frame(width: 115)
            }

            // ✅ 주 이용 병원: 직접 입력이 아닌 탭하면 186개 동물병원 리스트 나와서 체크 선택! (사용자 요청 #1 100% 반영)
            VStack(alignment: .leading, spacing: 6) {
                Text("주 이용 동물병원 (터치하여 리스트에서 체크 선택)")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.accentSkyDark)

                Button {
                    showHospitalPicker = true
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: editingPet.hospital.isEmpty ? "building.2" : "checkmark.circle.fill")
                            .foregroundColor(editingPet.hospital.isEmpty ? BaldongTheme.textSecondary : BaldongTheme.accentSky)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(editingPet.hospital.isEmpty ? "동물병원 리스트에서 선택하기" : editingPet.hospital)
                                .font(.subheadline.bold())
                                .foregroundColor(editingPet.hospital.isEmpty ? BaldongTheme.textSecondary : BaldongTheme.textPrimary)
                            Text("부산·양산 186개 동물병원 목록에서 체크 선택")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .padding(12)
                    .background(BaldongTheme.softSkyBg)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.accentSky.opacity(0.6), lineWidth: 1))
                }
            }

            // 특이사항 / 알레르기 / 주의사항
            VStack(alignment: .leading, spacing: 6) {
                Text("특이사항 / 알레르기 / 성격 주의사항")
                    .font(.caption.bold())
                    .foregroundColor(BaldongTheme.textSecondary)
                TextEditor(text: $editingPet.symptoms)
                    .frame(minHeight: 74)
                    .padding(6)
                    .background(BaldongTheme.softCardBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
            }

            // 저장 버튼
            Button {
                store.savePet(editingPet)
                store.showToast("💾 \(editingPet.name.isEmpty ? "우리 아이" : editingPet.name) 정보가 저장되었습니다!")
            } label: {
                Text("💾 우리 아이 정보 저장하기")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background(BaldongTheme.accentTeal)
                    .foregroundColor(.white)
                    .cornerRadius(14)
            }
        }
        .baldongCard()
    }

    private func formTextField(_ label: String, placeholder: String, text: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label)
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textSecondary)
            TextField(placeholder, text: text)
                .padding(10)
                .background(BaldongTheme.softCardBg)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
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

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("분류", selection: $tab) {
                    Text("💊 투약 체크 (\(store.medications.count))").tag(0)
                    Text("💉 예방접종 일정 (\(store.vaccines.count))").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(12)
                .background(BaldongTheme.background)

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
                                    Text(vac.isCompleted ? "완료" : "D-\(vac.dDay)")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 4)
                                        .background(vac.isCompleted ? BaldongTheme.softGreenBg : BaldongTheme.softAmberBg)
                                        .foregroundColor(vac.isCompleted ? BaldongTheme.accentGreenDark : BaldongTheme.accentAmberDark)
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
                                dismiss()
                                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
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
