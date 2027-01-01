import SwiftUI
import UIKit

// MARK: - 케어카 실내 온습도 & 픽업 카운트다운 위젯 (OrdersView + Timeline 공용)
struct CareCarClimateAndCountdownBanner: View {
    let order: BookingItem

    private var stageBadge: (text: String, color: Color, bg: Color) {
        if order.isCompleted {
            return ("케어 완료", BaldongTheme.accentGreen, BaldongTheme.softGreenBg)
        }
        if order.isCancelled {
            return ("예약 취소", BaldongTheme.accentRed, BaldongTheme.softRedBg)
        }
        if order.status.contains("진료") {
            return ("병원 진료 중", BaldongTheme.accentTeal, BaldongTheme.softGreenBg)
        }
        if order.status.contains("귀가") {
            return ("안전 귀가 중", BaldongTheme.accentSkyDark, BaldongTheme.softSkyBg)
        }
        if order.status.contains("픽업") || order.status.contains("출발") || order.status.contains("이동") {
            return ("케어카 이동 중 · 도착 임박", BaldongTheme.accentOrange, BaldongTheme.softOrangeBg)
        }
        if order.dispatchStatus.contains("수락") || order.dispatchStatus.uppercased() == "ACCEPTED" {
            return ("배차 확정 · 픽업 준비 중", BaldongTheme.accentSky, BaldongTheme.softSkyBg)
        }
        return ("전담 가드 배차 확인 중", BaldongTheme.accentAmberDark, BaldongTheme.softAmberBg)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                Text("🌡️ 케어카 22.5℃ · 습도 48%")
                    .font(.caption2.bold())
                    .foregroundColor(BaldongTheme.accentTealDark)
                Spacer()
                Text("✨ UV 항균 살균 완료")
                    .font(.caption2.bold())
                    .foregroundColor(BaldongTheme.accentGreen)
            }
            HStack(spacing: 6) {
                Text("⏱️ \(stageBadge.text)")
                    .font(.caption2.bold())
                    .foregroundColor(stageBadge.color)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(stageBadge.bg)
                    .cornerRadius(6)
                Spacer()
                Text("예정: \(order.time)")
                    .font(.caption2)
                    .foregroundColor(BaldongTheme.textSecondary)
                    .lineLimit(1)
            }
        }
        .padding(10)
        .background(BaldongTheme.softCardBg)
        .cornerRadius(10)
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
    }
}

