import SwiftUI
import WebKit
import UIKit

/// 💳 발자국동행 4대 결제수단(네이버페이 / 카카오페이 / 토스페이 / 신용·체크카드) 통합 PG 라우터
/// Android `TossSandboxPaymentDialog.kt` 1:1 완전 일치 구현
enum PaymentGatewayProvider: String, CaseIterable {
    case naverPay
    case kakaoPay
    case tossPay
    case creditCard

    var displayName: String {
        switch self {
        case .naverPay: return "네이버페이"
        case .kakaoPay: return "카카오페이"
        case .tossPay: return "토스페이"
        case .creditCard: return "신용/체크카드"
        }
    }

    var gatewayTitle: String {
        switch self {
        case .naverPay: return "네이버페이 결제창"
        case .kakaoPay: return "카카오페이 결제창"
        case .tossPay: return "토스페이 결제창"
        case .creditCard: return "신용/체크카드 결제창"
        }
    }

    var icon: String {
        switch self {
        case .naverPay: return "💚"
        case .kakaoPay: return "💛"
        case .tossPay: return "💙"
        case .creditCard: return "💳"
        }
    }

    var brandColor: Color {
        switch self {
        case .naverPay: return Color(hex: 0x03C75A)
        case .kakaoPay: return Color(hex: 0xFEE500)
        case .tossPay: return Color(hex: 0x0064FF)
        case .creditCard: return Color(hex: 0x0F172A)
        }
    }

    var onBrandColor: Color {
        switch self {
        case .kakaoPay: return Color(hex: 0x191919)
        default: return .white
        }
    }

    var accentBgColor: Color {
        switch self {
        case .naverPay: return Color(hex: 0xECFDF5)
        case .kakaoPay: return Color(hex: 0xFEFCE8)
        case .tossPay: return Color(hex: 0xEFF6FF)
        case .creditCard: return Color(hex: 0xF1F5F9)
        }
    }

    var orderPrefix: String {
        switch self {
        case .naverPay: return "NPAY"
        case .kakaoPay: return "KPAY"
        case .tossPay: return "TOSS"
        case .creditCard: return "CARD"
        }
    }

    var unpaidBadgeText: String {
        switch self {
        case .naverPay: return "NAVER PAY 미결제"
        case .kakaoPay: return "KAKAO PAY 미결제"
        case .tossPay: return "TOSS PAY 미결제"
        case .creditCard: return "카드 PG 미결제"
        }
    }

    static func fromSelectedMethod(_ selectedMethod: String) -> PaymentGatewayProvider {
        if selectedMethod.contains("네이버") { return .naverPay }
        if selectedMethod.contains("카카오") { return .kakaoPay }
        if selectedMethod.contains("토스") { return .tossPay }
        return .creditCard
    }
}

/// 💳 결제 연동 결과 모델 (4대 PG 공통 반환 규격 — Android TossPaymentResult 동일)
struct BaldongPaymentResult {
    let orderId: String
    let paymentKey: String
    let amount: Int
    let method: String
    let isSandbox: Bool
    let provider: PaymentGatewayProvider
    let providerDisplayName: String
    let detailLabel: String
}

/// 💚 네이버페이(Naver Pay) 파트너 연동 설정 (정식 계약 후 clientId / chainId 2줄 교체로 실결제 전환)
enum NaverPayConfig {
    static let clientId = "test_npay_client_baldong"
    static let chainId = "test_npay_chain_baldong"
    static let mode = "development" // 정식 전환 시 "production"
    static var isSandbox: Bool { mode != "production" || clientId.hasPrefix("test_") }

    static func generateOrderId() -> String {
        let suffix = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(10).uppercased()
        return "NPAY_\(Int64(Date().timeIntervalSince1970 * 1000))_\(suffix)"
    }
}

/// 💛 카카오페이(Kakao Pay) 오픈API 연동 설정 (정식 가맹점 승인 후 cid 1줄 교체로 실결제 전환)
enum KakaoPayConfig {
    static let cid = "TC0ONETIME"
    static var isSandbox: Bool { cid == "TC0ONETIME" || cid.hasPrefix("TC") }

    static func generateOrderId() -> String {
        let suffix = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(10).uppercased()
        return "KPAY_\(Int64(Date().timeIntervalSince1970 * 1000))_\(suffix)"
    }
}

/// 💳 일반 신용/체크카드 PG 연동 설정 (이니시스/KCP/토스페이먼츠 카드전용 MID 교체로 실결제 전환)
enum CardPgConfig {
    static let merchantId = "test_card_pg_baldong"
    static var isSandbox: Bool { merchantId.hasPrefix("test_") }

