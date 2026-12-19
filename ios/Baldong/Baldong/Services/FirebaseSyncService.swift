import Foundation

#if canImport(FirebaseCore)
import FirebaseCore
#endif
#if canImport(FirebaseAuth)
import FirebaseAuth
#endif
#if canImport(FirebaseFirestore)
import FirebaseFirestore
#endif

/// Firebase(forpetapp-c603e) 실시간 연동 서비스
/// - GoogleService-Info.plist가 번들에 포함되면 자동으로 Firebase가 활성화되어
///   안드로이드 앱 · gate96 관리자 페이지 · track.html과 100% 실시간 동기화됩니다.
/// - GoogleService-Info.plist 추가 전에도 크래시 없이 로컬 미리보기 모드로 안전하게 동작합니다.
final class FirebaseSyncService {
    static let shared = FirebaseSyncService()

    private(set) var isConfigured: Bool = false
    private(set) var statusDescription: String = "로컬 미리보기 모드 (GoogleService-Info.plist 미등록)"

    #if canImport(FirebaseFirestore)
    private var ordersListener: ListenerRegistration?
    private var chatListener: ListenerRegistration?
    #endif

    private init() {}

    func configureIfAvailable() {
        #if canImport(FirebaseCore)
        guard Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil else {
            isConfigured = false
            statusDescription = "로컬 미리보기 모드 (GoogleService-Info.plist 추가 시 실시간 DB 자동 연결)"
            return
        }
        if FirebaseApp.app() == nil {
            FirebaseApp.configure()
        }
        isConfigured = true
        statusDescription = "Firebase Cloud DB 실시간 연동 정상"
        ensureAnonymousSession { _ in }
        #else
        isConfigured = false
        statusDescription = "로컬 미리보기 모드 (Firebase SDK 패키지 미설치)"
        #endif
    }

    func ensureAnonymousSession(completion: @escaping (String?) -> Void) {
        #if canImport(FirebaseAuth)
        guard isConfigured else {
            completion(nil)
            return
        }
        if let uid = Auth.auth().currentUser?.uid {
            completion(uid)
            return
        }
        Auth.auth().signInAnonymously { result, _ in
            completion(result?.user.uid)
        }
        #else
        completion(nil)
        #endif
    }

    // MARK: - 1. 오더 실시간 수신 (orders)
    func listenToOrders(onUpdate: @escaping ([BookingItem]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.ordersListener?.remove()
            self.ordersListener = Firestore.firestore().collection("orders")
                .addSnapshotListener { snapshot, _ in
                    guard let docs = snapshot?.documents else { return }
                    let items: [BookingItem] = docs.compactMap { doc in
                        let d = doc.data()
                        let id = (d["id"] as? String) ?? doc.documentID
                        let petName = (d["petName"] as? String) ?? "반려동물"
                        let hospitalName = (d["hospitalName"] as? String) ?? "동물병원"
                        let createdAt = (d["createdAt"] as? Int64)
                            ?? Int64((d["createdAt"] as? Double) ?? 0)
                        let updatedAt = (d["updatedAt"] as? Int64)
                            ?? Int64((d["updatedAt"] as? Double) ?? Double(createdAt))
                        return BookingItem(
                            id: id,
                            userId: (d["userId"] as? String) ?? "",
                            userEmail: (d["userEmail"] as? String) ?? "",
                            serviceTrim: (d["serviceTrim"] as? String) ?? ServiceTrim.reserved.rawValue,
                            serviceType: (d["serviceType"] as? String) ?? "병원 진료 동행",
                            species: (d["species"] as? String) ?? "🐶 강아지",
                            petName: petName,
                            ownerName: (d["ownerName"] as? String) ?? "보호자님",
                            ownerPhone: (d["ownerPhone"] as? String) ?? "",
                            pickupAddress: (d["pickupAddress"] as? String) ?? "",
                            hospitalName: hospitalName,
                            time: (d["time"] as? String) ?? "시간 미정",
                            status: (d["status"] as? String) ?? "1. 배차 대기 중",
                            dispatchStatus: (d["dispatchStatus"] as? String) ?? "배차 대기",
                            assignedGuardName: (d["assignedGuardName"] as? String) ?? "",
                            vehicleInfo: (d["vehicleInfo"] as? String) ?? "발동 케어카 (펫전용차)",
                            symptomNote: (d["symptomNote"] as? String) ?? "",
                            estimatedPrice: (d["estimatedPrice"] as? String) ?? "33,000원",
                            waitingPackageHours: (d["waitingPackageHours"] as? Int) ?? 0,
                            isCompleted: (d["isCompleted"] as? Bool) ?? false,
                            trackingToken: (d["trackingToken"] as? String) ?? "",
                            createdAt: createdAt,
                            updatedAt: updatedAt
                        )
                    }.sorted { ($0.createdAt, $0.updatedAt) > ($1.createdAt, $1.updatedAt) }
                    onUpdate(items)
                }
        }
        #endif
    }