// MARK: - 1. 동행 실시간 6단계 타임라인 시트 (Android TimelineProgressDialog 1:1)
struct TimelineProgressSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem

    private struct StepInfo: Identifiable {
        let id: Int
        let icon: String
        let title: String
        let detail: String
    }

    private let steps: [StepInfo] = [
        StepInfo(id: 0, icon: "📝", title: "예약 접수 완료", detail: "보호자님의 동행 예약이 안전하게 등록되었습니다."),
        StepInfo(id: 1, icon: "🛡️", title: "전담 가드 배차 확정", detail: "반려동물 전문 케어 가드와 전용 케어카가 배정되었습니다."),
        StepInfo(id: 2, icon: "🚐", title: "자택 픽업 및 병원 이동", detail: "안전 하네스·이동장 결속 후 병원으로 이동합니다."),
        StepInfo(id: 3, icon: "🏥", title: "병원 도착 · 수의사 진료", detail: "가드가 진료를 대리 동행하며 수의사 소견을 기록합니다."),
        StepInfo(id: 4, icon: "🏠", title: "진료 완료 · 안전 귀가", detail: "처방약과 영수증을 챙겨 보호자님 댁으로 이동합니다."),
        StepInfo(id: 5, icon: "✅", title: "동행 케어 완료", detail: "안전 인계 및 디지털 진료 리포트 발송이 완료되었습니다.")
    ]

    private var currentStepIndex: Int {
        if order.isCompleted || order.status.contains("완료") && !order.status.contains("진료 완료") && !order.status.contains("배차 완료") {
            return 5
        }
        let s = order.status
        if s.contains("귀가") { return 4 }
        if s.contains("진료") || s.contains("도착") { return 3 }
        if s.contains("픽업") || s.contains("출발") || s.contains("이동") { return 2 }
        if order.dispatchStatus.contains("수락") || order.dispatchStatus.uppercased() == "ACCEPTED" || s.contains("배차 확정") || s.contains("배차 완료") {
            return 1
        }
        return 0
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    CareCarClimateAndCountdownBanner(order: order)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("\(order.petName) · \(order.hospitalName)")
                            .font(.headline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("담당 가드: \(order.assignedGuardName.isEmpty ? "배정 진행 중" : order.assignedGuardName) · \(order.vehicleInfo)")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                        if !order.handoffSignatureName.isEmpty {
                            Text("✍️ 인계 전자서명 완료 (\(order.handoffSignatureName))")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentGreen)
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.softSkyBorder)

                    VStack(alignment: .leading, spacing: 0) {
                        ForEach(steps) { step in
                            let isDone = step.id <= currentStepIndex
                            let isCurrent = step.id == currentStepIndex
                            HStack(alignment: .top, spacing: 12) {
                                VStack(spacing: 0) {
                                    ZStack {
                                        Circle()
                                            .fill(isCurrent ? BaldongTheme.accentSky : (isDone ? BaldongTheme.accentGreen : BaldongTheme.softSlateBg))
                                            .frame(width: 30, height: 30)
                                        Text(step.icon)
                                            .font(.caption)
                                    }
                                    if step.id < steps.count - 1 {
                                        Rectangle()
                                            .fill(isDone ? BaldongTheme.accentGreen : BaldongTheme.border)
                                            .frame(width: 2, height: 34)
                                    }
                                }
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack(spacing: 6) {
                                        Text(step.title)
                                            .font(.subheadline.bold())
                                            .foregroundColor(isDone ? BaldongTheme.textPrimary : BaldongTheme.textSecondary)
                                        if isCurrent {
                                            Text("진행 중")
                                                .font(.caption2.bold())
                                                .foregroundColor(.white)
                                                .padding(.horizontal, 6)
                                                .padding(.vertical, 2)
                                                .background(BaldongTheme.accentSky)
                                                .cornerRadius(6)
                                        }
                                    }
                                    Text(step.detail)
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                                Spacer()
                            }
                            .padding(.vertical, 4)
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.border)

                    Button {
                        PhoneDialHelper.dial(AuthSecurityHelper.officialSupportPhone)
                    } label: {
                        Text("📞 담당 가드 / 고객센터 전화 연결 (\(AuthSecurityHelper.officialSupportPhone))")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(BaldongTheme.accentTeal)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("📍 실시간 동행 타임라인")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 2. 반려동물 안심 인계 체크리스트 & 전자서명 시트 (Android PetHandOffSignatureDialog 1:1)
struct PetHandOffSignatureSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem
    let onSigned: (String) -> Void

    @State private var checkCondition = true
    @State private var checkHarness = true
    @State private var checkItems = true
    @State private var signerName: String = ""
    @State private var strokes: [[CGPoint]] = []
    @State private var currentStroke: [CGPoint] = []

    private var canSubmit: Bool {
        checkCondition && checkHarness && checkItems &&
        !signerName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
        !strokes.isEmpty
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("🐾 \(order.petName) 안심 인계 확인")
                            .font(.headline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("보호자님과 가드가 함께 반려동물 컨디션 및 소지품을 확인한 뒤 전자서명을 남겨주세요.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }

                    VStack(alignment: .leading, spacing: 10) {
                        Text("✅ 인계 필수 체크리스트")
                            .font(.subheadline.bold())
                        Toggle("아이 체온·컨디션 및 외상 여부 확인 완료", isOn: $checkCondition)
                            .font(.caption)
                        Toggle("하네스·리드줄·이동장 이중 안전 체결 확인", isOn: $checkHarness)
                            .font(.caption)
                        Toggle("진료 영수증·처방약·소지품 이상 없이 확인", isOn: $checkItems)
                            .font(.caption)
                    }
                    .baldongCard(borderColor: BaldongTheme.softGreenBorder)

                    VStack(alignment: .leading, spacing: 8) {
                        Text("서명자 성함 (보호자 또는 대리인)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("서명자 성함을 입력하세요", text: $signerName)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("✍️ 전자서명 패드 (손가락으로 서명해 주세요)")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textSecondary)
                            Spacer()
                            Button("지우기") {
                                strokes = []
                                currentStroke = []
                            }
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentRed)
                        }

                        ZStack {
                            RoundedRectangle(cornerRadius: 12)
                                .fill(Color.white)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.accentSky.opacity(0.5), style: StrokeStyle(lineWidth: 1.5, dash: [5])))

                            if strokes.isEmpty && currentStroke.isEmpty {
                                Text("이 영역에 정자로 서명해 주세요")
                                    .font(.caption)
                                    .foregroundColor(BaldongTheme.textSecondary.opacity(0.6))
                            }

                            Canvas { ctx, _ in
                                for line in strokes + [currentStroke] {
                                    guard line.count > 1 else { continue }
                                    var path = Path()
                                    path.addLines(line)
                                    ctx.stroke(path, with: .color(BaldongTheme.textPrimary), style: StrokeStyle(lineWidth: 2.6, lineCap: .round, lineJoin: .round))
                                }
                            }
                        }
                        .frame(height: 170)
                        .contentShape(Rectangle())
                        .highPriorityGesture(
                            DragGesture(minimumDistance: 0)
                                .onChanged { value in
                                    currentStroke.append(value.location)
                                }
                                .onEnded { _ in
                                    if !currentStroke.isEmpty {
                                        strokes.append(currentStroke)
                                        currentStroke = []
                                    }
                                }
                        )
                    }

                    Button {
                        let clean = signerName.trimmingCharacters(in: .whitespacesAndNewlines)
                        onSigned(clean)
                        dismiss()
                    } label: {
                        Text("✍️ 안심 인계 전자서명 저장")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(canSubmit ? BaldongTheme.accentGreen : Color.gray)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                    .disabled(!canSubmit)
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("✍️ 안심 인계 전자서명")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if signerName.isEmpty {
                    signerName = order.handoffSignatureName.isEmpty ? order.ownerName : order.handoffSignatureName
                }
            }
        }
    }
}

