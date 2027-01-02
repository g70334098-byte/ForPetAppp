/**
 * 🐾 발자국동행 Cloud Functions (v2) — 실운영 서버 백엔드
 *
 * [자동 트리거]
 * 1) onOrderCreated: 출근 ON + 담당 권역 가드 우선 스마트 배차 FCM/APNs 푸시 + 보호자 카카오 알림톡 발송
 * 2) onOrderStatusChanged: 배차 수락/거절/상태변경 + 추가금 결제 요청(extraFeeAmount) 시 보호자 FCM/APNs & 카카오 알림톡
 * 3) onChatMessageCreated: 보호자 ↔ 가드 실시간 1:1 채팅 FCM/APNs 푸시 (담당 가드 우선 타겟팅)
 * 4) onFcmBroadcastCreated: 관리자 공지 브로드캐스트 (Android + iOS APNs)
 *
 * [보안 Callable API (서버 검증 — API 키·시크릿은 앱에 절대 저장하지 않음)]
 * 5) confirmPgPayment: 토스/카드/카카오페이/네이버페이 서버 결제 승인 검증 & 오더/추가금 결제 확정
 * 6) cancelPgPayment: PG 서버 환불/취소 처리 & 감사 로그 기록
 * 7) requestSmsVerification / verifySmsCode: 알리고(Aligo) 서버 SMS OTP 발송 & 5분 TTL 검증
 * 8) decryptOrderDoorlock: 배차 확정 담당 가드/관리자/본인 한정 서버 도어락 복호화 & 열람 감사 로그
 * 9) estimateDrivingRoute: 카카오내비 추천경로(우선) + OSRM 실도로 경로(자동 백업) + 사전 확정 거리요금(왕복 10km 무료 · 초과 km당 850원)
 *
 * [운영 시크릿 설정 가이드]
 * firebase functions:secrets:set TOSS_SECRET_KEY
 * firebase functions:secrets:set ALIGO_API_KEY
 * firebase functions:secrets:set ALIGO_USER_ID
 * firebase functions:secrets:set ALIGO_SENDER_PHONE
 * firebase functions:secrets:set KAKAO_ALIMTALK_WEBHOOK_URL
 * firebase functions:secrets:set KAKAO_ALIMTALK_API_KEY
 * firebase functions:secrets:set KAKAO_PFID
 * firebase functions:secrets:set DOORLOCK_KMS_KEY
 * firebase-functions/.env -> KAKAO_REST_API_KEY=<카카오 디벨로퍼스 REST API 키>
 */

const { onDocumentCreated, onDocumentUpdated, onDocumentWritten } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");
const crypto = require("crypto");

admin.initializeApp();
const db = admin.firestore();

const REGION = "asia-northeast3"; // 서울 리전
const AUTH_SALT = "BaldongAuthSalt#2026!";
const GUARD_COMMON_HASH = "9c737949e0aaadf077b21f76be89408f24804bbb99893b4dff9533c4614c7642";
const ADMIN_EMAILS = ["g70334098@gmail.com", "seonha2525@gmail.com"];
const DEFAULT_GUARD_IDS = new Set(["guard1", "guard2", "guard3", "driver"]);

function sha256SaltedGuardPin(pin) {
  const cleanPin = String(pin || "").trim();
  if (!cleanPin) return "";
  return crypto
    .createHash("sha256")
    .update(`${AUTH_SALT}|guard_common|${cleanPin}`, "utf8")
    .digest("hex");
}

// 부산 16개 구·군 + 양산시 권역 키워드 매핑 (스마트 배차 타겟팅용)
const DISTRICT_KEYWORDS = [
  "강서구", "사하구", "사상구", "북구", "부산진구", "동래구", "연제구", "금정구",
  "해운대구", "수영구", "남구", "동구", "서구", "중구", "영도구", "기장군", "양산시",
];

// 공통 Android + iOS(APNs) 고우선순위 푸시 설정
function buildPlatformPushConfig(channelId = "baldong_urgent_channel") {
  return {
    android: {
      priority: "high",
      notification: {
        channelId,
        sound: "default",
      },
    },
    apns: {
      headers: {
        "apns-priority": "10",
      },
      payload: {
        aps: {
          sound: "default",
          badge: 1,
          "mutable-content": 1,
        },
      },
    },
  };
}

function extractDistrictFromText(text) {
  const src = String(text || "");
  for (const d of DISTRICT_KEYWORDS) {
    const shortName = d.replace(/[구군시]$/, "");
    if (src.includes(d) || (shortName.length >= 2 && src.includes(shortName))) {
      return d;
    }
  }
  return "";
}

function isCallerAdmin(auth) {
  if (!auth || !auth.token) return false;
  if (auth.token.admin === true) return true;
  if (auth.token.email_verified === true) {
    const email = String(auth.token.email || "").toLowerCase();
    return email === "g70334098@gmail.com" || email === "seonha2525@gmail.com";
  }
  return false;
}

function isCallerGuardOrAdmin(auth) {
  if (!auth || !auth.token) return false;
  if (isCallerAdmin(auth)) return true;
  if (auth.token.guard === true) return true;
  const email = String(auth.token.email || "").toLowerCase();
  return email.endsWith("@baldong.com");
}

async function isCallerOrderOwner(auth, orderData, { allowLegacyWithoutOwnerUid = false } = {}) {
  if (!auth || !auth.uid || !orderData) return false;
  const orderOwnerUid = String(orderData.ownerAuthUid || "").trim();
  if (orderOwnerUid && orderOwnerUid === auth.uid) return true;
  if (!orderOwnerUid && allowLegacyWithoutOwnerUid) return true;
  // 앱 재설치·기기 변경 후 users/{userId} 문서의 ownerAuthUid가 갱신된 본인 확인
  const candidateUserIds = [orderData.userId, orderData.userEmail]
    .map((v) => String(v || "").trim())
    .filter((v) => v.length > 0 && !v.includes("/"));
  for (const docId of candidateUserIds) {
    try {
      const uSnap = await db.collection("users").doc(docId).get();
      if (uSnap.exists && String((uSnap.data() || {}).ownerAuthUid || "").trim() === auth.uid) {
        return true;
      }
    } catch (_) {}
  }
  return false;
}

/**
 * 💛 카카오 알림톡 발송 헬퍼 (Solapi / 비즈엠 연동 + notification_logs 감사 적재)
 */
async function sendKakaoAlimtalk({ toPhone, templateCode, title, message, trackingUrl, orderId = "" }) {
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
    // 📱 카카오 알림톡 웹훅 미설정 시, 알리고(Aligo) SMS 키가 설정되어 있으면 실시간 추적 링크 문자 자동 폴백 발송
    const aligoKey = process.env.ALIGO_API_KEY || "";
    const aligoUser = process.env.ALIGO_USER_ID || "";
    const aligoSender = process.env.ALIGO_SENDER_PHONE || "";
    if (aligoKey && aligoUser && aligoSender) {
      try {
        const smsText = `[발자국동행] ${title}\n${message}`.slice(0, 900);
        const msgByteLen = Buffer.byteLength(smsText, "utf8");
        const form = new URLSearchParams({
          key: aligoKey,
          user_id: aligoUser,
          sender: aligoSender,
          receiver: cleanPhone,
          msg: smsText,
          msg_type: msgByteLen > 88 ? "LMS" : "SMS",
          ...(msgByteLen > 88 ? { title: `[발자국동행] ${String(title || "").slice(0, 30)}` } : {}),
        });
        const smsRes = await fetch("https://apis.aligo.in/send/", {
          method: "POST",
          headers: { "Content-Type": "application/x-www-form-urlencoded" },
          body: form.toString(),
        });
        const smsJson = await smsRes.json().catch(() => ({}));
        const ok = smsRes.ok && Number(smsJson.result_code || 0) > 0;
        logger.info("Aligo SMS fallback dispatch result", { ok, templateCode, resultCode: smsJson.result_code });
        await db.collection("notification_logs").add({
          channel: "ALIGO_SMS_FALLBACK",
          mode: "LIVE",
          ok,
          orderId,
          toPhone: cleanPhone.replace(/(\d{3})\d{4}(\d{4})/, "$1-****-$2"),
          templateCode,
          title,
          createdAt: Date.now(),
        }).catch(() => {});
        return { sent: ok, channel: "ALIGO_SMS_FALLBACK" };
      } catch (smsErr) {
        logger.warn("Aligo SMS fallback failed", { orderId, error: String(smsErr) });
      }
    }

    logger.info("Alimtalk dry-run (set KAKAO_ALIMTALK_WEBHOOK_URL or ALIGO_API_KEY to activate)", payload);
    await db.collection("notification_logs").add({
      channel: "KAKAO_ALIMTALK",
      mode: "DRY_RUN",
      orderId,
      toPhone: cleanPhone.replace(/(\d{3})\d{4}(\d{4})/, "$1-****-$2"),
      templateCode,
      title,
      createdAt: Date.now(),
    }).catch(() => {});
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
    await db.collection("notification_logs").add({
      channel: "KAKAO_ALIMTALK",
      mode: "LIVE",
      ok,
      status: res.status,
      orderId,
      toPhone: cleanPhone.replace(/(\d{3})\d{4}(\d{4})/, "$1-****-$2"),
      templateCode,
      title,
      createdAt: Date.now(),
    }).catch(() => {});
    return { sent: ok, status: res.status };
  } catch (err) {
    logger.error("Alimtalk dispatch failed", err);
    return { sent: false, error: String(err) };
  }
}

/**
 * 🔔 사용자 ID / 이메일로 FCM 토큰 조회 후 Android + iOS(APNs) 원격 푸시 발송
 */
async function sendPushToCustomer({ userId, userEmail, title, body, data = {} }) {
  const candidates = [userId, userEmail].filter((v) => typeof v === "string" && v.trim().length > 0);
  const tokens = new Set();

  for (const id of candidates) {
    const snap = await db.collection("users").doc(id.trim()).get();
    if (snap.exists) {
      const d = snap.data() || {};
      if (typeof d.fcmToken === "string" && d.fcmToken.length > 10) tokens.add(d.fcmToken);
      if (typeof d.iosFcmToken === "string" && d.iosFcmToken.length > 10) tokens.add(d.iosFcmToken);
    }
  }

  if (tokens.size === 0) {
    logger.info("Customer FCM token not found", { userId, userEmail });
    return false;
  }

  const stringData = Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v ?? "")]));
  try {
    await admin.messaging().sendEachForMulticast({
      tokens: [...tokens],
      notification: { title, body },
      data: stringData,
      ...buildPlatformPushConfig("baldong_urgent_channel"),
    });
    return true;
  } catch (err) {
    logger.warn("Customer FCM send failed", { userId, userEmail, error: String(err) });
    return false;
  }
}

