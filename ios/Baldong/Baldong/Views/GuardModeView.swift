import SwiftUI

struct GuardModeView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @StateObject private var gpsManager = GuardLocationManager()
    @Environment(\.dismiss) private var dismiss

    @State private var selectedSlot: GuardSlot = .guard1
    @State private var guardName: String = GuardSlot.guard1.defaultGuardName
    @State private var carPlate: String = GuardSlot.guard1.defaultCarPlate
    @State private var chatOrder: BookingItem? = nil
    @State private var sosAlertMsg: String? = nil

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    // 1. 1·2·3호차 슬롯 선택 & 실시간 GPS 송출
                    VStack(alignment: .leading, spacing: 10) {
                        Text("📡 다중 가드 실시간 GPS 송출 (gate96 연동)")
                            .font(.headline)

                        Picker("차량 슬롯", selection: $selectedSlot) {
                            ForEach(GuardSlot.allCases) { slot in
                                Text(slot.rawValue.uppercased()).tag(slot)
                            }
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: selectedSlot) { newSlot in
                            guardName = newSlot.defaultGuardName
                            carPlate = newSlot.defaultCarPlate
                            if gpsManager.isBroadcasting {
                                gpsManager.startBroadcast(slot: newSlot, guardName: guardName, carPlate: carPlate)
                            }
                        }

                        TextField("가드 성함", text: $guardName)
                            .textFieldStyle(.roundedBorder)
                        TextField("차량 정보", text: $carPlate)
                            .textFieldStyle(.roundedBorder)

                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(gpsManager.isBroadcasting ? "🟢 실시간 GPS 송출 중" : "⏸️ 운행 대기 (GPS 꺼짐)")
                                    .font(.subheadline.bold())
                                    .foregroundColor(gpsManager.isBroadcasting ? BaldongTheme.accentGreen : BaldongTheme.textSecondary)
                                Text(String(format: "위도 %.5f, 경도 %.5f · %@", gpsManager.currentLat, gpsManager.currentLng, gpsManager.lastSentTimeText))
                                    .font(.caption2.monospaced())
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                            Spacer()
                            Button(action: toggleGps) {
                                Text(gpsManager.isBroadcasting ? "운행 종료" : "출근·송출 시작")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .background(gpsManager.isBroadcasting ? BaldongTheme.accentRed : BaldongTheme.accentGreen)
                                    .foregroundColor(.white)
                                    .cornerRadius(10)
                            }
                        }
                    }
                    .baldongCard(borderColor: gpsManager.isBroadcasting ? BaldongTheme.accentGreen : BaldongTheme.border)

                    // 2. 현장 응급 SOS 버튼
                    Button(action: triggerSos) {
                        HStack {
                            Image(systemName: "exclamationmark.triangle.fill")
                            Text("🚨 현장 응급 SOS 관제실 즉시 호출")
                                .font(.subheadline.bold())
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .background(BaldongTheme.accentRed)
                        .foregroundColor(.white)
                        .cornerRadius(14)
                    }

                    // 3. 실시간 접수 오더 배차 관리
                    VStack(alignment: .leading, spacing: 10) {
                        Text("📋 실시간 배차 오더 (\(store.orders.count)건)")
                            .font(.headline)

                        if store.orders.isEmpty {
                            Text("접수된 오더가 없습니다. 보호자 아이폰에서 예약을 접수하면 여기에 즉시 표시됩니다.")
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)
                                .padding(.vertical, 16)
                        } else {
                            ForEach(store.orders) { order in
                                VStack(alignment: .leading, spacing: 8) {
                                    HStack {
                                        Text("\(order.petName) → \(order.hospitalName)")
                                            .font(.subheadline.bold())
                                        Spacer()
                                        Text(order.status)
                                            .font(.caption2.bold())
                                            .foregroundColor(BaldongTheme.accentSky)
                                    }
                                    Text("보호자: \(order.ownerName) (\(order.ownerPhone)) · \(order.time)")
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                    Text("픽업: \(order.pickupAddress)")
                                        .font(.caption)
                                        .foregroundColor(BaldongTheme.textSecondary)

                                    ScrollView(.horizontal, showsIndicators: false) {
                                        HStack(spacing: 6) {
                                            statusActionBtn("배차 수락", color: BaldongTheme.accentSky) {
                                                store.updateOrderAsGuard(
                                                    order: order,
                                                    newStatus: "2. 픽업 출발 및 완료 🐶",
                                                    dispatchStatus: "배차 수락",
                                                    guardName: guardName,
                                                    vehicleInfo: carPlate,
                                                    isCompleted: false
                                                )
                                            }
                                            statusActionBtn("병원 진료 중", color: BaldongTheme.accentOrange) {
                                                store.updateOrderAsGuard(
                                                    order: order,
                                                    newStatus: "3. 병원 진료 진행 중 🩺",
                                                    dispatchStatus: "배차 수락",
                                                    guardName: guardName,
                                                    vehicleInfo: carPlate,
                                                    isCompleted: false
                                                )
                                            }
                                            statusActionBtn("귀가 완료", color: BaldongTheme.accentGreen) {
                                                store.updateOrderAsGuard(
                                                    order: order,
                                                    newStatus: "귀가 완료 🏠",
                                                    dispatchStatus: "배차 수락",
                                                    guardName: guardName,
                                                    vehicleInfo: carPlate,
                                                    isCompleted: true
                                                )
                                            }
                                            statusActionBtn("💬 안심톡", color: BaldongTheme.textPrimary) {
                                                chatOrder = order
                                            }
                                        }
                                    }
                                }
                                .baldongCard()
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("🚘 전담 가드 관제 (\(selectedSlot.rawValue))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("보호자 모드") {
                        gpsManager.stopBroadcast()
                        dismiss()
                    }
                }
            }
            .sheet(item: $chatOrder) { order in
                OrderChatSheet(order: order, isDriver: true, senderName: guardName)
            }
            .alert("SOS 알림", isPresented: Binding(get: { sosAlertMsg != nil }, set: { if !$0 { sosAlertMsg = nil } })) {
                Button("확인") { sosAlertMsg = nil }
            } message: {
                Text(sosAlertMsg ?? "")
            }
        }
    }

    private func statusActionBtn(_ title: String, color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption.bold())
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(color)
                .foregroundColor(.white)
                .cornerRadius(8)
        }
    }

    private func toggleGps() {
        if gpsManager.isBroadcasting {
            gpsManager.stopBroadcast()
        } else {
            gpsManager.startBroadcast(slot: selectedSlot, guardName: guardName, carPlate: carPlate)
        }
    }

    private func triggerSos() {
        FirebaseSyncService.shared.sendGuardSosAlert(
            guardName: guardName,
            carPlate: carPlate,
            reason: "현장 긴급 지원 요청 (iOS 가드 앱)",
            lat: gpsManager.currentLat,
            lng: gpsManager.currentLng
        ) { synced in
            DispatchQueue.main.async {
                sosAlertMsg = synced
                    ? "🚨 SOS 긴급 호출이 gate96 관제센터로 즉시 전송되었습니다!"
                    : "⚠️ 현재 로컬 미리보기 모드입니다. GoogleService-Info.plist 추가 후 gate96 관제센터로 즉시 전송됩니다."
            }
        }
    }
}