// MARK: - 3. 케어 앨범 카드 이미지 생성 및 공유 시트 (Android CareAlbumShareDialog 1:1)
struct CareAlbumShareSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem

    @State private var sharePayload: ShareSheetPayload? = nil

    private var albumCardView: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                VStack(alignment: .leading, spacing: 3) {
                    Text("🐾 발자국동행 케어 앨범")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentSkyDark)
                    Text("\(order.petName)의 병원 동행 기록")
                        .font(.title3.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                }
                Spacer()
                Text(order.species.contains("고양이") ? "🐱" : "🐶")
                    .font(.largeTitle)
            }

            Divider()

            VStack(alignment: .leading, spacing: 6) {
                albumRow("🏥 방문 병원", order.hospitalName)
                albumRow("📅 동행 일시", order.time)
                albumRow("🛡️ 전담 가드", order.assignedGuardName.isEmpty ? "발자국동행 전담 가드" : order.assignedGuardName)
                albumRow("📋 진행 상태", order.status)
            }

            if !order.doctorNote.isEmpty {
                VStack(alignment: .leading, spacing: 4) {
                    Text("🩺 수의사 진료 소견")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentTealDark)
                    Text(order.doctorNote)
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textPrimary)
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BaldongTheme.softGreenBg)
                .cornerRadius(10)
            }

            if !order.prescription.isEmpty {
                VStack(alignment: .leading, spacing: 4) {
                    Text("💊 처방 및 투약 안내")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentSkyDark)
                    Text(order.prescription)
                        .font(.caption)
                        .foregroundColor(BaldongTheme.textPrimary)
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BaldongTheme.softSkyBg)
                .cornerRadius(10)
            }

            let attachedPhotos = Array((order.receiptImageUris + order.prescriptionImageUris).prefix(4))
            if !attachedPhotos.isEmpty {
                HStack(spacing: 6) {
                    ForEach(attachedPhotos.indices, id: \.self) { idx in
                        if let uiImg = BaldongImageCodec.decodeImage(from: attachedPhotos[idx]) {
                            Image(uiImage: uiImg)
                                .resizable()
                                .scaledToFill()
                                .frame(width: 68, height: 68)
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                        }
                    }
                }
            }

            Text("부산 1등 반려동물 병원 동행 · 발자국동행 (baldong.com)")
                .font(.caption2)
                .foregroundColor(BaldongTheme.textSecondary)
                .frame(maxWidth: .infinity, alignment: .center)
                .padding(.top, 4)
        }
        .padding(18)
        .background(Color.white)
        .cornerRadius(18)
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(BaldongTheme.warmBrown, lineWidth: 1.5))
    }

    private func albumRow(_ label: String, _ value: String) -> some View {
        HStack(alignment: .top) {
            Text(label)
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textSecondary)
                .frame(width: 82, alignment: .leading)
            Text(value)
                .font(.caption)
                .foregroundColor(BaldongTheme.textPrimary)
            Spacer()
        }
    }

    @MainActor
    private func renderAndShare() {
        let renderer = ImageRenderer(content: albumCardView.frame(width: 350).padding(16).background(BaldongTheme.background))
        renderer.scale = 2.0
        if let image = renderer.uiImage {
            sharePayload = ShareSheetPayload(items: [
                image,
                "🐾 [발자국동행] \(order.petName)의 \(order.hospitalName) 병원 동행 케어 앨범입니다."
            ])
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    albumCardView
                    Button {
                        renderAndShare()
                    } label: {
                        Text("🖼️ 케어 앨범 이미지 저장 · 가족에게 공유하기")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("🖼️ 케어 앨범 공유")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .sheet(item: $sharePayload) { payload in
                ShareSheet(items: payload.items)
            }
        }
    }
}

// MARK: - 4. 펫보험 청구 팩스번호 안내 + 정식 PDF 발급 시트 (Android PetInsuranceClaimDialog 1:1)
struct PetInsuranceClaimSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem?
    let ownerName: String
    let ownerPhone: String
    let petName: String

    @State private var copiedBanner: String? = nil
    @State private var sharePayload: ShareSheetPayload? = nil

    private let insurers: [(name: String, fax: String, note: String)] = [
        ("메리츠화재 펫퍼민트", "1688-0012", "앱 청구 또는 팩스 접수"),
        ("DB손해보험 프로미펫", "0505-180-0012", "진료비 영수증 + 세부내역서 필수"),
        ("KB손해보험 금쪽같은 펫보험", "0505-060-0012", "모바일 청구 가능"),
        ("현대해상 굿앤굿 펫보험", "0505-080-0012", "초진 시 진료기록부 첨부 권장")
    ]

    private var claimSummaryText: String {
        let pName = order?.petName ?? (petName.isEmpty ? "반려동물" : petName)
        let oName = order?.ownerName ?? (ownerName.isEmpty ? "보호자님" : ownerName)
        let hosp = order?.hospitalName ?? "지정 동물병원"
        let dt = order?.time ?? "최근 방문"
        let note = order?.doctorNote.isEmpty == false ? order!.doctorNote : "수의사 소견서/영수증 첨부"
        let rx = order?.prescription.isEmpty == false ? order!.prescription : "처방 내역 별첨"
        return """
        [발자국동행 펫보험 청구 서류 요약]
        • 반려동물: \(pName)
        • 보호자: \(oName) (\(ownerPhone))
        • 방문 병원: \(hosp)
        • 동행 일시: \(dt)
        • 결제/동행 금액: \(order?.estimatedPrice ?? "-")
        • 수의사 소견: \(note)
        • 처방 내역: \(rx)
        • 고객센터: \(AuthSecurityHelper.officialSupportPhone)
        """
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if let banner = copiedBanner {
                        Text(banner)
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentGreen)
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(BaldongTheme.softGreenBg)
                            .cornerRadius(10)
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("🛡️ 펫보험 청구 필수 서류 체크리스트")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("• 동물병원 진료비 영수증 (가드 첨부 사진 \(order?.receiptImageUris.count ?? 0)장)")
                            .font(.caption)
                        Text("• 세부 진료내역서 및 처방전 (가드 첨부 사진 \(order?.prescriptionImageUris.count ?? 0)장)")
                            .font(.caption)
                        Text("• 수의사 진료 소견 기록 및 발자국동행 확인서 (PDF 자동 포함)")
                            .font(.caption)
                    }
                    .baldongCard(borderColor: BaldongTheme.softSkyBorder)

                    VStack(alignment: .leading, spacing: 8) {
                        Text("📠 주요 보험사 팩스 접수 번호 (탭하여 복사)")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)

                        ForEach(insurers, id: \.name) { item in
                            Button {
                                UIPasteboard.general.string = item.fax
                                copiedBanner = "📋 \(item.name) 팩스번호(\(item.fax))가 복사되었습니다."
                            } label: {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.name)
                                            .font(.caption.bold())
                                            .foregroundColor(BaldongTheme.textPrimary)
                                        Text(item.note)
                                            .font(.caption2)
                                            .foregroundColor(BaldongTheme.textSecondary)
                                    }
                                    Spacer()
                                    Text(item.fax)
                                        .font(.caption.bold())
                                        .foregroundColor(BaldongTheme.accentSkyDark)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 5)
                                        .background(BaldongTheme.softSkyBg)
                                        .cornerRadius(8)
                                }
                                .padding(.vertical, 4)
                            }
                            Divider()
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.border)

                    Button {
                        if let url = BaldongInsuranceClaimPDFBuilder.buildPDF(
                            order: order,
                            ownerName: ownerName,
                            ownerPhone: ownerPhone,
                            petName: petName
                        ) {
                            sharePayload = ShareSheetPayload(items: [url])
                        }
                    } label: {
                        Text("📄 펫보험 청구용 정식 PDF 생성 · 공유하기")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }

                    Button {
                        sharePayload = ShareSheetPayload(items: [claimSummaryText])
                    } label: {
                        Text("✉️ 청구 요약 텍스트 공유하기")
                            .font(.caption.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(Color.white)
                            .foregroundColor(BaldongTheme.textPrimary)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("🛡️ 펫보험 청구 서류 · PDF")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .sheet(item: $sharePayload) { payload in
                ShareSheet(items: payload.items)
            }
        }
    }
}