/**
 * 👑 관리자 단말(Android/iOS) 긴급 알림 푸시 발송 헬퍼 (SOS · 정산 신청 등)
 */
async function sendPushToAdmins({ title, body, data = {}, eventType = "ADMIN_ALERT" }) {
  const tokens = new Set();
  const candidateIds = ["k7turbo", "seonha2525", ...ADMIN_EMAILS];
  for (const id of candidateIds) {
    try {
      const snap = await db.collection("users").doc(id).get();
      if (snap.exists) {
        const d = snap.data() || {};
        if (typeof d.fcmToken === "string" && d.fcmToken.length > 10) tokens.add(d.fcmToken);
        if (typeof d.iosFcmToken === "string" && d.iosFcmToken.length > 10) tokens.add(d.iosFcmToken);
      }
    } catch (_) {}
  }
  try {
    const adminQuery = await db.collection("users").where("role", "==", "ADMIN").limit(20).get();
    adminQuery.forEach((doc) => {
      const d = doc.data() || {};
      if (typeof d.fcmToken === "string" && d.fcmToken.length > 10) tokens.add(d.fcmToken);
      if (typeof d.iosFcmToken === "string" && d.iosFcmToken.length > 10) tokens.add(d.iosFcmToken);
    });
  } catch (_) {}

  const stringData = Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v ?? "")]));
  let sentCount = 0;
  if (tokens.size > 0) {
    try {
      const res = await admin.messaging().sendEachForMulticast({
        tokens: [...tokens],
        notification: { title, body },
        data: stringData,
        ...buildPlatformPushConfig("baldong_urgent_channel"),
      });
      sentCount = res.successCount || 0;
    } catch (err) {
      logger.warn("Admin FCM multicast failed", { eventType, error: String(err) });
    }
  }

  try {
    await db.collection("notification_logs").add({
      channel: "ADMIN_FCM",
      eventType,
      title,
      body,
      tokenCount: tokens.size,
      sentCount,
      createdAt: Date.now(),
    });
  } catch (_) {}

  return sentCount > 0;
}

/**
 * 🎯 출근 ON + 담당 권역 기반 스마트 배차 대상 가드 토큰 선별
 * - Tier 1: 출근 ON + 해당 권역(또는 '부산 전체') 일치 가드
 * - Tier 2: 출근 ON 전체 가드
 * - Tier 3: 전체 등록 가드 (누락 방지 폴백)
 */
async function resolveSmartDispatchGuardTokens(order) {
  const targetDistrict = extractDistrictFromText(`${order.pickupAddress || ""} ${order.hospitalName || ""}`);
  const guardSnaps = await db.collection("guard_accounts").get();

  const tier1 = [];
  const tier2 = [];
  const tier3 = [];

  for (const doc of guardSnaps.docs) {
    const g = doc.data() || {};
    if (g.deleted === true) continue;
    const gTokens = [g.fcmToken, g.iosFcmToken].filter((t) => typeof t === "string" && t.length > 10);
    if (gTokens.length === 0) continue;

    tier3.push(...gTokens);

    // isOnDuty 미설정 기존 가드는 기본 출근(true)로 간주해 하위 호환 보장
    const isOnDuty = g.isOnDuty !== false;
    if (!isOnDuty) continue;

    tier2.push(...gTokens);

    const districts = Array.isArray(g.serviceDistricts) ? g.serviceDistricts.map(String) : [];
    const baseArea = String(g.baseArea || "");
    const coversAll = districts.length === 0 ||
      districts.some((d) => d.includes("전체")) ||
      baseArea.includes("전체");
    const matchesDistrict = !targetDistrict ||
      coversAll ||
      districts.some((d) => d === targetDistrict || d.includes(targetDistrict.replace(/[구군시]$/, ""))) ||
      baseArea.includes(targetDistrict.replace(/[구군시]$/, ""));

    if (matchesDistrict) {
      tier1.push(...gTokens);
    }
  }

  if (tier1.length > 0) {
    return { tokens: [...new Set(tier1)], tier: "DISTRICT_ON_DUTY", targetDistrict };
  }
  if (tier2.length > 0) {
    return { tokens: [...new Set(tier2)], tier: "ALL_ON_DUTY", targetDistrict };
  }
  return { tokens: [...new Set(tier3)], tier: "ALL_GUARDS_FALLBACK", targetDistrict };
}

/**
 * 👨‍👩‍👧‍👦 가족용 실시간 추적 스냅샷(public_tracking) 자동 보강 헬퍼 (개인정보 제로)
 * - 병원 목적지 좌표(hospitalLat/hospitalLng) + 카카오내비 기준 왕복 거리/거리요금 자동 동기화
 */
async function resolveHospitalCoordsForTracking(hospitalName, order) {
  const oLat = Number(order?.hospitalLat || 0);
  const oLng = Number(order?.hospitalLng || 0);
  if (oLat >= 33.0 && oLat <= 39.0 && oLng >= 124.0 && oLng <= 132.0) {
    return { lat: oLat, lng: oLng };
  }
  const cleanName = String(hospitalName || "").trim();
  if (!cleanName) return null;

  try {
    // 1) Firestore 원격 hospitals 컬렉션 조회
    const hSnap = await db.collection("hospitals").where("name", "==", cleanName).limit(1).get();
    if (!hSnap.empty) {
      const hd = hSnap.docs[0].data() || {};
      const lat = Number(hd.lat || 0);
      const lng = Number(hd.lng || 0);
      if (lat >= 33.0 && lat <= 39.0 && lng >= 124.0 && lng <= 132.0) {
        return { lat, lng };
      }
    }
  } catch (e) {
    logger.warn("hospitals lookup for tracking failed", { cleanName, error: String(e) });
  }

  try {
    // 2) hospital_pin_coords 캐시 컬렉션 조회 (병원명 docId + 관리자 핀 key(hosp1 등) name 필드 양쪽 호환)
    let pd = null;
    if (!cleanName.includes("/")) {
      const pinDoc = await db.collection("hospital_pin_coords").doc(cleanName).get();
      if (pinDoc.exists) pd = pinDoc.data() || {};
    }
    if (!pd) {
      const byNameSnap = await db.collection("hospital_pin_coords")
        .where("name", "==", cleanName)
        .limit(1)
        .get();
      if (!byNameSnap.empty) {
        pd = byNameSnap.docs[0].data() || {};
      }
    }
    if (pd) {
      const lat = Number(pd.lat || 0);
      const lng = Number(pd.lng || 0);
      if (lat >= 33.0 && lat <= 39.0 && lng >= 124.0 && lng <= 132.0) {
        return { lat, lng };
      }
    }
  } catch (e) {
    logger.warn("hospital_pin_coords lookup failed", { cleanName, error: String(e) });
  }

  try {
    // 3) 카카오 로컬 / Nominatim 지오코딩 폴백 (성공 시 hospital_pin_coords에 캐시)
    const kakaoKey = String(process.env.KAKAO_REST_API_KEY || "").trim();
    const query = cleanName.includes("부산") || cleanName.includes("양산") ? cleanName : `부산 ${cleanName}`;
    let geo = null;
    if (kakaoKey && typeof geocodeWithKakao === "function") {
      geo = await geocodeWithKakao(query, kakaoKey);
    }
    if (!geo && typeof geocodeWithNominatim === "function") {
      geo = await geocodeWithNominatim(query);
    }
    if (geo && geo.lat >= 33.0 && geo.lat <= 39.0 && geo.lng >= 124.0 && geo.lng <= 132.0) {
      db.collection("hospital_pin_coords").doc(cleanName).set(
        { lat: geo.lat, lng: geo.lng, hospitalName: cleanName, updatedAt: Date.now() },
        { merge: true }
      ).catch(() => {});
      return { lat: geo.lat, lng: geo.lng };
    }
  } catch (e) {
    logger.warn("hospital geocode fallback failed", { cleanName, error: String(e) });
  }
  return null;
}