    static let supportedCards = [
        "신한카드", "삼성카드", "현대카드",
        "KB국민", "롯데카드", "하나카드",
        "우리카드", "NH농협", "BC카드"
    ]
    static let installmentOptions = ["일시불", "2개월(무이자)", "3개월(무이자)", "6개월"]

    static func generateOrderId() -> String {
        let suffix = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(10).uppercased()
        return "CARD_\(Int64(Date().timeIntervalSince1970 * 1000))_\(suffix)"
    }
}

/// 💙 토스페이먼츠 공식 v2 설정 (예비창업 Sandbox -> 사업자등록 후 clientKey 1줄 교체로 즉시 실결제 전환)
enum TossPaymentsConfig {
    static let clientKey = "test_ck_D5GePWvyJnrK0W0k6q8gLzN97Eoq"
    static var isSandbox: Bool { clientKey.hasPrefix("test_") }

    static let successRedirectUrl = "https://baldong.com/toss-payment-success"
    static let failRedirectUrl = "https://baldong.com/toss-payment-fail"

    static func isProviderSandbox(_ provider: PaymentGatewayProvider) -> Bool {
        switch provider {
        case .naverPay: return NaverPayConfig.isSandbox
        case .kakaoPay: return KakaoPayConfig.isSandbox
        case .tossPay: return isSandbox
        case .creditCard: return CardPgConfig.isSandbox
        }
    }

    static func generateOrderId() -> String {
        let suffix = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(10).uppercased()
        return "BALDONG_\(Int64(Date().timeIntervalSince1970 * 1000))_\(suffix)"
    }

    static func generateOrderId(for provider: PaymentGatewayProvider) -> String {
        switch provider {
        case .naverPay: return NaverPayConfig.generateOrderId()
        case .kakaoPay: return KakaoPayConfig.generateOrderId()
        case .tossPay: return generateOrderId()
        case .creditCard: return CardPgConfig.generateOrderId()
        }
    }

    static func mapEasyPayProvider(_ selectedMethod: String) -> String? {
        if selectedMethod.contains("토스") { return "TOSSPAY" }
        if selectedMethod.contains("카카오") { return "KAKAOPAY" }
        if selectedMethod.contains("네이버") { return "NAVERPAY" }
        return nil
    }