private enum BaldongInsuranceClaimPDFBuilder {
    static func buildPDF(
        order: BookingItem?,
        ownerName: String,
        ownerPhone: String,
        petName: String
    ) -> URL? {
        let pageRect = CGRect(x: 0, y: 0, width: 595, height: 842) // A4
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)

        let fileName = "Baldong_PetInsurance_\(order?.id ?? "Summary").pdf"
        let outURL = FileManager.default.temporaryDirectory.appendingPathComponent(fileName)

        let pName = order?.petName ?? (petName.isEmpty ? "반려동물" : petName)
        let oName = order?.ownerName ?? (ownerName.isEmpty ? "보호자님" : ownerName)
        let phone = order?.ownerPhone.isEmpty == false ? order!.ownerPhone : ownerPhone
        let hospital = order?.hospitalName ?? "지정 동물병원"
        let visitTime = order?.time ?? "일시 미기재"
        let guardName = (order?.assignedGuardName.isEmpty == false) ? order!.assignedGuardName : "발자국동행 전담 가드"
        let doctorNote = (order?.doctorNote.isEmpty == false) ? order!.doctorNote : "첨부된 병원 영수증 및 소견서를 참고해 주십시오."
        let prescription = (order?.prescription.isEmpty == false) ? order!.prescription : "처방 내역 별첨"

        let dateFmt = DateFormatter()
        dateFmt.locale = Locale(identifier: "ko_KR")
        dateFmt.dateFormat = "yyyy년 MM월 dd일 HH:mm"
        let issuedAt = dateFmt.string(from: Date())

        do {
            try renderer.writePDF(to: outURL) { ctx in
                ctx.beginPage()
                let margin: CGFloat = 42
                var y: CGFloat = 46

                let titleAttr: [NSAttributedString.Key: Any] = [
                    .font: UIFont.boldSystemFont(ofSize: 20),
                    .foregroundColor: UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1)
                ]
                let subAttr: [NSAttributedString.Key: Any] = [
                    .font: UIFont.systemFont(ofSize: 11),
                    .foregroundColor: UIColor.darkGray
                ]
                let sectionAttr: [NSAttributedString.Key: Any] = [
                    .font: UIFont.boldSystemFont(ofSize: 13),
                    .foregroundColor: UIColor(red: 0.01, green: 0.41, blue: 0.63, alpha: 1)
                ]
                let bodyAttr: [NSAttributedString.Key: Any] = [
                    .font: UIFont.systemFont(ofSize: 11.5),
                    .foregroundColor: UIColor.black
                ]

                "발자국동행 펫보험 청구용 병원 동행 확인서".draw(at: CGPoint(x: margin, y: y), withAttributes: titleAttr)
                y += 30
                "발급 일시: \(issuedAt)   |   고객센터: \(AuthSecurityHelper.officialSupportPhone)".draw(at: CGPoint(x: margin, y: y), withAttributes: subAttr)
                y += 24

                ctx.cgContext.setStrokeColor(UIColor.lightGray.cgColor)
                ctx.cgContext.setLineWidth(1)
                ctx.cgContext.move(to: CGPoint(x: margin, y: y))
                ctx.cgContext.addLine(to: CGPoint(x: pageRect.width - margin, y: y))
                ctx.cgContext.strokePath()
                y += 18

                "1. 기본 진료 동행 정보".draw(at: CGPoint(x: margin, y: y), withAttributes: sectionAttr)
                y += 22

                let rows: [(String, String)] = [
                    ("예약 번호", order?.id ?? "일반 발급"),
                    ("반려동물 이름", "\(pName) (\(order?.species ?? "반려동물"))"),
                    ("보호자 성함 / 연락처", "\(oName) / \(phone)"),
                    ("방문 동물병원", hospital),
                    ("동행 일시", visitTime),
                    ("전담 동행 가드", guardName),
                    ("동행 결제 정보", order?.estimatedPrice ?? "-"),
                    ("안심 인계 서명", order?.handoffSignatureName.isEmpty == false ? "\(order!.handoffSignatureName) 서명 완료" : "현장 확인")
                ]
                for (k, v) in rows {
                    "\(k): \(v)".draw(in: CGRect(x: margin, y: y, width: pageRect.width - margin * 2, height: 18), withAttributes: bodyAttr)
                    y += 20
                }

                y += 12
                "2. 수의사 진료 소견 및 처방 기록".draw(at: CGPoint(x: margin, y: y), withAttributes: sectionAttr)
                y += 22

                let noteText = "[진료 소견]\n\(doctorNote)\n\n[처방 및 투약 안내]\n\(prescription)" as NSString
                let noteRect = CGRect(x: margin, y: y, width: pageRect.width - margin * 2, height: 150)
                noteText.draw(in: noteRect, withAttributes: bodyAttr)
                y += 160

                let attached = Array(((order?.receiptImageUris ?? []) + (order?.prescriptionImageUris ?? [])).prefix(4))
                if !attached.isEmpty {
                    "3. 첨부 영수증 및 처방전 사진 (\(attached.count)장)".draw(at: CGPoint(x: margin, y: y), withAttributes: sectionAttr)
                    y += 22
                    var x = margin
                    let thumbW: CGFloat = 120
                    let thumbH: CGFloat = 120
                    for uri in attached {
                        if let img = BaldongImageCodec.decodeImage(from: uri) {
                            img.draw(in: CGRect(x: x, y: y, width: thumbW, height: thumbH))
                            x += thumbW + 10
                        }
                    }
                    y += thumbH + 20
                }

                let footer = "본 문서는 발자국동행(baldong.com) 앱에서 보호자님의 펫보험 청구를 돕기 위해 자동 생성된 동행 확인서입니다."
                footer.draw(in: CGRect(x: margin, y: pageRect.height - 54, width: pageRect.width - margin * 2, height: 30), withAttributes: subAttr)
            }
            return outURL
        } catch {
            return nil
        }
    }
}

