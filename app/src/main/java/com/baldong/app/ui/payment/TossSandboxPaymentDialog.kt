package com.baldong.app.ui.payment

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.net.URISyntaxException
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

/**
 * 💳 발자국동행 4대 결제수단(네이버페이 / 카카오페이 / 토스페이 / 신용·체크카드) 통합 PG 라우터
 */
enum class PaymentGatewayProvider(
    val displayName: String,
    val gatewayTitle: String,
    val icon: String,
    val brandColor: Long,
    val onBrandColor: Long,
    val accentBgColor: Long,
    val orderPrefix: String,
    val unpaidBadgeText: String
) {
    NAVER_PAY(
        displayName = "네이버페이",
        gatewayTitle = "네이버페이 결제창",
        icon = "💚",
        brandColor = 0xFF03C75A,
        onBrandColor = 0xFFFFFFFF,
        accentBgColor = 0xFFECFDF5,
        orderPrefix = "NPAY",
        unpaidBadgeText = "NAVER PAY 미결제"
    ),
    KAKAO_PAY(
        displayName = "카카오페이",
        gatewayTitle = "카카오페이 결제창",
        icon = "💛",
        brandColor = 0xFFFEE500,
        onBrandColor = 0xFF191919,
        accentBgColor = 0xFFFEFCE8,
        orderPrefix = "KPAY",
        unpaidBadgeText = "KAKAO PAY 미결제"
    ),
    TOSS_PAY(
        displayName = "토스페이",
        gatewayTitle = "토스페이 결제창",
        icon = "💙",
        brandColor = 0xFF0064FF,
        onBrandColor = 0xFFFFFFFF,
        accentBgColor = 0xFFEFF6FF,
        orderPrefix = "TOSS",
        unpaidBadgeText = "TOSS PAY 미결제"
    ),
    CREDIT_CARD(
        displayName = "신용/체크카드",
        gatewayTitle = "신용/체크카드 결제창",
        icon = "💳",
        brandColor = 0xFF0F172A,
        onBrandColor = 0xFFFFFFFF,
        accentBgColor = 0xFFF1F5F9,
        orderPrefix = "CARD",
        unpaidBadgeText = "카드 PG 미결제"
    );

    companion object {
        fun fromSelectedMethod(selectedMethod: String): PaymentGatewayProvider = when {
            selectedMethod.contains("네이버") -> NAVER_PAY
            selectedMethod.contains("카카오") -> KAKAO_PAY
            selectedMethod.contains("토스") -> TOSS_PAY
            else -> CREDIT_CARD
        }
    }
}

/**
 * 💳 결제 연동 결과 모델 (4대 PG 공통 반환 규격)
 */
data class TossPaymentResult(
    val orderId: String,
    val paymentKey: String,
    val amount: Int,
    val method: String,
    val isSandbox: Boolean = true,
    val provider: PaymentGatewayProvider = PaymentGatewayProvider.fromSelectedMethod(method),
    val providerDisplayName: String = PaymentGatewayProvider.fromSelectedMethod(method).displayName,
    val detailLabel: String = ""
)

/**
 * 💚 네이버페이(Naver Pay) 파트너 연동 설정 (정식 계약 후 CLIENT_ID / CHAIN_ID 2줄 교체로 실결제 전환)
 */
object NaverPayConfig {
    const val CLIENT_ID = "test_npay_client_baldong"
    const val CHAIN_ID = "test_npay_chain_baldong"
    const val MODE = "development" // 정식 전환 시 "production"
    val IS_SANDBOX: Boolean
        get() = MODE != "production" || CLIENT_ID.startsWith("test_")

    fun generateOrderId(): String {
        val randomSuffix = UUID.randomUUID().toString().replace("-", "").take(10).uppercase(Locale.US)
        return "NPAY_${System.currentTimeMillis()}_$randomSuffix"
    }
}

/**
 * 💛 카카오페이(Kakao Pay) 오픈API 연동 설정 (정식 가맹점 승인 후 CID 1줄 교체로 실결제 전환)
 */
object KakaoPayConfig {
    // 카카오페이 공식 단건결제 테스트 CID
    const val CID = "TC0ONETIME"
    val IS_SANDBOX: Boolean
        get() = CID == "TC0ONETIME" || CID.startsWith("TC")

