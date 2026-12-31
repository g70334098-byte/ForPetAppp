package com.baldong.app.data.firebase

import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * ☁️ 발자국동행 Cloud Functions v2 (asia-northeast3) 보안 Callable 클라이언트
 * - PG 서버 결제 승인/환불 검증 (confirmPgPayment / cancelPgPayment)
 * - 서버 기반 SMS 본인확인 OTP (requestSmsVerification / verifySmsCode)
 * - 서버 전용 도어락 복호화 & 감사 로그 (decryptOrderDoorlock)
 * - 모든 호출은 Firebase Auth ID Token Bearer 인증을 자동 첨부하며, 미배포/오프라인 시 안전하게 폴백합니다.
 */
object BaldongCloudFunctionsClient {
    private const val TAG = "BaldongCloudFn"
    private const val BASE_URL = "https://asia-northeast3-forpetapp-c603e.cloudfunctions.net"

    data class CallableResponse(
        val ok: Boolean,
        val result: JSONObject? = null,
        val errorMessage: String = ""
    )

    private suspend fun invokeCallable(
        functionName: String,
        payload: JSONObject,
        timeoutMs: Int = 7000
    ): CallableResponse = withContext(Dispatchers.IO) {
        try {
            val idToken = try {
                val user = FirebaseAuth.getInstance().currentUser
                if (user != null) {
                    Tasks.await(user.getIdToken(false), 4, TimeUnit.SECONDS)?.token
                } else null
            } catch (_: Exception) {
                null
            }

            val url = URL("$BASE_URL/$functionName")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                doInput = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (!idToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $idToken")
                }
            }

            val body = JSONObject().put("data", payload).toString()
            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawText = stream?.let { s ->
                    BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
                }.orEmpty()

                if (code in 200..299) {
                    val root = JSONObject(rawText.ifBlank { "{}" })
                    val resultObj = root.optJSONObject("result") ?: root.optJSONObject("data") ?: root
                    CallableResponse(ok = true, result = resultObj)
                } else {
                    val errMsg = try {
                        JSONObject(rawText).optJSONObject("error")?.optString("message").orEmpty()
                    } catch (_: Exception) {
                        rawText.take(180)
                    }
                    Log.w(TAG, "Callable [$functionName] HTTP $code: $errMsg")
                    CallableResponse(ok = false, errorMessage = errMsg.ifBlank { "HTTP $code" })
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Callable [$functionName] unreachable (fallback available): ${e.message}")
            CallableResponse(ok = false, errorMessage = e.message ?: "network_error")
        }
    }

    /** 💳 서버 PG 결제 승인 검증 (기본 예약 / 추가금 결제 공통) */
    suspend fun confirmPgPayment(
        orderId: String,
        paymentKey: String,
        amount: Int,
        provider: String,
        isExtraFee: Boolean = false
    ): CallableResponse {
        val payload = JSONObject().apply {
            put("orderId", orderId)
            put("paymentKey", paymentKey)
            put("amount", amount)
            put("provider", provider)
            put("isExtraFee", isExtraFee)
        }
        return invokeCallable("confirmPgPayment", payload)
    }

    /** 💳 서버 PG 결제 취소/환불 요청 */
    suspend fun cancelPgPayment(
        orderId: String,
        paymentKey: String,
        cancelReason: String,
        cancelAmount: Int? = null
    ): CallableResponse {
        val payload = JSONObject().apply {
            put("orderId", orderId)
            put("paymentKey", paymentKey)
            put("cancelReason", cancelReason)
            if (cancelAmount != null && cancelAmount > 0) put("cancelAmount", cancelAmount)
        }
        return invokeCallable("cancelPgPayment", payload)
    }

    /** 📱 서버 SMS 본인확인 인증번호 발송 (API 키 앱 비노출) */
    suspend fun requestSmsVerification(phone: String): CallableResponse {
        val payload = JSONObject().put("phone", phone)
        return invokeCallable("requestSmsVerification", payload)
    }

    /** 📱 서버 SMS 본인확인 6자리 코드 검증 */
    suspend fun verifySmsCode(phone: String, code: String): CallableResponse {
        val payload = JSONObject()
            .put("phone", phone)
            .put("code", code)
        return invokeCallable("verifySmsCode", payload)
    }

    /** 🔑 서버 전용 도어락 복호화 (열람 감사 로그 자동 적재) */
    suspend fun decryptOrderDoorlock(orderId: String): CallableResponse {
        val payload = JSONObject().put("orderId", orderId)
        return invokeCallable("decryptOrderDoorlock", payload)
    }

    /** 🛡️ 가드 전용 Firebase Custom Token 발급 (신규 가드·PIN 변경 포함 guard=true 클레임 보장) */
    suspend fun issueGuardCustomToken(loginId: String, pin: String): CallableResponse {
        val payload = JSONObject()
            .put("loginId", loginId.trim())
            .put("pin", pin.trim())
        return invokeCallable("issueGuardCustomToken", payload)
    }

    /** 🧭 실주행 내비 거리 & 사전 확정 거리요금 서버 조회 (카카오모빌리티 우선 + OSRM 자동 백업) */
    suspend fun estimateDrivingRoute(
        pickupAddress: String,
        pickupLat: Double,
        pickupLng: Double,
        hospitalName: String,
        hospitalAddress: String,
        hospitalLat: Double,
        hospitalLng: Double,
        isExactAddress: Boolean
    ): CallableResponse {
        val payload = JSONObject().apply {
            put("pickupAddress", pickupAddress.trim())
            put("pickupLat", pickupLat)
            put("pickupLng", pickupLng)
            put("hospitalName", hospitalName.trim())
            put("hospitalAddress", hospitalAddress.trim())
            put("hospitalLat", hospitalLat)
            put("hospitalLng", hospitalLng)
            put("isExactAddress", isExactAddress)
        }
        return invokeCallable("estimateDrivingRoute", payload, timeoutMs = 5500)
    }
}