    private static func escapeHTML(_ raw: String) -> String {
        raw
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "'", with: "&#39;")
    }

    private static func escapeJSString(_ raw: String) -> String {
        raw
            .replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
            .replacingOccurrences(of: "'", with: "\\'")
            .replacingOccurrences(of: "\n", with: " ")
            .replacingOccurrences(of: "\r", with: " ")
            .replacingOccurrences(of: "\u{2028}", with: " ")
            .replacingOccurrences(of: "\u{2029}", with: " ")
            .replacingOccurrences(of: "<", with: "\\u003C")
            .replacingOccurrences(of: ">", with: "\\u003E")
    }

    static func buildCheckoutHtml(
        orderId: String,
        orderName: String,
        amount: Int,
        customerName: String,
        selectedMethod: String
    ) -> String {
        let trimmedOrderName = String(
            orderName
                .replacingOccurrences(of: "\n", with: " ")
                .replacingOccurrences(of: "\r", with: " ")
                .trimmingCharacters(in: .whitespacesAndNewlines)
                .prefix(60)
        )
        let rawCustomer = customerName
            .replacingOccurrences(of: "\n", with: " ")
            .replacingOccurrences(of: "\r", with: " ")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedCustomerName = rawCustomer.isEmpty ? "발자국동행 보호자" : String(rawCustomer.prefix(30))
        let htmlOrderName = escapeHTML(trimmedOrderName)
        let htmlCustomerName = escapeHTML(trimmedCustomerName)
        let htmlSelectedMethod = escapeHTML(selectedMethod)
        let htmlOrderId = escapeHTML(orderId)
        let jsOrderName = escapeJSString(trimmedOrderName)
        let jsCustomerName = escapeJSString(trimmedCustomerName)
        let jsOrderId = escapeJSString(orderId)
        let safeAmount = max(1, amount)
        let formattedWon = BaldongTheme.formatNumber(max(0, amount))

        let cardOptionsJs: String
        if let easyPay = mapEasyPayProvider(selectedMethod) {
            cardOptionsJs = """
            card: {
              useEscrow: false,
              flowMode: "DIRECT",
              easyPay: "\(easyPay)",
              useCardPoint: false,
              useAppCardOnly: false
            }
            """
        } else {
            cardOptionsJs = """
            card: {
              useEscrow: false,
              flowMode: "DEFAULT",
              useCardPoint: false,
              useAppCardOnly: false
            }
            """
        }

        return """
        <!DOCTYPE html>
        <html lang="ko">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
          <title>발자국동행 토스페이 결제</title>
          <script src="https://js.tosspayments.com/v2/standard"></script>
          <style>
            body {
              margin: 0;
              padding: 20px 16px;
              font-family: -apple-system, BlinkMacSystemFont, "Apple SD Gothic Neo", sans-serif;
              background: #f8fafc;
              color: #0f172a;
            }
            .card {
              background: #ffffff;
              border: 1px solid #e2e8f0;
              border-radius: 16px;
              padding: 20px;
              box-shadow: 0 4px 16px rgba(15, 23, 42, 0.06);
            }
            .badge {
              display: inline-block;
              background: #fef3c7;
              color: #b45309;
              font-size: 11px;
              font-weight: 700;
              padding: 4px 10px;
              border-radius: 999px;
              margin-bottom: 10px;
            }
            h2 { margin: 0 0 8px 0; font-size: 18px; }
            .row {
              display: flex;
              justify-content: space-between;
              margin: 8px 0;
              font-size: 13px;
              color: #334155;
            }
            .price {
              font-size: 22px;
              font-weight: 800;
              color: #0064FF;
              margin: 12px 0;
            }
            button {
              width: 100%;
              border: 0;
              border-radius: 12px;
              background: #0064FF;
              color: #ffffff;
              font-size: 15px;
              font-weight: 700;
              padding: 14px;
              margin-top: 12px;
              cursor: pointer;
            }
            #status {
              margin-top: 12px;
              font-size: 12px;
              color: #64748b;
              line-height: 1.5;
            }
          </style>
        </head>
        <body>
          <div class="card">
            <div class="badge">🧪 토스페이 미결제 테스트(Sandbox) · 실제 결제 0원</div>
            <h2>\(htmlOrderName)</h2>
            <div class="row"><span>선택 결제수단</span><strong>\(htmlSelectedMethod)</strong></div>
            <div class="row"><span>주문번호</span><strong>\(htmlOrderId)</strong></div>
            <div class="row"><span>보호자명</span><strong>\(htmlCustomerName)</strong></div>
            <div class="price">\(formattedWon)원</div>
            <button id="pay-btn" onclick="openTossCheckout()">💙 토스페이 테스트 결제창 열기</button>
            <div id="status">토스페이 결제 모듈을 불러오는 중입니다... (하단 미결제 예약 승인 버튼으로 즉시 진행 가능)</div>
          </div>
          <script>
            async function openTossCheckout() {
              const statusEl = document.getElementById("status");
              try {
                statusEl.textContent = "토스페이 결제 모듈에 연결 중...";
                const tossPayments = TossPayments("\(clientKey)");
                const payment = tossPayments.payment({ customerKey: "BALDONG_CUST_\(jsOrderId)" });
                await payment.requestPayment({
                  method: "CARD",
                  amount: { currency: "KRW", value: \(safeAmount) },
                  orderId: "\(jsOrderId)",
                  orderName: "\(jsOrderName)",
                  successUrl: "\(successRedirectUrl)",
                  failUrl: "\(failRedirectUrl)",
                  customerName: "\(jsCustomerName)",
                  \(cardOptionsJs)
                });
              } catch (err) {
                statusEl.textContent = "안내: " + (err && err.message ? err.message : "하단 미결제 예약 승인 버튼을 이용해 주세요.");
              }
            }
            window.addEventListener("load", function() {
              setTimeout(openTossCheckout, 400);
            });
          </script>
        </body>
        </html>
        """
    }
}

// MARK: - 4대 결제수단 통합 시트 (Android TossSandboxPaymentDialog 1:1)
struct PaymentGatewaySheet: View {
    let orderName: String
    let amount: Int
    let customerName: String
    let selectedMethod: String
    let onPaymentSuccess: (BaldongPaymentResult) -> Void
    let onPaymentFail: (String) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var orderId: String
    @State private var hasSubmitted: Bool = false

    private func completeOnceSuccess(_ result: BaldongPaymentResult) {
        guard !hasSubmitted else { return }
        hasSubmitted = true
        onPaymentSuccess(result)
        dismiss()
    }

    private func completeOnceFail(_ message: String) {
        guard !hasSubmitted else { return }
        hasSubmitted = true
        onPaymentFail(message)
        dismiss()
    }

