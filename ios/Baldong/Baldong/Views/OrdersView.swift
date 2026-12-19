import SwiftUI
import UIKit

struct OrdersView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var chatOrder: BookingItem? = nil
    @State private var copiedOrderId: String? = nil

    var body: some View {
        NavigationStack {
            Group {
                if store.orders.isEmpty {
                    VStack(spacing: 12) {
                        Image(systemName: "doc.text.magnifyingglass")
                            .font(.system(size: 44))
                            .foregroundColor(BaldongTheme.warmBrown)
                        Text("아직 접수된 동행 예약이 없습니다.")
                            .font(.headline)
                            .foregroundColor(BaldongTheme.textPrimary)
                        Text("홈 또는 병원 지도에서 원하는 병원을 골라 예약해 보세요.")
                            .font(.caption)
                            .foregroundColor(BaldongTheme.textSecondary)
                        Button("동행 예약하러 가기") {
                            store.selectedTab = .booking
                        }
                        .font(.subheadline.bold())
                        .padding(.horizontal, 18)
                        .padding(.vertical, 10)
                        .background(BaldongTheme.accentOrange)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(BaldongTheme.background)
                } else {
                    ScrollView {
                        LazyVStack(spacing: 12) {
                            ForEach(store.orders) { order in
                                OrderCardView(
                                    order: order,
                                    isCopied: copiedOrderId == order.id,
                                    onCopyTracking: {
                                        UIPasteboard.general.string = order.familyTrackingURLString
                                        copiedOrderId = order.id
                                    },
                                    onOpenChat: { chatOrder = order },
                                    onCancel: { store.cancelOrder(order) }
                                )
                            }
                        }
                        .padding(16)
                    }
                    .background(BaldongTheme.background)
                }
            }
            .navigationTitle("📋 이용내역 (\(store.orders.count))")
            .navigationBarTitleDisplayMode(.inline)
            .sheet(item: $chatOrder) { order in
                OrderChatSheet(order: order, isDriver: false, senderName: order.ownerName)
            }
        }
    }
}

struct OrderCardView: View {
    let order: BookingItem
    let isCopied: Bool
    let onCopyTracking: () -> Void
    let onOpenChat: () -> Void
    let onCancel: () -> Void

    private var badgeColor: Color {
        if order.isCancelled { return BaldongTheme.accentRed }
        if order.isCompleted { return BaldongTheme.accentGreen }
        return BaldongTheme.accentSky
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(order.status)
                    .font(.caption.bold())
                    .padding(.horizontal, 9)
                    .padding(.vertical, 4)
                    .background(badgeColor.opacity(0.12))
                    .foregroundColor(badgeColor)
                    .cornerRadius(8)
                Spacer()
                Text(order.id)
                    .font(.caption2.monospaced())
                    .foregroundColor(BaldongTheme.textSecondary)
            }

            Text("\(order.species) \(order.petName) → \(order.hospitalName)")
                .font(.headline)
                .foregroundColor(BaldongTheme.textPrimary)

            VStack(alignment: .leading, spacing: 3) {
                Text("🕒 \(order.time) · \(order.serviceTrim)")
                Text("📍 \(order.pickupAddress)")
                Text("🚘 담당 가드: \(order.assignedGuardName.isEmpty ? "배정 대기 중" : order.assignedGuardName)")
                Text("💳 \(order.estimatedPrice)")
                    .bold()
                    .foregroundColor(BaldongTheme.accentOrange)
            }
            .font(.caption)
            .foregroundColor(BaldongTheme.textSecondary)

            HStack(spacing: 8) {
                Button(action: onOpenChat) {
                    Label("1:1 안심톡", systemImage: "bubble.left.and.bubble.right.fill")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }

                Button(action: onCopyTracking) {
                    Label(isCopied ? "링크 복사됨!" : "가족 추적 링크", systemImage: "link")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.softOrangeBg)
                        .foregroundColor(BaldongTheme.accentOrange)
                        .cornerRadius(10)
                }
            }

            if BookingPricingEngine.isFreeCancellationAllowed(order: order) {
                Button(action: onCancel) {
                    Text("배차 수락 전 100% 무료 취소")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color.red.opacity(0.1))
                        .foregroundColor(BaldongTheme.accentRed)
                        .cornerRadius(10)
                }
            }
        }
        .baldongCard()
    }
}

// MARK: - 실시간 1:1 안심톡 채팅 시트 (orders/{orderId}/chats)
struct OrderChatSheet: View {
    let order: BookingItem
    let isDriver: Bool
    let senderName: String

    @State private var messages: [ChatMessage] = []
    @State private var draftText: String = ""
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollView {
                    LazyVStack(spacing: 8) {
                        if messages.isEmpty {
                            Text("실시간 1:1 안심톡방입니다.\n메시지를 입력하면 상대방 앱과 gate96 관제실에 즉시 연동됩니다.")
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)
                                .multilineTextAlignment(.center)
                                .padding(.top, 40)
                        }
                        ForEach(messages) { msg in
                            let isMine = (msg.isDriver == isDriver)
                            HStack {
                                if isMine { Spacer(minLength: 40) }
                                VStack(alignment: isMine ? .trailing : .leading, spacing: 3) {
                                    Text("\(msg.senderName) · \(msg.timestamp)")
                                        .font(.caption2)
                                        .foregroundColor(BaldongTheme.textSecondary)
                                    Text(msg.messageText)
                                        .font(.subheadline)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .background(isMine ? BaldongTheme.accentSky : BaldongTheme.surface)
                                        .foregroundColor(isMine ? .white : BaldongTheme.textPrimary)
                                        .cornerRadius(14)
                                }
                                if !isMine { Spacer(minLength: 40) }
                            }
                        }
                    }
                    .padding(14)
                }
                .background(BaldongTheme.background)

                HStack(spacing: 8) {
                    TextField("메시지를 입력하세요...", text: $draftText)
                        .textFieldStyle(.roundedBorder)
                    Button("전송", action: sendMessage)
                        .font(.subheadline.bold())
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                        .disabled(draftText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
                .padding(12)
                .background(BaldongTheme.surface)
            }
            .navigationTitle("💬 안심톡 · \(order.petName)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                FirebaseSyncService.shared.listenToChats(orderId: order.id) { list in
                    DispatchQueue.main.async {
                        self.messages = list
                    }
                }
            }
            .onDisappear {
                FirebaseSyncService.shared.detachChatListener()
            }
        }
    }

    private func sendMessage() {
        let text = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        let df = DateFormatter()
        df.dateFormat = "HH:mm"
        let msg = ChatMessage(
            id: String(Int64(Date().timeIntervalSince1970 * 1000)),
            senderName: senderName.isEmpty ? (isDriver ? "전담 가드" : "보호자님") : senderName,
            isDriver: isDriver,
            messageText: text,
            timestamp: df.string(from: Date()),
            createdAt: Int64(Date().timeIntervalSince1970 * 1000)
        )
        draftText = ""
        if !FirebaseSyncService.shared.isConfigured {
            messages.append(msg)
        } else {
            FirebaseSyncService.shared.sendChatMessage(orderId: order.id, message: msg) { _ in }
        }
    }
}
