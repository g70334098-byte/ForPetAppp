import SwiftUI
import UIKit
#if canImport(FirebaseFirestore)
import FirebaseFirestore
#endif

// MARK: - 🏥 Firestore 원격 제휴 병원 실시간 동기화 모델 & 병합 엔진 (Android RemoteHospitalSyncManager 1:1)
struct RemoteHospitalRecord: Codable, Hashable {
    let id: String
    let name: String
    let region: String
    let type: String
    let address: String
    let phone: String
    let targetSpecies: [String]
    let departments: [String]
    let additionalServices: [String]
    let businessHours: String
    let parkingInfo: String
    let lat: Double
    let lng: Double
    let isDeleted: Bool
}

extension HospitalRepository {
    private static let remoteCacheKey = "baldong_remote_hospitals_cache_v1"

    static func normalizeHospitalKey(_ name: String) -> String {
        name.trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .replacingOccurrences(of: " ", with: "")
    }

    /// 186개 번들 병원 목록에 Firestore 원격 추가/수정/숨김(soft-delete) 레코드를 1:1 병합
    static func mergeRemoteHospitals(
        baseList: [HospitalInfo],
        remoteRecords: [RemoteHospitalRecord]
    ) -> [HospitalInfo] {
        guard !remoteRecords.isEmpty else { return baseList }

        let deletedKeys = Set(
            remoteRecords
                .filter { $0.isDeleted && !$0.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
                .map { normalizeHospitalKey($0.name) }
        )

        var activeRemoteByKey: [String: RemoteHospitalRecord] = [:]
        var remoteOrderKeys: [String] = []
        for rec in remoteRecords where !rec.isDeleted && !rec.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            let key = normalizeHospitalKey(rec.name)
            if activeRemoteByKey[key] == nil {
                remoteOrderKeys.append(key)
            }
            activeRemoteByKey[key] = rec
        }

        var seenKeys = Set<String>()
        var mergedBase: [HospitalInfo] = []
        mergedBase.reserveCapacity(baseList.count + remoteOrderKeys.count)

        for base in baseList {
            let key = normalizeHospitalKey(base.name)
            if deletedKeys.contains(key) { continue }
            seenKeys.insert(key)
            if let ov = activeRemoteByKey[key] {
                mergedBase.append(
                    HospitalInfo(
                        id: ov.id.isEmpty ? base.id : ov.id,
                        name: ov.name.isEmpty ? base.name : ov.name,
                        region: ov.region.isEmpty ? base.region : ov.region,
                        type: ov.type.isEmpty ? base.type : ov.type,
                        address: ov.address.isEmpty ? base.address : ov.address,
                        phone: ov.phone.isEmpty ? base.phone : ov.phone,
                        targetSpecies: ov.targetSpecies.isEmpty ? base.targetSpecies : ov.targetSpecies,
                        departments: ov.departments.isEmpty ? base.departments : ov.departments,
                        additionalServices: ov.additionalServices.isEmpty ? base.additionalServices : ov.additionalServices,
                        businessHours: ov.businessHours.isEmpty ? base.businessHours : ov.businessHours,
                        parkingInfo: ov.parkingInfo.isEmpty ? base.parkingInfo : ov.parkingInfo,
                        lat: (ov.lat >= 33.0 && ov.lat <= 39.0) ? ov.lat : base.lat,
                        lng: (ov.lng >= 124.0 && ov.lng <= 132.0) ? ov.lng : base.lng
                    )
                )
            } else {
                mergedBase.append(base)
            }
        }

        var newRemotes: [HospitalInfo] = []
        for key in remoteOrderKeys where !seenKeys.contains(key) {
            guard let rec = activeRemoteByKey[key] else { continue }
            newRemotes.append(
                HospitalInfo(
                    id: rec.id.isEmpty ? "remote_\(key)" : rec.id,
                    name: rec.name,
                    region: rec.region.isEmpty ? "부산광역시" : rec.region,
                    type: rec.type.isEmpty ? "주간 진료" : rec.type,
                    address: rec.address,
                    phone: rec.phone,
                    targetSpecies: rec.targetSpecies.isEmpty ? ["개", "고양이"] : rec.targetSpecies,
                    departments: rec.departments,
                    additionalServices: rec.additionalServices,
                    businessHours: rec.businessHours,
                    parkingInfo: rec.parkingInfo,
                    lat: (rec.lat >= 33.0 && rec.lat <= 39.0) ? rec.lat : 35.1587,
                    lng: (rec.lng >= 124.0 && rec.lng <= 132.0) ? rec.lng : 129.0604
                )
            )
        }

        return newRemotes + mergedBase
    }