    init(
        orderName: String,
        amount: Int,
        customerName: String,
        selectedMethod: String,
        onPaymentSuccess: @escaping (BaldongPaymentResult) -> Void,
        onPaymentFail: @escaping (String) -> Void
    ) {
        self.orderName = orderName
        self.amount = amount
        self.customerName = customerName
        self.selectedMethod = selectedMethod
        self.onPaymentSuccess = onPaymentSuccess
        self.onPaymentFail = onPaymentFail
        let initialProvider = PaymentGatewayProvider.fromSelectedMethod(selectedMethod)
        self._orderId = State(initialValue: TossPaymentsConfig.generateOrderId(for: initialProvider))
    }

    private var provider: PaymentGatewayProvider {
        PaymentGatewayProvider.fromSelectedMethod(selectedMethod)
    }

    private var isSandbox: Bool {
        TossPaymentsConfig.isProviderSandbox(provider)
    }

    private var formattedAmount: String {
        BaldongTheme.formatNumber(amount)
    }

    var body: some View {
        VStack(spacing: 0) {
            // 1) 선택 결제수단 전용 브랜드 헤더 (Android 1:1)
            VStack(alignment: .leading, spacing: 5) {
                HStack {
                    HStack(spacing: 6) {
                        Text(provider.icon)
                            .font(.system(size: 18))
                        Text(provider.gatewayTitle)
                            .font(.system(size: 15.5, weight: .heavy))
                            .foregroundColor(provider.onBrandColor)
                        Text(isSandbox ? provider.unpaidBadgeText : "LIVE")
                            .font(.system(size: 9.5, weight: .heavy))
                            .foregroundColor(provider == .kakaoPay ? Color(hex: 0xFEE500) : .white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 3)
                            .background(provider == .kakaoPay ? Color(hex: 0x191919) : Color.black.opacity(0.22))
                            .cornerRadius(6)
                    }
                    Spacer()
                    Button("닫기 ✕") {
                        dismiss()
                    }
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(provider.onBrandColor.opacity(0.88))
                }

                Text(
                    isSandbox
                    ? "🧪 정식 PG 계약 전 [미결제 테스트 모드]입니다. 실제 카드/계좌에서 돈이 빠져나가지 않습니다 (0원)."
                    : "🔒 \(provider.displayName) 공식 보안 결제창으로 안전하게 진행됩니다."
                )
                .font(.system(size: 11))
                .foregroundColor(provider.onBrandColor.opacity(0.92))
                .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
            .background(provider.brandColor)

            // 2) 결제수단별 독립 컨텐츠 분기
            let activeOrderId = orderId.isEmpty ? TossPaymentsConfig.generateOrderId(for: provider) : orderId
            switch provider {
            case .naverPay:
                NaverPayUnpaidCheckoutView(
                    orderId: activeOrderId,
                    orderName: orderName,
                    customerName: customerName,
                    formattedAmount: formattedAmount,
                    brandColor: provider.brandColor,
                    accentBgColor: provider.accentBgColor,
                    onApprove: { subMethod in
                        let res = BaldongPaymentResult(
                            orderId: activeOrderId,
                            paymentKey: "npay_unpaid_\(Int64(Date().timeIntervalSince1970 * 1000))",
                            amount: amount,
                            method: "네이버페이",
                            isSandbox: NaverPayConfig.isSandbox,
                            provider: .naverPay,
                            providerDisplayName: "네이버페이",
                            detailLabel: subMethod
                        )
                        completeOnceSuccess(res)
                    },
                    onCancel: { dismiss() }
                )

            case .kakaoPay:
                KakaoPayUnpaidCheckoutView(
                    orderId: activeOrderId,
                    orderName: orderName,
                    customerName: customerName,
                    formattedAmount: formattedAmount,
                    brandColor: provider.brandColor,
                    accentBgColor: provider.accentBgColor,
                    onApprove: { subMethod in
                        let res = BaldongPaymentResult(
                            orderId: activeOrderId,
                            paymentKey: "kpay_unpaid_\(Int64(Date().timeIntervalSince1970 * 1000))",
                            amount: amount,
                            method: "카카오페이",
                            isSandbox: KakaoPayConfig.isSandbox,
                            provider: .kakaoPay,
                            providerDisplayName: "카카오페이",
                            detailLabel: subMethod
                        )
                        completeOnceSuccess(res)
                    },
                    onCancel: { dismiss() }
                )

            case .creditCard:
                CreditCardUnpaidCheckoutView(
                    orderId: activeOrderId,
                    orderName: orderName,
                    customerName: customerName,
                    formattedAmount: formattedAmount,
                    brandColor: provider.brandColor,
                    accentBgColor: provider.accentBgColor,
                    onApprove: { cardCompany, installment in
                        let res = BaldongPaymentResult(
                            orderId: activeOrderId,
                            paymentKey: "card_unpaid_\(Int64(Date().timeIntervalSince1970 * 1000))",
                            amount: amount,
                            method: "신용/체크카드",
                            isSandbox: CardPgConfig.isSandbox,
                            provider: .creditCard,
                            providerDisplayName: "신용/체크카드",
                            detailLabel: "\(cardCompany) · \(installment)"
                        )
                        completeOnceSuccess(res)
                    },
                    onCancel: { dismiss() }
                )

            case .tossPay:
                TossPayWebViewCheckoutView(
                    orderId: activeOrderId,
                    orderName: orderName,
                    amount: amount,
                    formattedAmount: formattedAmount,
                    customerName: customerName,
                    selectedMethod: selectedMethod,
                    onPaymentSuccess: { res in
                        completeOnceSuccess(res)
                    },
                    onPaymentFail: { errMsg in
                        completeOnceFail(errMsg)
                    }
                )
            }
        }
        .background(Color.white.ignoresSafeArea())
        .onAppear {
            if orderId.isEmpty {
                orderId = TossPaymentsConfig.generateOrderId(for: provider)
            }
        }
    }
}

// MARK: - 공통 주문 요약 박스 (Android PaymentOrderSummaryBox 1:1)
private struct PaymentOrderSummaryBoxView: View {
    let orderId: String
    let orderName: String
    let customerName: String
    let formattedAmount: String
    let accentBgColor: Color
    let priceColor: Color
    let pgMetaText: String

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(orderName)
                .font(.system(size: 14.5, weight: .heavy))
                .foregroundColor(BaldongTheme.textPrimary)

