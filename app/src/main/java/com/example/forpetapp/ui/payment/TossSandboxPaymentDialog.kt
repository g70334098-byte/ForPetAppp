package com.example.forpetapp.ui.payment

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
 * 💳 토스페이먼츠 공식 v2 결제창 연동 결과 모델
 */
data class TossPaymentResult(
    val orderId: String,
    val paymentKey: String,
    val amount: Int,
    val method: String,
    val isSandbox: Boolean = true
)

/**
 * 💳 토스페이먼츠 설정 (예비창업 Sandbox → 사업자등록 후 1줄 교체로 즉시 실결제 전환)
 */
object TossPaymentsConfig {
    // ✅ 토스페이먼츠 공식 공개 테스트 클라이언트 키 (사업자등록 없이 무료 테스트 가능)
    // 📌 정식 사업자등록 + PG 가맹점 심사 완료 후 아래 키 1줄만 "live_ck_..."로 교체하면 실결제 활성화!
    const val CLIENT_KEY = "test_ck_D5GePWvyJnrK0W0k6q8gLzN97Eoq"
    val IS_SANDBOX: Boolean
        get() = CLIENT_KEY.startsWith("test_")

    const val SUCCESS_REDIRECT_URL = "https://baldong.com/toss-payment-success"
    const val FAIL_REDIRECT_URL = "https://baldong.com/toss-payment-fail"

    fun generateOrderId(): String {
        val randomSuffix = UUID.randomUUID().toString().replace("-", "").take(10).uppercase(Locale.US)
        return "BALDONG_${System.currentTimeMillis()}_$randomSuffix"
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
              <title>발자국동행 토스페이먼츠 결제</title>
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
                <div class="badge">🧪 토스페이먼츠 공식 테스트(Sandbox) · 실제 결제 0원</div>
                <h2>$safeOrderName</h2>
                <div class="row"><span>선택 결제수단</span><strong>$selectedMethod</strong></div>
                <div class="row"><span>주문번호</span><strong>$orderId</strong></div>
                <div class="row"><span>보호자명</span><strong>$safeCustomerName</strong></div>
                <div class="price">${NumberFormat.getNumberInstance(Locale.KOREA).format(amount)}원</div>
                <button id="pay-btn" onclick="openTossCheckout()">💳 토스페이먼츠 테스트 결제창 열기</button>
                <div id="status">결제창을 불러오는 중입니다... (자동으로 열리지 않으면 위 버튼을 눌러주세요)</div>
              </div>
              <script>
                async function openTossCheckout() {
                  const statusEl = document.getElementById("status");
                  try {
                    statusEl.textContent = "토스페이먼츠 결제 모듈에 연결 중...";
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
                    statusEl.textContent = "결제창 안내: " + (err && err.message ? err.message : "다시 시도하거나 하단 테스트 즉시 승인 버튼을 이용해 주세요.");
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
    val orderId = remember { TossPaymentsConfig.generateOrderId() }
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
    var statusMessage by remember { mutableStateOf("토스페이먼츠 테스트 결제창 연결 중...") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 상단 헤더 & Sandbox 안내 배너
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            Text("💳", fontSize = 18.sp)
                            Text(
                                "토스페이먼츠 결제창",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (TossPaymentsConfig.IS_SANDBOX) Color(0xFFF59E0B) else Color(0xFF10B981)
                            ) {
                                Text(
                                    if (TossPaymentsConfig.IS_SANDBOX) "TEST SANDBOX" else "LIVE",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("닫기 ✕", color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Text(
                        if (TossPaymentsConfig.IS_SANDBOX)
                            "🧪 예비창업 테스트 모드입니다. 실제 카드/계좌에서 돈이 빠져나가지 않습니다."
                        else
                            "🔒 토스페이먼츠 정식 보안 결제창으로 안전하게 진행됩니다.",
                        color = Color(0xFF93C5FD),
                        fontSize = 11.sp
                    )
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF0064FF)
                    )
                }

                // 공식 토스페이먼츠 WebView 영역
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.setSupportMultipleWindows(false)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                        statusMessage = "결제창 준비 완료"
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val uri = request?.url ?: return false
                                        val urlStr = uri.toString()

                                        if (urlStr.startsWith(TossPaymentsConfig.SUCCESS_REDIRECT_URL)) {
                                            val paymentKey = uri.getQueryParameter("paymentKey") ?: "test_pk_$orderId"
                                            val resOrderId = uri.getQueryParameter("orderId") ?: orderId
                                            val resAmount = uri.getQueryParameter("amount")?.toIntOrNull() ?: amount
                                            onPaymentSuccess(
                                                TossPaymentResult(
                                                    orderId = resOrderId,
                                                    paymentKey = paymentKey,
                                                    amount = resAmount,
                                                    method = selectedMethod,
                                                    isSandbox = TossPaymentsConfig.IS_SANDBOX
                                                )
                                            )
                                            return true
                                        }

                                        if (urlStr.startsWith(TossPaymentsConfig.FAIL_REDIRECT_URL)) {
                                            val errMsg = uri.getQueryParameter("message") ?: "결제가 취소되었습니다."
                                            onPaymentFail(errMsg)
                                            return true
                                        }

                                        // 카드사/간편결제 앱 스킴(intent://, supertoss:// 등) 안전 처리
                                        if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) {
                                            try {
                                                val intent = if (urlStr.startsWith("intent://")) {
                                                    Intent.parseUri(urlStr, Intent.URI_INTENT_SCHEME)
                                                } else {
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(urlStr))
                                                }
                                                ctx.startActivity(intent)
                                            } catch (_: URISyntaxException) {
                                                statusMessage = "결제 앱 실행이 지원되지 않는 환경입니다. 하단 테스트 즉시 승인 버튼을 사용해 주세요."
                                            } catch (_: Exception) {
                                                statusMessage = "해당 간편결제 앱이 미설치되어 있습니다. 하단 테스트 즉시 승인 버튼을 이용해 주세요."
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

                // 하단 테스트 시연/에뮬레이터용 즉시 승인 폴백 바 (Sandbox 모드 전용)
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
                                            paymentKey = "tgen_sandbox_${System.currentTimeMillis()}",
                                            amount = amount,
                                            method = selectedMethod,
                                            isSandbox = true
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0064FF))
                            ) {
                                Text(
                                    "⚡ 테스트 결제 승인 완료 처리 (시연/미설치 기기용)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