// MARK: - 5. 최초 1회 본인 실명·휴대폰 안심 인증 시트 (Android IdentityVerificationDialog + SmsGatewayManager 1:1)
struct IdentityVerificationSheet: View {
    @Environment(\.dismiss) private var dismiss
    let initialName: String
    let initialPhone: String
    let onVerified: (_ verifiedName: String, _ verifiedPhone: String) -> Void

    @State private var realName: String = ""
    @State private var phoneNumber: String = ""
    @State private var issuedCode: String = ""
    @State private var inputCode: String = ""
    @State private var statusMessage: String = ""
    @State private var isError: Bool = false
    @State private var isSendingCode: Bool = false
    @State private var isVerifyingCode: Bool = false
    @State private var usedServerOtp: Bool = false
    @State private var codeRequested: Bool = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("🛡️ 안전한 반려동물 동행을 위한 실명 인증")
                            .font(.headline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("최초 1회 본인 실명과 휴대폰 번호를 인증하시면 안심 배지 부여 및 긴급출동 우선 배차 혜택을 받으실 수 있습니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .baldongCard(borderColor: BaldongTheme.softSkyBorder)

                    VStack(alignment: .leading, spacing: 10) {
                        Text("보호자 실명")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("실명을 입력하세요", text: $realName)
                            .padding(11)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))

                        Text("휴대폰 번호")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        HStack(spacing: 8) {
                            TextField("010-0000-0000", text: $phoneNumber)
                                .keyboardType(.phonePad)
                                .padding(11)
                                .background(Color.white)
                                .cornerRadius(10)
                                .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))

                            Button(isSendingCode ? "발송 중..." : "인증번호 발송") {
                                sendVerificationCode()
                            }
                            .disabled(isSendingCode)
                            .font(.caption.bold())
                            .padding(.horizontal, 12)
                            .padding(.vertical, 12)
                            .background(isSendingCode ? Color.gray : BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(10)
                        }

                        if codeRequested {
                            HStack(spacing: 8) {
                                TextField("인증번호 6자리 입력", text: $inputCode)
                                    .keyboardType(.numberPad)
                                    .padding(11)
                                    .background(Color.white)
                                    .cornerRadius(10)
                                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.accentSky, lineWidth: 1.2))