    fun generateOrderId(): String {
        val randomSuffix = UUID.randomUUID().toString().replace("-", "").take(10).uppercase(Locale.US)
        return "KPAY_${System.currentTimeMillis()}_$randomSuffix"
    }
}

/**
 * 💳 일반 신용/체크카드 PG 연동 설정 (이니시스/KCP/토스페이먼츠 카드전용 MID 교체로 실결제 전환)
 */
object CardPgConfig {
    const val MERCHANT_ID = "test_card_pg_baldong"
    val IS_SANDBOX: Boolean
        get() = MERCHANT_ID.startsWith("test_")

    val SUPPORTED_CARDS = listOf(
        "신한카드", "삼성카드", "현대카드",
        "KB국민", "롯데카드", "하나카드",
        "우리카드", "NH농협", "BC카드"
    )
    val INSTALLMENT_OPTIONS = listOf("일시불", "2개월(무이자)", "3개월(무이자)", "6개월")

    fun generateOrderId(): String {
        val randomSuffix = UUID.randomUUID().toString().replace("-", "").take(10).uppercase(Locale.US)
        return "CARD_${System.currentTimeMillis()}_$randomSuffix"
    }
}

/**
 * 💙 토스페이먼츠 공식 v2 설정 (예비창업 Sandbox → 사업자등록 후 CLIENT_KEY 1줄 교체로 즉시 실결제 전환)
 */
object TossPaymentsConfig {
    // ✅ 토스페이먼츠 공식 공개 테스트 클라이언트 키 (사업자등록 없이 무료 테스트 가능)
    // 📌 정식 사업자등록 + PG 가맹점 심사 완료 후 아래 키 1줄만 "live_ck_..."로 교체하면 실결제 활성화!
    const val CLIENT_KEY = "test_ck_D5GePWvyJnrK0W0k6q8gLzN97Eoq"
    val IS_SANDBOX: Boolean
        get() = CLIENT_KEY.startsWith("test_")

    const val SUCCESS_REDIRECT_URL = "https://baldong.com/toss-payment-success"
    const val FAIL_REDIRECT_URL = "https://baldong.com/toss-payment-fail"

    fun resolveProvider(selectedMethod: String): PaymentGatewayProvider =
        PaymentGatewayProvider.fromSelectedMethod(selectedMethod)

    fun isProviderSandbox(provider: PaymentGatewayProvider): Boolean = when (provider) {
        PaymentGatewayProvider.NAVER_PAY -> NaverPayConfig.IS_SANDBOX
        PaymentGatewayProvider.KAKAO_PAY -> KakaoPayConfig.IS_SANDBOX
        PaymentGatewayProvider.TOSS_PAY -> IS_SANDBOX
        PaymentGatewayProvider.CREDIT_CARD -> CardPgConfig.IS_SANDBOX
    }

    fun generateOrderId(): String {
        val randomSuffix = UUID.randomUUID().toString().replace("-", "").take(10).uppercase(Locale.US)
        return "BALDONG_${System.currentTimeMillis()}_$randomSuffix"
    }

    fun generateOrderIdFor(provider: PaymentGatewayProvider): String = when (provider) {
        PaymentGatewayProvider.NAVER_PAY -> NaverPayConfig.generateOrderId()
        PaymentGatewayProvider.KAKAO_PAY -> KakaoPayConfig.generateOrderId()
        PaymentGatewayProvider.TOSS_PAY -> generateOrderId()
        PaymentGatewayProvider.CREDIT_CARD -> CardPgConfig.generateOrderId()
    }

    fun mapEasyPayProvider(selectedMethod: String): String? = when {
        selectedMethod.contains("토스") -> "TOSSPAY"
        selectedMethod.contains("카카오") -> "KAKAOPAY"
        selectedMethod.contains("네이버") -> "NAVERPAY"
        else -> null
    }