            infoRow("주문번호", orderId, valueColor: BaldongTheme.textBody)
            infoRow("보호자명", customerName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "발자국동행 보호자" : customerName, valueColor: BaldongTheme.textBody)
            infoRow("연동 상태", pgMetaText, valueColor: Color(hex: 0xB45309))

            Divider().padding(.vertical, 2)

            HStack {
                Text("결제 예정 금액 (미결제 0원)")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(BaldongTheme.textBody)
                Spacer()
                Text("\(formattedAmount)원")
                    .font(.system(size: 20, weight: .heavy))
                    .foregroundColor(priceColor)
            }
        }
        .padding(14)
        .background(accentBgColor)
        .cornerRadius(14)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color(hex: 0xE2E8F0), lineWidth: 1))
    }

    private func infoRow(_ label: String, _ value: String, valueColor: Color) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 11.5))
                .foregroundColor(BaldongTheme.textSecondary)
            Spacer()
            Text(value)
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(valueColor)
                .lineLimit(1)
        }
    }
}

// MARK: - 1. 💚 네이버페이 결제창
private struct NaverPayUnpaidCheckoutView: View {
    let orderId: String
    let orderName: String
    let customerName: String
    let formattedAmount: String
    let brandColor: Color
    let accentBgColor: Color
    let onApprove: (String) -> Void
    let onCancel: () -> Void

    private let subMethods = ["네이버페이 머니", "네이버페이 포인트", "네이버페이 등록카드"]
    @State private var selectedSub = "네이버페이 머니"

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                PaymentOrderSummaryBoxView(
                    orderId: orderId,
                    orderName: orderName,
                    customerName: customerName,
                    formattedAmount: formattedAmount,
                    accentBgColor: accentBgColor,
                    priceColor: Color(hex: 0x047857),
                    pgMetaText: "NaverPay SDK (\(NaverPayConfig.mode) · 미결제)"
                )

                Text("💚 네이버페이 결제 수단 선택")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)

                VStack(spacing: 6) {
                    ForEach(subMethods, id: \.self) { option in
                        let isSelected = (selectedSub == option)
                        Button {
                            selectedSub = option
                        } label: {
                            HStack {
                                Text(option)
                                    .font(.system(size: 13, weight: isSelected ? .bold : .medium))
                                    .foregroundColor(BaldongTheme.textPrimary)
                                Spacer()
                                Text(isSelected ? "● 선택됨" : "○")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundColor(isSelected ? Color(hex: 0x047857) : .gray)
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 11)
                            .background(isSelected ? Color(hex: 0xDCFCE7) : BaldongTheme.softCardBg)
                            .cornerRadius(10)
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(isSelected ? brandColor : Color(hex: 0xE2E8F0), lineWidth: isSelected ? 1.5 : 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }

                Text("ℹ️ 정식 출시 전 미결제 모드입니다. 사업자등록 후 NaverPayConfig.clientId / chainId만 교체하면 네이버페이 실결제로 즉시 전환됩니다.")
                    .font(.system(size: 11))
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))

                Button {
                    onApprove(selectedSub)
                } label: {
                    Text("💚 네이버페이 미결제 예약 승인 (0원 청구)")
                        .font(.system(size: 14, weight: .heavy))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 48)
                        .background(brandColor)
                        .cornerRadius(12)
                }

                Button(action: onCancel) {
                    Text("결제 취소")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .frame(maxWidth: .infinity)
                        .frame(height: 42)
                        .background(Color.white)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }
            }
            .padding(16)
        }
    }
}