    static func loadBundledWithCachedRemoteOverrides() -> [HospitalInfo] {
        let bundled = loadBundledHospitals()
        guard let data = UserDefaults.standard.data(forKey: remoteCacheKey),
              let cachedRecords = try? JSONDecoder().decode([RemoteHospitalRecord].self, from: data) else {
            return bundled
        }
        return mergeRemoteHospitals(baseList: bundled, remoteRecords: cachedRecords)
    }

    static func saveRemoteOverridesCache(_ records: [RemoteHospitalRecord]) {
        if let data = try? JSONEncoder().encode(records) {
            UserDefaults.standard.set(data, forKey: remoteCacheKey)
        }
    }
}

final class RemoteHospitalSyncService {
    static let shared = RemoteHospitalSyncService()
    private init() {}

    #if canImport(FirebaseFirestore)
    private var listener: ListenerRegistration?
    #endif

    private func parseStringList(_ raw: Any?) -> [String] {
        if let arr = raw as? [String] {
            return arr.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        }
        if let str = raw as? String {
            return str.components(separatedBy: CharacterSet(charactersIn: ",·/"))
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
        }
        return []
    }

    func startListening(onMerged: @escaping ([HospitalInfo]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard listener == nil, FirebaseSyncService.shared.isConfigured else { return }
        listener = Firestore.firestore().collection("hospitals")
            .addSnapshotListener { [weak self] snapshot, error in
                guard let self = self, error == nil, let docs = snapshot?.documents else { return }
                let records: [RemoteHospitalRecord] = docs.compactMap { doc in
                    let d = doc.data()
                    let name = ((d["name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !name.isEmpty else { return nil }
                    let lat = (d["lat"] as? NSNumber)?.doubleValue ?? 0.0
                    let lng = (d["lng"] as? NSNumber)?.doubleValue ?? 0.0
                    let parsedSpecies = self.parseStringList(d["targetSpecies"])
                    return RemoteHospitalRecord(
                        id: doc.documentID,
                        name: name,
                        region: ((d["region"] as? String) ?? "부산광역시").trimmingCharacters(in: .whitespacesAndNewlines),
                        type: ((d["type"] as? String) ?? "주간 진료").trimmingCharacters(in: .whitespacesAndNewlines),
                        address: ((d["address"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                        phone: ((d["phone"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                        targetSpecies: parsedSpecies.isEmpty ? ["개", "고양이"] : parsedSpecies,
                        departments: self.parseStringList(d["departments"]),
                        additionalServices: self.parseStringList(d["additionalServices"]),
                        businessHours: ((d["businessHours"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                        parkingInfo: ((d["parkingInfo"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                        lat: lat,
                        lng: lng,
                        isDeleted: (d["isDeleted"] as? Bool) ?? false
                    )
                }
                HospitalRepository.saveRemoteOverridesCache(records)
                let merged = HospitalRepository.mergeRemoteHospitals(
                    baseList: HospitalRepository.loadBundledHospitals(),
                    remoteRecords: records
                )
                DispatchQueue.main.async {
                    onMerged(merged)
                }
            }
        #endif
    }
}

// MARK: - 🧾 투명 정산 영수증 (PNG 이미지 저장·공유 — Android TransparentSettlementReceiptDialog 1:1)
struct SettlementReceiptLineItem: Identifiable {
    let id = UUID()
    let label: String
    let value: String
    let valueColor: Color
    let isSubtle: Bool
}

struct TransparentSettlementReceiptSheet: View {
    @Environment(\.dismiss) private var dismiss
    let order: BookingItem

    @State private var shareItems: [Any] = []
    @State private var showShareSheet = false
    @State private var saveToast: String? = nil

    private var baseTrimPrice: Int {
        if order.serviceTrim.contains("긴급") { return 59_000 }
        if order.serviceTrim.contains("당일") || order.serviceTrim.contains("미예약") { return 42_000 }
        return 35_000
    }

    private var trimShortLabel: String {
        if order.serviceTrim.contains("긴급") { return "긴급 출동 동행" }
        if order.serviceTrim.contains("당일") || order.serviceTrim.contains("미예약") { return "당일 미예약 동행" }
        return "예약 진료 동행"
    }

    private var breakdownLines: [SettlementReceiptLineItem] {
        var rows: [SettlementReceiptLineItem] = [
            SettlementReceiptLineItem(
                label: "기본 동행 요금 (\(trimShortLabel))",
                value: BaldongTheme.formatWon(baseTrimPrice),
                valueColor: BaldongTheme.textPrimary,
                isSubtle: false
            )
        ]

        if order.waitingPackageHours > 0 {
            let pkgFee = BookingPricingEngine.waitingPackagePrice(for: order.waitingPackageHours)
            rows.append(
                SettlementReceiptLineItem(
                    label: "대기시간 패키지 (총 \(order.waitingPackageHours)시간)",
                    value: "+\(BaldongTheme.formatWon(pkgFee))",
                    valueColor: BaldongTheme.textPrimary,
                    isSubtle: false
                )
            )
        } else {
            rows.append(
                SettlementReceiptLineItem(
                    label: "병원 진료 대기 (기본 30분)",
                    value: "0원 (무료 포함)",
                    valueColor: BaldongTheme.textSecondary,
                    isSubtle: true
                )
            )
        }

        if order.estimatedRoundTripKm > 0 || order.distanceSurcharge > 0 {
            let kmLabel = order.estimatedRoundTripKm > 0
                ? String(format: "왕복 %.1fkm", order.estimatedRoundTripKm)
                : "10km 초과 구간"
            let val = order.distanceSurcharge > 0
                ? "+\(BaldongTheme.formatWon(order.distanceSurcharge))"
                : "0원 (10km 무료)"
            rows.append(
                SettlementReceiptLineItem(
                    label: "🚕 카카오내비 기준 거리 (\(kmLabel))",
                    value: val,
                    valueColor: order.distanceSurcharge > 0 ? BaldongTheme.accentOrange : BaldongTheme.accentGreen,
                    isSubtle: false
                )
            )
        } else {
            rows.append(
                SettlementReceiptLineItem(
                    label: "🚕 카카오내비 거리 (기본 왕복 10km)",
                    value: "0원 (무료 포함)",
                    valueColor: BaldongTheme.accentGreen,
                    isSubtle: false
                )
            )
        }

        rows.append(
            SettlementReceiptLineItem(
                label: "🛣️ 부산·양산 시내 유료도로 통행료",
                value: "0원 (회사 부담)",
                valueColor: BaldongTheme.accentGreen,
                isSubtle: false
            )
        )

        if order.multiPetDiscountAmount > 0 {
            rows.append(
                SettlementReceiptLineItem(
                    label: "다견·다묘 동반 추가",
                    value: "+\(BaldongTheme.formatWon(order.multiPetDiscountAmount))",
                    valueColor: Color(red: 0.486, green: 0.227, blue: 0.929),
                    isSubtle: false
                )
            )
        }

        if let regex = try? NSRegularExpression(pattern: "체중구간\\(([^)]*)\\):\\s*\\+([\\d,]+)원"),
           let match = regex.firstMatch(
               in: order.symptomNote,
               range: NSRange(order.symptomNote.startIndex..., in: order.symptomNote)
           ),
           let labelRange = Range(match.range(at: 1), in: order.symptomNote),
           let feeRange = Range(match.range(at: 2), in: order.symptomNote) {
            let weightLabel = String(order.symptomNote[labelRange]).trimmingCharacters(in: .whitespaces)
            let weightFee = String(order.symptomNote[feeRange]).trimmingCharacters(in: .whitespaces)
            rows.append(
                SettlementReceiptLineItem(
                    label: "체중 구간 추가 (\(weightLabel))",
                    value: "+\(weightFee)원",
                    valueColor: BaldongTheme.accentAmber,
                    isSubtle: false
                )
            )
        }

        if order.usedPoints > 0 {
            rows.append(
                SettlementReceiptLineItem(
                    label: "적립 포인트 사용",
                    value: "-\(BaldongTheme.formatPoints(order.usedPoints))",
                    valueColor: BaldongTheme.accentSkyDark,
                    isSubtle: false
                )
            )
        }

        if !order.couponId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            rows.append(
                SettlementReceiptLineItem(
                    label: "이벤트 할인 쿠폰",
                    value: "쿠폰 할인 적용됨",
                    valueColor: BaldongTheme.accentSkyDark,
                    isSubtle: false
                )
            )
        }

        if order.extraFeeAmount > 0 {
            let paidTag = order.extraFeePaid ? "결제완료" : "정산대기"
            let reason = order.extraFeeReason.isEmpty ? "현장 대기/거리 추가 정산" : String(order.extraFeeReason.prefix(24))
            rows.append(
                SettlementReceiptLineItem(
                    label: "추가 정산 (\(reason) · \(paidTag))",
                    value: "+\(BaldongTheme.formatWon(order.extraFeeAmount))",
                    valueColor: BaldongTheme.accentRed,
                    isSubtle: false
                )
            )
        }

        return rows
    }

    private var receiptCardView: some View {
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 4) {
                Text("🧾 발자국동행 투명 정산 영수증")
                    .font(.system(size: 18, weight: .heavy))
                    .foregroundColor(.white)
                Text("카카오내비 추천 경로 기준 · 시내 통행료 0원 (회사 부담)")
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundColor(Color(red: 0.73, green: 0.90, blue: 0.99))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(18)
            .background(Color(red: 0.06, green: 0.09, blue: 0.16))

            VStack(alignment: .leading, spacing: 9) {
                metaRow("오더 번호", order.id)
                metaRow("이용 일시", order.time)
                metaRow("반려동물", "\(order.petName) (\(order.species))")
                metaRow("방문 병원", order.hospitalName)
                metaRow("담당 가드", order.assignedGuardName.isEmpty ? "전담 안심 가드" : order.assignedGuardName)

                Divider().padding(.vertical, 4)

                Text("상세 요금 정산 내역")
                    .font(.system(size: 13, weight: .heavy))
                    .foregroundColor(BaldongTheme.accentSkyDark)

                ForEach(breakdownLines) { line in
                    HStack(alignment: .firstTextBaseline) {
                        Text(line.label)
                            .font(.system(size: 12.5, weight: line.isSubtle ? .regular : .semibold))
                            .foregroundColor(line.isSubtle ? BaldongTheme.textSecondary : BaldongTheme.textPrimary)
                        Spacer(minLength: 8)
                        Text(line.value)
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(line.valueColor)
                    }
                }

                HStack {
                    Text("최종 결제 금액")
                        .font(.system(size: 14, weight: .heavy))
                        .foregroundColor(Color(red: 0.05, green: 0.29, blue: 0.43))
                    Spacer()
                    Text(order.estimatedPrice)
                        .font(.system(size: 17, weight: .heavy))
                        .foregroundColor(BaldongTheme.accentSkyDark)
                }
                .padding(13)
                .background(BaldongTheme.softSkyBg)
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                .padding(.top, 4)

                Text("🚕 왕복 10km 무료 · 초과 1km당 850원 (100원 반올림) · 부산·양산 시내 유료도로 통행료 전액 회사 부담 · www.baldong.com")
                    .font(.system(size: 10.5, weight: .semibold))
                    .foregroundColor(Color(red: 0.44, green: 0.25, blue: 0.07))
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color(red: 1.0, green: 0.99, blue: 0.91))
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color(red: 0.99, green: 0.88, blue: 0.28), lineWidth: 1))
            }
            .padding(16)
            .background(Color.white)
        }
        .clipShape(RoundedRectangle(cornerRadius: 18))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(BaldongTheme.border, lineWidth: 1))
    }

    @MainActor
    private func renderReceiptImage() -> UIImage? {
        let renderer = ImageRenderer(
            content: receiptCardView
                .frame(width: 380)
                .padding(14)
                .background(Color(red: 0.97, green: 0.98, blue: 0.99))
        )
        renderer.scale = 3.0
        return renderer.uiImage
    }

    @MainActor
    private func shareReceiptPng() {
        guard let image = renderReceiptImage(), let pngData = image.pngData() else { return }
        let safePet = order.petName.filter { $0.isLetter || $0.isNumber }
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("baldong_receipt_\(safePet.isEmpty ? "pet" : safePet)_\(Int(Date().timeIntervalSince1970)).png")
        try? pngData.write(to: url)
        shareItems = [url]
        showShareSheet = true
    }

    @MainActor
    private func saveReceiptToPhotos() {
        guard let image = renderReceiptImage() else { return }
        UIImageWriteToSavedPhotosAlbum(image, nil, nil, nil)
        saveToast = "📸 투명 정산 영수증(PNG)이 사진첩에 저장되었습니다."
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) {
            saveToast = nil
        }
    }

    private func metaRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label)
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)
            Spacer()
            Text(value)
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textPrimary)
                .multilineTextAlignment(.trailing)
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    receiptCardView

                    if let msg = saveToast {
                        Text(msg)
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.accentGreenDark)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .frame(maxWidth: .infinity)
                            .background(BaldongTheme.softGreenBg)
                            .cornerRadius(10)
                    }

                    HStack(spacing: 8) {
                        Button {
                            shareReceiptPng()
                        } label: {
                            Text("📤 영수증 이미지 공유")
                                .font(.system(size: 13, weight: .bold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 13)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(12)
                        }

                        Button {
                            saveReceiptToPhotos()
                        } label: {
                            Text("💾 사진첩 저장")
                                .font(.system(size: 13, weight: .bold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 13)
                                .background(Color.white)
                                .foregroundColor(BaldongTheme.accentSkyDark)
                                .cornerRadius(12)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.accentSky, lineWidth: 1.2))
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("🧾 투명 정산 영수증")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .sheet(isPresented: $showShareSheet) {
                ShareSheet(items: shareItems)
            }
        }
    }
}
