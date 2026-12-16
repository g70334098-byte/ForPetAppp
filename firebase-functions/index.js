/**
 * 🐾 발자국동행 Cloud Functions (v2)
 * 1) 신규 예약 접수 시 -> 가드 전원 FCM 원격 푸시 + 보호자 카카오 알림톡 자동 발송
 * 2) 오더 배차 수락/거절 및 운행 상태 변경 시 -> 보호자 FCM 푸시 + 가족 실시간 추적 링크 카카오 알림톡 발송
 * 3) 보호자 ↔ 가드 실시간 1:1 채팅 메시지 생성 시 -> 상대방 FCM 푸시 자동 발송
 * 4) 관리자 공지(fcm_broadcasts) 생성 시 -> 전체 회원/가드 토픽 FCM 원격 브로드캐스트
 *
 * [카카오 알림톡 환경변수 설정 예시 (Solapi / 비즈엠 연동)]
 * firebase functions:secrets:set KAKAO_ALIMTALK_WEBHOOK_URL
 * firebase functions:secrets:set KAKAO_ALIMTALK_API_KEY
 * firebase functions:secrets:set KAKAO_PFID
 */

const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

const REGION = "asia-northeast3"; // 서울 리전

/**
 * 💛 카카오 알림톡 발송 헬퍼 (Solapi / 비즈엠 등 승인된 발송 엔드포인트 연동)
 * - 환경변수(KAKAO_ALIMTALK_WEBHOOK_URL, KAKAO_ALIMTALK_API_KEY)가 설정되면 실발송
 * - 미설정 시 로그 기록 및 Firestore notification_logs 적재로 안전 동작
 */
async function sendKakaoAlimtalk({ toPhone, templateCode, title, message, trackingUrl }) {
  const cleanPhone = (toPhone || "").replace(/[^0-9]/g, "");
  if (!cleanPhone || cleanPhone.length < 10) {
    logger.info("Alimtalk skipped: invalid phone", { toPhone });
    return { sent: false, reason: "invalid_phone" };
  }

  const webhookUrl = process.env.KAKAO_ALIMTALK_WEBHOOK_URL;
  const apiKey = process.env.KAKAO_ALIMTALK_API_KEY;
  const pfId = process.env.KAKAO_PFID || "";

  const payload = {
    to: cleanPhone,
    pfId,
    templateCode,
    title,
    message,
    buttons: trackingUrl
      ? [{ name: "실시간 위치 보기", type: "WL", urlMobile: trackingUrl, urlPc: trackingUrl }]
      : [],
  };

  if (!webhookUrl) {
    logger.info("Alimtalk dry-run (set KAKAO_ALIMTALK_WEBHOOK_URL to activate)", payload);
    return { sent: false, reason: "webhook_not_configured" };
  }

  try {
    const res = await fetch(webhookUrl, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(apiKey ? { Authorization: `Bearer ${apiKey}` } : {}),
      },
      body: JSON.stringify(payload),
    });
    const ok = res.ok;
    logger.info("Alimtalk dispatch result", { ok, status: res.status, templateCode, to: cleanPhone });
    return { sent: ok, status: res.status };
  } catch (err) {
    logger.error("Alimtalk dispatch failed", err);
    return { sent: false, error: String(err) };
  }
}

/**
 * 🔔 사용자 ID / 이메일로 FCM 토큰 조회 후 원격 푸시 발송
 */
async function sendPushToCustomer({ userId, userEmail, title, body, data = {} }) {
  const candidates = [userId, userEmail].filter((v) => typeof v === "string" && v.trim().length > 0);
  let token = null;

  for (const id of candidates) {
    const snap = await db.collection("users").doc(id.trim()).get();
    if (snap.exists && snap.data()?.fcmToken) {
      token = snap.data().fcmToken;
      break;
    }
  }

  if (!token) {
    logger.info("Customer FCM token not found", { userId, userEmail });
    return false;
  }

  try {
    await admin.messaging().send({
      token,
      notification: { title, body },
      data: Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v ?? "")])),
      android: {
        priority: "high",
        notification: {
          channelId: "baldong_urgent_channel",
          sound: "default",
        },
      },
    });
    return true;
  } catch (err) {
    logger.warn("Customer FCM send failed (stale/invalid token ignored)", { userId, userEmail, error: String(err) });
    return false;
  }
}