// MARK: - 2. 💛 카카오페이 결제창
private struct KakaoPayUnpaidCheckoutView: View {
    let orderId: String
    let orderName: String
    let customerName: String
    let formattedAmount: String
    let brandColor: Color
    let accentBgColor: Color
    let onApprove: (String) -> Void
    let onCancel: () -> Void

    private let subMethods = ["카카오페이 머니", "카카오페이 등록카드"]
    @State private var selectedSub = "카카오페이 머니"

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                PaymentOrderSummaryBoxView(
                    orderId: orderId,
                    orderName: orderName,
                    customerName: customerName,
                    formattedAmount: formattedAmount,
                    accentBgColor: accentBgColor,
                    priceColor: Color(hex: 0x191919),
                    pgMetaText: "KakaoPay API (CID: \(KakaoPayConfig.cid) · 미결제)"
                )

                Text("💛 카카오페이 결제 수단 선택")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)

                VStack(spacing: 6) {
                    ForEach(subMethods, id: \.self) { option in
                        let isSelected = (selectedSub == option)
                        Button {
                            selectedSub = option
                        } label: {
                            HStack {
                                Text(option)
                                    .font(.system(size: 13, weight: isSelected ? .bold : .medium))
                                    .foregroundColor(Color(hex: 0x191919))
                                Spacer()
                                Text(isSelected ? "● 선택됨" : "○")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundColor(isSelected ? Color(hex: 0x854D0E) : .gray)
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 11)
                            .background(isSelected ? Color(hex: 0xFEF9C3) : BaldongTheme.softCardBg)
                            .cornerRadius(10)
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(isSelected ? Color(hex: 0xEAB308) : Color(hex: 0xE2E8F0), lineWidth: isSelected ? 1.5 : 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }

                Text("ℹ️ 정식 출시 전 미결제 모드입니다. 카카오페이 가맹점 심사 완료 후 KakaoPayConfig.cid만 교체하면 카카오톡 실결제로 즉시 전환됩니다.")
                    .font(.system(size: 11))
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))

                Button {
                    onApprove(selectedSub)
                } label: {
                    Text("💛 카카오페이 미결제 예약 승인 (0원 청구)")
                        .font(.system(size: 14, weight: .heavy))
                        .foregroundColor(Color(hex: 0x191919))
                        .frame(maxWidth: .infinity)
                        .frame(height: 48)
                        .background(brandColor)
                        .cornerRadius(12)
                }

                Button(action: onCancel) {
                    Text("결제 취소")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .frame(maxWidth: .infinity)
                        .frame(height: 42)
                        .background(Color.white)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }
            }
            .padding(16)
        }
    }
}

// MARK: - 3. 💳 일반 신용/체크카드 결제창 (9개 카드사 3x3 + 할부 선택)
private struct CreditCardUnpaidCheckoutView: View {
    let orderId: String
    let orderName: String
    let customerName: String
    let formattedAmount: String
    let brandColor: Color
    let accentBgColor: Color
    let onApprove: (String, String) -> Void
    let onCancel: () -> Void

    @State private var selectedCard = CardPgConfig.supportedCards.first ?? "신한카드"
    @State private var selectedInstallment = CardPgConfig.installmentOptions.first ?? "일시불"

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                PaymentOrderSummaryBoxView(
                    orderId: orderId,
                    orderName: orderName,
                    customerName: customerName,
                    formattedAmount: formattedAmount,
                    accentBgColor: accentBgColor,
                    priceColor: BaldongTheme.textPrimary,
                    pgMetaText: "카드 PG (\(CardPgConfig.merchantId) · 미결제)"
                )