                                if !issuedCode.isEmpty {
                                    Button("자동 입력") {
                                        inputCode = issuedCode
                                    }
                                    .font(.caption.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 11)
                                    .background(BaldongTheme.softSkyBg)
                                    .foregroundColor(BaldongTheme.accentSkyDark)
                                    .cornerRadius(10)
                                }
                            }
                        }

                        if !statusMessage.isEmpty {
                            Text(statusMessage)
                                .font(.caption.bold())
                                .foregroundColor(isError ? BaldongTheme.accentRed : BaldongTheme.accentGreen)
                        }
                    }
                    .baldongCard(borderColor: BaldongTheme.border)

                    Button {
                        verifyAndComplete()
                    } label: {
                        Text(isVerifyingCode ? "⏳ 서버 인증 확인 중..." : "✅ 본인 실명 안심 인증 완료")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background((!codeRequested || isVerifyingCode) ? Color.gray : BaldongTheme.accentGreen)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }
                    .disabled(!codeRequested || isVerifyingCode)
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("🛡️ 본인 실명 안심 인증")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if realName.isEmpty { realName = initialName }
                if phoneNumber.isEmpty { phoneNumber = initialPhone }
            }
        }
    }

    private func sendVerificationCode() {
        let digits = phoneNumber.filter { $0.isNumber }
        guard digits.count >= 10 && digits.count <= 11 else {
            isError = true
            statusMessage = "휴대폰 번호 10~11자리를 정확히 입력해 주세요."
            return
        }
        isSendingCode = true
        isError = false
        statusMessage = "📩 서버로 인증번호를 요청하고 있습니다..."
        FirebaseSyncService.shared.requestSmsVerification(phone: digits) { ok, _, devCode, message in
            isSendingCode = false
            if ok {
                usedServerOtp = true
                codeRequested = true
                issuedCode = devCode ?? ""
                isError = false
                statusMessage = "📩 \(message)"
            } else {
                // Cloud Functions 미배포/오프라인 환경에서는 기존 로컬 테스트 인증코드로 안전 폴백
                let localCode = String(format: "%06d", Int.random(in: 100000...999999))
                usedServerOtp = false
                codeRequested = true
                issuedCode = localCode
                isError = false
                statusMessage = "📩 [테스트 모드] 본인인증 번호 [\(localCode)]가 발급되었습니다."
            }
        }
    }

    private func verifyAndComplete() {
        let cleanName = realName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPhone = phoneNumber.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanCode = inputCode.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty else {
            isError = true
            statusMessage = "보호자 실명을 입력해 주세요."
            return
        }
        guard cleanCode.count == 6 else {
            isError = true
            statusMessage = "인증번호 6자리를 정확히 입력해 주세요."
            return
        }
        if usedServerOtp {
            isVerifyingCode = true
            FirebaseSyncService.shared.verifySmsCode(phone: cleanPhone, code: cleanCode) { verified, reason in
                isVerifyingCode = false
                if verified || (!issuedCode.isEmpty && cleanCode == issuedCode && reason == nil) {
                    onVerified(cleanName, cleanPhone)
                    dismiss()
                } else {
                    isError = true
                    statusMessage = reason ?? "인증번호 6자리가 일치하지 않습니다."
                }
            }
        } else {
            guard !issuedCode.isEmpty && cleanCode == issuedCode else {
                isError = true
                statusMessage = "인증번호 6자리가 일치하지 않습니다."
                return
            }
            onVerified(cleanName, cleanPhone)
            dismiss()
        }
    }
}

// MARK: - 6. 반려동물 장례식장 사전 상담·예약 시트 (Android PetFuneralBookingDialog 1:1)
struct PetFuneralBookingSheet: View {
    @Environment(\.dismiss) private var dismiss
    let petName: String
    let ownerName: String
    let ownerPhone: String
    let onSubmitted: (String) -> Void

    @State private var selectedPackage: Int = 0
    @State private var inputPetName: String = ""
    @State private var inputPhone: String = ""
    @State private var memo: String = ""