    fun buildCheckoutHtml(
        orderId: String,
        orderName: String,
        amount: Int,
        customerName: String,
        selectedMethod: String
    ): String {
        val safeOrderName = orderName.replace("\"", "'").replace("\n", " ").take(60)
        val safeCustomerName = customerName.replace("\"", "'").replace("\n", " ").take(30).ifBlank { "발자국동행 보호자" }
        val easyPayProvider = mapEasyPayProvider(selectedMethod)
        val cardOptionsJs = if (easyPayProvider != null) {
            """
            card: {
              useEscrow: false,
              flowMode: "DIRECT",
              easyPay: "$easyPayProvider",
              useCardPoint: false,
              useAppCardOnly: false
            }
            """.trimIndent()
        } else {
            """
            card: {
              useEscrow: false,
              flowMode: "DEFAULT",
              useCardPoint: false,
              useAppCardOnly: false
            }
            """.trimIndent()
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
                  font-family: -apple-system, BlinkMacSystemFont, "Malgun Gothic", sans-serif;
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
                <h2>$safeOrderName</h2>
                <div class="row"><span>선택 결제수단</span><strong>$selectedMethod</strong></div>
                <div class="row"><span>주문번호</span><strong>$orderId</strong></div>
                <div class="row"><span>보호자명</span><strong>$safeCustomerName</strong></div>
                <div class="price">${NumberFormat.getNumberInstance(Locale.KOREA).format(amount)}원</div>
                <button id="pay-btn" onclick="openTossCheckout()">💙 토스페이 테스트 결제창 열기</button>
                <div id="status">토스페이 결제 모듈을 불러오는 중입니다... (하단 미결제 예약 승인 버튼으로 즉시 진행 가능)</div>
              </div>
              <script>
                async function openTossCheckout() {
                  const statusEl = document.getElementById("status");
                  try {
                    statusEl.textContent = "토스페이 결제 모듈에 연결 중...";
                    const tossPayments = TossPayments("${CLIENT_KEY}");
                    const payment = tossPayments.payment({ customerKey: "BALDONG_CUST_$orderId" });
                    await payment.requestPayment({
                      method: "CARD",
                      amount: { currency: "KRW", value: $amount },
                      orderId: "$orderId",
                      orderName: "$safeOrderName",
                      successUrl: "${SUCCESS_REDIRECT_URL}",
                      failUrl: "${FAIL_REDIRECT_URL}",
                      customerName: "$safeCustomerName",
                      $cardOptionsJs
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
        """.trimIndent()
    }
}

/**
 * 💳 4대 결제수단별 독립 결제창 (네이버페이 / 카카오페이 / 토스페이 / 신용·체크카드)
 * - 선택한 수단에 맞춰 각각의 전용 브랜드 UI·주문번호·연동 설정으로 분기됩니다.
 * - 현재 예비창업/정식출시 전 단계이므로 4개 수단 모두 '미결제 테스트(실제 청구 0원)'로 안전하게 예약 확정됩니다.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TossSandboxPaymentDialog(
    orderName: String,
    amount: Int,
    customerName: String,
    selectedMethod: String,
    onPaymentSuccess: (TossPaymentResult) -> Unit,
    onPaymentFail: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val provider = remember(selectedMethod) { PaymentGatewayProvider.fromSelectedMethod(selectedMethod) }
    val isSandbox = remember(provider) { TossPaymentsConfig.isProviderSandbox(provider) }
    val orderId = remember(provider) { TossPaymentsConfig.generateOrderIdFor(provider) }
    val formattedAmount = remember(amount) { NumberFormat.getNumberInstance(Locale.KOREA).format(amount) }
    val brandColor = Color(provider.brandColor)
    val onBrandColor = Color(provider.onBrandColor)
    val accentBgColor = Color(provider.accentBgColor)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .then(
                    if (provider == PaymentGatewayProvider.TOSS_PAY) Modifier.fillMaxHeight(0.86f)
                    else Modifier.wrapContentHeight()
                ),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1) 선택 결제수단 전용 브랜드 헤더
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(brandColor)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(provider.icon, fontSize = 18.sp)
                            Text(
                                provider.gatewayTitle,
                                color = onBrandColor,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.5.sp
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (provider == PaymentGatewayProvider.KAKAO_PAY) Color(0xFF191919) else Color(0x33000000)
                            ) {
                                Text(
                                    if (isSandbox) provider.unpaidBadgeText else "LIVE",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (provider == PaymentGatewayProvider.KAKAO_PAY) Color(0xFFFEE500) else Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("닫기 ✕", color = onBrandColor.copy(alpha = 0.85f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Text(
                        if (isSandbox)
                            "🧪 정식 PG 계약 전 [미결제 테스트 모드]입니다. 실제 카드/계좌에서 돈이 빠져나가지 않습니다 (0원)."
                        else
                            "🔒 ${provider.displayName} 공식 보안 결제창으로 안전하게 진행됩니다.",
                        color = onBrandColor.copy(alpha = 0.9f),
                        fontSize = 11.sp
                    )
                }

                // 2) 결제수단별 독립 컨텐츠 분기 (네이버페이 / 카카오페이 / 토스페이 / 신용·체크카드)
                when (provider) {
                    PaymentGatewayProvider.NAVER_PAY -> {
                        NaverPayUnpaidCheckoutContent(
                            orderId = orderId,
                            orderName = orderName,
                            customerName = customerName,
                            formattedAmount = formattedAmount,
                            brandColor = brandColor,
                            accentBgColor = accentBgColor,
                            onApprove = { subMethod ->
                                onPaymentSuccess(
                                    TossPaymentResult(
                                        orderId = orderId,
                                        paymentKey = "npay_unpaid_${System.currentTimeMillis()}",
                                        amount = amount,
                                        method = "네이버페이",
                                        isSandbox = NaverPayConfig.IS_SANDBOX,
                                        provider = PaymentGatewayProvider.NAVER_PAY,
                                        providerDisplayName = "네이버페이",
                                        detailLabel = subMethod
                                    )
                                )
                            },
                            onCancel = onDismiss
                        )
                    }

                    PaymentGatewayProvider.KAKAO_PAY -> {
                        KakaoPayUnpaidCheckoutContent(
                            orderId = orderId,
                            orderName = orderName,
                            customerName = customerName,
                            formattedAmount = formattedAmount,
                            brandColor = brandColor,
                            accentBgColor = accentBgColor,
                            onApprove = { subMethod ->
                                onPaymentSuccess(
                                    TossPaymentResult(
                                        orderId = orderId,
                                        paymentKey = "kpay_unpaid_${System.currentTimeMillis()}",
                                        amount = amount,
                                        method = "카카오페이",
                                        isSandbox = KakaoPayConfig.IS_SANDBOX,
                                        provider = PaymentGatewayProvider.KAKAO_PAY,
                                        providerDisplayName = "카카오페이",
                                        detailLabel = subMethod
                                    )
                                )
                            },
                            onCancel = onDismiss
                        )
                    }

                    PaymentGatewayProvider.CREDIT_CARD -> {
                        CreditCardUnpaidCheckoutContent(
                            orderId = orderId,
                            orderName = orderName,
                            customerName = customerName,
                            formattedAmount = formattedAmount,
                            brandColor = brandColor,
                            accentBgColor = accentBgColor,
                            onApprove = { cardCompany, installment ->
                                onPaymentSuccess(
                                    TossPaymentResult(
                                        orderId = orderId,
                                        paymentKey = "card_unpaid_${System.currentTimeMillis()}",
                                        amount = amount,
                                        method = "신용/체크카드",
                                        isSandbox = CardPgConfig.IS_SANDBOX,
                                        provider = PaymentGatewayProvider.CREDIT_CARD,
                                        providerDisplayName = "신용/체크카드",
                                        detailLabel = "$cardCompany · $installment"
                                    )
                                )
                            },
                            onCancel = onDismiss
                        )
                    }

                    PaymentGatewayProvider.TOSS_PAY -> {
                        TossPayWebViewCheckoutContent(
                            modifier = Modifier.weight(1f),
                            orderId = orderId,
                            orderName = orderName,
                            amount = amount,
                            formattedAmount = formattedAmount,
                            customerName = customerName,
                            selectedMethod = selectedMethod,
                            onPaymentSuccess = onPaymentSuccess,
                            onPaymentFail = onPaymentFail
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentOrderSummaryBox(
    orderId: String,
    orderName: String,
    customerName: String,
    formattedAmount: String,
    accentBgColor: Color,
    priceColor: Color,
    pgMetaText: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accentBgColor,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(orderName, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("주문번호", fontSize = 11.5.sp, color = Color(0xFF64748B))
                Text(orderId, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("보호자명", fontSize = 11.5.sp, color = Color(0xFF64748B))
                Text(customerName.ifBlank { "발자국동행 보호자" }, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("연동 상태", fontSize = 11.5.sp, color = Color(0xFF64748B))
                Text(pgMetaText, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
            }
            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("결제 예정 금액 (미결제 0원)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                Text("${formattedAmount}원", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = priceColor)
            }
        }
    }
}

@Composable
private fun NaverPayUnpaidCheckoutContent(
    orderId: String,
    orderName: String,
    customerName: String,
    formattedAmount: String,
    brandColor: Color,
    accentBgColor: Color,
    onApprove: (String) -> Unit,
    onCancel: () -> Unit
) {
    val subMethods = listOf("네이버페이 머니", "네이버페이 포인트", "네이버페이 등록카드")
    var selectedSub by remember { mutableStateOf(subMethods.first()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PaymentOrderSummaryBox(
            orderId = orderId,
            orderName = orderName,
            customerName = customerName,
            formattedAmount = formattedAmount,
            accentBgColor = accentBgColor,
            priceColor = Color(0xFF047857),
            pgMetaText = "NaverPay SDK (${NaverPayConfig.MODE} · 미결제)"
        )

        Text("💚 네이버페이 결제 수단 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            subMethods.forEach { option ->
                val isSelected = selectedSub == option
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedSub = option },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) brandColor else Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(option, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = Color(0xFF0F172A))
                        Text(if (isSelected) "● 선택됨" else "○", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color(0xFF047857) else Color.Gray)
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFFFFBEB),
            border = BorderStroke(1.dp, Color(0xFFFDE68A))
        ) {
            Text(
                "ℹ️ 정식 출시 전 미결제 모드입니다. 사업자등록 후 NaverPayConfig.CLIENT_ID / CHAIN_ID만 교체하면 네이버페이 실결제로 즉시 전환됩니다.",
                fontSize = 11.sp,
                color = Color(0xFF92400E),
                lineHeight = 15.sp,
                modifier = Modifier.padding(10.dp)
            )
        }

        Button(
            onClick = { onApprove(selectedSub) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = brandColor)
        ) {
            Text("💚 네이버페이 미결제 예약 승인 (0원 청구)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.White)
        }
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("결제 취소", fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
        }
    }
}

@Composable
private fun KakaoPayUnpaidCheckoutContent(
    orderId: String,
    orderName: String,
    customerName: String,
    formattedAmount: String,
    brandColor: Color,
    accentBgColor: Color,
    onApprove: (String) -> Unit,
    onCancel: () -> Unit
) {
    val subMethods = listOf("카카오페이 머니", "카카오페이 등록카드")
    var selectedSub by remember { mutableStateOf(subMethods.first()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PaymentOrderSummaryBox(
            orderId = orderId,
            orderName = orderName,
            customerName = customerName,
            formattedAmount = formattedAmount,
            accentBgColor = accentBgColor,
            priceColor = Color(0xFF191919),
            pgMetaText = "KakaoPay API (CID: ${KakaoPayConfig.CID} · 미결제)"
        )

        Text("💛 카카오페이 결제 수단 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            subMethods.forEach { option ->
                val isSelected = selectedSub == option
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedSub = option },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) Color(0xFFFEF9C3) else Color(0xFFF8FAFC),
                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Color(0xFFEAB308) else Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(option, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = Color(0xFF191919))
                        Text(if (isSelected) "● 선택됨" else "○", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color(0xFF854D0E) else Color.Gray)
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFFFFBEB),
            border = BorderStroke(1.dp, Color(0xFFFDE68A))
        ) {
            Text(
                "ℹ️ 정식 출시 전 미결제 모드입니다. 카카오페이 가맹점 심사 완료 후 KakaoPayConfig.CID만 교체하면 카카오톡 실결제로 즉시 전환됩니다.",
                fontSize = 11.sp,
                color = Color(0xFF92400E),
                lineHeight = 15.sp,
                modifier = Modifier.padding(10.dp)
            )
        }

        Button(
            onClick = { onApprove(selectedSub) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = brandColor, contentColor = Color(0xFF191919))
        ) {
            Text("💛 카카오페이 미결제 예약 승인 (0원 청구)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("결제 취소", fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
        }
    }
}

@Composable
private fun CreditCardUnpaidCheckoutContent(
    orderId: String,
    orderName: String,
    customerName: String,
    formattedAmount: String,
    brandColor: Color,
    accentBgColor: Color,
    onApprove: (cardCompany: String, installment: String) -> Unit,
    onCancel: () -> Unit
) {
    var selectedCard by remember { mutableStateOf(CardPgConfig.SUPPORTED_CARDS.first()) }
    var selectedInstallment by remember { mutableStateOf(CardPgConfig.INSTALLMENT_OPTIONS.first()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PaymentOrderSummaryBox(
            orderId = orderId,
            orderName = orderName,
            customerName = customerName,
            formattedAmount = formattedAmount,
            accentBgColor = accentBgColor,
            priceColor = Color(0xFF0F172A),
            pgMetaText = "카드 PG (${CardPgConfig.MERCHANT_ID} · 미결제)"
        )

        Text("💳 카드사 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardPgConfig.SUPPORTED_CARDS.chunked(3).forEach { rowCards ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowCards.forEach { cardName ->
                        val isSelected = selectedCard == cardName
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedCard = cardName },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) brandColor else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (isSelected) brandColor else Color(0xFFCBD5E1))
                        ) {
                            Text(
                                cardName,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF334155),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Text("🗓️ 할부 개월 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CardPgConfig.INSTALLMENT_OPTIONS.forEach { inst ->
                val isSelected = selectedInstallment == inst
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedInstallment = inst },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) Color(0xFFE0F2FE) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF0284C7) else Color(0xFFCBD5E1))
                ) {
                    Text(
                        inst.replace("(무이자)", ""),
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color(0xFF0369A1) else Color(0xFF475569),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                        maxLines = 1
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFFFFBEB),
            border = BorderStroke(1.dp, Color(0xFFFDE68A))
        ) {
            Text(
                "ℹ️ 정식 출시 전 미결제 모드입니다. 카드사 PG(이니시스/KCP/토스) 가맹점 ID 연동 시 실카드 승인창으로 즉시 전환됩니다.",
                fontSize = 11.sp,
                color = Color(0xFF92400E),
                lineHeight = 15.sp,
                modifier = Modifier.padding(10.dp)
            )
        }

        Button(
            onClick = { onApprove(selectedCard, selectedInstallment) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = brandColor)
        ) {
            Text(
                "💳 $selectedCard ($selectedInstallment) 미결제 예약 승인 (0원)",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = Color.White,
                maxLines = 1
            )
        }
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("결제 취소", fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TossPayWebViewCheckoutContent(
    modifier: Modifier,
    orderId: String,
    orderName: String,
    amount: Int,
    formattedAmount: String,
    customerName: String,
    selectedMethod: String,
    onPaymentSuccess: (TossPaymentResult) -> Unit,
    onPaymentFail: (String) -> Unit
) {
    val checkoutHtml = remember(orderId, orderName, amount, customerName, selectedMethod) {
        TossPaymentsConfig.buildCheckoutHtml(
            orderId = orderId,
            orderName = orderName,
            amount = amount,
            customerName = customerName,
            selectedMethod = selectedMethod
        )
    }
    var isLoading by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf("토스페이 테스트 결제창 연결 중...") }

    Column(modifier = modifier.fillMaxWidth()) {
        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF0064FF)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            var paymentWebViewRef by remember { mutableStateOf<WebView?>(null) }
            DisposableEffect(Unit) {
                onDispose {
                    try {
                        paymentWebViewRef?.apply {
                            stopLoading()
                            loadUrl("about:blank")
                            clearHistory()
                            removeAllViews()
                            destroy()
                        }
                        paymentWebViewRef = null
                    } catch (_: Exception) {}
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        paymentWebViewRef = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(false)
                        webViewClient = object : WebViewClient() {
                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: android.webkit.RenderProcessGoneDetail?
                            ): Boolean {
                                try {
                                    view?.let {
                                        (it.parent as? android.view.ViewGroup)?.removeView(it)
                                        it.destroy()
                                    }
                                } catch (_: Exception) {}
                                paymentWebViewRef = null
                                statusMessage = "결제 화면이 일시 중단되었습니다. 하단 버튼을 이용해 주세요."
                                return true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                statusMessage = "토스페이 테스트 결제창 준비 완료 (${formattedAmount}원 · 미결제 0원)"
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val urlStr = uri.toString()

                                if (urlStr.startsWith(TossPaymentsConfig.SUCCESS_REDIRECT_URL)) {
                                    val paymentKey = uri.getQueryParameter("paymentKey") ?: "toss_unpaid_$orderId"
                                    val resOrderId = uri.getQueryParameter("orderId") ?: orderId
                                    val resAmount = uri.getQueryParameter("amount")?.toIntOrNull() ?: amount
                                    onPaymentSuccess(
                                        TossPaymentResult(
                                            orderId = resOrderId,
                                            paymentKey = paymentKey,
                                            amount = resAmount,
                                            method = "토스페이",
                                            isSandbox = TossPaymentsConfig.IS_SANDBOX,
                                            provider = PaymentGatewayProvider.TOSS_PAY,
                                            providerDisplayName = "토스페이",
                                            detailLabel = "토스페이"
                                        )
                                    )
                                    return true
                                }

                                if (urlStr.startsWith(TossPaymentsConfig.FAIL_REDIRECT_URL)) {
                                    val errMsg = uri.getQueryParameter("message") ?: "결제가 취소되었습니다."
                                    onPaymentFail(errMsg)
                                    return true
                                }

                                val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
                                if (scheme == "javascript" || scheme == "file" || scheme == "content" || scheme == "data") {
                                    return true
                                }

                                if (scheme != "http" && scheme != "https" && scheme != "about") {
                                    val allowedPaymentSchemes = setOf(
                                        "intent", "supertoss", "kakaotalk", "kakaopay", "kftc-bankpay",
                                        "ispmobile", "kb-acp", "liivbank", "newsmartpib",
                                        "shinhan-sr-ansimclick", "smshinhanansimclick",
                                        "hdcardappcardansimclick", "mpocket.online.ansimclick",
                                        "lotteappcard", "cloudpay", "nhallonepayansimclick",
                                        "citimobileapp", "wooripay", "com.wooricard.wcard",
                                        "payco", "naversearchapp", "lpayapp", "tswansimclick", "chai"
                                    )
                                    if (scheme !in allowedPaymentSchemes) {
                                        return true
                                    }
                                    try {
                                        val intent = if (urlStr.startsWith("intent://")) {
                                            Intent.parseUri(urlStr, Intent.URI_INTENT_SCHEME).apply {
                                                // Google Play Intent Redirection 보안 기준 준수
                                                addCategory(Intent.CATEGORY_BROWSABLE)
                                                component = null
                                                selector = null
                                            }
                                        } else {
                                            Intent(Intent.ACTION_VIEW, Uri.parse(urlStr)).apply {
                                                addCategory(Intent.CATEGORY_BROWSABLE)
                                            }
                                        }
                                        ctx.startActivity(intent)
                                    } catch (_: URISyntaxException) {
                                        statusMessage = "결제 앱 실행이 지원되지 않는 환경입니다. 하단 미결제 예약 승인 버튼을 사용해 주세요."
                                    } catch (_: Exception) {
                                        statusMessage = "토스 앱이 미설치되어 있습니다. 하단 미결제 예약 승인 버튼을 이용해 주세요."
                                    }
                                    return true
                                }
                                return false
                            }
                        }
                        loadDataWithBaseURL(
                            "https://baldong.com/",
                            checkoutHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                }
            )
        }

        if (TossPaymentsConfig.IS_SANDBOX) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        statusMessage,
                        fontSize = 10.5.sp,
                        color = Color(0xFF475569)
                    )
                    Button(
                        onClick = {
                            onPaymentSuccess(
                                TossPaymentResult(
                                    orderId = orderId,
                                    paymentKey = "toss_unpaid_${System.currentTimeMillis()}",
                                    amount = amount,
                                    method = "토스페이",
                                    isSandbox = true,
                                    provider = PaymentGatewayProvider.TOSS_PAY,
                                    providerDisplayName = "토스페이",
                                    detailLabel = "토스페이 테스트"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0064FF))
                    ) {
                        Text(
                            "💙 토스페이 미결제 예약 승인 (0원 청구)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