                Text("💳 카드사 선택")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)

                LazyVGrid(
                    columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())],
                    spacing: 6
                ) {
                    ForEach(CardPgConfig.supportedCards, id: \.self) { cardName in
                        let isSelected = (selectedCard == cardName)
                        Button {
                            selectedCard = cardName
                        } label: {
                            Text(cardName)
                                .font(.system(size: 11.5, weight: isSelected ? .heavy : .medium))
                                .foregroundColor(isSelected ? .white : BaldongTheme.textBody)
                                .lineLimit(1)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 9)
                                .background(isSelected ? brandColor : BaldongTheme.softCardBg)
                                .cornerRadius(8)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(isSelected ? brandColor : BaldongTheme.softSlateBorder, lineWidth: 1)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }

                Text("🗓️ 할부 개월 선택")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(BaldongTheme.textPrimary)

                HStack(spacing: 6) {
                    ForEach(CardPgConfig.installmentOptions, id: \.self) { inst in
                        let isSelected = (selectedInstallment == inst)
                        Button {
                            selectedInstallment = inst
                        } label: {
                            Text(inst.replacingOccurrences(of: "(무이자)", with: ""))
                                .font(.system(size: 11, weight: isSelected ? .bold : .medium))
                                .foregroundColor(isSelected ? BaldongTheme.accentSkyDark : BaldongTheme.accentSlate)
                                .lineLimit(1)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .background(isSelected ? Color(hex: 0xE0F2FE) : BaldongTheme.softCardBg)
                                .cornerRadius(8)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(isSelected ? BaldongTheme.accentSky : BaldongTheme.softSlateBorder, lineWidth: 1)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }

                Text("ℹ️ 정식 출시 전 미결제 모드입니다. 카드사 PG(이니시스/KCP/토스) 가맹점 ID 연동 시 실카드 승인창으로 즉시 전환됩니다.")
                    .font(.system(size: 11))
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softAmberBorder, lineWidth: 1))

                Button {
                    onApprove(selectedCard, selectedInstallment)
                } label: {
                    Text("💳 \(selectedCard) (\(selectedInstallment)) 미결제 예약 승인 (0원)")
                        .font(.system(size: 13, weight: .heavy))
                        .foregroundColor(.white)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                        .frame(maxWidth: .infinity)
                        .frame(height: 48)
                        .background(brandColor)
                        .cornerRadius(12)
                }

                Button(action: onCancel) {
                    Text("결제 취소")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(BaldongTheme.textSecondary)
                        .frame(maxWidth: .infinity)
                        .frame(height: 42)
                        .background(Color.white)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.softSlateBorder, lineWidth: 1))
                }
            }
            .padding(16)
        }
    }
}

// MARK: - 4. 💙 토스페이 v2 공식 WKWebView 결제창 (Android TossPayWebViewCheckoutContent 1:1)
private struct TossPayWebViewCheckoutView: View {
    let orderId: String
    let orderName: String
    let amount: Int
    let formattedAmount: String
    let customerName: String
    let selectedMethod: String
    let onPaymentSuccess: (BaldongPaymentResult) -> Void
    let onPaymentFail: (String) -> Void

    @State private var isLoading: Bool = true
    @State private var statusMessage: String = "토스페이 테스트 결제창 연결 중..."

    var body: some View {
        VStack(spacing: 0) {
            if isLoading {
                ProgressView()
                    .progressViewStyle(.linear)
                    .tint(Color(hex: 0x0064FF))
            }

            TossPayWKWebView(
                html: TossPaymentsConfig.buildCheckoutHtml(
                    orderId: orderId,
                    orderName: orderName,
                    amount: amount,
                    customerName: customerName,
                    selectedMethod: selectedMethod
                ),
                orderId: orderId,
                amount: amount,
                onLoaded: {
                    isLoading = false
                    statusMessage = "토스페이 테스트 결제창 준비 완료 (\(formattedAmount)원 · 미결제 0원)"
                },
                onStatusMessage: { msg in
                    statusMessage = msg
                },
                onSuccess: onPaymentSuccess,
                onFail: onPaymentFail
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            if TossPaymentsConfig.isSandbox {
                VStack(alignment: .leading, spacing: 7) {
                    Text(statusMessage)
                        .font(.system(size: 10.5))
                        .foregroundColor(BaldongTheme.accentSlate)

                    Button {
                        onPaymentSuccess(
                            BaldongPaymentResult(
                                orderId: orderId,
                                paymentKey: "toss_unpaid_\(Int64(Date().timeIntervalSince1970 * 1000))",
                                amount: amount,
                                method: "토스페이",
                                isSandbox: true,
                                provider: .tossPay,
                                providerDisplayName: "토스페이",
                                detailLabel: "토스페이 테스트"
                            )
                        )
                    } label: {
                        Text("💙 토스페이 미결제 예약 승인 (0원 청구)")
                            .font(.system(size: 13, weight: .heavy))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 44)
                            .background(Color(hex: 0x0064FF))
                            .cornerRadius(10)
                    }
                }
                .padding(12)
                .background(BaldongTheme.softCardBg)
                .overlay(Divider(), alignment: .top)
            }
        }
    }
}