async function syncEnrichedPublicTrackingSnapshot(orderId, order) {
  try {
    if (!orderId || !order) return;
    const trackingToken = String(
      order.trackingToken || `TRK_${String(orderId).replace(/[^a-zA-Z0-9]/g, "")}_BALDONG`
    ).trim();
    if (trackingToken.length < 12) return;

    const hospitalName = String(order.hospitalName || "동물병원").slice(0, 120);
    const roundTripKm = Number(order.estimatedRoundTripKm || 0);
    const distSurcharge = Number(order.distanceSurcharge || 0);
    const payload = {
      orderId: String(orderId),
      petName: String(order.petName || "반려동물").slice(0, 60),
      species: String(order.species || "반려동물").slice(0, 40),
      hospitalName,
      status: String(order.status || "배차 확인 중").slice(0, 120),
      dispatchStatus: String(order.dispatchStatus || "PENDING").slice(0, 40),
      vehicleInfo: String(order.vehicleInfo || "발동 안심 케어카").slice(0, 100),
      guardName: String(order.assignedGuardName || "담당 안심 가드").slice(0, 60),
      isCompleted: Boolean(order.isCompleted),
      tollFreeNote: "카카오내비 추천 경로 · 시내 통행료 0원 (회사 부담)",
      updatedAt: Date.now(),
    };
    if (Number.isFinite(roundTripKm) && roundTripKm > 0 && roundTripKm <= 500) {
      payload.estimatedRoundTripKm = Math.round(roundTripKm * 10) / 10;
    }
    if (Number.isFinite(distSurcharge) && distSurcharge >= 0 && distSurcharge <= 500000) {
      payload.distanceSurcharge = Math.round(distSurcharge);
    }

    const coords = await resolveHospitalCoordsForTracking(hospitalName, order);
    if (coords) {
      payload.hospitalLat = coords.lat;
      payload.hospitalLng = coords.lng;
    }

    await db.collection("public_tracking").doc(trackingToken).set(payload, { merge: true });
  } catch (err) {
    logger.warn("syncEnrichedPublicTrackingSnapshot failed", { orderId, error: String(err) });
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

    // 0) 가족 실시간 추적 스냅샷(public_tracking) 병원 좌표·카카오내비 거리 자동 보강
    await syncEnrichedPublicTrackingSnapshot(orderId, order);

    // 1) 출근 ON + 권역 우선 스마트 배차 푸시 발송
    try {
      const dispatch = await resolveSmartDispatchGuardTokens(order);
      const districtTag = dispatch.targetDistrict ? `[${dispatch.targetDistrict}] ` : "";
      const title = `🚨 ${districtTag}신규 동행 배차 요청 (${petName})`;
      const body = `${hospitalName} · ${order.time || "즉시 확인"} | 앱에서 배차 수락/거절을 선택해 주세요.`;

      if (dispatch.tokens.length > 0) {
        await admin.messaging().sendEachForMulticast({
          tokens: dispatch.tokens,
          notification: { title, body },
          data: {
            type: "NEW_DISPATCH",
            orderId,
            district: dispatch.targetDistrict || "",
            dispatchTier: dispatch.tier,
          },
          ...buildPlatformPushConfig("baldong_urgent_channel"),
        });
        logger.info("Smart dispatch push sent", {
          orderId,
          tier: dispatch.tier,
          district: dispatch.targetDistrict,
          recipientCount: dispatch.tokens.length,
        });
      } else {
        await admin.messaging().send({
          topic: "guards",
          notification: { title, body },
          data: { type: "NEW_DISPATCH", orderId, district: dispatch.targetDistrict || "" },
          ...buildPlatformPushConfig("baldong_urgent_channel"),
        });
      }
    } catch (fcmErr) {
      logger.warn("onOrderCreated FCM dispatch failed (continuing to Alimtalk)", { orderId, error: String(fcmErr) });
    }

    // 2) 보호자 카카오 알림톡 접수 확인 + 가족용 실시간 추적 링크 발송
    await sendKakaoAlimtalk({
      orderId,
      toPhone: order.ownerPhone,
      templateCode: "BALDONG_ORDER_CREATED",
      title: "[발자국동행] 동행 예약 접수 완료",
      message: `${petName} 아이의 ${hospitalName} 안심 병원 동행 예약이 접수되었습니다.\n아래 링크에서 가족 누구나 실시간 이동 현황을 확인하실 수 있습니다.`,
      trackingUrl,
    });
  }
);

/**
 * 2. 오더 상태 / 배차 수락·거절 / 추가금 결제 요청 변경 트리거 (orders/{orderId} onUpdate)
 */
exports.onOrderStatusChanged = onDocumentUpdated(
  { document: "orders/{orderId}", region: REGION },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;

    const orderId = event.params.orderId;
    const petName = after.petName || "반려동물";
    const hospitalName = after.hospitalName || "동물병원";
    const guardName = after.assignedGuardName || "담당 가드";
    const trackingToken = after.trackingToken || `TRK_${orderId.replace(/[^a-zA-Z0-9]/g, "")}_BALDONG`;
    const trackingUrl = `https://baldong.com/track.html?t=${encodeURIComponent(trackingToken)}`;

    // 2-0) 가족 실시간 추적 스냅샷(public_tracking) 최신 상태·병원 좌표·거리 자동 동기화
    await syncEnrichedPublicTrackingSnapshot(orderId, after);

    // 2-A) 추가 요금(초과 대기 / 초과 거리) 정산 요청 발생 시 즉시 보호자 푸시
    // 동일 금액 재청구(extraFeeRequestedAt 변경) 시에도 미결제 상태라면 재알림 발송
    const prevExtra = Number(before.extraFeeAmount || 0);
    const nextExtra = Number(after.extraFeeAmount || 0);
    const prevExtraReqAt = Number(before.extraFeeRequestedAt || 0);
    const nextExtraReqAt = Number(after.extraFeeRequestedAt || 0);
    const isExtraFeeTriggered = nextExtra > 0 && after.extraFeePaid !== true && (
      nextExtra !== prevExtra ||
      (nextExtraReqAt > 0 && nextExtraReqAt !== prevExtraReqAt)
    );
    if (isExtraFeeTriggered) {
      const formattedWon = nextExtra.toLocaleString("ko-KR");
      const reason = after.extraFeeReason || "병원 진료 대기 연장 / 추가 운행 정산";
      const extraTitle = `💳 추가 요금 결제 요청 (${formattedWon}원)`;
      const extraBody = `${petName} · ${reason} | 앱 [예약 내역]에서 확인 후 간편 결제해 주세요.`;
      await sendPushToCustomer({
        userId: after.userId,
        userEmail: after.userEmail,
        title: extraTitle,
        body: extraBody,
        data: { type: "EXTRA_FEE_REQUEST", orderId, amount: String(nextExtra) },
      });
      await sendKakaoAlimtalk({
        orderId,
        toPhone: after.ownerPhone,
        templateCode: "BALDONG_EXTRA_FEE",
        title: extraTitle,
        message: extraBody,
        trackingUrl,
      });
    }

    // 2-B) 🔒 6단계 안전 귀가 완료 시 서버 측 도어락 비밀번호/사진 강제 자동 파기 안전장치
    const isNowCompleted = after.isCompleted === true ||
      String(after.status || "").includes("안전 귀가 완료") ||
      String(after.status || "").includes("귀가 완료");
    const hasResidualDoorlock = Boolean(
      (typeof after.encryptedDoorlock === "string" && after.encryptedDoorlock.trim().length > 0) ||
      (typeof after.doorlockPassword === "string" && after.doorlockPassword.trim().length > 0) ||
      (typeof after.doorlockPhotoUri === "string" && after.doorlockPhotoUri.trim().length > 0) ||
      after.doorlockPurged !== true
    );
    if (isNowCompleted && hasResidualDoorlock) {
      try {
        const purgedAt = Date.now();
        await event.data.after.ref.set({
          encryptedDoorlock: admin.firestore.FieldValue.delete(),
          doorlockPassword: admin.firestore.FieldValue.delete(),
          doorlockPhotoUri: admin.firestore.FieldValue.delete(),
          doorlockPurged: true,
          doorlockPurgedAt: purgedAt,
          doorlockPurgedBy: "SERVER_AUTO",
        }, { merge: true });
        await db.collection("doorlock_access_logs").add({
          orderId,
          action: "SERVER_AUTO_PURGE",
          assignedGuardName: guardName,
          accessedAt: purgedAt,
        });
        logger.info("Server auto-purged doorlock credentials on order completion", { orderId });
      } catch (purgeErr) {
        logger.error("Server doorlock auto-purge failed", { orderId, error: String(purgeErr) });
      }
    }

    // 2-C) ⏱️ 병원 무료 대기 종료 5분 전 보호자 사전 경고 (가드 앱 25분 도달 즉시 요청 · 트랜잭션 중복 차단)
    const prevWarnReq = Number(before.waitingWarnRequestedAt || 0);
    const nextWarnReq = Number(after.waitingWarnRequestedAt || 0);
    if (nextWarnReq > 0 && nextWarnReq !== prevWarnReq && after.waitingWarn5MinSent !== true) {
      await sendHospitalWaiting5MinWarning(event.data.after.ref, orderId, after);
    }

    const statusChanged = before.status !== after.status;
    const dispatchChanged = before.dispatchStatus !== after.dispatchStatus;
    const completedChanged = before.isCompleted !== after.isCompleted;
    if (!statusChanged && !dispatchChanged && !completedChanged) return;

    const classifyStage = (doc) => {
      const s = String(doc?.status || "").trim();
      const d = String(doc?.dispatchStatus || "").trim();
      const dUpper = d.toUpperCase();
      if (dUpper === "REJECTED" || d.includes("거절")) return "REDISPATCH";
      if (dUpper === "CANCELLED" || s.includes("취소")) return "CANCELLED";
      if (dUpper === "REFUNDED" || s.includes("환불")) return "REFUNDED";
      if (
        doc?.isCompleted === true ||
        s.startsWith("6.") ||
        s.includes("안전 귀가 완료") ||
        s.includes("귀가 완료") ||
        s.includes("동행 완료") ||
        s.includes("정산 완료")
      ) {
        return "STAGE_5_COMPLETED";
      }
      if (
        s.startsWith("5.") ||
        s.includes("귀가 이송") ||
        s.includes("귀가 출발") ||
        s.includes("안전 귀가 중") ||
        (s.includes("귀가") && !s.includes("완료")) ||
        s.includes("복귀")
      ) {
        return "STAGE_4B_RETURNING";
      }
      if (s.startsWith("4.") || s.includes("리포트 전송") || s.includes("진료 완료")) {
        return "STAGE_4_REPORT";
      }
      if (s.startsWith("3.") || s.includes("병원 도착") || s.includes("진료 동행") || s.includes("진료 중") || s.includes("진료 진행")) {
        return "STAGE_3_HOSPITAL";
      }
      // ⚠️ '배차 대기 / 접수 대기'(레거시 '1. 배차 대기 중' 포함)는 출동 전이므로 '1.' 출발 판별보다 먼저 제외
      if (s.includes("배차 대기") || s.includes("접수 대기")) {
        return "STATUS_UPDATE";
      }
      // ⚠️ '1. 픽업 출동' / '픽업 장소로 이동 중'은 출발 단계(STAGE_1)이므로 '픽업 완료(STAGE_2)'보다 먼저 판별
      if (
        s.startsWith("1.") ||
        s.includes("픽업 출동") ||
        s.includes("픽업 장소로 이동") ||
        s.includes("운행 시작") ||
        (s.includes("픽업") && (s.includes("출발") || s.includes("출동") || s.includes("이동")))
      ) {
        return "STAGE_1_DEPARTED";
      }
      if (
        s.startsWith("2.") ||
        s.includes("픽업 완료") ||
        s.includes("안심 픽업") ||
        s.includes("자택 도착") ||
        s.includes("탑승") ||
        s.includes("바디캠")
      ) {
        return "STAGE_2_PICKED_UP";
      }
      if (s.includes("출발") || s.includes("출동")) {
        return "STAGE_1_DEPARTED";
      }
      if (dUpper === "ACCEPTED" || d.includes("수락") || s.includes("배차 확정") || s.includes("배차 완료")) {
        return "STAGE_0_ACCEPTED";
      }
      return "STATUS_UPDATE";
    };

    const statusStr = String(after.status || "").trim();
    const prevStageCode = classifyStage(before);
    const stageCode = classifyStage(after);

    // 동일 단계 중복 푸시 원천 차단 (예: 상태 문구만 미세 수정 시 재발송 방지)
    if (stageCode !== "STATUS_UPDATE" && stageCode === prevStageCode && !completedChanged) {
      logger.info("Duplicate stage notification skipped", { orderId, stageCode });
      return;
    }

    const isCancelled = stageCode === "CANCELLED";
    const isRefunded = stageCode === "REFUNDED";

    let title = `🐾 ${petName} 동행 상태 업데이트`;
    let body = `[${statusStr}] ${hospitalName} (${guardName})`;

    if (stageCode === "REDISPATCH") {
      title = "🔄 대체 가드 재배차 진행 중";
      body = `${petName} 아이의 안전한 이동을 위해 다른 전담 가드를 신속 배정 중입니다.`;
    } else if (stageCode === "CANCELLED") {
      title = `❌ ${petName} 동행 예약 취소 완료`;
      body = `${hospitalName} 동행 예약이 취소 처리되었습니다.`;
      try {
        await admin.messaging().send({
          topic: "guards",
          notification: {
            title: `❌ 예약 취소 안내 (${petName})`,
            body: `${hospitalName} · ${after.cancelReason || "보호자 직접 취소"}`,
          },
          data: { type: "ORDER_CANCELLED", orderId },
          ...buildPlatformPushConfig("baldong_urgent_channel"),
        });
      } catch (cancelFcmErr) {
        logger.warn("Cancel guard topic FCM failed", { orderId, error: String(cancelFcmErr) });
      }
    } else if (stageCode === "REFUNDED") {
      title = `💳 ${petName} 예약 환불 취소 완료`;
      body = `${hospitalName} 예약의 가결제 환불 취소가 완료되었습니다.`;
    } else if (stageCode === "STAGE_5_COMPLETED") {
      title = `✅ [${petName}] 안전 귀가 완료!`;
      body = `${hospitalName} 동행이 안전하게 마무리되었습니다. 디지털 진료 리포트와 영수증을 확인해 주세요.`;
    } else if (stageCode === "STAGE_4B_RETURNING") {
      title = `🏠 [${petName}] 안전 귀가 출발!`;
      body = `${guardName} 가드와 함께 ${petName} 아이가 자택으로 안전하게 출발했습니다. 실시간 위치로 확인해 보세요.`;
    } else if (stageCode === "STAGE_4_REPORT") {
      title = `🩺 [${petName}] 진료 완료 · 수의사 리포트 도착`;
      body = `${hospitalName} 진료와 영수증·처방전 등록이 완료되었습니다. 앱에서 상세 소견서를 확인해 주세요.`;
    } else if (stageCode === "STAGE_3_HOSPITAL") {
      title = `🏥 [${petName}] ${hospitalName} 도착 · 진료 동행 중`;
      body = `${guardName} 가드가 수의사 진료 과정을 꼼꼼히 동행하며 기록하고 있습니다. (기본 무료 대기 30분 시작)`;
      // iOS/관리자 웹 등 어떤 경로로 병원 도착 처리되어도 서버에서 hospitalArrivedAt 보장
      if (!(Number(after.hospitalArrivedAt || 0) > 0)) {
        try {
          await event.data.after.ref.set({ hospitalArrivedAt: Date.now() }, { merge: true });
        } catch (arrErr) {
          logger.warn("Auto-stamp hospitalArrivedAt failed", { orderId, error: String(arrErr) });
        }
      }
    } else if (stageCode === "STAGE_2_PICKED_UP") {
      title = `🔴 [${petName}] 픽업 완료 · 바디캠 중계 시작`;
      body = `${petName} 아이가 안전하게 탑승해 ${hospitalName}(으)로 이동합니다. 앱에서 실시간 바디캠을 바로 보실 수 있어요.`;
    } else if (stageCode === "STAGE_1_DEPARTED") {
      title = `🚗 [${petName}] 가드가 픽업지로 출발했습니다 (${guardName})`;
      body = `${guardName} 가드가 자택 픽업지로 이동 중입니다. 앱에서 실시간 위치와 도착 예정 시간을 확인해 보세요.`;
    } else if (stageCode === "STAGE_0_ACCEPTED") {
      title = `🛡️ [${petName}] 전담 가드 배차 확정 (${guardName})`;
      body = `${guardName} 가드가 배차를 수락했습니다. 출발 시 실시간 알림과 위치 추적이 자동 시작됩니다.`;
    }

    // 1) 보호자 원격 FCM/APNs 푸시 발송
    await sendPushToCustomer({
      userId: after.userId,
      userEmail: after.userEmail,
      title,
      body,
      data: { type: "ORDER_STATUS", stageCode, orderId, status: statusStr, trackingUrl },
    });

    // 2) 보호자 카카오 알림톡 발송 (실시간 위치 링크 포함)
    await sendKakaoAlimtalk({
      orderId,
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
      await sendPushToCustomer({
        userId: order.userId,
        userEmail: order.userEmail,
        title: `💬 ${msg.senderName || "담당 가드"}님의 메시지`,
        body: preview,
        data: { type: "CHAT_MESSAGE", orderId },
      });
    } else {
      // 담당 가드가 배정되어 있으면 해당 가드에게 우선 발송, 없으면 guards 토픽 발송
      const assignedName = String(order.assignedGuardName || "").replace("가드", "").trim();
      let sentDirect = false;
      if (assignedName) {
        const gSnaps = await db.collection("guard_accounts").get();
        const exactTokens = [];
        const fallbackTokens = [];
        for (const d of gSnaps.docs) {
          const g = d.data() || {};
          if (g.deleted === true || g.isDeleted === true) continue;
          const gName = String(g.guardName || g.name || "").replace("가드", "").trim();
          if (!gName) continue;
          const tokensForGuard = [];
          if (typeof g.fcmToken === "string" && g.fcmToken.length > 10) tokensForGuard.push(g.fcmToken);
          if (typeof g.iosFcmToken === "string" && g.iosFcmToken.length > 10) tokensForGuard.push(g.iosFcmToken);
          if (tokensForGuard.length === 0) continue;

          if (gName === assignedName) {
            exactTokens.push(...tokensForGuard);
          } else if (assignedName.length >= 2 && (gName.includes(assignedName) || assignedName.includes(gName))) {
            fallbackTokens.push(...tokensForGuard);
          }
        }
        const targetTokens = exactTokens.length > 0 ? exactTokens : fallbackTokens;
        if (targetTokens.length > 0) {
          try {
            const multicastRes = await admin.messaging().sendEachForMulticast({
              tokens: [...new Set(targetTokens)],
              notification: {
                title: `💬 ${msg.senderName || "보호자님"}의 안심톡 (${order.petName || ""})`,
                body: preview,
              },
              data: { type: "CHAT_MESSAGE", orderId },
              ...buildPlatformPushConfig("baldong_urgent_channel"),
            });
            if (multicastRes.successCount > 0) {
              sentDirect = true;
            }
          } catch (directErr) {
            logger.warn("Direct guard chat push failed (falling back to guards topic)", { orderId, error: String(directErr) });
          }
        }
      }
      if (!sentDirect) {
        await admin.messaging().send({
          topic: "guards",
          notification: {
            title: `💬 ${msg.senderName || "보호자님"}의 안심톡 (${order.petName || ""})`,
            body: preview,
          },
          data: { type: "CHAT_MESSAGE", orderId },
          ...buildPlatformPushConfig("baldong_urgent_channel"),
        });
      }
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
      ...buildPlatformPushConfig("baldong_urgent_channel"),
    });

    await event.data.ref.set(
      { deliveredAt: Date.now(), status: `원격 FCM/APNs 전송 완료 (topic: ${topic})` },
      { merge: true }
    );
  }
);