/**
 * 1. 신규 예약 접수 트리거 (orders/{orderId} onCreate)
 */
exports.onOrderCreated = onDocumentCreated(
  { document: "orders/{orderId}", region: REGION },
  async (event) => {
    const order = event.data?.data();
    if (!order) return;

    const orderId = event.params.orderId;
    const petName = order.petName || "반려동물";
    const hospitalName = order.hospitalName || "지정 병원";
    const trackingToken = order.trackingToken || `TRK_${orderId.replace(/[^a-zA-Z0-9]/g, "")}_BALDONG`;
    const trackingUrl = `https://baldong.com/track.html?t=${encodeURIComponent(trackingToken)}`;

    // 1) 가드 전원에게 신규 배차 호출 원격 FCM 푸시 발송
    try {
      const guardSnaps = await db.collection("guard_accounts").get();
      const guardTokens = guardSnaps.docs
        .map((d) => d.data()?.fcmToken)
        .filter((t) => typeof t === "string" && t.length > 10);

      if (guardTokens.length > 0) {
        await admin.messaging().sendEachForMulticast({
          tokens: [...new Set(guardTokens)],
          notification: {
            title: `🚨 신규 동행 배차 요청 (${petName})`,
            body: `${hospitalName} · ${order.time || "즉시 확인"} | 앱에서 배차 수락/거절을 선택해 주세요.`,
          },
          data: { type: "NEW_DISPATCH", orderId },
          android: { priority: "high" },
        });
      } else {
        await admin.messaging().send({
          topic: "guards",
          notification: {
            title: `🚨 신규 동행 배차 요청 (${petName})`,
            body: `${hospitalName} · 앱에서 배차 수락/거절을 선택해 주세요.`,
          },
          data: { type: "NEW_DISPATCH", orderId },
        });
      }
    } catch (fcmErr) {
      logger.warn("onOrderCreated FCM dispatch failed (continuing to Alimtalk)", { orderId, error: String(fcmErr) });
    }

    // 2) 보호자 카카오 알림톡 접수 확인 + 가족용 실시간 추적 링크 발송
    await sendKakaoAlimtalk({
      toPhone: order.ownerPhone,
      templateCode: "BALDONG_ORDER_CREATED",
      title: "[발자국동행] 동행 예약 접수 완료",
      message: `${petName} 아이의 ${hospitalName} 안심 병원 동행 예약이 접수되었습니다.\n아래 링크에서 가족 누구나 실시간 이동 현황을 확인하실 수 있습니다.`,
      trackingUrl,
    });
  }
);

/**
 * 2. 오더 상태 / 배차 수락·거절 변경 트리거 (orders/{orderId} onUpdate)
 */