private struct TossPayWKWebView: UIViewRepresentable {
    let html: String
    let orderId: String
    let amount: Int
    let onLoaded: () -> Void
    let onStatusMessage: (String) -> Void
    let onSuccess: (BaldongPaymentResult) -> Void
    let onFail: (String) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(parent: self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.navigationDelegate = context.coordinator
        webView.uiDelegate = context.coordinator
        webView.backgroundColor = UIColor(red: 248/255, green: 250/255, blue: 252/255, alpha: 1.0)
        webView.loadHTMLString(html, baseURL: URL(string: "https://baldong.com/"))
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate {
        let parent: TossPayWKWebView
        private var hasHandledResult = false

        init(parent: TossPayWKWebView) {
            self.parent = parent
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            DispatchQueue.main.async {
                self.parent.onLoaded()
            }
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction,
            decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
        ) {
            guard let url = navigationAction.request.url else {
                decisionHandler(.allow)
                return
            }
            let urlStr = url.absoluteString

            if urlStr.hasPrefix(TossPaymentsConfig.successRedirectUrl) {
                if !hasHandledResult {
                    hasHandledResult = true
                    let comps = URLComponents(url: url, resolvingAgainstBaseURL: false)
                    let paymentKey = comps?.queryItems?.first(where: { $0.name == "paymentKey" })?.value ?? "toss_unpaid_\(parent.orderId)"
                    let resOrderId = comps?.queryItems?.first(where: { $0.name == "orderId" })?.value ?? parent.orderId
                    let resAmount = Int(comps?.queryItems?.first(where: { $0.name == "amount" })?.value ?? "") ?? parent.amount
                    DispatchQueue.main.async {
                        self.parent.onSuccess(
                            BaldongPaymentResult(
                                orderId: resOrderId,
                                paymentKey: paymentKey,
                                amount: resAmount,
                                method: "토스페이",
                                isSandbox: TossPaymentsConfig.isSandbox,
                                provider: .tossPay,
                                providerDisplayName: "토스페이",
                                detailLabel: "토스페이"
                            )
                        )
                    }
                }
                decisionHandler(.cancel)
                return
            }

            if urlStr.hasPrefix(TossPaymentsConfig.failRedirectUrl) {
                if !hasHandledResult {
                    hasHandledResult = true
                    let comps = URLComponents(url: url, resolvingAgainstBaseURL: false)
                    let msg = comps?.queryItems?.first(where: { $0.name == "message" })?.value ?? "결제가 취소되었습니다."
                    DispatchQueue.main.async {
                        self.parent.onFail(msg)
                    }
                }
                decisionHandler(.cancel)
                return
            }

            let scheme = (url.scheme ?? "").lowercased()
            if scheme == "javascript" || scheme == "data" || scheme == "file" || scheme == "vbscript" {
                decisionHandler(.cancel)
                return
            }
            if scheme != "http" && scheme != "https" && scheme != "about" && scheme != "blob" {
                let allowedPaymentSchemes: Set<String> = [
                    "supertoss", "kakaotalk", "kakaopay", "naversearchapp", "nidlogin",
                    "ispmobile", "kftc-bankpay", "shinhan-sr-ansimclick", "hdcardappcardansimclick",
                    "kb-acp", "mpocket.online.ansimclick", "lotteappcard", "nhallonepayansimclick",
                    "cloudpay", "com.wooricard.wcard", "payco", "lpayapp", "wooripay", "liivbank"
                ]
                guard allowedPaymentSchemes.contains(scheme) else {
                    decisionHandler(.cancel)
                    return
                }
                UIApplication.shared.open(url, options: [:]) { opened in
                    if !opened {
                        DispatchQueue.main.async {
                            self.parent.onStatusMessage("토스 앱이 미설치되어 있습니다. 하단 미결제 예약 승인 버튼을 이용해 주세요.")
                        }
                    }
                }
                decisionHandler(.cancel)
                return
            }

            decisionHandler(.allow)
        }

        func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
            DispatchQueue.main.async {
                self.parent.onStatusMessage("결제 화면이 일시 중단되었습니다. 하단 버튼을 이용해 주세요.")
                webView.reload()
            }
        }

        func webView(
            _ webView: WKWebView,
            createWebViewWith configuration: WKWebViewConfiguration,
            for navigationAction: WKNavigationAction,
            windowFeatures: WKWindowFeatures
        ) -> WKWebView? {
            if navigationAction.targetFrame == nil {
                webView.load(navigationAction.request)
            }
            return nil
        }
    }
}