/**
 * 5. 💳 PG 실결제 서버 승인 검증 API (토스페이먼츠 / 카드 / 간편결제 공통)
 * - 클라이언트 위변조 방지: 서버에서 시크릿 키로 PG 승인 검증 후 orders 문서에 결제 확정 기록
 */
exports.confirmPgPayment = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "로그인이 필요합니다.");
  }

  const { orderId, paymentKey, amount, provider = "TOSS_PAY", isExtraFee = false } = request.data || {};
  const numericAmount = Number(amount || 0);
  if (!orderId || !paymentKey || !Number.isFinite(numericAmount) || numericAmount <= 0) {
    throw new HttpsError("invalid-argument", "결제 승인 필수 파라미터(orderId, paymentKey, amount)가 누락되었습니다.");
  }

  const secretKey = process.env.TOSS_SECRET_KEY || "";
  const isLiveKey = secretKey.startsWith("live_") || (secretKey.length > 10 && !secretKey.startsWith("test_"));
  let pgVerified = false;
  let pgReceiptUrl = "";
  let pgRawStatus = "SANDBOX_APPROVED";

  const now = Date.now();
  const orderRef = db.collection("orders").doc(String(orderId));
  const orderSnap = await orderRef.get();

  if (!orderSnap.exists) {
    throw new HttpsError("not-found", "결제 대상 주문 정보를 찾을 수 없습니다.");
  }
  const orderData = orderSnap.data() || {};
  const isOwner = await isCallerOrderOwner(request.auth, orderData, { allowLegacyWithoutOwnerUid: true });
  if (!isCallerAdmin(request.auth) && !isOwner) {
    throw new HttpsError("permission-denied", "본인 주문 또는 관리자만 결제를 확정할 수 있습니다.");
  }
  if (isExtraFee) {
    const expectedExtra = Number(orderData.extraFeeAmount || 0);
    if (expectedExtra <= 0 || numericAmount < expectedExtra) {
      throw new HttpsError("failed-precondition", "청구된 추가 요금 금액과 결제 금액이 일치하지 않습니다.");
    }
  } else {
    // 🛡️ 서버 측 기본 예약 결제 금액 교차 검증 (클라이언트 금액 위변조 차단)
    const priceStr = String(orderData.estimatedPrice || "");
    const wonMatch = priceStr.match(/([\d,]+)\s*원/);
    const storedOrderWon = wonMatch ? (parseInt(wonMatch[1].replace(/,/g, ""), 10) || 0) : 0;
    if (storedOrderWon > 0 && numericAmount < storedOrderWon) {
      logger.warn("PG confirm underpayment blocked", { orderId, numericAmount, storedOrderWon });
      throw new HttpsError(
        "failed-precondition",
        `주문 확정 금액(${storedOrderWon.toLocaleString("ko-KR")}원)과 결제 요청 금액이 일치하지 않습니다.`
      );
    }
    // 트림 최소 기본료 검증 (쿠폰/포인트 전액 차감이 아닌 이상 비정상 1원 결제 등 차단)
    const usedPts = Math.max(0, Number(orderData.usedPoints || 0));
    const serviceStr = String(orderData.serviceType || "");
    const trimBase = serviceStr.includes("긴급") ? 59000 : (serviceStr.includes("당일") || serviceStr.includes("미예약") ? 42000 : 35000);
    const waitPkgHours = Number(orderData.waitingPackageHours || 0);
    const waitPkgFee = waitPkgHours >= 3 ? 35000 : (waitPkgHours >= 2 ? 20000 : 0);
    const distFee = Math.max(0, Number(orderData.distanceSurcharge || 0));
    // 최대 허용 할인(포인트 + 쿠폰 최대 20,000원) 감안 하한선 검증
    const maxAllowedDiscount = usedPts + 20000;
    const minSanityFloor = Math.max(0, (trimBase + waitPkgFee + distFee) - maxAllowedDiscount);
    if (!isCallerAdmin(request.auth) && minSanityFloor > 0 && numericAmount < minSanityFloor) {
      logger.warn("PG confirm below server sanity floor", { orderId, numericAmount, minSanityFloor, trimBase, waitPkgFee, distFee, usedPts });
      throw new HttpsError("failed-precondition", "서버 요금 산정 기준과 결제 금액이 일치하지 않습니다.");
    }
  }

  const keyStr = String(paymentKey);
  const isSandboxPaymentKey = keyStr.startsWith("SANDBOX_") || keyStr.startsWith("SIM_") || keyStr.startsWith("MOCK_");
  if (secretKey && !isSandboxPaymentKey) {
    const encodedAuth = Buffer.from(`${secretKey}:`).toString("base64");
    const res = await fetch("https://api.tosspayments.com/v1/payments/confirm", {
      method: "POST",
      headers: {
        Authorization: `Basic ${encodedAuth}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ paymentKey, orderId, amount: numericAmount }),
    });
    const bodyJson = await res.json().catch(() => ({}));
    if (!res.ok) {
      logger.error("PG confirm rejected", { orderId, status: res.status, bodyJson });
      throw new HttpsError("failed-precondition", bodyJson.message || "PG 결제 승인에 실패했습니다.");
    }
    if (Number(bodyJson.totalAmount) !== numericAmount) {
      throw new HttpsError("failed-precondition", "결제 금액 위변조가 감지되었습니다.");
    }
    pgVerified = true;
    pgRawStatus = String(bodyJson.status || "DONE");
    pgReceiptUrl = String(bodyJson.receipt?.url || "");
  }

  if (isExtraFee) {
    await orderRef.set({
      extraFeePaid: true,
      extraFeePaymentKey: String(paymentKey),
      extraFeePaidAt: now,
      extraFeeVerifiedByServer: pgVerified,
      updatedAt: now,
    }, { merge: true });
  } else {
    await orderRef.set({
      paymentKey: String(paymentKey),
      paymentProvider: String(provider),
      paymentVerifiedByServer: pgVerified,
      paymentIsLive: isLiveKey,
      paymentReceiptUrl: pgReceiptUrl,
      paymentApprovedAt: now,
      serverVerifiedAmount: numericAmount,
      updatedAt: now,
    }, { merge: true });
  }

  await db.collection("payment_audit_logs").add({
    action: isExtraFee ? "CONFIRM_EXTRA_FEE" : "CONFIRM_ORDER",
    orderId: String(orderId),
    paymentKey: String(paymentKey),
    amount: numericAmount,
    provider: String(provider),
    pgVerified,
    isLive: isLiveKey,
    pgRawStatus,
    callerUid: request.auth.uid,
    createdAt: now,
  });

  return {
    ok: true,
    isSandbox: !isLiveKey,
    pgVerified,
    status: pgRawStatus,
    receiptUrl: pgReceiptUrl,
  };
});

/**
 * 6. 💳 PG 서버 결제 취소/환불 API
 */
exports.cancelPgPayment = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "로그인이 필요합니다.");
  }

  const { orderId, paymentKey, cancelReason = "보호자 요청 취소", cancelAmount = null } = request.data || {};
  if (!orderId || !paymentKey) {
    throw new HttpsError("invalid-argument", "orderId와 paymentKey가 필요합니다.");
  }

  const orderRef = db.collection("orders").doc(String(orderId));
  const snap = await orderRef.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "주문 정보를 찾을 수 없습니다.");
  }
  const order = snap.data() || {};
  const isOwner = await isCallerOrderOwner(request.auth, order, { allowLegacyWithoutOwnerUid: true });
  if (!isCallerAdmin(request.auth) && !isOwner) {
    throw new HttpsError("permission-denied", "본인 주문 또는 관리자만 환불 취소할 수 있습니다.");
  }

  const secretKey = process.env.TOSS_SECRET_KEY || "";
  let pgCancelled = false;
  const cancelKeyStr = String(paymentKey);
  const isNonLiveCancelKey =
    cancelKeyStr.startsWith("SANDBOX_") ||
    cancelKeyStr.startsWith("SIM_") ||
    cancelKeyStr.startsWith("MOCK_") ||
    cancelKeyStr.startsWith("point_full_");

  if (secretKey && !isNonLiveCancelKey) {
    const encodedAuth = Buffer.from(`${secretKey}:`).toString("base64");
    const payload = { cancelReason: String(cancelReason) };
    if (cancelAmount && Number(cancelAmount) > 0) payload.cancelAmount = Number(cancelAmount);
    const res = await fetch(`https://api.tosspayments.com/v1/payments/${encodeURIComponent(paymentKey)}/cancel`, {
      method: "POST",
      headers: {
        Authorization: `Basic ${encodedAuth}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(payload),
    });
    const bodyJson = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new HttpsError("failed-precondition", bodyJson.message || "PG 환불 취소에 실패했습니다.");
    }
    pgCancelled = true;
  }

  await db.collection("payment_audit_logs").add({
    action: "CANCEL_PAYMENT",
    orderId: String(orderId),
    paymentKey: String(paymentKey),
    cancelReason: String(cancelReason),
    pgCancelled,
    callerUid: request.auth.uid,
    createdAt: Date.now(),
  });

  return { ok: true, pgCancelled };
});

/**
 * 7. 📱 서버 기반 본인확인 SMS OTP 발송 & 검증 (API 키 앱 비노출 보안 구조)
 */
exports.requestSmsVerification = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "인증 세션이 필요합니다.");
  }

  const cleanPhone = String(request.data?.phone || "").replace(/[^0-9]/g, "");
  if (cleanPhone.length < 10 || cleanPhone.length > 11) {
    throw new HttpsError("invalid-argument", "올바른 휴대폰 번호를 입력해 주세요.");
  }

  const code = String(crypto.randomInt(100000, 1000000));
  const salt = process.env.SMS_OTP_SALT || "BaldongSmsOtpSalt#2026";
  const phoneHash = crypto.createHash("sha256").update(`${cleanPhone}:${salt}`).digest("hex");
  const codeHash = crypto.createHash("sha256").update(`${cleanPhone}:${code}:${salt}`).digest("hex");

  const now = Date.now();
  await db.collection("sms_verifications").doc(phoneHash).set({
    codeHash,
    callerUid: request.auth.uid,
    attempts: 0,
    expiresAt: now + 5 * 60 * 1000,
    createdAt: now,
  });

  const apiKey = process.env.ALIGO_API_KEY || "";
  const userId = process.env.ALIGO_USER_ID || "";
  const sender = process.env.ALIGO_SENDER_PHONE || "01037865394";

  if (!apiKey || !userId) {
    logger.info("SMS OTP sandbox fallback (ALIGO_API_KEY / ALIGO_USER_ID not set)");
    return {
      ok: true,
      isSandbox: true,
      devCode: code,
      message: `테스트 모드: 인증번호 [${code}]가 발급되었습니다.`,
    };
  }

  const formBody = new URLSearchParams({
    key: apiKey,
    user_id: userId,
    sender: sender.replace(/[^0-9]/g, ""),
    receiver: cleanPhone,
    msg: `[발자국동행] 본인확인 인증번호 [${code}]를 입력해 주세요. (5분 내 유효)`,
    title: "발자국동행 본인인증",
  });

  const res = await fetch("https://apis.aligo.in/send/", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8" },
    body: formBody.toString(),
  });
  const json = await res.json().catch(() => ({}));
  const success = res.ok && (json.result_code === 1 || json.result_code === "1");
  if (!success) {
    logger.error("Aligo SMS send failed", { status: res.status, json });
    throw new HttpsError("internal", json.message || "SMS 발송에 실패했습니다.");
  }

  return {
    ok: true,
    isSandbox: false,
    message: "인증번호가 휴대폰 문자로 발송되었습니다.",
  };
});

exports.verifySmsCode = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "인증 세션이 필요합니다.");
  }

  const cleanPhone = String(request.data?.phone || "").replace(/[^0-9]/g, "");
  const inputCode = String(request.data?.code || "").trim();
  if (cleanPhone.length < 10 || inputCode.length !== 6) {
    throw new HttpsError("invalid-argument", "6자리 인증번호를 입력해 주세요.");
  }

  const salt = process.env.SMS_OTP_SALT || "BaldongSmsOtpSalt#2026";
  const phoneHash = crypto.createHash("sha256").update(`${cleanPhone}:${salt}`).digest("hex");
  const docRef = db.collection("sms_verifications").doc(phoneHash);
  const snap = await docRef.get();
  if (!snap.exists) {
    return { verified: false, reason: "인증 요청 내역이 없습니다." };
  }

  const data = snap.data() || {};
  if (Date.now() > Number(data.expiresAt || 0)) {
    await docRef.delete().catch(() => {});
    return { verified: false, reason: "인증번호 유효시간(5분)이 만료되었습니다." };
  }
  if (Number(data.attempts || 0) >= 5) {
    return { verified: false, reason: "인증 시도 횟수(5회)를 초과했습니다. 재전송해 주세요." };
  }

  const expectedHash = crypto.createHash("sha256").update(`${cleanPhone}:${inputCode}:${salt}`).digest("hex");
  if (expectedHash !== data.codeHash) {
    await docRef.update({ attempts: admin.firestore.FieldValue.increment(1) }).catch(() => {});
    return { verified: false, reason: "인증번호가 일치하지 않습니다." };
  }

  await docRef.delete().catch(() => {});
  return { verified: true };
});

/**
 * 8. 🔑 서버 전용 도어락 복호화 & 열람 감사 로그 API
 * - 배차 수락된 가드 / 관리자 / 본인만 복호화 가능, 완료·파기된 주문은 즉시 차단
 */
exports.decryptOrderDoorlock = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "로그인이 필요합니다.");
  }

  const orderId = String(request.data?.orderId || "").trim();
  if (!orderId) {
    throw new HttpsError("invalid-argument", "orderId가 필요합니다.");
  }

  const orderSnap = await db.collection("orders").doc(orderId).get();
  if (!orderSnap.exists) {
    throw new HttpsError("not-found", "주문 정보를 찾을 수 없습니다.");
  }
  const order = orderSnap.data() || {};

  const isOwner = await isCallerOrderOwner(request.auth, order, { allowLegacyWithoutOwnerUid: false });
  let isRegisteredGuard = false;
  if (isCallerGuardOrAdmin(request.auth) && !isCallerAdmin(request.auth)) {
    const callerEmail = String(request.auth.token.email || "").toLowerCase();
    const rawAccountId = callerEmail.endsWith("@baldong.com") ? callerEmail.split("@")[0] : "";
    const guardAccountId = rawAccountId === "driver" ? "guard1" : rawAccountId;
    if (request.auth.token.guard === true) {
      const claimGuardDocId = String(request.auth.token.guardDocId || "").trim();
      if (claimGuardDocId) {
        const gSnap = await db.collection("guard_accounts").doc(claimGuardDocId).get();
        const gData = gSnap.exists ? (gSnap.data() || {}) : null;
        isRegisteredGuard = !(gData && (gData.deleted === true || gData.isDeleted === true));
      } else {
        isRegisteredGuard = true;
      }
    } else if (guardAccountId) {
      const gSnap = await db.collection("guard_accounts").doc(guardAccountId).get();
      let gData = gSnap.exists ? (gSnap.data() || {}) : null;
      if (!gData && rawAccountId) {
        const qSnap = await db.collection("guard_accounts").where("accountId", "==", rawAccountId).limit(1).get();
        if (!qSnap.empty) gData = qSnap.docs[0].data() || {};
      }
      isRegisteredGuard = Boolean(gData && gData.deleted !== true && gData.isDeleted !== true);
    }
  }
  if (!isCallerAdmin(request.auth) && !isRegisteredGuard && !isOwner) {
    throw new HttpsError("permission-denied", "도어락 정보 열람 권한이 없습니다.");
  }
  if (order.doorlockPurged === true || order.isCompleted === true) {
    throw new HttpsError("failed-precondition", "이미 안전 귀가 완료 및 영구 파기된 도어락 정보입니다.");
  }

  const cipherText = String(order.encryptedDoorlock || "");
  if (!cipherText) {
    return { plaintext: "" };
  }

  let plaintext = cipherText;
  if (cipherText.startsWith("ENC_AES256:")) {
    const raw = Buffer.from(cipherText.slice("ENC_AES256:".length), "base64");
    if (raw.length <= 16) {
      throw new HttpsError("internal", "암호화 데이터 형식이 올바르지 않습니다.");
    }
    const iv = raw.subarray(0, 16);
    const enc = raw.subarray(16);

    // 서버 KMS 시크릿 우선, 하위 호환 키 폴백
    const keyCandidates = [];
    if (process.env.DOORLOCK_KMS_KEY && Buffer.from(process.env.DOORLOCK_KMS_KEY, "utf8").length === 32) {
      keyCandidates.push(Buffer.from(process.env.DOORLOCK_KMS_KEY, "utf8"));
    }
    const legacyMasked = [
      0x1c, 0x35, 0x28, 0x0a, 0x3f, 0x2e, 0x18, 0x3b,
      0x36, 0x3e, 0x35, 0x34, 0x3d, 0x68, 0x6a, 0x68,
      0x6c, 0x09, 0x3f, 0x39, 0x2f, 0x28, 0x3f, 0x11,
      0x3f, 0x23, 0x68, 0x6f, 0x6c, 0x18, 0x33, 0x2e,
    ];
    keyCandidates.push(Buffer.from(legacyMasked.map((b) => b ^ 0x5a)));

    let decoded = null;
    for (const keyBuf of keyCandidates) {
      try {
        const decipher = crypto.createDecipheriv("aes-256-cbc", keyBuf, iv);
        decoded = Buffer.concat([decipher.update(enc), decipher.final()]).toString("utf8");
        break;
      } catch (_) {}
    }
    if (decoded === null) {
      throw new HttpsError("internal", "도어락 복호화에 실패했습니다.");
    }
    plaintext = decoded;
  }

  await db.collection("doorlock_access_logs").add({
    orderId,
    callerUid: request.auth.uid,
    callerEmail: request.auth.token.email || "",
    assignedGuardName: order.assignedGuardName || "",
    accessedAt: Date.now(),
  });

  return { plaintext };
});

/**
 * 9. 🚨 가드 현장 응급 SOS 발생 시 관리자 즉시 긴급 알림 (guard_sos_alerts onCreate)
 */
exports.onGuardSosCreated = onDocumentCreated(
  { document: "guard_sos_alerts/{alertId}", region: REGION },
  async (event) => {
    const alert = event.data?.data();
    if (!alert) return;
    const alertId = event.params.alertId;
    const guardName = String(alert.guardName || "현장 가드");
    const carPlate = String(alert.carPlate || "");
    const reason = String(alert.reason || "현장 긴급 호출");
    const lat = Number(alert.lat || 0);
    const lng = Number(alert.lng || 0);
    const mapUrl = (lat > 1 && lng > 1)
      ? `https://map.naver.com/v5/search/${lat.toFixed(6)},${lng.toFixed(6)}`
      : "https://baldong.com/gate96/";

    const title = `🚨 [긴급 SOS] ${guardName} 현장 호출`;
    const body = `${reason}${carPlate ? ` (${carPlate})` : ""} · 관리자 관제실에서 즉시 확인하세요.`;

    await sendPushToAdmins({
      title,
      body,
      eventType: "GUARD_SOS",
      data: { type: "GUARD_SOS", alertId, guardName, carPlate, reason, mapUrl },
    });

    const adminAlertPhone = String(process.env.ADMIN_ALERT_PHONE || "").trim();
    if (adminAlertPhone) {
      await sendKakaoAlimtalk({
        orderId: alertId,
        toPhone: adminAlertPhone,
        templateCode: "BALDONG_GUARD_SOS",
        title,
        message: body,
        trackingUrl: mapUrl,
      });
    }
  }
);

/**
 * 10. 💸 가드 주간 정산 신청 접수 시 관리자 실시간 알림 (settlement_requests onCreate)
 */
exports.onSettlementRequestCreated = onDocumentCreated(
  { document: "settlement_requests/{reqId}", region: REGION },
  async (event) => {
    const req = event.data?.data();
    if (!req) return;
    const reqId = event.params.reqId;
    const guardName = String(req.guardName || "가드");
    const orderCount = Number(req.orderCount || 0);
    const netAmount = Number(req.netAmount || 0);
    const formattedNet = netAmount.toLocaleString("ko-KR");

    await sendPushToAdmins({
      title: `💸 주간 정산 신청 접수 (${guardName})`,
      body: `완료 ${orderCount}건 · 실지급 예상 ${formattedNet}원 | gate96 정산 승인 센터에서 확인해 주세요.`,
      eventType: "SETTLEMENT_REQUEST",
      data: { type: "SETTLEMENT_REQUEST", reqId, guardName, netAmount: String(netAmount), orderCount: String(orderCount) },
    });
  }
);

/**
 * 11. 🔐 가드 전용 Firebase Custom Token 발급 (신규 가드 · PIN 변경 · 짧은 PIN 포함 100% guard=true 클레임 보장)
 */
exports.issueGuardCustomToken = onCall({ region: REGION }, async (request) => {
  const rawLoginId = String(request.data?.loginId || "").trim();
  const rawPin = String(request.data?.pin || "").trim();
  if (!rawLoginId || !rawPin) {
    throw new HttpsError("invalid-argument", "가드 아이디와 비밀번호를 입력해 주세요.");
  }

  const normalizedId = rawLoginId.toLowerCase();
  const targetDocId = normalizedId === "driver" ? "guard1" : normalizedId;
  const inputHash = sha256SaltedGuardPin(rawPin);

  let matchedDocId = "";
  let matchedData = null;

  // 1) 문서 ID 직접 조회
  const directSnap = await db.collection("guard_accounts").doc(targetDocId).get();
  if (directSnap.exists) {
    matchedDocId = directSnap.id;
    matchedData = directSnap.data() || {};
  }

  // 2) accountId / loginId 필드 검색 (웹 관리자 신규 생성 가드 대응)
  if (!matchedData) {
    const allSnaps = await db.collection("guard_accounts").limit(100).get();
    for (const doc of allSnaps.docs) {
      const d = doc.data() || {};
      const candidates = [
        doc.id,
        d.accountId,
        d.loginId,
        ...(Array.isArray(d.loginIds) ? d.loginIds : []),
      ]
        .map((v) => String(v || "").trim().toLowerCase())
        .filter(Boolean);
      if (candidates.includes(normalizedId)) {
        matchedDocId = doc.id;
        matchedData = d;
        break;
      }
    }
  }

  // 3) Firestore에 아직 문서가 없는 기본 가드(guard1/guard2/guard3/driver) 폴백 허용
  if (!matchedData && DEFAULT_GUARD_IDS.has(normalizedId)) {
    matchedDocId = targetDocId;
    matchedData = { guardName: targetDocId, deleted: false };
  }

  if (!matchedData || matchedData.deleted === true || matchedData.isDeleted === true) {
    throw new HttpsError("permission-denied", "등록되지 않았거나 비활성화된 가드 계정입니다.");
  }

  const storedHash = String(matchedData.passwordHash || "").trim().toLowerCase();
  const storedPlain = String(matchedData.customPinPlain || matchedData.guardPin || matchedData.pin || "").trim();

  let verified = false;
  if (storedHash) {
    verified = inputHash === storedHash;
  } else if (storedPlain) {
    verified = rawPin === storedPlain || inputHash === sha256SaltedGuardPin(storedPlain);
  } else {
    verified = inputHash === GUARD_COMMON_HASH;
  }

  if (!verified) {
    throw new HttpsError("permission-denied", "가드 아이디 또는 비밀번호가 일치하지 않습니다.");
  }

  const uid = `guard_${matchedDocId}`;
  const guardName = String(matchedData.guardName || matchedData.name || matchedDocId);
  const customToken = await admin.auth().createCustomToken(uid, {
    guard: true,
    guardDocId: matchedDocId,
    guardName,
  });

  return {
    ok: true,
    customToken,
    guardDocId: matchedDocId,
    guardName,
  };
});

/**
 * 12. 🛡️ 가드 계정 삭제/비밀번호 변경 시 기존 인증 토큰 자동 회수 (guard_accounts onWrite)
 */
exports.onGuardAccountWritten = onDocumentWritten(
  { document: "guard_accounts/{guardId}", region: REGION },
  async (event) => {
    const guardId = event.params.guardId;
    const before = event.data?.before?.data() || null;
    const after = event.data?.after?.data() || null;

    const wasDeleted = !after || after.deleted === true || after.isDeleted === true;
    const pinChanged = Boolean(
      before && after &&
      (String(before.passwordHash || "") !== String(after.passwordHash || "") ||
       String(before.customPinPlain || "") !== String(after.customPinPlain || ""))
    );

    if (!wasDeleted && !pinChanged) return;

    const customUid = `guard_${guardId}`;
    try {
      await admin.auth().revokeRefreshTokens(customUid);
      logger.info("Revoked guard custom token refresh tokens", { guardId, wasDeleted, pinChanged });
    } catch (_) {}

    const rawAccountId = String(after?.accountId || before?.accountId || guardId).trim().toLowerCase();
    if (rawAccountId) {
      try {
        const userRecord = await admin.auth().getUserByEmail(`${rawAccountId}@baldong.com`);
        if (wasDeleted) {
          await admin.auth().updateUser(userRecord.uid, { disabled: true });
        }
        await admin.auth().revokeRefreshTokens(userRecord.uid);
      } catch (_) {}
    }
  }
);

// ═════════════════════════════════════════════════════════════════════════════
// 13. 🚕 카카오내비 추천경로 거리 & 사전 확정 거리요금 계산 API (카카오내비 우선 + OSRM 자동 백업)
// - 왕복 10.0km 무료 · 초과 1km당 850원 (100원 단위 반올림 · 사후 추가금 0원 사전 확정 정찰제)
// ═════════════════════════════════════════════════════════════════════════════
const FREE_ROUND_TRIP_KM = 10.0;
const SURCHARGE_PER_KM = 850;
const ROAD_DETOUR_FALLBACK_FACTOR = 1.32;
const ROUTE_CACHE_TTL_MS = 30 * 60 * 1000; // 30분
const GEOCODE_CACHE_TTL_MS = 24 * 60 * 60 * 1000; // 24시간
const MAX_CACHE_ENTRIES = 500;

const routeMemoryCache = new Map();
const geocodeMemoryCache = new Map();

function pruneMemoryCache(cache, maxSize) {
  if (cache.size <= maxSize) return;
  const oldestKey = cache.keys().next().value;
  if (oldestKey !== undefined) cache.delete(oldestKey);
}

function isValidKoreaLatLng(lat, lng) {
  return (
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    lat >= 33.0 && lat <= 39.0 &&
    lng >= 124.0 && lng <= 132.0
  );
}

function haversineDistanceKm(lat1, lng1, lat2, lng2) {
  const R = 6371.0;
  const dLat = ((lat2 - lat1) * Math.PI) / 180;
  const dLng = ((lng2 - lng1) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos((lat1 * Math.PI) / 180) *
      Math.cos((lat2 * Math.PI) / 180) *
      Math.sin(dLng / 2) *
      Math.sin(dLng / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0, 1 - a)));
  return R * c;
}

async function geocodeWithKakao(query, kakaoKey) {
  const cleanQuery = String(query || "").trim();
  if (!cleanQuery || !kakaoKey) return null;

  const cached = geocodeMemoryCache.get(cleanQuery);
  if (cached && cached.expiresAt > Date.now()) {
    return cached.value;
  }

  const headers = { Authorization: `KakaoAK ${kakaoKey}` };
  // 1) 도로명/지번 주소 정밀 검색
  try {
    const addrUrl = `https://dapi.kakao.com/v2/local/search/address.json?query=${encodeURIComponent(cleanQuery)}&size=1`;
    const res = await fetch(addrUrl, { headers, signal: AbortSignal.timeout(3500) });
    if (res.ok) {
      const json = await res.json().catch(() => null);
      const doc = json?.documents?.[0];
      const lat = Number(doc?.y);
      const lng = Number(doc?.x);
      if (isValidKoreaLatLng(lat, lng)) {
        const val = { lat, lng, isExactAddress: true };
        geocodeMemoryCache.set(cleanQuery, { value: val, expiresAt: Date.now() + GEOCODE_CACHE_TTL_MS });
        pruneMemoryCache(geocodeMemoryCache, MAX_CACHE_ENTRIES);
        return val;
      }
    }
  } catch (_) {}

  // 2) 아파트명·건물명·병원명 키워드 검색 폴백
  try {
    const kwUrl = `https://dapi.kakao.com/v2/local/search/keyword.json?query=${encodeURIComponent(cleanQuery)}&size=1`;
    const res = await fetch(kwUrl, { headers, signal: AbortSignal.timeout(3500) });
    if (res.ok) {
      const json = await res.json().catch(() => null);
      const doc = json?.documents?.[0];
      const lat = Number(doc?.y);
      const lng = Number(doc?.x);
      if (isValidKoreaLatLng(lat, lng)) {
        const val = { lat, lng, isExactAddress: true };
        geocodeMemoryCache.set(cleanQuery, { value: val, expiresAt: Date.now() + GEOCODE_CACHE_TTL_MS });
        pruneMemoryCache(geocodeMemoryCache, MAX_CACHE_ENTRIES);
        return val;
      }
    }
  } catch (_) {}

  return null;
}

async function fetchKakaoDrivingRoute(pickupLat, pickupLng, hospitalLat, hospitalLng, kakaoKey) {
  if (!kakaoKey) return null;
  try {
    const url =
      `https://apis-navi.kakaomobility.com/v1/directions` +
      `?origin=${pickupLng.toFixed(6)},${pickupLat.toFixed(6)}` +
      `&destination=${hospitalLng.toFixed(6)},${hospitalLat.toFixed(6)}` +
      `&priority=RECOMMEND&car_fuel=GASOLINE&car_hipass=false&alternatives=false&road_details=false`;
    const res = await fetch(url, {
      headers: {
        Authorization: `KakaoAK ${kakaoKey}`,
        "Content-Type": "application/json",
      },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) {
      logger.warn("Kakao Mobility Directions HTTP error", { status: res.status });
      return null;
    }
    const json = await res.json().catch(() => null);
    const route = json?.routes?.[0];
    if (!route || Number(route.result_code) !== 0 || !route.summary) {
      logger.warn("Kakao Mobility Directions empty/failed route", { resultCode: route?.result_code });
      return null;
    }
    const distanceMeters = Number(route.summary.distance || 0);
    const durationSeconds = Number(route.summary.duration || 0);
    const tollWon = Number(route.summary.fare?.toll || 0);
    if (!Number.isFinite(distanceMeters) || distanceMeters <= 0) return null;
    return {
      oneWayMeters: distanceMeters,
      oneWaySeconds: Math.max(120, durationSeconds),
      oneWayTollWon: Number.isFinite(tollWon) && tollWon > 0 ? Math.round(tollWon) : 0,
      source: "KAKAO_NAVI",
      sourceLabel: "카카오내비 추천 경로 기준",
      isRealNavi: true,
    };
  } catch (err) {
    logger.warn("Kakao Mobility Directions exception", { message: err?.message });
    return null;
  }
}

async function fetchOsrmDrivingRoute(pickupLat, pickupLng, hospitalLat, hospitalLng, straightKm) {
  try {
    const url =
      `https://router.project-osrm.org/route/v1/driving/` +
      `${pickupLng.toFixed(6)},${pickupLat.toFixed(6)};` +
      `${hospitalLng.toFixed(6)},${hospitalLat.toFixed(6)}` +
      `?overview=false&alternatives=false`;
    const res = await fetch(url, {
      headers: { "User-Agent": "BaldongPetCare/1.0 (+https://baldong.com)" },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return null;
    const json = await res.json().catch(() => null);
    const route = json?.routes?.[0];
    const distanceMeters = Number(route?.distance || 0);
    const durationSeconds = Number(route?.duration || 0);
    if (!Number.isFinite(distanceMeters) || distanceMeters <= 0) return null;

    const km = distanceMeters / 1000.0;
    // 비정상 경로 이상치 방어 (직선거리 대비 과도하게 작거나 200km 초과 시 폴백)
    if (km > 200.0 || (straightKm >= 0.5 && km < straightKm * 0.85)) {
      return null;
    }

    // OSRM은 자유교통 흐름 기준이므로 도심 신호·정체 보정(×1.25) 적용
    const adjustedSeconds = Math.max(120, Math.round(durationSeconds * 1.25));
    return {
      oneWayMeters: distanceMeters,
      oneWaySeconds: adjustedSeconds,
      oneWayTollWon: 0,
      source: "OSRM_ROAD",
      sourceLabel: "실도로 내비 경로 기준",
      isRealNavi: true,
    };
  } catch (err) {
    logger.warn("OSRM driving route exception", { message: err?.message });
    return null;
  }
}

function buildRoundTripFareResult({
  oneWayMeters,
  oneWaySeconds,
  oneWayTollWon,
  source,
  sourceLabel,
  isRealNavi,
  isExactAddress,
  pickupLat,
  pickupLng,
  hospitalLat,
  hospitalLng,
}) {
  const oneWayKmRaw = Math.max(0.5, oneWayMeters / 1000.0);
  const oneWayRoadKm = Math.round(oneWayKmRaw * 10) / 10;
  const roundTripRoadKm = Math.round(oneWayRoadKm * 2 * 10) / 10;
  const excessKm = Math.round(Math.max(0, roundTripRoadKm - FREE_ROUND_TRIP_KM) * 10) / 10;
  const rawSurcharge = excessKm * SURCHARGE_PER_KM;
  const distanceSurcharge =
    excessKm <= 0 ? 0 : Math.max(100, Math.round(rawSurcharge / 100) * 100);
  const estimatedOneWayMinutes = Math.max(2, Math.round(oneWaySeconds / 60));
  const estimatedRoundTripToll = Math.max(0, Math.round(oneWayTollWon * 2));

  return {
    ok: true,
    oneWayRoadKm,
    roundTripRoadKm,
    excessKm,
    distanceSurcharge,
    estimatedOneWayMinutes,
    estimatedRoundTripToll,
    isExactAddress: Boolean(isExactAddress),
    isRealNavi: Boolean(isRealNavi),
    source,
    sourceLabel,
    pickupLat,
    pickupLng,
    hospitalLat,
    hospitalLng,
    freeRoundTripKm: FREE_ROUND_TRIP_KM,
    surchargePerKm: SURCHARGE_PER_KM,
  };
}

exports.estimateDrivingRoute = onCall({ region: REGION, cors: true }, async (request) => {
  const data = request.data || {};
  const pickupAddress = String(data.pickupAddress || "").trim().slice(0, 200);
  const hospitalName = String(data.hospitalName || "").trim().slice(0, 120);
  const hospitalAddress = String(data.hospitalAddress || "").trim().slice(0, 200);

  let pickupLat = Number(data.pickupLat || 0);
  let pickupLng = Number(data.pickupLng || 0);
  let hospitalLat = Number(data.hospitalLat || 0);
  let hospitalLng = Number(data.hospitalLng || 0);
  let isExactAddress = Boolean(data.isExactAddress);

  const kakaoKey = String(process.env.KAKAO_REST_API_KEY || "").trim();

  // 1) 카카오 REST API 키가 있으면 도로명/아파트 주소를 카카오 로컬로 최우선 정밀 좌표화
  if (kakaoKey && pickupAddress.length >= 2) {
    const kakaoPickup = await geocodeWithKakao(pickupAddress, kakaoKey);
    if (kakaoPickup) {
      pickupLat = kakaoPickup.lat;
      pickupLng = kakaoPickup.lng;
      isExactAddress = true;
    }
  }

  // 병원 좌표가 없거나 부산시청 기본값(35.1580, 129.0600)이면 카카오 로컬로 보정
  const isGenericHospitalCoord =
    !isValidKoreaLatLng(hospitalLat, hospitalLng) ||
    (Math.abs(hospitalLat - 35.158) < 0.0005 && Math.abs(hospitalLng - 129.06) < 0.0005);
  if (kakaoKey && isGenericHospitalCoord && (hospitalAddress || hospitalName)) {
    const hospQuery = hospitalAddress || `부산 ${hospitalName}`;
    const kakaoHosp = await geocodeWithKakao(hospQuery, kakaoKey);
    if (kakaoHosp) {
      hospitalLat = kakaoHosp.lat;
      hospitalLng = kakaoHosp.lng;
    }
  }

  if (!isValidKoreaLatLng(pickupLat, pickupLng) || !isValidKoreaLatLng(hospitalLat, hospitalLng)) {
    throw new HttpsError("invalid-argument", "유효한 출발지 또는 병원 좌표가 필요합니다.");
  }

  // ~50m 그리드 캐시 키 (동일 경로 반복 조회 시 즉시 응답 & API 할당량 절약)
  const r = (v) => Math.round(v * 2000) / 2000;
  const cacheKey = `${kakaoKey ? "K" : "O"}:${r(pickupLat)},${r(pickupLng)}->${r(hospitalLat)},${r(hospitalLng)}`;
  const cached = routeMemoryCache.get(cacheKey);
  if (cached && cached.expiresAt > Date.now()) {
    return {
      ...cached.value,
      isExactAddress: isExactAddress || cached.value.isExactAddress,
    };
  }

  const straightKm = haversineDistanceKm(pickupLat, pickupLng, hospitalLat, hospitalLng);

  // 2) 실주행 경로 조회: 1순위 카카오내비 추천경로 → 2순위 OSRM 실도로 → 3순위 직선×1.32 폴백
  let routeResult = null;
  if (kakaoKey) {
    routeResult = await fetchKakaoDrivingRoute(pickupLat, pickupLng, hospitalLat, hospitalLng, kakaoKey);
  }
  if (!routeResult) {
    routeResult = await fetchOsrmDrivingRoute(pickupLat, pickupLng, hospitalLat, hospitalLng, straightKm);
  }
  if (!routeResult) {
    const fallbackMeters = Math.max(500, Math.round(straightKm * ROAD_DETOUR_FALLBACK_FACTOR * 1000));
    const fallbackSeconds = Math.max(120, Math.round(((fallbackMeters / 1000) / 26.0) * 3600));
    routeResult = {
      oneWayMeters: fallbackMeters,
      oneWaySeconds: fallbackSeconds,
      oneWayTollWon: 0,
      source: "FALLBACK_ESTIMATE",
      sourceLabel: "예상 주행거리 기준",
      isRealNavi: false,
    };
  }

  const responsePayload = buildRoundTripFareResult({
    ...routeResult,
    isExactAddress,
    pickupLat,
    pickupLng,
    hospitalLat,
    hospitalLng,
  });

  routeMemoryCache.set(cacheKey, {
    value: responsePayload,
    expiresAt: Date.now() + ROUTE_CACHE_TTL_MS,
  });
  pruneMemoryCache(routeMemoryCache, MAX_CACHE_ENTRIES);

  return responsePayload;
});

/**
 * ⏱️ 병원 무료 대기 종료 5분 전 보호자 사전 알림 공용 발송기 (트랜잭션 1회 발송 보장)
 */
async function sendHospitalWaiting5MinWarning(orderRef, orderId, orderData) {
  const now = Date.now();
  let shouldSend = false;
  try {
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(orderRef);
      if (!snap.exists) return;
      const d = snap.data() || {};
      if (d.waitingWarn5MinSent === true || d.isCompleted === true) return;
      const dStatus = String(d.dispatchStatus || "").toUpperCase();
      const s = String(d.status || "");
      if (dStatus === "CANCELLED" || dStatus === "REFUNDED" || s.includes("취소") || s.includes("환불")) return;
      tx.set(orderRef, {
        waitingWarn5MinSent: true,
        waitingWarn5MinSentAt: now,
      }, { merge: true });
      shouldSend = true;
    });
  } catch (err) {
    logger.warn("waitingWarn5MinSent transaction failed", { orderId, error: String(err) });
    return false;
  }
  if (!shouldSend) return false;

  const petName = orderData.petName || "반려동물";
  const hospitalName = orderData.hospitalName || "동물병원";
  const pkgHours = Number(orderData.waitingPackageHours || 0);
  const extraMin = Number(orderData.extraWaitingMinutes || 0);
  const allowedMin = (pkgHours > 0 ? pkgHours * 60 : 30) + extraMin;
  const trackingToken = orderData.trackingToken || `TRK_${String(orderId).replace(/[^a-zA-Z0-9]/g, "")}_BALDONG`;
  const trackingUrl = `https://baldong.com/track.html?t=${encodeURIComponent(trackingToken)}`;

  const warnTitle = `⏱️ [${petName}] 병원 무료 대기 종료 5분 전`;
  const warnBody = `${hospitalName} 기본 무료 대기(${allowedMin}분)가 5분 뒤 종료됩니다. 진료 지연 시 초과 10분당 3,000원(30분당 8,000원)이 안내 후 정산됩니다.`;

  await sendPushToCustomer({
    userId: orderData.userId,
    userEmail: orderData.userEmail,
    title: warnTitle,
    body: warnBody,
    data: { type: "WAITING_WARNING_5MIN", orderId, allowedMin: String(allowedMin), trackingUrl },
  });
  await sendKakaoAlimtalk({
    orderId,
    toPhone: orderData.ownerPhone,
    templateCode: "BALDONG_WAITING_WARN",
    title: warnTitle,
    message: `${warnBody}\n실시간 확인: ${trackingUrl}`,
    trackingUrl,
  });
  logger.info("Sent 5-min hospital waiting warning to customer", { orderId, allowedMin });
  return true;
}

/**
 * 13. ⏱️ 병원 무료 대기 30분 자동 감시 스케줄러 (2분 주기 — 가드 화면 잠금 상태에서도 5분 전 보호자 자동 알림 보장)
 */
exports.checkHospitalWaitingWarnings = onSchedule(
  { schedule: "every 2 minutes", region: REGION, timeZone: "Asia/Seoul" },
  async () => {
    const now = Date.now();
    // 최근 24시간 내 실제 병원 도착 기록이 있는 활성 오더만 조회 (단일 필드 인덱스, 오래된 취소건으로 인한 limit 누락 방지)
    const recentArrivalCutoff = now - (24 * 60 * 60 * 1000);
    const snap = await db.collection("orders")
      .where("hospitalArrivedAt", ">", recentArrivalCutoff)
      .limit(120)
      .get();

    let sent = 0;
    for (const doc of snap.docs) {
      const d = doc.data() || {};
      if (d.isCompleted === true) continue;
      if (d.waitingWarn5MinSent === true) continue;
      const arrivedAt = Number(d.hospitalArrivedAt || 0);
      if (!(arrivedAt > 0)) continue;

      const s = String(d.status || "");
      const ds = String(d.dispatchStatus || "").toUpperCase();
      if (ds === "CANCELLED" || ds === "REFUNDED" || s.includes("취소") || s.includes("환불")) continue;
      const isStep3 = s.startsWith("3.") || s.includes("병원 도착") || s.includes("진료 동행") || s.includes("진료 중") || s.includes("진료 진행");
      if (!isStep3) continue;

      const pkgHours = Number(d.waitingPackageHours || 0);
      const extraMin = Number(d.extraWaitingMinutes || 0);
      const allowedMin = (pkgHours > 0 ? pkgHours * 60 : 30) + extraMin;
      const elapsedMin = Math.floor((now - arrivedAt) / 60000);

      // 무료 대기 종료 5분 전 도달(예: 25분 경과) ~ 최대 2시간 이내 활성 건 자동 발송
      if (elapsedMin >= allowedMin - 5 && elapsedMin < allowedMin + 120) {
        const ok = await sendHospitalWaiting5MinWarning(doc.ref, doc.id, d);
        if (ok) sent += 1;
      }
    }
    if (sent > 0) {
      logger.info("checkHospitalWaitingWarnings dispatched", { sent });
    }
  }
);