exports.onOrderStatusChanged = onDocumentUpdated(
  { document: "orders/{orderId}", region: REGION },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;

    const statusChanged = before.status !== after.status;
    const dispatchChanged = before.dispatchStatus !== after.dispatchStatus;
    if (!statusChanged && !dispatchChanged) return;

    const orderId = event.params.orderId;
    const petName = after.petName || "반려동물";
    const hospitalName = after.hospitalName || "동물병원";
    const guardName = after.assignedGuardName || "담당 가드";
    const trackingToken = after.trackingToken || `TRK_${orderId.replace(/[^a-zA-Z0-9]/g, "")}_BALDONG`;
    const trackingUrl = `https://baldong.com/track.html?t=${encodeURIComponent(trackingToken)}`;

    let title = `🐾 ${petName} 동행 상태 업데이트`;
    let body = `[${after.status}] ${hospitalName} (${guardName})`;

    const dispatchStr = String(after.dispatchStatus || "").trim();
    const dispatchUpper = dispatchStr.toUpperCase();
    const isAccepted = dispatchUpper === "ACCEPTED" || dispatchStr.includes("수락");
    const isRejected = dispatchUpper === "REJECTED" || dispatchStr.includes("거절");
    const isCancelled = dispatchUpper === "CANCELLED" || String(after.status || "").includes("취소");
    const isRefunded = dispatchUpper === "REFUNDED" || String(after.status || "").includes("환불");

    if (dispatchChanged && isAccepted) {
      title = `✅ 담당 가드 배차 확정 (${guardName})`;
      body = `${petName} 아이의 ${hospitalName} 동행을 ${guardName}가 수락했습니다.`;
    } else if (dispatchChanged && isRejected) {
      title = "🔄 대체 가드 재배차 진행 중";
      body = `${petName} 아이의 안전한 이동을 위해 다른 전담 가드를 신속 배정 중입니다.`;
    } else if (dispatchChanged && isCancelled) {
      title = `❌ ${petName} 동행 예약 취소 완료`;
      body = `${hospitalName} 동행 예약이 취소 처리되었습니다.`;
      // 취소 시 가드 토픽에도 즉시 알림 전송 (실패해도 알림톡은 계속 진행)
      try {
        await admin.messaging().send({
          topic: "guards",
          notification: {
            title: `❌ 예약 취소 안내 (${petName})`,
            body: `${hospitalName} · ${after.cancelReason || "보호자 직접 취소"}`,
          },
          data: { type: "ORDER_CANCELLED", orderId },
          android: { priority: "high" },
        });
      } catch (cancelFcmErr) {
        logger.warn("Cancel guard topic FCM failed", { orderId, error: String(cancelFcmErr) });
      }
    } else if (dispatchChanged && isRefunded) {
      title = `💳 ${petName} 예약 환불 취소 완료`;
      body = `${hospitalName} 예약의 가결제 환불 취소가 완료되었습니다.`;
    }

    // 1) 보호자 원격 FCM 푸시 발송
    await sendPushToCustomer({
      userId: after.userId,
      userEmail: after.userEmail,
      title,
      body,
      data: { type: "ORDER_STATUS", orderId, status: after.status, trackingUrl },
    });

    // 2) 보호자 카카오 알림톡 발송 (실시간 위치 링크 포함)
    await sendKakaoAlimtalk({
      toPhone: after.ownerPhone,
      templateCode: "BALDONG_STATUS_UPDATE",
      title,
      message: isCancelled || isRefunded ? body : `${body}\n실시간 이동 현황: ${trackingUrl}`,
      trackingUrl: isCancelled || isRefunded ? "" : trackingUrl,
    });
  }
);

/**
 * 3. 보호자 ↔ 가드 1:1 채팅 메시지 생성 트리거 (orders/{orderId}/chats/{msgId})
 */
exports.onChatMessageCreated = onDocumentCreated(
  { document: "orders/{orderId}/chats/{msgId}", region: REGION },
  async (event) => {
    const msg = event.data?.data();
    if (!msg) return;

    const orderId = event.params.orderId;
    const orderSnap = await db.collection("orders").doc(orderId).get();
    if (!orderSnap.exists) return;
    const order = orderSnap.data();

    const preview = msg.photoUri ? "📷 사진을 보냈습니다." : (msg.messageText || "새 메시지가 도착했습니다.");

    if (msg.isDriver) {
      // 가드 → 보호자 푸시
      await sendPushToCustomer({
        userId: order.userId,
        userEmail: order.userEmail,
        title: `💬 ${msg.senderName || "담당 가드"}님의 메시지`,
        body: preview,
        data: { type: "CHAT_MESSAGE", orderId },
      });
    } else {
      // 보호자 → 가드 토픽 푸시
      await admin.messaging().send({
        topic: "guards",
        notification: {
          title: `💬 ${msg.senderName || "보호자님"}의 안심톡 (${order.petName || ""})`,
          body: preview,
        },
        data: { type: "CHAT_MESSAGE", orderId },
        android: { priority: "high" },
      });
    }
  }
);

/**
 * 4. 관리자 공지 브로드캐스트 트리거 (fcm_broadcasts/{broadcastId})
 */
exports.onFcmBroadcastCreated = onDocumentCreated(
  { document: "fcm_broadcasts/{broadcastId}", region: REGION },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;

    const topic = (data.targetAudience || "").includes("가드") ? "guards" : "all_users";
    await admin.messaging().send({
      topic,
      notification: {
        title: data.title || "🐾 발자국동행 안내",
        body: data.body || "",
      },
      data: { type: "ADMIN_BROADCAST", broadcastId: event.params.broadcastId },
      android: { priority: "high" },
    });

    await event.data.ref.set(
      { deliveredAt: Date.now(), status: `원격 FCM 전송 완료 (topic: ${topic})` },
      { merge: true }
    );
  }
);