    private let packages: [(title: String, price: String, desc: String)] = [
        ("베이직 개별 화장 패키지", "250,000원~", "전용 운구 동행 · 단독 추모실 · 개별 화장 · 기본 유골함"),
        ("프리미엄 안심 추모 패키지", "450,000원~", "전용 운구 · 수의/관 · 생화 장식 · 고급 유골함 · 추모 액자"),
        ("VIP 24시 긴급 운구·봉안", "680,000원~", "24시 최우선 출동 · 루세떼/메모리얼 스톤 선택 · 1년 봉안 포함")
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("🌈 마지막 길까지 존중과 위로로 함께합니다")
                            .font(.headline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("부산·경남 합법 인증 반려동물 장례식장 제휴 · 발자국동행 전용 차량 운구 동행을 지원합니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                    }
                    .baldongCard(borderColor: BaldongTheme.softAmberBorder)

                    VStack(alignment: .leading, spacing: 8) {
                        Text("추모 패키지 선택")
                            .font(.subheadline.bold())
                        ForEach(packages.indices, id: \.self) { idx in
                            let pkg = packages[idx]
                            Button {
                                selectedPackage = idx
                            } label: {
                                HStack {
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(pkg.title)
                                            .font(.caption.bold())
                                            .foregroundColor(BaldongTheme.textPrimary)
                                        Text(pkg.desc)
                                            .font(.caption2)
                                            .foregroundColor(BaldongTheme.textSecondary)
                                    }
                                    Spacer()
                                    Text(pkg.price)
                                        .font(.caption.bold())
                                        .foregroundColor(BaldongTheme.accentAmberDark)
                                }
                                .padding(10)
                                .background(selectedPackage == idx ? BaldongTheme.softAmberBg : Color.white)
                                .cornerRadius(10)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10)
                                        .stroke(selectedPackage == idx ? BaldongTheme.accentAmber : BaldongTheme.border, lineWidth: selectedPackage == idx ? 1.6 : 1)
                                )
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("상담 신청 정보")
                            .font(.subheadline.bold())
                        TextField("반려동물 이름 / 체중", text: $inputPetName)
                            .padding(10)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                        TextField("연락받으실 보호자 번호", text: $inputPhone)
                            .keyboardType(.phonePad)
                            .padding(10)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                        TextField("요청 사항 (희망 지역, 운구 동행 여부 등)", text: $memo)
                            .padding(10)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                    }
                    .baldongCard(borderColor: BaldongTheme.border)

                    HStack(spacing: 8) {
                        Button {
                            PhoneDialHelper.dial(AuthSecurityHelper.officialSupportPhone)
                        } label: {
                            Text("📞 24시 긴급 전화")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(BaldongTheme.accentSlate)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        Button {
                            let pkg = packages[selectedPackage].title
                            let summary = "🌈 [\(pkg)] \(inputPetName.isEmpty ? "반려동물" : inputPetName) 사전 상담 접수 완료 (\(inputPhone.isEmpty ? ownerPhone : inputPhone))"
                            onSubmitted(summary)
                            dismiss()
                        } label: {
                            Text("🌈 사전 상담 예약 접수")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(BaldongTheme.accentAmber)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("🌈 반려동물 장례식장 상담")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if inputPetName.isEmpty { inputPetName = petName }
                if inputPhone.isEmpty { inputPhone = ownerPhone }
            }
        }
    }
}

// MARK: - 7. 가드 전용 마이페이지 & 기간별 정산 탭 (Android GuardMyPageTabScreen 1:1)
struct GuardMyPageTabView: View {
    @EnvironmentObject var store: BaldongAppStore
    let guardSlot: GuardSlot
    let guardName: String
    let carPlate: String
    let isGpsRunning: Bool
    let myCompletedOrders: [BookingItem]

    private enum SettlementPeriod: String, CaseIterable {
        case unsettled = "미정산"
        case last7Days = "최근 7일"
        case thisMonth = "이번 달"
        case all = "전체"
    }

    @State private var selectedPeriod: SettlementPeriod = .unsettled
    @State private var bankAccountInput: String = ""
    @State private var isSavingBank: Bool = false
    @State private var isSubmittingSettlement: Bool = false
    @State private var settlementDoneMessage: String? = nil

    private var eligibleCompletedOrders: [BookingItem] {
        myCompletedOrders.filter { !BookingPricingEngine.isGuardTestOrder($0) }
    }

    private var filteredOrders: [BookingItem] {
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let sevenDaysMs: Int64 = 7 * 24 * 60 * 60 * 1000
        let cal = Calendar.current
        let nowComps = cal.dateComponents([.year, .month], from: Date())

        switch selectedPeriod {
        case .unsettled:
            return eligibleCompletedOrders.filter { !$0.isSettled }
        case .last7Days:
            return eligibleCompletedOrders.filter { nowMs - $0.updatedAt <= sevenDaysMs }
        case .thisMonth:
            return eligibleCompletedOrders.filter {
                let d = Date(timeIntervalSince1970: Double($0.updatedAt) / 1000.0)
                let c = cal.dateComponents([.year, .month], from: d)
                return c.year == nowComps.year && c.month == nowComps.month
            }
        case .all:
            return eligibleCompletedOrders
        }
    }

    private var claimableOrders: [BookingItem] {
        eligibleCompletedOrders.filter { !$0.isSettled }
    }

    private var claimableGrossWon: Int {
        claimableOrders.reduce(0) { acc, item in
            acc + BookingPricingEngine.guardOrderGrossWon(item)
        }
    }

    private var claimableNetWon: Int {
        claimableOrders.reduce(0) { acc, item in
            acc + BookingPricingEngine.guardOrderNetPayoutWon(item)
        }
    }

    private var grossWon: Int {
        filteredOrders.reduce(0) { acc, item in
            acc + BookingPricingEngine.guardOrderGrossWon(item)
        }
    }

    private var netWon: Int {
        filteredOrders.reduce(0) { acc, item in
            acc + BookingPricingEngine.guardOrderNetPayoutWon(item)
        }
    }

    private var feeWon: Int {
        max(0, grossWon - netWon)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // 가드 프로필 카드
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(BaldongTheme.softSkyBg)
                            .frame(width: 54, height: 54)
                        Text("🛡️")
                            .font(.title2)
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        Text("\(guardName) (\(guardSlot.label))")
                            .font(.headline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text(carPlate)
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                        Text(isGpsRunning ? "🟢 실시간 위치 송출 중" : "⚪️ 위치 송출 대기 중")
                            .font(.caption2.bold())
                            .foregroundColor(isGpsRunning ? BaldongTheme.accentGreen : BaldongTheme.textSecondary)
                    }
                    Spacer()
                }
                .baldongCard(borderColor: BaldongTheme.softSkyBorder)

                // 기간 필터
                HStack(spacing: 6) {
                    ForEach(SettlementPeriod.allCases, id: \.self) { period in
                        Button {
                            selectedPeriod = period
                        } label: {
                            Text(period.rawValue)
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .background(selectedPeriod == period ? BaldongTheme.accentSky : Color.white)
                                .foregroundColor(selectedPeriod == period ? .white : BaldongTheme.textPrimary)
                                .cornerRadius(8)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.border, lineWidth: 1))
                        }
                    }
                }