    // MARK: - 2. 신규 오더 생성 + 가족용 public_tracking 동시 기록
    func createOrder(_ order: BookingItem, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion(false)
            return
        }
        ensureAnonymousSession { uid in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let token = order.resolvedTrackingToken

            let orderData: [String: Any] = [
                "id": order.id,
                "userId": order.userId.isEmpty ? (uid ?? "") : order.userId,
                "userEmail": order.userEmail,
                "serviceTrim": order.serviceTrim,
                "serviceType": order.serviceType,
                "species": order.species,
                "petName": order.petName,
                "ownerName": order.ownerName,
                "ownerPhone": order.ownerPhone,
                "pickupAddress": order.pickupAddress,
                "hospitalName": order.hospitalName,
                "time": order.time,
                "status": order.status,
                "dispatchStatus": order.dispatchStatus,
                "assignedGuardName": order.assignedGuardName,
                "vehicleInfo": order.vehicleInfo,
                "symptomNote": order.symptomNote,
                "estimatedPrice": order.estimatedPrice,
                "waitingPackageHours": order.waitingPackageHours,
                "isCompleted": order.isCompleted,
                "trackingToken": token,
                "createdAt": order.createdAt > 0 ? order.createdAt : now,
                "updatedAt": now
            ]

            let trackingData: [String: Any] = [
                "orderId": order.id,
                "petName": order.petName,
                "species": order.species,
                "hospitalName": order.hospitalName,
                "status": order.status,
                "dispatchStatus": order.dispatchStatus,
                "vehicleInfo": order.vehicleInfo,
                "guardName": order.assignedGuardName.isEmpty ? "배정 대기 중" : order.assignedGuardName,
                "isCompleted": order.isCompleted,
                "ownerAuthUid": uid ?? "",
                "updatedAt": now
            ]

            let batch = db.batch()
            batch.setData(orderData, forDocument: db.collection("orders").document(order.id), merge: true)
            if token.count >= 12 {
                batch.setData(trackingData, forDocument: db.collection("public_tracking").document(token), merge: true)
            }
            batch.commit { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    // MARK: - 3. 오더 상태 / 배차 수락 / 취소 업데이트 (orders + public_tracking 동시 반영)
    func updateOrderStatus(
        order: BookingItem,
        newStatus: String,
        dispatchStatus: String,
        assignedGuardName: String? = nil,
        vehicleInfo: String? = nil,
        isCompleted: Bool,
        cancelReason: String? = nil,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let token = order.resolvedTrackingToken

            var orderPatch: [String: Any] = [
                "status": newStatus,
                "dispatchStatus": dispatchStatus,
                "isCompleted": isCompleted,
                "updatedAt": now
            ]
            if let gName = assignedGuardName, !gName.isEmpty {
                orderPatch["assignedGuardName"] = gName
            }
            if let vInfo = vehicleInfo, !vInfo.isEmpty {
                orderPatch["vehicleInfo"] = vInfo
            }
            if let reason = cancelReason, !reason.isEmpty {
                orderPatch["cancelReason"] = reason
            }

            var trackPatch: [String: Any] = [
                "status": newStatus,
                "dispatchStatus": dispatchStatus,
                "isCompleted": isCompleted,
                "updatedAt": now
            ]
            if let gName = assignedGuardName, !gName.isEmpty {
                trackPatch["guardName"] = gName
            }
            if let vInfo = vehicleInfo, !vInfo.isEmpty {
                trackPatch["vehicleInfo"] = vInfo
            }

            let batch = db.batch()
            batch.setData(orderPatch, forDocument: db.collection("orders").document(order.id), merge: true)
            if token.count >= 12 {
                batch.setData(trackPatch, forDocument: db.collection("public_tracking").document(token), merge: true)
            }
            batch.commit { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    // MARK: - 4. 1:1 안심톡 채팅 실시간 송수신 (orders/{orderId}/chats)
    func listenToChats(orderId: String, onUpdate: @escaping ([ChatMessage]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.chatListener?.remove()
            self.chatListener = Firestore.firestore()
                .collection("orders").document(orderId)
                .collection("chats")
                .order(by: "createdAt", descending: false)
                .addSnapshotListener { snap, _ in
                    guard let docs = snap?.documents else { return }
                    let list: [ChatMessage] = docs.map { doc in
                        let d = doc.data()
                        return ChatMessage(
                            id: (d["id"] as? String) ?? doc.documentID,
                            senderName: (d["senderName"] as? String) ?? "참여자",
                            isDriver: (d["isDriver"] as? Bool) ?? false,
                            messageText: (d["messageText"] as? String) ?? "",
                            timestamp: (d["timestamp"] as? String) ?? "",
                            createdAt: (d["createdAt"] as? Int64) ?? Int64((d["createdAt"] as? Double) ?? 0),
                            photoUri: (d["photoUri"] as? String) ?? ""
                        )
                    }
                    onUpdate(list)
                }
        }
        #endif
    }

    func detachChatListener() {
        #if canImport(FirebaseFirestore)
        chatListener?.remove()
        chatListener = nil
        #endif
    }

    func sendChatMessage(orderId: String, message: ChatMessage, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion(false)
            return
        }
        ensureAnonymousSession { uid in
            let data: [String: Any] = [
                "id": message.id,
                "senderName": message.senderName,
                "senderUid": uid ?? "",
                "isDriver": message.isDriver,
                "messageText": message.messageText,
                "photoUri": message.photoUri,
                "timestamp": message.timestamp,
                "createdAt": message.createdAt
            ]
            Firestore.firestore()
                .collection("orders").document(orderId)
                .collection("chats").document(message.id)
                .setData(data) { err in
                    completion(err == nil)
                }
        }
        #else
        completion(false)
        #endif
    }

    // MARK: - 5. 다중 가드(1·2·3호차) 실시간 GPS 송출 (guard_live — Android v1.0.286 100% 동일 계약)
    func publishGuardGps(
        slot: GuardSlot,
        guardName: String,
        carPlate: String,
        lat: Double,
        lng: Double,
        isOnline: Bool
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let payload: [String: Any] = [
                "guardId": slot.rawValue,
                "guardName": guardName,
                "carPlate": carPlate,
                "lat": lat,
                "lng": lng,
                "isOnline": isOnline,
                "status": isOnline ? "🟢 LIVE 운행" : "⏸️ 운행 종료",
                "updatedAt": now
            ]
            let batch = db.batch()
            // 1) 슬롯 문서 (guard1 / guard2 / guard3) -> gate96 다중 가드 핀 독립 이동
            batch.setData(payload, forDocument: db.collection("guard_live").document(slot.rawValue), merge: true)
            // 2) 이름 기반 문서 (guard_{name}) -> track.html 가족 추적 페이지 연동
            let sanitized = guardName.trimmingCharacters(in: .whitespacesAndNewlines)
                .replacingOccurrences(of: " ", with: "_")
            if !sanitized.isEmpty {
                batch.setData(payload, forDocument: db.collection("guard_live").document("guard_\(sanitized)"), merge: true)
            }
            // 3) 1호차만 레거시 ray_care_car 미러링 (2·3호차 덮어쓰기 방지)
            if slot == .guard1 {
                batch.setData(payload, forDocument: db.collection("guard_live").document("ray_care_car"), merge: true)
            }
            batch.commit(completion: nil)
        }
        #endif
    }

    // MARK: - 6. 현장 응급 SOS 발신 (guard_sos_alerts -> gate96 경고음 & 배너 즉시 수신)
    func sendGuardSosAlert(
        guardName: String,
        carPlate: String,
        reason: String,
        lat: Double,
        lng: Double,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let alertId = "SOS_\(now)"
            let data: [String: Any] = [
                "id": alertId,
                "guardName": guardName,
                "carPlate": carPlate,
                "reason": reason,
                "lat": lat,
                "lng": lng,
                "status": "긴급 접수",
                "createdAt": now
            ]
            Firestore.firestore().collection("guard_sos_alerts").document(alertId).setData(data) { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }
}