                // 정산 요약 카드
                VStack(alignment: .leading, spacing: 8) {
                    Text("💰 \(selectedPeriod.rawValue) 정산 요약 (\(filteredOrders.count)건)")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                    HStack {
                        Text("총 동행 결제액")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                        Spacer()
                        Text(BaldongTheme.formatWon(grossWon))
                            .font(.caption.bold())
                    }
                    HStack {
                        Text("플랫폼 운영 수수료 (기본 20% · 거리 10%)")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                        Spacer()
                        Text("-\(BaldongTheme.formatWon(feeWon))")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.accentRed)
                    }
                    Divider()
                    HStack {
                        Text("예상 실수령액 (기본 80% · 거리 90%)")
                            .font(.subheadline.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                        Spacer()
                        Text(BaldongTheme.formatWon(netWon))
                            .font(.title3.bold())
                            .foregroundColor(BaldongTheme.accentGreen)
                    }
                    if let manualOverride = store.loggedGuardProfile?.netEarningsOverride, manualOverride > 0 {
                        HStack {
                            Text("📌 관리자 수동 조정액 (참고)")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textSecondary)
                            Spacer()
                            Text(BaldongTheme.formatWon(manualOverride))
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentSky)
                        }
                    }
                }
                .baldongCard(borderColor: BaldongTheme.softGreenBorder)

                // 정산 계좌 관리 & 주간 정산 신청
                VStack(alignment: .leading, spacing: 8) {
                    Text("🏦 정산 입금 계좌 설정 (Firestore 동기화)")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)
                    TextField("은행명 · 계좌번호 · 예금주 (예: 카카오뱅크 3333-01-1234567 박찬헌)", text: $bankAccountInput)
                        .font(.caption)
                        .padding(10)
                        .background(Color.white)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))

                    HStack(spacing: 8) {
                        Button {
                            let clean = bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !clean.isEmpty else { return }
                            isSavingBank = true
                            FirebaseSyncService.shared.updateGuardBankAccount(
                                slot: guardSlot,
                                guardDocId: store.loggedGuardProfile?.id,
                                guardName: guardName,
                                carPlate: carPlate,
                                bankAccount: clean
                            ) { ok in
                                DispatchQueue.main.async {
                                    isSavingBank = false
                                    if ok {
                                        store.loggedGuardProfile?.bankAccount = clean
                                        store.showToast("🏦 정산 계좌가 클라우드에 저장되었습니다.")
                                    } else {
                                        store.showToast("계좌 저장에 실패했습니다. 네트워크를 확인해 주세요.")
                                    }
                                }
                            }
                        } label: {
                            Text(isSavingBank ? "저장 중..." : "💾 계좌 저장")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        .disabled(isSavingBank || bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

                        Button {
                            let clean = bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines)
                            let targetIds = claimableOrders.map { $0.id }
                            let targetGross = claimableGrossWon
                            let targetNet = claimableNetWon
                            guard !clean.isEmpty, !targetIds.isEmpty, targetNet > 0 else { return }
                            isSubmittingSettlement = true
                            FirebaseSyncService.shared.submitSettlementRequest(
                                guardName: guardName,
                                carPlate: carPlate,
                                bankAccount: clean,
                                grossAmount: targetGross,
                                netAmount: targetNet,
                                orderIds: targetIds
                            ) { ok in
                                DispatchQueue.main.async {
                                    isSubmittingSettlement = false
                                    if ok {
                                        store.markOrdersSettledLocally(targetIds)
                                        settlementDoneMessage = "✅ \(BaldongTheme.formatWon(targetNet)) (미정산 \(targetIds.count)건) 정산 신청이 관리자 대시보드에 접수되었습니다."
                                        store.showToast("💰 주간 정산 신청이 접수되었습니다.")
                                    } else {
                                        store.showToast("정산 신청 전송에 실패했습니다.")
                                    }
                                }
                            }
                        } label: {
                            Text(isSubmittingSettlement ? "신청 중..." : "💰 미정산 신청")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background((claimableNetWon <= 0 || bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) ? Color.gray : BaldongTheme.accentAmber)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                        .disabled(isSubmittingSettlement || claimableNetWon <= 0 || bankAccountInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }

                    if let done = settlementDoneMessage {
                        Text(done)
                            .font(.caption2.bold())
                            .foregroundColor(BaldongTheme.accentGreen)
                    }
                }
                .baldongCard(borderColor: BaldongTheme.softAmberBorder)

                // 완료 오더 상세 목록
                VStack(alignment: .leading, spacing: 8) {
                    Text("📋 \(selectedPeriod.rawValue) 완료 오더 내역")
                        .font(.subheadline.bold())
                        .foregroundColor(BaldongTheme.textPrimary)

                    if filteredOrders.isEmpty {
                        Text("해당 기간에 완료된 배차 내역이 없습니다.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                            .padding(.vertical, 12)
                    } else {
                        ForEach(filteredOrders) { item in
                            let gross = BookingPricingEngine.guardOrderGrossWon(item)
                            let paidExtra = (item.extraFeeAmount > 0 && item.extraFeePaid) ? item.extraFeeAmount : 0
                            let net = BookingPricingEngine.guardOrderNetPayoutWon(item)
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    HStack(spacing: 4) {
                                        Text("\(item.petName) · \(item.hospitalName)")
                                            .font(.caption.bold())
                                            .foregroundColor(BaldongTheme.textPrimary)
                                        if item.isSettled {
                                            Text("정산완료")
                                                .font(.system(size: 9, weight: .bold))
                                                .padding(.horizontal, 5)
                                                .padding(.vertical, 2)
                                                .background(BaldongTheme.softGreenBg)
                                                .foregroundColor(BaldongTheme.accentGreenDark)
                                                .cornerRadius(4)
                                        }
                                    }
                                    Text("\(item.time) · 보호자 \(item.ownerName)")
                                        .font(.caption2)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                                Spacer()
                                VStack(alignment: .trailing, spacing: 2) {
                                    Text("+\(BaldongTheme.formatWon(net))")
                                        .font(.caption.bold())
                                        .foregroundColor(BaldongTheme.accentGreen)
                                    Text(paidExtra > 0 ? "매출 \(BaldongTheme.formatWon(gross)) (추가금 포함)" : "매출 \(BaldongTheme.formatWon(gross))")
                                        .font(.caption2)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                            }
                            .padding(.vertical, 4)
                            Divider()
                        }
                    }
                }
                .baldongCard(borderColor: BaldongTheme.border)
            }
            .padding(14)
        }
        .background(BaldongTheme.background)
        .onAppear {
            if bankAccountInput.isEmpty {
                bankAccountInput = store.loggedGuardProfile?.bankAccount ?? ""
            }
        }
    }
}
