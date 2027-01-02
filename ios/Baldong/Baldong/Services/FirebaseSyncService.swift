import Foundation
import UserNotifications

#if canImport(FirebaseCore)
import FirebaseCore
#endif
#if canImport(FirebaseAuth)
import FirebaseAuth
#endif
#if canImport(FirebaseFirestore)
import FirebaseFirestore
#endif
#if canImport(FirebaseMessaging)
import FirebaseMessaging
#endif

/// Firebase(forpetapp-c603e) 실시간 연동 서비스 (Android FirebaseSyncManager.kt 1:1 호환)
final class FirebaseSyncService {
    static let shared = FirebaseSyncService()

    private(set) var isConfigured: Bool = false
    private(set) var statusDescription: String = "로컬 미리보기 모드 (GoogleService-Info.plist 미등록)"

    #if canImport(FirebaseFirestore)
    private var ordersListener: ListenerRegistration?
    private var chatListener: ListenerRegistration?
    private var guardLiveListener: ListenerRegistration?
    private var allGuardsListener: ListenerRegistration?
    private var allGuardAccountsListener: ListenerRegistration?
    private var sosListener: ListenerRegistration?
    private var adminUsersListener: ListenerRegistration?
    private var myUserProfileListener: ListenerRegistration?
    private var myUserProfileListenerDocId: String?
    private var settlementRequestsListener: ListenerRegistration?
    private var appVersionListener: ListenerRegistration?
    private var guardChatBadgeListeners: [String: ListenerRegistration] = [:]
    private var ordersRetryWorkItem: DispatchWorkItem?
    private var ordersRetryAttempt: Int = 0
    #endif

    private var isSigningInAnonymously: Bool = false
    private var pendingAnonCompletions: [(String?) -> Void] = []
    private let parseQueue = DispatchQueue(label: "com.baldong.firebase.parse", qos: .userInitiated)

    var hasActiveOrdersListener: Bool {
        #if canImport(FirebaseFirestore)
        return ordersListener != nil
        #else
        return false
        #endif
    }

    func hasActiveMyUserProfileListener(for userId: String) -> Bool {
        #if canImport(FirebaseFirestore)
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        return myUserProfileListener != nil && myUserProfileListenerDocId == cleanId && !cleanId.isEmpty
        #else
        return false
        #endif
    }

    private init() {}

    func configureIfAvailable() {
        #if canImport(FirebaseCore)
        if isConfigured {
            ensureAnonymousSession { _ in }
            return
        }
        guard Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil else {
            isConfigured = false
            statusDescription = "로컬 미리보기 모드 (GoogleService-Info.plist 추가 시 실시간 DB 자동 연결)"
            return
        }
        FirebaseApp.configure()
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
        DispatchQueue.main.async {
            if let uid = Auth.auth().currentUser?.uid, !uid.isEmpty {
                completion(uid)
                return
            }
            self.pendingAnonCompletions.append(completion)
            guard !self.isSigningInAnonymously else { return }
            self.isSigningInAnonymously = true
            Auth.auth().signInAnonymously { result, _ in
                DispatchQueue.main.async {
                    let uid = result?.user.uid
                    let callbacks = self.pendingAnonCompletions
                    self.pendingAnonCompletions.removeAll()
                    self.isSigningInAnonymously = false
                    callbacks.forEach { $0(uid) }
                }
            }
        }
        #else
        completion(nil)
        #endif
    }

    func signOutAuth() {
        #if canImport(FirebaseAuth)
        guard isConfigured else { return }
        try? Auth.auth().signOut()
        #endif
    }

    /// 로그아웃·계정전환 시 모든 Firestore 실시간 리스너 정리 (재로그인 시 PERMISSION_DENIED 고착 방지)
    func detachAllListeners() {
        #if canImport(FirebaseFirestore)
        ordersRetryWorkItem?.cancel()
        ordersRetryWorkItem = nil
        ordersRetryAttempt = 0
        ordersListener?.remove()
        ordersListener = nil
        chatListener?.remove()
        chatListener = nil
        guardLiveListener?.remove()
        guardLiveListener = nil
        allGuardsListener?.remove()
        allGuardsListener = nil
        allGuardAccountsListener?.remove()
        allGuardAccountsListener = nil
        sosListener?.remove()
        sosListener = nil
        adminUsersListener?.remove()
        adminUsersListener = nil
        myUserProfileListener?.remove()
        myUserProfileListener = nil
        myUserProfileListenerDocId = nil
        settlementRequestsListener?.remove()
        settlementRequestsListener = nil
        detachGuardChatBadgeListeners()
        #endif
    }

    func signInStaffEmail(_ email: String, password: String, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseAuth)
        guard isConfigured else {
            completion(true)
            return
        }
        Auth.auth().signIn(withEmail: email, password: password) { result, _ in
            if result != nil {
                completion(true)
            } else {
                let lowerEmail = email.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                if lowerEmail.hasSuffix("@baldong.com") {
                    let loginId = String(lowerEmail.dropLast("@baldong.com".count))
                    self.callCloudFunction(
                        name: "issueGuardCustomToken",
                        data: ["loginId": loginId, "pin": password]
                    ) { ok, payload in
                        if ok, let token = payload?["customToken"] as? String, !token.isEmpty {
                            Auth.auth().signIn(withCustomToken: token) { ctResult, _ in
                                if ctResult != nil {
                                    completion(true)
                                } else {
                                    self.ensureAnonymousSession { _ in completion(true) }
                                }
                            }
                        } else {
                            self.ensureAnonymousSession { _ in completion(true) }
                        }
                    }
                } else {
                    self.ensureAnonymousSession { _ in completion(true) }
                }
            }
        }
        #else
        completion(true)
        #endif
    }

    func signInWithApple(idToken: String, rawNonce: String, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseAuth)
        guard isConfigured else {
            completion(true)
            return
        }
        let credential = OAuthProvider.credential(
            providerID: .apple,
            idToken: idToken,
            rawNonce: rawNonce
        )
        Auth.auth().signIn(with: credential) { result, _ in
            if result != nil {
                completion(true)
            } else {
                self.ensureAnonymousSession { _ in completion(true) }
            }
        }
        #else
        completion(true)
        #endif
    }

    func signInWithGoogle(idToken: String, accessToken: String, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseAuth)
        guard isConfigured else {
            completion(true)
            return
        }
        let credential = GoogleAuthProvider.credential(
            withIDToken: idToken,
            accessToken: accessToken
        )
        Auth.auth().signIn(with: credential) { result, _ in
            if result != nil {
                completion(true)
            } else {
                self.ensureAnonymousSession { _ in completion(true) }
            }
        }
        #else
        completion(true)
        #endif
    }

    #if canImport(FirebaseFirestore)
    private func parseOrderDocument(_ doc: QueryDocumentSnapshot) -> BookingItem {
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
            species: (d["species"] as? String) ?? "강아지",
            petName: petName,
            ownerName: (d["ownerName"] as? String) ?? "보호자님",
            ownerPhone: (d["ownerPhone"] as? String) ?? "",
            pickupAddress: (d["pickupAddress"] as? String) ?? "",
            hospitalName: hospitalName,
            time: (d["time"] as? String) ?? "시간 미정",
            status: (d["status"] as? String) ?? "예약 확정 (배차 대기)",
            dispatchStatus: (d["dispatchStatus"] as? String) ?? "배차 대기",
            assignedGuardName: (d["assignedGuardName"] as? String) ?? "",
            dispatchRejectReason: (d["dispatchRejectReason"] as? String) ?? "",
            vehicleInfo: (d["vehicleInfo"] as? String) ?? "발동 케어카 (펫전용차)",
            symptomNote: (d["symptomNote"] as? String) ?? "",
            estimatedPrice: (d["estimatedPrice"] as? String) ?? "35,000원 (가결제)",
            waitingPackageHours: (d["waitingPackageHours"] as? Int) ?? 0,
            isCompleted: (d["isCompleted"] as? Bool) ?? false,
            doctorNote: (d["doctorNote"] as? String) ?? "",
            prescription: (d["prescription"] as? String) ?? "",
            bodycamLiveUrl: (d["bodycamLiveUrl"] as? String) ?? "",
            usedPoints: (d["usedPoints"] as? Int) ?? 0,
            couponId: (d["couponId"] as? String) ?? "",
            multiPetDiscountAmount: (d["multiPetDiscountAmount"] as? Int) ?? 0,
            selectedPetList: (d["selectedPetList"] as? String) ?? "",
            familyPhone: (d["familyPhone"] as? String) ?? "",
            petTags: (d["petTags"] as? String) ?? "",
            vetQuestions: (d["vetQuestions"] as? String) ?? "",
            vetAnswers: (d["vetAnswers"] as? String) ?? "",
            trackingToken: (d["trackingToken"] as? String) ?? "",
            estimatedRoundTripKm: (d["estimatedRoundTripKm"] as? Double) ?? 0.0,
            distanceSurcharge: (d["distanceSurcharge"] as? Int) ?? 0,
            proxyConsentAgreed: (d["proxyConsentAgreed"] as? Bool) ?? false,
            vetFeeApprovalLimit: (d["vetFeeApprovalLimit"] as? String) ?? "",
            proxySignatureDataUrl: (d["proxySignatureDataUrl"] as? String) ?? "",
            proxySignedAt: Self.parseInt64(d["proxySignedAt"]),
            pickupSafetyChecklist: (d["pickupSafetyChecklist"] as? String) ?? "",
            pickupSafetyNote: (d["pickupSafetyNote"] as? String) ?? "",
            cancelReason: (d["cancelReason"] as? String) ?? "",
            receiptImageUris: {
                var list = (d["extraReceiptImageUris"] as? [String]) ?? []
                if let single = d["receiptImageUri"] as? String, !single.isEmpty, !list.contains(single) {
                    list.insert(single, at: 0)
                }
                return Array(list.prefix(10))
            }(),
            prescriptionImageUris: {
                var list = (d["extraPrescriptionImageUris"] as? [String]) ?? []
                if let single = d["prescriptionImageUri"] as? String, !single.isEmpty, !list.contains(single) {
                    list.insert(single, at: 0)
                }
                return Array(list.prefix(10))
            }(),
            handoffSignatureName: (d["handoffSignatureName"] as? String) ?? "",
            handoffSignedAt: (d["handoffSignedAt"] as? Int64) ?? Int64((d["handoffSignedAt"] as? Int) ?? 0),
            doorlockLiabilityAgreed: (d["doorlockLiabilityAgreed"] as? Bool) ?? false,
            doorlockSignatureDataUrl: (d["doorlockSignatureDataUrl"] as? String) ?? "",
            doorlockSignedAt: (d["doorlockSignedAt"] as? Int64) ?? Int64((d["doorlockSignedAt"] as? Int) ?? 0),
            encryptedDoorlock: (d["encryptedDoorlock"] as? String) ?? "",
            doorlockPurged: (d["doorlockPurged"] as? Bool) ?? false,
            isSettled: (d["isSettled"] as? Bool) ?? false,
            extraWaitingMinutes: Self.parseInt(d["extraWaitingMinutes"]),
            extraFeeAmount: Self.parseInt(d["extraFeeAmount"]),
            extraFeeReason: (d["extraFeeReason"] as? String) ?? "",
            extraFeePaid: (d["extraFeePaid"] as? Bool) ?? false,
            extraFeePaymentKey: (d["extraFeePaymentKey"] as? String) ?? "",
            extraFeePaidAt: Self.parseInt64(d["extraFeePaidAt"]),
            hospitalArrivedAt: Self.parseInt64(d["hospitalArrivedAt"]),
            pickupPhotoUri: (d["pickupPhotoUri"] as? String) ?? "",
            returnPhotoUri: (d["returnPhotoUri"] as? String) ?? "",
            createdAt: createdAt,
            updatedAt: updatedAt
        )
    }
    #endif

    // MARK: - 1. 오더 실시간 수신 (orders) — Auth 세션 보장 + 에러 시 자동 재연결
    func listenToOrders(onUpdate: @escaping ([BookingItem]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ordersRetryWorkItem?.cancel()
        ordersRetryWorkItem = nil
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.ordersListener?.remove()
            self.ordersListener = Firestore.firestore().collection("orders")
                .addSnapshotListener { [weak self] snapshot, error in
                    guard let self = self else { return }
                    if error != nil {
                        self.ordersListener?.remove()
                        self.ordersListener = nil
                        self.ordersRetryAttempt += 1
                        let delaySec = min(12.0, Double(min(self.ordersRetryAttempt, 6)) * 2.0)
                        let retryWork = DispatchWorkItem { [weak self] in
                            self?.listenToOrders(onUpdate: onUpdate)
                        }
                        self.ordersRetryWorkItem?.cancel()
                        self.ordersRetryWorkItem = retryWork
                        DispatchQueue.main.asyncAfter(deadline: .now() + delaySec, execute: retryWork)
                        return
                    }
                    guard let docs = snapshot?.documents else { return }
                    self.ordersRetryAttempt = 0
                    self.parseQueue.async { [weak self] in
                        guard let self = self else { return }
                        let items = docs.map { self.parseOrderDocument($0) }
                            .sorted { ($0.createdAt, $0.updatedAt) > ($1.createdAt, $1.updatedAt) }
                        onUpdate(items)
                    }
                }
        }
        #endif
    }

    // MARK: - 1-1. 포그라운드 복귀 / 수동 새로고침용 최신 오더 서버 강제 조회
    func fetchOrdersOnce(onLoaded: @escaping ([BookingItem]?) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            onLoaded(nil)
            return
        }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else {
                onLoaded(nil)
                return
            }
            Firestore.firestore().collection("orders").getDocuments(source: .server) { [weak self] snapshot, error in
                guard let self = self else {
                    onLoaded(nil)
                    return
                }
                if let docs = snapshot?.documents, error == nil {
                    self.parseQueue.async { [weak self] in
                        guard let self = self else {
                            onLoaded(nil)
                            return
                        }
                        let items = docs.map { self.parseOrderDocument($0) }
                            .sorted { ($0.createdAt, $0.updatedAt) > ($1.createdAt, $1.updatedAt) }
                        onLoaded(items)
                    }
                } else {
                    Firestore.firestore().collection("orders").getDocuments { [weak self] fallbackSnap, _ in
                        guard let self = self, let docs = fallbackSnap?.documents else {
                            onLoaded(nil)
                            return
                        }
                        self.parseQueue.async { [weak self] in
                            guard let self = self else {
                                onLoaded(nil)
                                return
                            }
                            let items = docs.map { self.parseOrderDocument($0) }
                                .sorted { ($0.createdAt, $0.updatedAt) > ($1.createdAt, $1.updatedAt) }
                            onLoaded(items)
                        }
                    }
                }
            }
        }
        #else
        onLoaded(nil)
        #endif
    }

    // MARK: - 2. 신규 오더 생성 + 가족용 public_tracking 동시 기록
    func createOrder(_ order: BookingItem, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            completion(false)
            return
        }
        ensureAnonymousSession { uid in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let token = order.resolvedTrackingToken

            let safePetName = String(order.petName.prefix(60))
            let safeOwnerName = String(order.ownerName.prefix(60))
            let safeOwnerPhone = String(order.ownerPhone.prefix(30))
            let safePickupAddress = String(order.pickupAddress.prefix(240))
            let safeHospitalName = String(order.hospitalName.prefix(120))
            let safeStatus = String(order.status.prefix(80))
            let safeDispatchStatus = String(order.dispatchStatus.prefix(40))
            let safeSymptomNote = String(order.symptomNote.prefix(1000))

            var orderData: [String: Any] = [
                "id": order.id,
                "userId": order.userId.isEmpty ? (uid ?? "") : order.userId,
                "userEmail": order.userEmail,
                "serviceTrim": order.serviceTrim,
                "serviceType": order.serviceType,
                "species": order.species,
                "petName": safePetName,
                "ownerName": safeOwnerName,
                "ownerPhone": safeOwnerPhone,
                "pickupAddress": safePickupAddress,
                "hospitalName": safeHospitalName,
                "time": order.time,
                "status": safeStatus,
                "dispatchStatus": safeDispatchStatus,
                "assignedGuardName": order.assignedGuardName,
                "vehicleInfo": order.vehicleInfo,
                "symptomNote": safeSymptomNote,
                "estimatedPrice": order.estimatedPrice,
                "waitingPackageHours": order.waitingPackageHours,
                "isCompleted": order.isCompleted,
                "usedPoints": order.usedPoints,
                "couponId": order.couponId,
                "multiPetDiscountAmount": order.multiPetDiscountAmount,
                "selectedPetList": order.selectedPetList,
                "familyPhone": order.familyPhone,
                "petTags": order.petTags,
                "vetQuestions": order.vetQuestions,
                "estimatedRoundTripKm": order.estimatedRoundTripKm,
                "distanceSurcharge": order.distanceSurcharge,
                "proxyConsentAgreed": order.proxyConsentAgreed,
                "vetFeeApprovalLimit": order.vetFeeApprovalLimit,
                "proxySignatureDataUrl": order.proxySignatureDataUrl,
                "proxySignedAt": order.proxySignedAt,
                "pickupSafetyChecklist": order.pickupSafetyChecklist,
                "pickupSafetyNote": order.pickupSafetyNote,
                "doorlockLiabilityAgreed": order.doorlockLiabilityAgreed,
                "doorlockSignatureDataUrl": order.doorlockSignatureDataUrl,
                "doorlockSignedAt": order.doorlockSignedAt,
                "doorlockPurged": order.doorlockPurged,
                "isSettled": order.isSettled,
                "extraFeeAmount": order.extraFeeAmount,
                "extraFeeReason": order.extraFeeReason,
                "extraFeePaid": order.extraFeePaid,
                "trackingToken": token,
                "createdAt": order.createdAt > 0 ? order.createdAt : now,
                "updatedAt": now
            ]
            if !order.encryptedDoorlock.isEmpty {
                orderData["encryptedDoorlock"] = order.encryptedDoorlock
            }
            if let uid = uid, !uid.isEmpty {
                orderData["ownerAuthUid"] = uid
            }

            var trackingData: [String: Any] = [
                "orderId": order.id,
                "petName": safePetName,
                "species": order.species,
                "hospitalName": safeHospitalName,
                "status": safeStatus,
                "dispatchStatus": safeDispatchStatus,
                "vehicleInfo": order.vehicleInfo,
                "guardName": order.assignedGuardName,
                "isCompleted": order.isCompleted,
                "updatedAt": now
            ]
            if let uid = uid, !uid.isEmpty {
                trackingData["ownerAuthUid"] = uid
            }

            let batch = db.batch()
            batch.setData(orderData, forDocument: db.collection("orders").document(order.id), merge: true)
            if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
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

    // MARK: - 3. 오더 상태 / 배차 수락 / 예약 수정 / 취소 업데이트
    func updateOrderStatus(
        order: BookingItem,
        newStatus: String,
        dispatchStatus: String,
        assignedGuardName: String? = nil,
        vehicleInfo: String? = nil,
        isCompleted: Bool,
        cancelReason: String? = nil,
        hospitalArrivedAt: Int64? = nil,
        returnPhotoUri: String? = nil,
        clearBodycamLive: Bool = false,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let token = order.resolvedTrackingToken

            let safeStatus = String(newStatus.prefix(80))
            let safeDispatchStatus = String(dispatchStatus.prefix(40))

            var orderPatch: [String: Any] = [
                "status": safeStatus,
                "dispatchStatus": safeDispatchStatus,
                "isCompleted": isCompleted,
                "updatedAt": now
            ]
            if let gName = assignedGuardName, !gName.isEmpty {
                orderPatch["assignedGuardName"] = String(gName.prefix(60))
            }
            if let vInfo = vehicleInfo, !vInfo.isEmpty {
                orderPatch["vehicleInfo"] = String(vInfo.prefix(40))
            }
            if let reason = cancelReason, !reason.isEmpty {
                orderPatch["cancelReason"] = String(reason.prefix(200))
            }
            if let arrived = hospitalArrivedAt, arrived > 0 {
                orderPatch["hospitalArrivedAt"] = arrived
            }
            if let retPhoto = returnPhotoUri, !retPhoto.isEmpty {
                orderPatch["returnPhotoUri"] = String(retPhoto.prefix(145000))
            }
            let upperDispatch = safeDispatchStatus.uppercased()
            let shouldPurgeDoorlock = isCompleted
                || upperDispatch == "CANCELLED"
                || upperDispatch == "REFUNDED"
                || safeStatus.contains("취소")
                || safeStatus.contains("환불")
            if shouldPurgeDoorlock {
                orderPatch["encryptedDoorlock"] = FieldValue.delete()
                orderPatch["doorlockPassword"] = FieldValue.delete()
                orderPatch["doorlockPhotoUri"] = FieldValue.delete()
                orderPatch["doorlockPurged"] = true
                orderPatch["doorlockPurgedAt"] = now
            }
            if isCompleted || clearBodycamLive {
                orderPatch["bodycamLiveUrl"] = ""
                orderPatch["bodycamLiveActive"] = false
                orderPatch["bodycamUpdatedAt"] = now
            }

            var trackPatch: [String: Any] = [
                "status": safeStatus,
                "dispatchStatus": safeDispatchStatus,
                "isCompleted": isCompleted,
                "updatedAt": now
            ]
            if let gName = assignedGuardName, !gName.isEmpty {
                trackPatch["guardName"] = String(gName.prefix(60))
            }
            if let vInfo = vehicleInfo, !vInfo.isEmpty {
                trackPatch["vehicleInfo"] = String(vInfo.prefix(40))
            }

            let batch = db.batch()
            batch.setData(orderPatch, forDocument: db.collection("orders").document(order.id), merge: true)
            if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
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

    /// 🔒 보호자·관리자 예약 취소 Firestore Transaction (firestore.rules 준수 + 배차 수락 경합 차단 + 도어락 즉시 파기 · Android 1:1)
    func cancelOrderWithReasonAtomically(
        order: BookingItem,
        reason: String,
        isAdmin: Bool,
        completion: @escaping (_ success: Bool, _ message: String, _ alreadyPointsRefunded: Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            DispatchQueue.main.async {
                completion(true, "예약이 취소되었습니다.", false)
            }
            return
        }
        guard AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            DispatchQueue.main.async {
                completion(false, "유효하지 않은 예약 번호입니다.", false)
            }
            return
        }
        let trimmedReason = reason.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanReason = String((trimmedReason.isEmpty ? "보호자 직접 무료 취소" : trimmedReason).prefix(120))
        let statusText = String("❌ 예약 취소 (\(cleanReason.prefix(36)))".prefix(120))
        let token = order.resolvedTrackingToken

        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let orderRef = db.collection("orders").document(order.id)

            db.runTransaction({ (transaction, errorPointer) -> Any? in
                let snapshot: DocumentSnapshot
                do {
                    snapshot = try transaction.getDocument(orderRef)
                } catch let fetchError as NSError {
                    errorPointer?.pointee = fetchError
                    return nil
                }

                let existingData = snapshot.data() ?? [:]
                let existingStatus = (existingData["status"] as? String) ?? ""
                let existingDispatch = (existingData["dispatchStatus"] as? String) ?? ""
                let existingCompleted = (existingData["isCompleted"] as? Bool) ?? false
                let existingPointsRefunded = (existingData["pointsRefunded"] as? Bool) ?? false

                let upperDispatch = existingDispatch.uppercased()
                let alreadyCancelled = upperDispatch == "CANCELLED"
                    || upperDispatch == "REFUNDED"
                    || existingStatus.contains("취소")
                    || existingStatus.contains("환불")
                if alreadyCancelled {
                    errorPointer?.pointee = NSError(
                        domain: "BaldongCancel",
                        code: 4091,
                        userInfo: [NSLocalizedDescriptionKey: "이미 취소 또는 환불 처리된 예약입니다."]
                    )
                    return nil
                }

                if !isAdmin && snapshot.exists {
                    let canCancel = BookingPricingEngine.isFreeCancellationAllowed(
                        status: existingStatus,
                        isCompleted: existingCompleted,
                        dispatchStatus: existingDispatch
                    )
                    if !canCancel {
                        errorPointer?.pointee = NSError(
                            domain: "BaldongCancel",
                            code: 4092,
                            userInfo: [NSLocalizedDescriptionKey: "이미 담당 가드가 배차를 수락하여 직접 취소할 수 없습니다. 고객센터(010-3786-5394)로 문의해 주세요."]
                        )
                        return nil
                    }
                }

                let now = Int64(Date().timeIntervalSince1970 * 1000)
                // 일반 보호자 권한에서도 firestore.rules 통과하도록 제한 필드(doorlockPurgedAt/bodycamLive*) 제외
                var orderPatch: [String: Any] = [
                    "status": statusText,
                    "dispatchStatus": "CANCELLED",
                    "cancelReason": cleanReason,
                    "cancelledAt": now,
                    "isCompleted": true,
                    "pointsRefunded": true,
                    "encryptedDoorlock": FieldValue.delete(),
                    "doorlockPassword": FieldValue.delete(),
                    "doorlockPhotoUri": FieldValue.delete(),
                    "doorlockPurged": true,
                    "updatedAt": now
                ]
                if isAdmin {
                    orderPatch["doorlockPurgedAt"] = now
                    orderPatch["bodycamLiveUrl"] = ""
                    orderPatch["bodycamLiveActive"] = false
                    orderPatch["bodycamUpdatedAt"] = now
                }
                transaction.setData(orderPatch, forDocument: orderRef, merge: true)

                if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
                    let trackRef = db.collection("public_tracking").document(token)
                    transaction.setData([
                        "status": statusText,
                        "dispatchStatus": "CANCELLED",
                        "isCompleted": true,
                        "updatedAt": now
                    ], forDocument: trackRef, merge: true)
                }
                return NSNumber(value: existingPointsRefunded)
            }) { result, err in
                DispatchQueue.main.async {
                    if let err = err as NSError? {
                        if err.domain == "BaldongCancel" {
                            completion(false, err.localizedDescription, false)
                        } else {
                            completion(false, "네트워크 또는 서버 권한 오류로 취소에 실패했습니다. 잠시 후 다시 시도해 주세요.", false)
                        }
                    } else {
                        let alreadyRefunded = (result as? Bool) ?? (result as? NSNumber)?.boolValue ?? false
                        completion(true, "예약이 정상 취소되었습니다.", alreadyRefunded)
                    }
                }
            }
        }
        #else
        DispatchQueue.main.async {
            completion(true, "예약이 취소되었습니다.", false)
        }
        #endif
    }

    /// 🔒 Firestore Transaction 원자적 배차 수락 (다중 가드 동시 수락 충돌 원천 차단 · Android 1:1)
    func acceptOrderAtomically(
        order: BookingItem,
        guardName: String,
        vehicleInfo: String,
        completion: @escaping (_ success: Bool, _ message: String) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            DispatchQueue.main.async {
                completion(false, "서버 연결을 확인한 뒤 다시 시도해 주세요.")
            }
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let orderRef = db.collection("orders").document(order.id)
            let token = order.resolvedTrackingToken
            let safeGuard = String(guardName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(60))
            let safeVehicle = String(vehicleInfo.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40))
            let myShort = safeGuard.replacingOccurrences(of: "가드", with: "").trimmingCharacters(in: .whitespacesAndNewlines)

            db.runTransaction({ (transaction, errorPointer) -> Any? in
                let snapshot: DocumentSnapshot
                do {
                    snapshot = try transaction.getDocument(orderRef)
                } catch let fetchError as NSError {
                    errorPointer?.pointee = fetchError
                    return nil
                }

                let existingData = snapshot.data() ?? [:]
                let existingStatus = (existingData["status"] as? String) ?? ""
                let existingDispatch = (existingData["dispatchStatus"] as? String) ?? ""
                let existingGuard = ((existingData["assignedGuardName"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let existingCompleted = (existingData["isCompleted"] as? Bool) ?? false

                if existingCompleted || existingDispatch.uppercased() == "CANCELLED" || existingDispatch.uppercased() == "REFUNDED" || existingStatus.contains("취소") {
                    let err = NSError(
                        domain: "BaldongDispatch",
                        code: 4091,
                        userInfo: [NSLocalizedDescriptionKey: "이미 취소되었거나 완료된 예약입니다."]
                    )
                    errorPointer?.pointee = err
                    return nil
                }

                let isAlreadyAccepted = existingDispatch.uppercased() == "ACCEPTED"
                    || existingDispatch.contains("수락")
                    || existingDispatch.contains("확정")
                let isSameGuard = !existingGuard.isEmpty && (existingGuard == safeGuard || (!myShort.isEmpty && existingGuard.contains(myShort)))
                if isAlreadyAccepted && !existingGuard.isEmpty && !isSameGuard {
                    let err = NSError(
                        domain: "BaldongDispatch",
                        code: 4092,
                        userInfo: [NSLocalizedDescriptionKey: "이미 \(existingGuard)님이 먼저 배차를 수락한 콜입니다."]
                    )
                    errorPointer?.pointee = err
                    return nil
                }

                let now = Int64(Date().timeIntervalSince1970 * 1000)
                let newStatus = "배차 확정 (\(safeGuard) 수락)"
                let orderPatch: [String: Any] = [
                    "status": newStatus,
                    "dispatchStatus": "배차 수락",
                    "assignedGuardName": safeGuard,
                    "vehicleInfo": safeVehicle,
                    "dispatchRejectReason": "",
                    "isCompleted": false,
                    "updatedAt": now
                ]
                transaction.setData(orderPatch, forDocument: orderRef, merge: true)

                if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
                    let trackRef = db.collection("public_tracking").document(token)
                    transaction.setData([
                        "status": newStatus,
                        "dispatchStatus": "배차 수락",
                        "guardName": safeGuard,
                        "vehicleInfo": safeVehicle,
                        "isCompleted": false,
                        "updatedAt": now
                    ], forDocument: trackRef, merge: true)
                }
                return newStatus
            }) { _, err in
                DispatchQueue.main.async {
                    if let err = err as NSError? {
                        if err.domain == "BaldongDispatch" {
                            completion(false, err.localizedDescription)
                        } else {
                            completion(false, "배차 수락 처리 중 오류가 발생했습니다. 다시 시도해 주세요.")
                        }
                    } else {
                        completion(true, "✅ [\(order.petName)] 배차를 안전하게 수락했습니다!")
                    }
                }
            }
        }
        #else
        DispatchQueue.main.async {
            completion(true, "✅ [\(order.petName)] 배차를 수락했습니다.")
        }
        #endif
    }

    /// 🐾 2단계 픽업 안전 체크리스트 + 탑승 인증 사진 저장 (Android 1:1)
    func updateOrderPickupHandoff(
        order: BookingItem,
        guardName: String,
        vehicleInfo: String,
        checklist: String,
        note: String,
        pickupPhotoUri: String,
        newStatus: String,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let safeStatus = String(newStatus.prefix(80))
            var orderPatch: [String: Any] = [
                "status": safeStatus,
                "dispatchStatus": "배차 수락",
                "assignedGuardName": String(guardName.prefix(60)),
                "vehicleInfo": String(vehicleInfo.prefix(40)),
                "pickupSafetyChecklist": String(checklist.prefix(500)),
                "pickupSafetyNote": String(note.prefix(500)),
                "updatedAt": now
            ]
            if !pickupPhotoUri.isEmpty {
                orderPatch["pickupPhotoUri"] = String(pickupPhotoUri.prefix(145000))
            }
            let token = order.resolvedTrackingToken
            let batch = db.batch()
            batch.setData(orderPatch, forDocument: db.collection("orders").document(order.id), merge: true)
            if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
                batch.setData([
                    "status": safeStatus,
                    "dispatchStatus": "배차 수락",
                    "guardName": String(guardName.prefix(60)),
                    "vehicleInfo": String(vehicleInfo.prefix(40)),
                    "updatedAt": now
                ], forDocument: db.collection("public_tracking").document(token), merge: true)
            }
            batch.commit { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    /// ⏱️ 3단계 병원 대기 타이머 +30분 연장 기록 (Android 1:1)
    func extendOrderHospitalWaiting(
        orderId: String,
        newExtraMinutes: Int,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            Firestore.firestore().collection("orders").document(orderId).setData([
                "extraWaitingMinutes": max(0, newExtraMinutes),
                "updatedAt": now
            ], merge: true) { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    func updateOrderDetails(_ order: BookingItem, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let safeHospital = String(order.hospitalName.prefix(120))
            let safePickup = String(order.pickupAddress.prefix(240))
            let safeNote = String(order.symptomNote.prefix(1000))
            let patch: [String: Any] = [
                "hospitalName": safeHospital,
                "time": order.time,
                "pickupAddress": safePickup,
                "symptomNote": safeNote,
                "updatedAt": now
            ]
            let token = order.resolvedTrackingToken
            let batch = db.batch()
            batch.setData(patch, forDocument: db.collection("orders").document(order.id), merge: true)
            if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
                batch.setData([
                    "hospitalName": safeHospital,
                    "updatedAt": now
                ], forDocument: db.collection("public_tracking").document(token), merge: true)
            }
            batch.commit { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    /// 🩺 가드 진료 리포트(수의사 소견·처방·바디캠 URL·영수증/처방전 사진 최대 10장) 실시간 저장 (Android 1:1)
    func updateOrderMedicalReport(
        orderId: String,
        doctorNote: String,
        prescription: String,
        bodycamLiveUrl: String,
        receiptImageUris: [String]? = nil,
        prescriptionImageUris: [String]? = nil,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            var patch: [String: Any] = [
                "doctorNote": doctorNote,
                "prescription": prescription,
                "bodycamLiveUrl": bodycamLiveUrl,
                "updatedAt": now
            ]
            if let receipts = receiptImageUris {
                let capped = Array(receipts.prefix(10))
                patch["extraReceiptImageUris"] = capped
                patch["receiptImageUri"] = capped.first ?? ""
            }
            if let rxs = prescriptionImageUris {
                let capped = Array(rxs.prefix(10))
                patch["extraPrescriptionImageUris"] = capped
                patch["prescriptionImageUri"] = capped.first ?? ""
            }
            Firestore.firestore().collection("orders").document(orderId).setData(patch, merge: true) { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    /// ✍️ 보호자 안심 인계 전자서명 기록
    func saveHandOffSignature(
        orderId: String,
        signerName: String,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let patch: [String: Any] = [
                "handoffSignatureName": String(signerName.prefix(60)),
                "handoffSignedAt": now,
                "updatedAt": now
            ]
            Firestore.firestore().collection("orders").document(orderId).setData(patch, merge: true) { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    /// 🏦 가드 정산 계좌번호 Firestore(guard_accounts) 저장 (firestore.rules 준수)
    func updateGuardBankAccount(
        slot: GuardSlot,
        guardDocId: String? = nil,
        guardName: String,
        carPlate: String,
        bankAccount: String,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        let trimmedDocId = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let resolvedDocId = trimmedDocId.isEmpty ? slot.rawValue : trimmedDocId
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(resolvedDocId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let payload: [String: Any] = [
                "guardName": String(guardName.prefix(60)),
                "carPlate": String(carPlate.prefix(40)),
                "bankAccount": String(bankAccount.prefix(120)),
                "platform": "iOS",
                "updatedAt": now
            ]
            Firestore.firestore().collection("guard_accounts").document(resolvedDocId).setData(payload, merge: true) { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    /// ❌ 가드 배차 거절 사유 기록 (orders + public_tracking 동기화)
    func rejectOrderAsGuard(
        order: BookingItem,
        reason: String,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let token = order.resolvedTrackingToken
            let orderPatch: [String: Any] = [
                "status": "배차 조정 중 (재배차 대기)",
                "dispatchStatus": "REJECTED",
                "assignedGuardName": "",
                "dispatchRejectReason": reason,
                "updatedAt": now
            ]
            let trackPatch: [String: Any] = [
                "status": "배차 조정 중 (재배차 대기)",
                "dispatchStatus": "REJECTED",
                "guardName": "",
                "updatedAt": now
            ]
            let batch = db.batch()
            batch.setData(orderPatch, forDocument: db.collection("orders").document(order.id), merge: true)
            if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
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

    /// 💰 가드 주간 정산 신청 (settlement_requests 컬렉션 — firestore.rules 100% 준수)
    func submitSettlementRequest(
        guardName: String,
        carPlate: String = "",
        bankAccount: String,
        grossAmount: Int = 0,
        netAmount: Int,
        orderIds: [String],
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
            let reqId = "SETTLE_\(now)"
            let validOrderIds = Array(Set(orderIds.filter { AuthSecurityHelper.isSafeFirestoreDocumentId($0) }).prefix(200))
            let data: [String: Any] = [
                "id": reqId,
                "guardName": String(guardName.prefix(60)),
                "carPlate": String(carPlate.prefix(40)),
                "bankAccount": String(bankAccount.prefix(120)),
                "grossAmount": max(0, grossAmount),
                "netAmount": max(0, netAmount),
                "orderCount": validOrderIds.count,
                "orderIds": validOrderIds,
                "status": "입금 대기",
                "createdAt": now,
                "requestedAt": now
            ]
            let batch = db.batch()
            batch.setData(data, forDocument: db.collection("settlement_requests").document(reqId))
            for oid in validOrderIds {
                batch.setData([
                    "isSettled": true,
                    "settledRequestId": reqId,
                    "updatedAt": now
                ], forDocument: db.collection("orders").document(oid), merge: true)
            }
            batch.commit { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    // MARK: - 4. 회원 프로필 / 포인트 Cloud Firestore users 동기화 (Android 100% 동일)
    func checkUserExists(
        userId: String,
        email: String = "",
        onError: ((String) -> Void)? = nil,
        completion: @escaping (Bool, [String: Any]?) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured else {
            onError?("Firebase 서버 연결이 준비되지 않았습니다.")
            if onError == nil { completion(false, nil) }
            return
        }
        guard !cleanId.isEmpty || !cleanEmail.isEmpty else {
            completion(false, nil)
            return
        }

        let queryByEmailField: () -> Void = {
            guard !cleanEmail.isEmpty else {
                completion(false, nil)
                return
            }
            Firestore.firestore().collection("users")
                .whereField("email", isEqualTo: cleanEmail)
                .limit(to: 1)
                .getDocuments { qs, err in
                    if let err = err {
                        if let onError = onError {
                            onError(err.localizedDescription)
                        } else {
                            completion(false, nil)
                        }
                        return
                    }
                    if let doc = qs?.documents.first {
                        var merged = doc.data()
                        if (merged["userId"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true {
                            merged["userId"] = doc.documentID
                        }
                        completion(true, merged)
                    } else {
                        completion(false, nil)
                    }
                }
        }

        let targetDocId = AuthSecurityHelper.isSafeFirestoreDocumentId(cleanId)
            ? cleanId
            : (AuthSecurityHelper.isSafeFirestoreDocumentId(cleanEmail) ? cleanEmail : "")

        ensureAnonymousSession { _ in
            guard !targetDocId.isEmpty else {
                queryByEmailField()
                return
            }
            Firestore.firestore().collection("users").document(targetDocId)
                .getDocument { snap, err in
                    if let err = err {
                        if let onError = onError {
                            onError(err.localizedDescription)
                        } else {
                            completion(false, nil)
                        }
                        return
                    }
                    if let snap = snap, snap.exists, var data = snap.data() {
                        if (data["userId"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true {
                            data["userId"] = snap.documentID
                        }
                        completion(true, data)
                    } else if !cleanEmail.isEmpty,
                              cleanEmail != targetDocId,
                              AuthSecurityHelper.isSafeFirestoreDocumentId(cleanEmail) {
                        Firestore.firestore().collection("users").document(cleanEmail)
                            .getDocument { emailSnap, emailErr in
                                if let emailErr = emailErr {
                                    if let onError = onError {
                                        onError(emailErr.localizedDescription)
                                    } else {
                                        completion(false, nil)
                                    }
                                    return
                                }
                                if let emailSnap = emailSnap, emailSnap.exists, var data = emailSnap.data() {
                                    if (data["userId"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true {
                                        data["userId"] = emailSnap.documentID
                                    }
                                    completion(true, data)
                                } else {
                                    queryByEmailField()
                                }
                            }
                    } else {
                        queryByEmailField()
                    }
                }
        }
        #else
        completion(false, nil)
        #endif
    }

    func syncUserProfile(
        profile: GuardianProfile,
        petSummary: String = "",
        syncPoints: Bool = false,
        syncAddressFields: Bool = true,
        updatedAt: Int64? = nil,
        completion: ((Bool) -> Void)? = nil
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion?(false)
            return
        }
        let rawCandidate = !profile.userId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? profile.userId
            : (!profile.userEmail.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ? profile.userEmail
                : profile.ownerPhone)
        let trimmedCandidate = rawCandidate.trimmingCharacters(in: .whitespacesAndNewlines)

        ensureAnonymousSession { uid in
            let targetId = !trimmedCandidate.isEmpty ? trimmedCandidate : (uid ?? "")
            guard AuthSecurityHelper.isSafeFirestoreDocumentId(targetId) else {
                completion?(false)
                return
            }
            let now = updatedAt ?? Int64(Date().timeIntervalSince1970 * 1000)
            var data: [String: Any] = [
                "userId": targetId,
                "role": "USER",
                "provider": profile.provider.isEmpty ? "iOS" : profile.provider,
                "lastLoginAt": now,
                "updatedAt": now,
                "lastRouletteDate": String(profile.lastRouletteDate.prefix(20)),
                "referralRedeemed": profile.referralRedeemed,
                "storeReviewClaimed": profile.storeReviewClaimed
            ]
            if let uid = uid, !uid.isEmpty {
                data["authUid"] = uid
                data["ownerAuthUid"] = uid
            }
            let cleanName = profile.ownerName.trimmingCharacters(in: .whitespacesAndNewlines)
            if !cleanName.isEmpty {
                let safeName = String(cleanName.prefix(60))
                data["name"] = safeName
                data["ownerRealName"] = safeName
            }
            let cleanPhone = profile.ownerPhone.trimmingCharacters(in: .whitespacesAndNewlines)
            if !cleanPhone.isEmpty { data["phone"] = String(cleanPhone.prefix(30)) }
            let cleanEmail = profile.userEmail.trimmingCharacters(in: .whitespacesAndNewlines)
            if !cleanEmail.isEmpty { data["email"] = String(cleanEmail.prefix(120)) }
            let cleanRef = profile.referralCode.trimmingCharacters(in: .whitespacesAndNewlines)
            if !cleanRef.isEmpty { data["referralCode"] = String(cleanRef.prefix(30)) }

            let cleanAddr = profile.pickupAddress.trimmingCharacters(in: .whitespacesAndNewlines)
            let cleanDetail = profile.detailAddress.trimmingCharacters(in: .whitespacesAndNewlines)
            let safeAddr = String(cleanAddr.prefix(200))
            let safeDetail = String(cleanDetail.prefix(120))
            let safeFullAddr = String("\(safeAddr) \(safeDetail)".trimmingCharacters(in: .whitespacesAndNewlines).prefix(320))
            let zipCode = String(profile.extractedZipCode.prefix(10))

            if syncAddressFields || !safeAddr.isEmpty {
                data["address"] = safeAddr
                if !zipCode.isEmpty || syncAddressFields {
                    data["zipCode"] = zipCode
                }
            }
            if syncAddressFields || !safeDetail.isEmpty {
                data["detailAddress"] = safeDetail
            }
            if syncAddressFields || !safeAddr.isEmpty || !safeDetail.isEmpty {
                data["fullAddress"] = safeFullAddr
            }

            let cleanPet = petSummary.trimmingCharacters(in: .whitespacesAndNewlines)
            if !cleanPet.isEmpty {
                let safePet = String(cleanPet.prefix(120))
                data["pet"] = safePet
                data["petSummary"] = safePet
            }

            let docRef = Firestore.firestore().collection("users").document(targetId)
            docRef.getDocument { snap, _ in
                let exists = snap?.exists ?? false
                var payload = data
                if !exists {
                    payload["createdAt"] = now
                    // firestore.rules allow create: points <= 1000 준수
                    let initialPts = syncPoints ? min(max(0, profile.points), 1000) : 1000
                    payload["points"] = initialPts
                    payload["points_ts"] = now
                } else {
                    if syncPoints {
                        payload["points"] = max(0, profile.points)
                        payload["points_ts"] = now
                    } else if let existingData = snap?.data(), existingData["points"] == nil {
                        payload["points"] = max(0, min(profile.points, 1000))
                        payload["points_ts"] = now
                    }
                }
                docRef.setData(payload, merge: true) { err in
                    if err == nil && !exists && syncPoints && profile.points > 1000 {
                        // 생성 직후 1000P 초과 적립분 추가 반영 (allow update 규칙 준수)
                        docRef.setData([
                            "points": max(0, profile.points),
                            "points_ts": now,
                            "updatedAt": now
                        ], merge: true) { updErr in
                            completion?(updErr == nil)
                        }
                    } else {
                        completion?(err == nil)
                    }
                }
            }
        }
        #else
        completion?(false)
        #endif
    }

    /// 다중 반려동물 / 포인트 내역 / 복약 / 예방접종 / 가계부 / 즐겨찾기 / 후기 JSON 클라우드 실시간 백업 (Android FirebaseSyncManager 1:1)
    func syncUserExtendedData(
        userId: String,
        fieldKey: String,
        jsonValue: String,
        timestamp: Int64 = Int64(Date().timeIntervalSince1970 * 1000),
        extraFields: [String: Any] = [:],
        completion: ((Bool) -> Void)? = nil
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion?(false)
            return
        }
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        ensureAnonymousSession { uid in
            let targetId = !cleanId.isEmpty ? cleanId : (uid ?? "")
            guard AuthSecurityHelper.isSafeFirestoreDocumentId(targetId) else {
                completion?(false)
                return
            }
            var payload: [String: Any] = [
                fieldKey: jsonValue,
                "\(fieldKey)_ts": timestamp,
                "updatedAt": timestamp
            ]
            if let uid = uid, !uid.isEmpty {
                payload["authUid"] = uid
                payload["ownerAuthUid"] = uid
            }
            for (k, v) in extraFields {
                payload[k] = v
            }
            Firestore.firestore().collection("users").document(targetId)
                .setData(payload, merge: true) { err in
                    completion?(err == nil)
                }
        }
        #else
        completion?(false)
        #endif
    }

    /// 내 계정 문서(users/{userId}) 실시간 구독 — 관리자 홈페이지(gate96)/안드로이드 수정분 즉시 반영 & 재실행 복원
    func listenToMyUserProfile(
        userId: String,
        onUpdate: @escaping ([String: Any]) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(cleanId) else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.myUserProfileListener?.remove()
            self.myUserProfileListenerDocId = cleanId
            self.myUserProfileListener = Firestore.firestore().collection("users").document(cleanId)
                .addSnapshotListener { snap, _ in
                    guard let snap = snap, snap.exists, let data = snap.data() else { return }
                    onUpdate(data)
                }
        }
        #endif
    }

    func detachMyUserProfileListener() {
        #if canImport(FirebaseFirestore)
        myUserProfileListener?.remove()
        myUserProfileListener = nil
        myUserProfileListenerDocId = nil
        #endif
    }

    func syncUserPoints(userId: String, newPoints: Int) {
        #if canImport(FirebaseFirestore)
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(cleanId) else { return }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            Firestore.firestore().collection("users").document(cleanId).setData([
                "points": max(0, newPoints),
                "points_ts": now,
                "updatedAt": now
            ], merge: true)
        }
        #endif
    }

    /// 관리자 주문 취소 시 고객 계정의 사용 포인트를 안전하게 환원 (users/{userId})
    func refundUserPoints(userId: String, refundDelta: Int, completion: ((Bool) -> Void)? = nil) {
        #if canImport(FirebaseFirestore)
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured, refundDelta > 0, AuthSecurityHelper.isSafeFirestoreDocumentId(cleanId) else {
            completion?(false)
            return
        }
        ensureAnonymousSession { _ in
            let ref = Firestore.firestore().collection("users").document(cleanId)
            ref.getDocument { snap, _ in
                guard let snap = snap, snap.exists, let d = snap.data() else {
                    completion?(false)
                    return
                }
                let currentPts = (d["points"] as? Int) ?? (d["points"] as? NSNumber)?.intValue ?? 0
                let now = Int64(Date().timeIntervalSince1970 * 1000)
                ref.setData([
                    "points": max(0, currentPts + refundDelta),
                    "points_ts": now,
                    "updatedAt": now
                ], merge: true) { err in
                    completion?(err == nil)
                }
            }
        }
        #else
        completion?(false)
        #endif
    }

    func deleteUserAccount(
        userId: String,
        email: String = "",
        phone: String = "",
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        let cleanId = userId.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPhone = phone.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured, (!cleanId.isEmpty || !cleanEmail.isEmpty || !cleanPhone.isEmpty) else {
            completion(true)
            return
        }
        ensureAnonymousSession { authUid in
            let db = Firestore.firestore()
            let currentAuthUid = authUid?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let group = DispatchGroup()

            func claimAndDeleteUserDoc(_ ref: DocumentReference) {
                group.enter()
                if !currentAuthUid.isEmpty {
                    ref.setData(["ownerAuthUid": currentAuthUid], merge: true) { _ in
                        ref.delete { _ in
                            group.leave()
                        }
                    }
                } else {
                    ref.delete { _ in
                        group.leave()
                    }
                }
            }

            // 1. users 컬렉션 직통 docId 삭제
            let directDocIds = Array(Set([cleanId, cleanEmail, cleanPhone].filter {
                !$0.isEmpty && AuthSecurityHelper.isSafeFirestoreDocumentId($0)
            }))
            for docId in directDocIds {
                claimAndDeleteUserDoc(db.collection("users").document(docId))
            }

            // 2. users 컬렉션 쿼리 일치 문서 삭제 (firestore.rules limit<=10 준수)
            let userQueries: [(String, String)] = [
                ("userId", cleanId),
                ("phone", cleanPhone),
                ("email", cleanEmail)
            ].filter { !$0.1.isEmpty }
            for (field, value) in userQueries {
                group.enter()
                db.collection("users").whereField(field, isEqualTo: value).limit(to: 10).getDocuments { snap, _ in
                    if let docs = snap?.documents {
                        for doc in docs {
                            claimAndDeleteUserDoc(doc.reference)
                        }
                    }
                    group.leave()
                }
            }

            // 3. orders 컬렉션의 탈퇴 회원 개인정보(이름·연락처·이메일·주소·도어락) 즉시 익명화·파기
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let orderPiiPurgePayload: [String: Any] = [
                "ownerName": "탈퇴회원",
                "ownerPhone": "",
                "userEmail": "",
                "pickupAddress": "(회원탈퇴 파기)",
                "encryptedDoorlock": FieldValue.delete(),
                "doorlockPassword": FieldValue.delete(),
                "doorlockPhotoUri": FieldValue.delete(),
                "doorlockPurged": true,
                "userWithdrawn": true,
                "updatedAt": now
            ]
            let orderQueries: [(String, String)] = [
                ("userId", cleanId),
                ("userEmail", cleanEmail),
                ("ownerPhone", cleanPhone)
            ].filter { !$0.1.isEmpty }
            for (field, value) in orderQueries {
                group.enter()
                db.collection("orders").whereField(field, isEqualTo: value).getDocuments { snap, _ in
                    if let docs = snap?.documents {
                        for doc in docs {
                            group.enter()
                            doc.reference.setData(orderPiiPurgePayload, merge: true) { _ in
                                group.leave()
                            }
                        }
                    }
                    group.leave()
                }
            }

            group.notify(queue: .main) {
                completion(true)
            }
        }
        #else
        completion(true)
        #endif
    }

    // MARK: - 5. 가드 계정 목록 동기화 (guard_accounts)
    func fetchGuardAccountsOnce(completion: @escaping () -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion()
            return
        }
        ensureAnonymousSession { _ in
            Firestore.firestore().collection("guard_accounts").getDocuments { snap, _ in
                if let docs = snap?.documents {
                    let parsed: [GuardAccountProfile] = docs.compactMap { doc in
                        let d = doc.data()
                        let name = ((d["guardName"] as? String) ?? (d["name"] as? String) ?? "")
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let plate = ((d["carPlate"] as? String) ?? (d["plateNumber"] as? String) ?? (d["plate"] as? String) ?? "")
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let phone = ((d["phone"] as? String) ?? AuthSecurityHelper.officialSupportPhone)
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let accountId = ((d["accountId"] as? String) ?? doc.documentID)
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let isDeleted = (d["deleted"] as? Bool) ?? (d["isDeleted"] as? Bool) ?? false
                        let customPin = ((d["guardPin"] as? String) ?? (d["password"] as? String) ?? (d["customPinPlain"] as? String) ?? (d["pin"] as? String) ?? "")
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let bankAccount = ((d["bankAccount"] as? String) ?? "")
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        let netEarnings = (d["netEarnings"] as? Int) ?? (d["netEarnings"] as? NSNumber)?.intValue
                        let isOnDuty = (d["isOnDuty"] as? Bool) ?? true
                        let districts = (d["serviceDistricts"] as? [String]) ?? ["부산 전체"]
                        if name.isEmpty && !isDeleted && accountId.isEmpty { return nil }
                        let loginIds = Array(Set([doc.documentID, accountId].filter { !$0.isEmpty }))
                        return GuardAccountProfile(
                            id: doc.documentID,
                            loginIds: loginIds,
                            name: name,
                            title: (d["title"] as? String) ?? "발자국동행 전담 케어 가드",
                            phone: phone.isEmpty ? AuthSecurityHelper.officialSupportPhone : phone,
                            plateNumber: plate,
                            vehicleLabel: plate.isEmpty ? "발동 케어카" : "발동 케어카 (\(plate))",
                            passwordHash: (d["passwordHash"] as? String) ?? "",
                            customPinPlain: customPin,
                            bankAccount: bankAccount,
                            netEarningsOverride: netEarnings,
                            isDeleted: isDeleted,
                            isOnDuty: isOnDuty,
                            serviceDistricts: districts.isEmpty ? ["부산 전체"] : districts
                        )
                    }
                    AuthSecurityHelper.mergeCloudGuards(parsed)
                }
                completion()
            }
        }
        #else
        completion()
        #endif
    }

    // MARK: - 6. 1:1 안심톡 채팅 실시간 송수신 (orders/{orderId}/chats)
    func listenToChats(orderId: String, onUpdate: @escaping ([ChatMessage]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.chatListener?.remove()
            self.chatListener = Firestore.firestore()
                .collection("orders").document(orderId)
                .collection("chats")
                .order(by: "createdAt", descending: false)
                .addSnapshotListener { [weak self] snap, _ in
                    guard let self = self, let docs = snap?.documents else { return }
                    self.parseQueue.async {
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
        }
        #endif
    }

    func detachChatListener() {
        #if canImport(FirebaseFirestore)
        chatListener?.remove()
        chatListener = nil
        #endif
    }

    /// 🔴 가드 오더 카드별 보호자 미확인 메시지(안심톡 배지) 실시간 감지 (Android 1:1)
    func syncGuardChatBadgeListeners(
        orderIds: [String],
        onOrderGuardianTimestamps: @escaping (_ orderId: String, _ guardianMessageTimestamps: [Int64]) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        let targetSet = Set(orderIds.filter { AuthSecurityHelper.isSafeFirestoreDocumentId($0) })
        for (existingId, reg) in guardChatBadgeListeners where !targetSet.contains(existingId) {
            reg.remove()
            guardChatBadgeListeners.removeValue(forKey: existingId)
        }
        let missingIds = targetSet.filter { guardChatBadgeListeners[$0] == nil }
        guard !missingIds.isEmpty else { return }

        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            let db = Firestore.firestore()
            for oid in missingIds {
                guard self.guardChatBadgeListeners[oid] == nil else { continue }
                let reg = db.collection("orders").document(oid)
                    .collection("chats")
                    .addSnapshotListener { snap, _ in
                        guard let docs = snap?.documents else { return }
                        let timestamps: [Int64] = docs.compactMap { doc in
                            let d = doc.data()
                            let isDriver = (d["isDriver"] as? Bool) ?? false
                            if isDriver { return nil }
                            let ts = Self.parseInt64(d["createdAt"])
                            return ts > 0 ? ts : Int64(Date().timeIntervalSince1970 * 1000)
                        }
                        DispatchQueue.main.async {
                            onOrderGuardianTimestamps(oid, timestamps)
                        }
                    }
                self.guardChatBadgeListeners[oid] = reg
            }
        }
        #endif
    }

    func detachGuardChatBadgeListeners() {
        #if canImport(FirebaseFirestore)
        for (_, reg) in guardChatBadgeListeners {
            reg.remove()
        }
        guardChatBadgeListeners.removeAll()
        #endif
    }

    func sendChatMessage(orderId: String, message: ChatMessage, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured,
              AuthSecurityHelper.isSafeFirestoreDocumentId(orderId),
              AuthSecurityHelper.isSafeFirestoreDocumentId(message.id) else {
            completion(false)
            return
        }
        ensureAnonymousSession { uid in
            let data: [String: Any] = [
                "id": message.id,
                "senderName": String(message.senderName.prefix(60)),
                "senderUid": uid ?? "",
                "isDriver": message.isDriver,
                "messageText": String((message.messageText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !message.photoUri.isEmpty ? "📷 사진을 전송했습니다." : message.messageText).prefix(1000)),
                "photoUri": String(message.photoUri.prefix(145000)),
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

    func sendOrderChatMessage(
        orderId: String,
        sender: String,
        isDriver: Bool,
        text: String,
        photoUri: String = "",
        completion: @escaping (Bool) -> Void
    ) {
        let resolvedText = text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !photoUri.isEmpty
            ? "📷 사진을 전송했습니다."
            : text
        let msg = ChatMessage(
            id: "\(Int64(Date().timeIntervalSince1970 * 1000))_\(UUID().uuidString.prefix(4))",
            senderName: sender,
            isDriver: isDriver,
            messageText: resolvedText,
            timestamp: BaldongDateFormatters.timeHM(),
            photoUri: String(photoUri.prefix(145000))
        )
        sendChatMessage(orderId: orderId, message: msg, completion: completion)
    }

    // MARK: - 7. 다중 가드 실시간 GPS 송출 & 수신 (guard_live + public_tracking 동기화)
    func publishGuardGps(
        slot: GuardSlot,
        guardDocId: String? = nil,
        guardName: String,
        carPlate: String,
        lat: Double,
        lng: Double,
        isOnline: Bool,
        activeOrderTokens: [String] = []
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        guard lat.isFinite, lng.isFinite,
              (33.0...39.0).contains(lat),
              (124.0...132.0).contains(lng) else { return }
        let trimmedDocId = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let resolvedDocId = (trimmedDocId.isEmpty || !AuthSecurityHelper.isSafeFirestoreDocumentId(trimmedDocId))
            ? slot.rawValue
            : trimmedDocId
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let safeGuardName = String(guardName.prefix(60))
            let safeCarPlate = String(carPlate.prefix(40))
            let payload: [String: Any] = [
                "guardId": resolvedDocId,
                "guardName": safeGuardName,
                "carPlate": safeCarPlate,
                "lat": lat,
                "lng": lng,
                "isOnline": isOnline,
                "status": isOnline ? "🟢 LIVE 운행" : "⏸️ 운행 종료",
                "updatedAt": now
            ]
            // guard_live 배치를 독립 커밋하여 public_tracking 개별 토큰 오류가 GPS 송출을 중단시키지 않도록 보호
            let guardBatch = db.batch()
            guardBatch.setData(payload, forDocument: db.collection("guard_live").document(resolvedDocId), merge: true)
            let sanitized = safeGuardName.trimmingCharacters(in: .whitespacesAndNewlines)
                .replacingOccurrences(of: "/", with: "_")
                .replacingOccurrences(of: " ", with: "_")
            if !sanitized.isEmpty && AuthSecurityHelper.isSafeFirestoreDocumentId("guard_\(sanitized)") {
                guardBatch.setData(payload, forDocument: db.collection("guard_live").document("guard_\(sanitized)"), merge: true)
            }
            if resolvedDocId == "guard1" {
                guardBatch.setData(payload, forDocument: db.collection("guard_live").document("ray_care_car"), merge: true)
            }
            guardBatch.commit(completion: nil)

            for token in activeOrderTokens where token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
                db.collection("public_tracking").document(token).setData([
                    "guardLat": lat,
                    "guardLng": lng,
                    "guardName": safeGuardName,
                    "vehicleInfo": safeCarPlate,
                    "updatedAt": now
                ], merge: true)
            }
        }
        #endif
    }

    /// 📹 가드 유튜브 RTMPS 바디캠 실시간 송출 상태 및 시청 URL 동기화 (Android 1:1)
    /// - 스트림 키(비밀키)는 절대 Firestore에 올리지 않고 시청 URL과 LIVE 여부만 동기화합니다.
    func syncBodycamLiveStatus(
        orderIds: [String],
        watchUrl: String,
        isLive: Bool,
        slot: GuardSlot,
        guardDocId: String? = nil,
        guardName: String,
        carPlate: String,
        lat: Double,
        lng: Double,
        completion: ((Bool) -> Void)? = nil
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion?(false)
            return
        }
        let trimmedDocId = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let resolvedDocId = (trimmedDocId.isEmpty || !AuthSecurityHelper.isSafeFirestoreDocumentId(trimmedDocId))
            ? slot.rawValue
            : trimmedDocId
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let safeUrl = String(watchUrl.trimmingCharacters(in: .whitespacesAndNewlines).prefix(500))
            let safeGuardName = String(guardName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(60))
            let safeCarPlate = String(carPlate.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40))

            let uniqueOrderIds = Array(Set(orderIds.filter { AuthSecurityHelper.isSafeFirestoreDocumentId($0) }))
            for oid in uniqueOrderIds {
                var orderPatch: [String: Any] = [
                    "bodycamLiveActive": isLive,
                    "bodycamUpdatedAt": now,
                    "updatedAt": now
                ]
                if !safeUrl.isEmpty || !isLive {
                    orderPatch["bodycamLiveUrl"] = isLive ? safeUrl : ""
                }
                db.collection("orders").document(oid).setData(orderPatch, merge: true)
            }

            var livePayload: [String: Any] = [
                "guardId": resolvedDocId,
                "guardName": safeGuardName.isEmpty ? "박찬헌 가드" : safeGuardName,
                "carPlate": safeCarPlate.isEmpty ? "발동 케어카" : safeCarPlate,
                "lat": lat,
                "lng": lng,
                "isBodycamLive": isLive,
                "bodycamUpdatedAt": now,
                "updatedAt": now
            ]
            if !safeUrl.isEmpty || !isLive {
                livePayload["bodycamLiveUrl"] = isLive ? safeUrl : ""
            }

            let guardBatch = db.batch()
            guardBatch.setData(livePayload, forDocument: db.collection("guard_live").document(resolvedDocId), merge: true)
            let sanitized = safeGuardName
                .replacingOccurrences(of: " ", with: "_")
                .replacingOccurrences(of: "/", with: "_")
            let namedGuardDocId = "guard_\(sanitized)"
            if !sanitized.isEmpty && AuthSecurityHelper.isSafeFirestoreDocumentId(namedGuardDocId) {
                guardBatch.setData(livePayload, forDocument: db.collection("guard_live").document(namedGuardDocId), merge: true)
            }
            if resolvedDocId == "guard1" {
                guardBatch.setData(livePayload, forDocument: db.collection("guard_live").document("ray_care_car"), merge: true)
            }
            guardBatch.commit { err in
                completion?(err == nil)
            }

            if !safeUrl.isEmpty {
                db.collection("guard_accounts").document(resolvedDocId).setData([
                    "guardName": safeGuardName.isEmpty ? "박찬헌 가드" : safeGuardName,
                    "carPlate": safeCarPlate.isEmpty ? "발동 케어카" : safeCarPlate,
                    "bodycamLiveUrl": safeUrl,
                    "isBodycamLive": isLive,
                    "updatedAt": now
                ], merge: true)
            }
        }
        #else
        completion?(false)
        #endif
    }

    func listenToGuardGps(guardName: String, onUpdate: @escaping (GuardLiveLocation) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            let clean = guardName.trimmingCharacters(in: .whitespacesAndNewlines)
                .replacingOccurrences(of: "/", with: "_")
                .replacingOccurrences(of: " ", with: "_")
            let candidate = clean.isEmpty ? "ray_care_car" : "guard_\(clean)"
            let primaryDocId = AuthSecurityHelper.isSafeFirestoreDocumentId(candidate) ? candidate : "ray_care_car"
            let fallbackName = guardName.isEmpty ? "박찬헌 가드" : guardName
            self.attachGuardGpsListener(
                docId: primaryDocId,
                fallbackName: fallbackName,
                allowFallback: primaryDocId != "ray_care_car",
                onUpdate: onUpdate
            )
        }
        #endif
    }

    #if canImport(FirebaseFirestore)
    private func attachGuardGpsListener(
        docId: String,
        fallbackName: String,
        allowFallback: Bool,
        onUpdate: @escaping (GuardLiveLocation) -> Void
    ) {
        guardLiveListener?.remove()
        guardLiveListener = Firestore.firestore().collection("guard_live").document(docId)
            .addSnapshotListener { [weak self] snap, _ in
                if let snap = snap, snap.exists, let d = snap.data() {
                    onUpdate(GuardLiveLocation(
                        id: docId,
                        guardName: (d["guardName"] as? String) ?? fallbackName,
                        carPlate: (d["carPlate"] as? String) ?? "발동 케어카",
                        lat: (d["lat"] as? Double) ?? 35.1576,
                        lng: (d["lng"] as? Double) ?? 129.0591,
                        isOnline: (d["isOnline"] as? Bool) ?? true,
                        status: (d["status"] as? String) ?? "🟢 LIVE 운행",
                        updatedAt: (d["updatedAt"] as? Int64) ?? Int64((d["updatedAt"] as? Double) ?? 0)
                    ))
                } else if allowFallback, docId != "ray_care_car" {
                    // 담당 가드 전용 문서가 아직 없으면 공용 ray_care_car 문서로 1회 자동 폴백
                    self?.attachGuardGpsListener(
                        docId: "ray_care_car",
                        fallbackName: fallbackName,
                        allowFallback: false,
                        onUpdate: onUpdate
                    )
                }
            }
    }
    #endif

    func detachGuardGpsListener() {
        #if canImport(FirebaseFirestore)
        guardLiveListener?.remove()
        guardLiveListener = nil
        #endif
    }

    /// 📹 오더에 bodycamLiveUrl이 아직 복사되지 않았을 때 담당 가드 guard_live 문서에서 실시간 송출 URL 보조 조회
    func fetchGuardLiveBodycamUrl(guardName: String, completion: @escaping (String) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            DispatchQueue.main.async { completion("") }
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let clean = guardName.trimmingCharacters(in: .whitespacesAndNewlines)
                .replacingOccurrences(of: "/", with: "_")
                .replacingOccurrences(of: " ", with: "_")
            let primaryDocId = (!clean.isEmpty && AuthSecurityHelper.isSafeFirestoreDocumentId("guard_\(clean)"))
                ? "guard_\(clean)"
                : "ray_care_car"

            func resolveFromDoc(_ docId: String, allowFallback: Bool) {
                db.collection("guard_live").document(docId).getDocument { snap, _ in
                    if let d = snap?.data() {
                        let isLive = (d["isBodycamLive"] as? Bool) ?? false
                        let url = ((d["bodycamLiveUrl"] as? String) ?? "")
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        if isLive && !url.isEmpty {
                            DispatchQueue.main.async { completion(url) }
                            return
                        }
                    }
                    if allowFallback && docId != "ray_care_car" {
                        resolveFromDoc("ray_care_car", allowFallback: false)
                    } else {
                        DispatchQueue.main.async { completion("") }
                    }
                }
            }
            let allowLegacyFallback = clean.isEmpty || clean.contains("박찬헌")
            resolveFromDoc(primaryDocId, allowFallback: allowLegacyFallback && primaryDocId != "ray_care_car")
        }
        #else
        DispatchQueue.main.async { completion("") }
        #endif
    }

    func listenToAllLiveGuards(onUpdate: @escaping ([GuardLiveLocation]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.allGuardsListener?.remove()
            self.allGuardAccountsListener?.remove()

            var accountsByKey: [String: GuardLiveLocation] = [:]
            var liveByKey: [String: GuardLiveLocation] = [:]
            let emit: () -> Void = {
                var merged: [String: GuardLiveLocation] = [:]
                for (key, acct) in accountsByKey {
                    merged[key] = acct
                }
                for (key, live) in liveByKey {
                    if let acct = merged[key] {
                        let resolvedLat = live.lat > 1.0 ? live.lat : acct.lat
                        let resolvedLng = live.lng > 1.0 ? live.lng : acct.lng
                        let resolvedPlate = live.carPlate.isEmpty || live.carPlate == "발동 케어카" ? acct.carPlate : live.carPlate
                        merged[key] = GuardLiveLocation(
                            id: live.id,
                            guardName: live.guardName.isEmpty ? acct.guardName : live.guardName,
                            carPlate: resolvedPlate,
                            lat: resolvedLat,
                            lng: resolvedLng,
                            isOnline: live.isOnline,
                            status: live.status,
                            updatedAt: max(live.updatedAt, acct.updatedAt),
                            isOnDuty: acct.isOnDuty,
                            serviceDistricts: acct.serviceDistricts
                        )
                    } else {
                        merged[key] = live
                    }
                }
                let list = merged.values.sorted { lhs, rhs in
                    if lhs.isOnline != rhs.isOnline { return lhs.isOnline && !rhs.isOnline }
                    if lhs.updatedAt != rhs.updatedAt { return lhs.updatedAt > rhs.updatedAt }
                    return lhs.id < rhs.id
                }
                onUpdate(list)
            }

            let db = Firestore.firestore()
            self.allGuardAccountsListener = db.collection("guard_accounts")
                .addSnapshotListener { snap, _ in
                    guard let docs = snap?.documents else { return }
                    var freshAccounts: [String: GuardLiveLocation] = [:]
                    for doc in docs {
                        let d = doc.data()
                        if (d["deleted"] as? Bool) == true || (d["isDeleted"] as? Bool) == true { continue }
                        let gName = ((d["guardName"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !gName.isEmpty else { continue }
                        let key = gName.lowercased()
                        let acctLat = (d["lat"] as? Double) ?? 0.0
                        let acctLng = (d["lng"] as? Double) ?? 0.0
                        let onDuty = (d["isOnDuty"] as? Bool) ?? true
                        let isOn = (d["isOnline"] as? Bool) ?? onDuty
                        let rawDistricts = (d["serviceDistricts"] as? [String])?
                            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                            .filter { !$0.isEmpty } ?? []
                        let districts = rawDistricts.isEmpty ? ["부산 전체"] : rawDistricts
                        let docTs = Self.parseInt64(d["updatedAt"])
                        freshAccounts[key] = GuardLiveLocation(
                            id: doc.documentID,
                            guardName: gName,
                            carPlate: (d["carPlate"] as? String) ?? "발동 케어카",
                            lat: acctLat > 1.0 ? acctLat : 35.1576,
                            lng: acctLng > 1.0 ? acctLng : 129.0591,
                            isOnline: isOn,
                            status: isOn ? "🟢 LIVE 운행" : "퇴근",
                            updatedAt: docTs,
                            isOnDuty: onDuty,
                            serviceDistricts: districts
                        )
                    }
                    accountsByKey = freshAccounts
                    emit()
                }

            self.allGuardsListener = db.collection("guard_live")
                .addSnapshotListener { snap, _ in
                    guard let docs = snap?.documents else { return }
                    var freshLive: [String: GuardLiveLocation] = [:]
                    for doc in docs {
                        if doc.documentID == "ray_care_car" { continue }
                        let d = doc.data()
                        let item = GuardLiveLocation(
                            id: doc.documentID,
                            guardName: (d["guardName"] as? String) ?? doc.documentID,
                            carPlate: (d["carPlate"] as? String) ?? "발동 케어카",
                            lat: (d["lat"] as? Double) ?? 35.1576,
                            lng: (d["lng"] as? Double) ?? 129.0591,
                            isOnline: (d["isOnline"] as? Bool) ?? false,
                            status: (d["status"] as? String) ?? "대기",
                            updatedAt: Self.parseInt64(d["updatedAt"])
                        )
                        let key = item.guardName.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                        let normalizedKey = key.isEmpty ? doc.documentID : key
                        if let existing = freshLive[normalizedKey] {
                            let isNewer = item.updatedAt > existing.updatedAt
                            let isSameTimePreferCanonical = item.updatedAt == existing.updatedAt &&
                                !item.id.hasPrefix("guard_") && existing.id.hasPrefix("guard_")
                            if isNewer || isSameTimePreferCanonical || (existing.lat <= 1.0 && item.lat > 1.0) {
                                freshLive[normalizedKey] = item
                            }
                        } else {
                            freshLive[normalizedKey] = item
                        }
                    }
                    liveByKey = freshLive
                    emit()
                }
        }
        #endif
    }

    // MARK: - 8. 현장 응급 SOS 발신 · 수신 · 해제 (guard_sos_alerts)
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
                "guardName": String(guardName.prefix(60)),
                "carPlate": String(carPlate.prefix(40)),
                "reason": String(reason.prefix(300)),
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

    func listenToSosAlerts(onUpdate: @escaping ([GuardSosAlertItem]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.sosListener?.remove()
            self.sosListener = Firestore.firestore().collection("guard_sos_alerts")
                .addSnapshotListener { snap, _ in
                    guard let docs = snap?.documents else { return }
                    let list: [GuardSosAlertItem] = docs.map { doc in
                        let d = doc.data()
                        return GuardSosAlertItem(
                            id: doc.documentID,
                            guardName: (d["guardName"] as? String) ?? "전담 가드",
                            carPlate: (d["carPlate"] as? String) ?? "",
                            reason: (d["reason"] as? String) ?? "현장 SOS 호출",
                            lat: (d["lat"] as? Double) ?? 0,
                            lng: (d["lng"] as? Double) ?? 0,
                            status: (d["status"] as? String) ?? "긴급 접수",
                            createdAt: Self.parseInt64(d["createdAt"]),
                            resolvedAt: Self.parseInt64(d["resolvedAt"]),
                            resolvedBy: (d["resolvedBy"] as? String) ?? ""
                        )
                    }.sorted { lhs, rhs in
                        if lhs.isActive != rhs.isActive { return lhs.isActive && !rhs.isActive }
                        return lhs.createdAt > rhs.createdAt
                    }
                    onUpdate(list)
                }
        }
        #endif
    }

    func resolveGuardSosAlert(
        alertId: String,
        resolverName: String = "총괄 관리자",
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(alertId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let updates: [String: Any] = [
                "status": "처리 완료",
                "resolvedAt": now,
                "resolvedBy": String(resolverName.prefix(60))
            ]
            Firestore.firestore().collection("guard_sos_alerts").document(alertId)
                .setData(updates, merge: true) { err in
                    completion(err == nil)
                }
        }
        #else
        completion(false)
        #endif
    }

    // MARK: - 9. 총괄 관리자 관제 API (Android AdminDashboardScreen / AdminOpsSyncManager 1:1)

    /// 👥 전체 가입 회원 DB 실시간 수신 (관리자 전용)
    func listenToCloudUsersDetailed(
        onUpdate: @escaping ([AdminCloudUser]) -> Void,
        onError: ((String) -> Void)? = nil
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.adminUsersListener?.remove()
            self.adminUsersListener = Firestore.firestore().collection("users")
                .addSnapshotListener { snap, err in
                    if let err = err {
                        onError?(err.localizedDescription)
                        return
                    }
                    guard let docs = snap?.documents else { return }
                    let list: [AdminCloudUser] = docs.map { doc in
                        let d = doc.data()
                        let rawName = ((d["ownerRealName"] as? String) ?? (d["name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawPhone = ((d["phone"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawProvider = ((d["provider"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawRoad = ((d["address"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawDetail = ((d["detailAddress"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawFull = ((d["fullAddress"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let resolvedAddr = !rawFull.isEmpty
                            ? rawFull
                            : "\(rawRoad) \(rawDetail)".trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawPet = ((d["pet"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let rawPetSummary = ((d["petSummary"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let resolvedPet = !rawPet.isEmpty ? rawPet : (!rawPetSummary.isEmpty ? rawPetSummary : "미등록")
                        return AdminCloudUser(
                            docId: doc.documentID,
                            name: rawName.isEmpty ? "발자국보호자" : rawName,
                            phone: rawPhone.isEmpty ? "연락처 미등록" : rawPhone,
                            email: (d["email"] as? String) ?? "",
                            provider: rawProvider.isEmpty ? "일반" : rawProvider,
                            address: resolvedAddr.isEmpty ? "주소 미등록" : resolvedAddr,
                            petSummary: resolvedPet,
                            points: Self.parseInt(d["points"])
                        )
                    }.sorted { $0.points > $1.points }
                    onUpdate(list)
                }
        }
        #endif
    }

    /// 💰 관리자 회원 포인트 직접 지급/차감 + point_logs_json 이력 기록 (Android 1:1)
    func adminAdjustUserPointsInCloud(
        targetDocId: String,
        deltaPoints: Int,
        reasonTitle: String,
        completion: @escaping (Bool, Int) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        let cleanDocId = targetDocId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(cleanDocId) else {
            completion(false, 0)
            return
        }
        ensureAnonymousSession { _ in
            let docRef = Firestore.firestore().collection("users").document(cleanDocId)
            docRef.getDocument { snap, err in
                guard err == nil, let snap = snap, snap.exists, let d = snap.data() else {
                    completion(false, 0)
                    return
                }
                let currentPts = Self.parseInt(d["points"])
                let newPts = max(0, currentPts + deltaPoints)

                var existingLogs: [[String: Any]] = []
                if let logsJson = d["point_logs_json"] as? String,
                   let data = logsJson.data(using: .utf8),
                   let parsed = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] {
                    existingLogs = parsed
                }

                let now = Date()
                let nowMs = Int64(now.timeIntervalSince1970 * 1000)
                let dfNow = DateFormatter()
                dfNow.locale = Locale(identifier: "ko_KR")
                dfNow.dateFormat = "yyyy.MM.dd HH:mm"

                let dfExpire = DateFormatter()
                dfExpire.locale = Locale(identifier: "ko_KR")
                dfExpire.dateFormat = "yyyy.MM.dd"
                let oneYearLater = Calendar.current.date(byAdding: .year, value: 1, to: now) ?? now
                let isEarned = deltaPoints >= 0
                let expireText = isEarned
                    ? "\(dfExpire.string(from: oneYearLater)) 소멸 예정 (적립 1년 후 자동 소멸)"
                    : "관리자 차감 완료 (잔여: \(newPts)P)"

                let newLog: [String: Any] = [
                    "id": "pt_\(nowMs)",
                    "title": reasonTitle,
                    "amount": deltaPoints,
                    "dateText": dfNow.string(from: now),
                    "expireDateText": expireText,
                    "isEarned": isEarned
                ]
                var updatedLogs = [newLog]
                updatedLogs.append(contentsOf: existingLogs)

                var updatedJsonString = "[]"
                if let jsonData = try? JSONSerialization.data(withJSONObject: updatedLogs),
                   let str = String(data: jsonData, encoding: .utf8) {
                    updatedJsonString = str
                }

                let updateData: [String: Any] = [
                    "points": newPts,
                    "points_ts": nowMs,
                    "point_logs_json": updatedJsonString,
                    "point_logs_json_ts": nowMs,
                    "updatedAt": nowMs
                ]
                docRef.setData(updateData, merge: true) { writeErr in
                    completion(writeErr == nil, newPts)
                }
            }
        }
        #else
        completion(false, 0)
        #endif
    }

    /// 💸 전체 가드 주간 정산 입금 신청 실시간 수신 (settlement_requests)
    func listenToAllSettlementRequests(onUpdate: @escaping ([GuardSettlementRequestItem]) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            self.settlementRequestsListener?.remove()
            self.settlementRequestsListener = Firestore.firestore().collection("settlement_requests")
                .addSnapshotListener { snap, _ in
                    guard let docs = snap?.documents else { return }
                    let list: [GuardSettlementRequestItem] = docs.map { doc in
                        let d = doc.data()
                        let net = Self.parseInt(d["netAmount"])
                        let grossRaw = Self.parseInt(d["grossAmount"])
                        let reqAt = Self.parseInt64(d["requestedAt"])
                        let createdAt = Self.parseInt64(d["createdAt"])
                        return GuardSettlementRequestItem(
                            id: doc.documentID,
                            guardName: (d["guardName"] as? String) ?? "담당 가드",
                            carPlate: (d["carPlate"] as? String) ?? "",
                            bankAccount: (d["bankAccount"] as? String) ?? "",
                            grossAmount: grossRaw > 0 ? grossRaw : net,
                            netAmount: net,
                            orderCount: Self.parseInt(d["orderCount"]),
                            status: (d["status"] as? String) ?? "입금 대기",
                            requestedAt: reqAt > 0 ? reqAt : createdAt
                        )
                    }.sorted { lhs, rhs in
                        if lhs.isPending != rhs.isPending { return lhs.isPending && !rhs.isPending }
                        return lhs.requestedAt > rhs.requestedAt
                    }
                    onUpdate(list)
                }
        }
        #endif
    }

    /// 💸 관리자 주간 정산 승인("입금 완료") / 반려("반려") 처리 (Android AdminOpsSyncManager 1:1)
    func updateSettlementRequestStatus(
        requestId: String,
        newStatus: String,
        adminName: String = "총괄 관리자",
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(requestId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let reqRef = db.collection("settlement_requests").document(requestId)
            reqRef.getDocument { snap, err in
                guard err == nil, let snap = snap, snap.exists else {
                    completion(false)
                    return
                }
                let d = snap.data() ?? [:]
                let currentStatus = (d["status"] as? String) ?? ""
                if !currentStatus.isEmpty && currentStatus != "입금 대기" {
                    completion(false)
                    return
                }

                let rawOrderIds = (d["orderIds"] as? [String]) ?? []
                let orderIds = Array(Set(rawOrderIds.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }))
                let guardName = ((d["guardName"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let netAmount = Self.parseInt(d["netAmount"])

                let batch = db.batch()
                batch.setData([
                    "status": newStatus,
                    "processedBy": String(adminName.prefix(60)),
                    "processedAt": now
                ], forDocument: reqRef, merge: true)

                if newStatus == "반려" && !orderIds.isEmpty {
                    for oid in orderIds where AuthSecurityHelper.isSafeFirestoreDocumentId(oid) {
                        let orderRef = db.collection("orders").document(oid)
                        batch.setData([
                            "isSettled": false,
                            "settledRequestId": FieldValue.delete(),
                            "updatedAt": now
                        ], forDocument: orderRef, merge: true)
                    }
                }

                batch.commit { commitErr in
                    guard commitErr == nil else {
                        completion(false)
                        return
                    }
                    if newStatus == "입금 완료" && !guardName.isEmpty && netAmount > 0 {
                        db.collection("guard_accounts")
                            .whereField("guardName", isEqualTo: guardName)
                            .limit(to: 3)
                            .getDocuments { gSnap, _ in
                                if let gDoc = gSnap?.documents.first {
                                    let curNet = Self.parseInt(gDoc.data()["netEarnings"])
                                    if curNet > 0 {
                                        let nextNet = max(0, curNet - netAmount)
                                        gDoc.reference.setData([
                                            "netEarnings": nextNet,
                                            "updatedAt": now
                                        ], merge: true)
                                    }
                                }
                            }
                    }
                    completion(true)
                }
            }
        }
        #else
        completion(false)
        #endif
    }

    /// 🗑️ 관리자 전용 오더 DB 영구 삭제 (orders/{orderId})
    func deleteOrderFromCloud(orderId: String, completion: @escaping (Bool) -> Void) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            Firestore.firestore().collection("orders").document(orderId).delete { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    /// 💳 관리자 전용 예약 정산 완료 / 100% 환불 취소 실반영 + 사용 포인트 자동 환원 (Android 1:1)
    func adminSettleOrRefundOrder(
        order: BookingItem,
        isRefund: Bool,
        completion: @escaping (Bool, String) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(order.id) else {
            completion(false, "Firebase 연결 상태를 확인해 주세요.")
            return
        }
        ensureAnonymousSession { [weak self] _ in
            guard let self = self else { return }
            let db = Firestore.firestore()
            let docRef = db.collection("orders").document(order.id)
            docRef.getDocument { snap, err in
                if let err = err {
                    completion(false, "주문 상태 확인 실패: \(err.localizedDescription)")
                    return
                }
                let d = snap?.data() ?? [:]
                let existingDispatch = (d["dispatchStatus"] as? String) ?? order.dispatchStatus
                let existingStatus = (d["status"] as? String) ?? order.status
                let alreadyPointsRefunded = (d["pointsRefunded"] as? Bool) == true
                let alreadyRefundedOrCancelled =
                    existingDispatch.caseInsensitiveCompare("REFUNDED") == .orderedSame ||
                    existingDispatch.caseInsensitiveCompare("CANCELLED") == .orderedSame ||
                    existingStatus.contains("환불") ||
                    existingStatus.contains("취소") ||
                    alreadyPointsRefunded

                if isRefund && alreadyRefundedOrCancelled {
                    completion(false, "이미 환불 또는 취소 처리된 주문입니다. (중복 포인트 환원 차단)")
                    return
                }

                var pgKeysToCancel: [String] = []
                if isRefund {
                    let mainKey = ((d["paymentKey"] as? String) ?? (d["pgPaymentKey"] as? String) ?? "")
                        .trimmingCharacters(in: .whitespacesAndNewlines)
                    if !mainKey.isEmpty && !mainKey.hasPrefix("point_full_") {
                        pgKeysToCancel.append(mainKey)
                    }
                    let extraPaid = (d["extraFeePaid"] as? Bool) ?? order.extraFeePaid
                    let extraKey = ((d["extraFeePaymentKey"] as? String) ?? order.extraFeePaymentKey)
                        .trimmingCharacters(in: .whitespacesAndNewlines)
                    if extraPaid && !extraKey.isEmpty && !extraKey.hasPrefix("point_full_") && !pgKeysToCancel.contains(extraKey) {
                        pgKeysToCancel.append(extraKey)
                    }
                }

                let applyFirestoreUpdate: (Bool) -> Void = { pgCancelledAny in
                    let newStatus = isRefund ? "💳 관리자 환불/가결제 취소 완료" : "✅ 관리자 최종 정산 완료"
                    let newDispatch = isRefund ? "REFUNDED" : "SETTLED"
                    let now = Int64(Date().timeIntervalSince1970 * 1000)

                    var updateMap: [String: Any] = [
                        "status": newStatus,
                        "isCompleted": true,
                        "dispatchStatus": newDispatch,
                        "encryptedDoorlock": FieldValue.delete(),
                        "doorlockPassword": FieldValue.delete(),
                        "doorlockPurged": true,
                        "bodycamLiveUrl": "",
                        "bodycamLiveActive": false,
                        "updatedAt": now
                    ]
                    if isRefund {
                        updateMap["pointsRefunded"] = true
                    }

                    let token = order.resolvedTrackingToken
                    let batch = db.batch()
                    batch.setData(updateMap, forDocument: docRef, merge: true)
                    if token.count >= 12 && AuthSecurityHelper.isSafeFirestoreDocumentId(token) {
                        batch.setData([
                            "status": newStatus,
                            "dispatchStatus": newDispatch,
                            "isCompleted": true,
                            "updatedAt": now
                        ], forDocument: db.collection("public_tracking").document(token), merge: true)
                    }

                    batch.commit { commitErr in
                        if let commitErr = commitErr {
                            completion(false, "서버 반영 실패: \(commitErr.localizedDescription)")
                            return
                        }

                        let refundPts = isRefund
                            ? BookingPricingEngine.calculateRefundPoints(usedPoints: order.usedPoints, symptomNote: order.symptomNote)
                            : 0
                        let targetUserDoc = order.userId.isEmpty ? order.userEmail : order.userId
                        let pgPrefix = pgCancelledAny ? "💳 PG 결제 취소 + " : "💳 "

                        if isRefund && refundPts > 0 && !targetUserDoc.isEmpty {
                            self.adminAdjustUserPointsInCloud(
                                targetDocId: targetUserDoc,
                                deltaPoints: refundPts,
                                reasonTitle: "🔄 [관리자 환불 취소] \(order.petName) 예약 사용 포인트 환원"
                            ) { ptOk, newPts in
                                let msg = ptOk
                                    ? "\(pgPrefix)환불 완료 + 사용 포인트 \(refundPts)P 자동 환원 (회원 보유: \(newPts)P)"
                                    : "\(pgPrefix)주문 환불 상태는 반영되었습니다. (포인트 수동 확인 필요)"
                                completion(true, msg)
                            }
                        } else {
                            completion(
                                true,
                                isRefund
                                    ? "\(pgPrefix)환불 취소 및 도어락 파기가 서버에 반영되었습니다."
                                    : "✅ 최종 정산 완료 및 도어락 파기가 서버에 반영되었습니다."
                            )
                        }
                    }
                }

                if pgKeysToCancel.isEmpty {
                    applyFirestoreUpdate(false)
                } else {
                    func cancelNextKey(_ idx: Int, _ anyPgCancelled: Bool) {
                        if idx >= pgKeysToCancel.count {
                            applyFirestoreUpdate(anyPgCancelled)
                            return
                        }
                        let key = pgKeysToCancel[idx]
                        self.callCloudFunction(
                            name: "cancelPgPayment",
                            data: [
                                "orderId": order.id,
                                "paymentKey": key,
                                "cancelReason": "관리자 환불 취소"
                            ]
                        ) { ok, result in
                            if !ok {
                                let errDetail = (result?["message"] as? String) ?? "PG 서버 응답 오류"
                                completion(false, "PG 환불 취소 실패: \(errDetail)")
                                return
                            }
                            let didCancel = (result?["pgCancelled"] as? Bool) == true
                            cancelNextKey(idx + 1, anyPgCancelled || didCancel)
                        }
                    }
                    cancelNextKey(0, false)
                }
            }
        }
        #else
        completion(false, "Firebase SDK가 활성화되지 않았습니다.")
        #endif
    }

    /// 📢 전체 회원 공지 & 푸시 알림 브로드캐스트 전송 (fcm_broadcasts 컬렉션 — Android 1:1)
    func sendFcmBroadcastNotification(
        title: String,
        body: String,
        targetAudience: String = "전체 가입 회원",
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let data: [String: Any] = [
                "title": String(title.prefix(120)),
                "body": String(body.prefix(1000)),
                "targetAudience": String(targetAudience.prefix(80)),
                "sentAt": now,
                "status": "전송 완료 (100%)"
            ]
            Firestore.firestore().collection("fcm_broadcasts").addDocument(data: data) { err in
                if err == nil {
                    let content = UNMutableNotificationContent()
                    content.title = title
                    content.body = body
                    content.sound = .default
                    let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
                    let req = UNNotificationRequest(identifier: "baldong_broadcast_\(now)", content: content, trigger: trigger)
                    UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
                    completion(true)
                } else {
                    completion(false)
                }
            }
        }
        #else
        completion(false)
        #endif
    }

    // MARK: - 10. iOS 원격 푸시(APNs/FCM) 토큰 동기화 · 추가 요금 결제 · 권역별 출근 스마트 배차

    private static let cachedFcmTokenKey = "baldong_ios_cached_fcm_token"
    private(set) var cachedIosFcmToken: String = UserDefaults.standard.string(forKey: "baldong_ios_cached_fcm_token") ?? ""
    private var lastSyncedUserId: String?
    private var lastSyncedGuardSlot: GuardSlot?
    private var lastSyncedGuardDocId: String?

    func cacheAndSyncIosFcmToken(_ token: String) {
        let clean = token.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        cachedIosFcmToken = clean
        UserDefaults.standard.set(clean, forKey: Self.cachedFcmTokenKey)
        syncCurrentIosFcmToken(
            userId: lastSyncedUserId,
            guardSlot: lastSyncedGuardSlot,
            guardDocId: lastSyncedGuardDocId
        )
    }

    func syncCurrentIosFcmToken(userId: String? = nil, guardSlot: GuardSlot? = nil, guardDocId: String? = nil) {
        if let userId = userId, !userId.isEmpty { lastSyncedUserId = userId }
        if let guardSlot = guardSlot { lastSyncedGuardSlot = guardSlot }
        if let guardDocId = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines), !guardDocId.isEmpty {
            lastSyncedGuardDocId = guardDocId
        }
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        let token = cachedIosFcmToken.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !token.isEmpty else { return }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        ensureAnonymousSession { _ in
            let db = Firestore.firestore()
            if let uidDoc = self.lastSyncedUserId, AuthSecurityHelper.isSafeFirestoreDocumentId(uidDoc) {
                db.collection("users").document(uidDoc).setData([
                    "iosFcmToken": token,
                    "fcmToken": token,
                    "fcmPlatform": "iOS",
                    "updatedAt": now
                ], merge: true)
            }
            let targetGuardDoc = self.lastSyncedGuardDocId ?? self.lastSyncedGuardSlot?.rawValue
            if let guardDoc = targetGuardDoc, AuthSecurityHelper.isSafeFirestoreDocumentId(guardDoc) {
                db.collection("guard_accounts").document(guardDoc).setData([
                    "iosFcmToken": token,
                    "fcmToken": token,
                    "platform": "iOS",
                    "updatedAt": now
                ], merge: true)
            }
        }
        #endif
    }

    func subscribeToGuardTopic(_ subscribe: Bool) {
        #if canImport(FirebaseMessaging)
        guard isConfigured else { return }
        if subscribe {
            Messaging.messaging().subscribe(toTopic: "guards") { _ in }
        } else {
            Messaging.messaging().unsubscribe(fromTopic: "guards") { _ in }
        }
        #endif
    }

    /// ⏱️ 3단계 병원 기본 대기 종료 5분 전 보호자 사전 경고 푸시·알림톡 즉시 트리거 (Android 1:1)
    func requestHospitalWaiting5MinWarning(orderId: String) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else { return }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            Firestore.firestore().collection("orders").document(orderId).setData([
                "waitingWarnRequestedAt": now,
                "updatedAt": now
            ], merge: true)
        }
        #endif
    }

    /// 💳 가드 현장 초과 대기·거리 추가 요금 청구 요청 (Cloud Functions onOrderStatusChanged → 보호자 푸시 자동 발송)
    func requestExtraFee(
        orderId: String,
        amount: Int,
        reason: String,
        extraWaitingMinutes: Int? = nil,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, amount > 0, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            var patch: [String: Any] = [
                "extraFeeAmount": min(amount, 500_000),
                "extraFeeReason": String(reason.trimmingCharacters(in: .whitespacesAndNewlines).prefix(200)),
                "extraFeePaid": false,
                "extraFeeRequestedAt": now,
                "updatedAt": now
            ]
            if let mins = extraWaitingMinutes, mins >= 0 {
                patch["extraWaitingMinutes"] = mins
            }
            Firestore.firestore().collection("orders").document(orderId).setData(patch, merge: true) { err in
                completion(err == nil)
            }
        }
        #else
        completion(false)
        #endif
    }

    /// ✅ 보호자 추가 요금 결제 완료 기록 — 서버 PG 승인 검증(confirmPgPayment) 우선 수행 + 오프라인 폴백
    func markExtraFeePaid(
        orderId: String,
        paymentKey: String,
        amount: Int,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(orderId) else {
            completion(false)
            return
        }
        ensureAnonymousSession { _ in
            let safeKey = String(paymentKey.prefix(160))
            self.callCloudFunction(
                name: "confirmPgPayment",
                data: [
                    "paymentKey": safeKey,
                    "orderId": orderId,
                    "amount": amount,
                    "provider": "TOSS_PAYMENTS",
                    "isExtraFee": true
                ]
            ) { fnOk, _ in
                if fnOk {
                    completion(true)
                    return
                }
                let now = Int64(Date().timeIntervalSince1970 * 1000)
                let patch: [String: Any] = [
                    "extraFeePaid": true,
                    "extraFeePaymentKey": safeKey,
                    "extraFeePaidAt": now,
                    "updatedAt": now
                ]
                Firestore.firestore().collection("orders").document(orderId).setData(patch, merge: true) { err in
                    completion(err == nil)
                }
            }
        }
        #else
        completion(false)
        #endif
    }

    /// 📍 가드 출근 상태(isOnDuty) + 담당 권역(serviceDistricts) 동기화 (스마트 배차 알림용)
    func syncGuardDispatchPreference(
        slot: GuardSlot,
        guardDocId: String? = nil,
        guardName: String,
        carPlate: String,
        isOnDuty: Bool,
        serviceDistricts: [String],
        completion: ((Bool) -> Void)? = nil
    ) {
        #if canImport(FirebaseFirestore)
        let trimmedDocId = guardDocId?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let resolvedDocId = trimmedDocId.isEmpty ? slot.rawValue : trimmedDocId
        guard isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(resolvedDocId) else {
            completion?(false)
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let safeDistricts = Array((serviceDistricts.isEmpty ? ["부산 전체"] : serviceDistricts).prefix(20))
            var payload: [String: Any] = [
                "guardName": String(guardName.prefix(60)),
                "carPlate": String(carPlate.prefix(40)),
                "isOnDuty": isOnDuty,
                "serviceDistricts": safeDistricts,
                "platform": "iOS",
                "updatedAt": now
            ]
            if !self.cachedIosFcmToken.isEmpty {
                payload["iosFcmToken"] = self.cachedIosFcmToken
                payload["fcmToken"] = self.cachedIosFcmToken
            }
            Firestore.firestore().collection("guard_accounts").document(resolvedDocId)
                .setData(payload, merge: true) { err in
                    completion?(err == nil)
                }
        }
        #else
        completion?(false)
        #endif
    }

    /// ☁️ Firebase Cloud Functions v2 HTTP Callable 경량 클라이언트 (추가 SDK 의존성 없음)
    func callCloudFunction(
        name: String,
        data: [String: Any],
        completion: @escaping (Bool, [String: Any]?) -> Void
    ) {
        guard let url = URL(string: "https://asia-northeast3-forpetapp-c603e.cloudfunctions.net/\(name)") else {
            completion(false, nil)
            return
        }
        let invokeWithToken: (String?) -> Void = { idToken in
            var request = URLRequest(url: url)
            request.httpMethod = "POST"
            request.timeoutInterval = 12
            request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
            if let token = idToken, !token.isEmpty {
                request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
            }
            request.httpBody = try? JSONSerialization.data(withJSONObject: ["data": data])
            URLSession.shared.dataTask(with: request) { body, response, error in
                guard error == nil,
                      let http = response as? HTTPURLResponse,
                      (200...299).contains(http.statusCode),
                      let body = body,
                      let json = try? JSONSerialization.jsonObject(with: body) as? [String: Any] else {
                    completion(false, nil)
                    return
                }
                let result = (json["result"] as? [String: Any]) ?? json
                completion(true, result)
            }.resume()
        }
        #if canImport(FirebaseAuth)
        if isConfigured, let user = Auth.auth().currentUser {
            user.getIDToken { token, _ in invokeWithToken(token) }
            return
        }
        #endif
        invokeWithToken(nil)
    }

    /// 💳 PG 서버 결제 취소/환불 요청 (Cloud Functions cancelPgPayment — Android 1:1)
    func cancelOrderPgPayment(
        orderId: String,
        cancelReason: String = "보호자 요청 취소",
        completion: ((Bool) -> Void)? = nil
    ) {
        let cleanOrderId = orderId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanOrderId.isEmpty else {
            completion?(false)
            return
        }
        let dispatchCancel: (String) -> Void = { resolvedKey in
            self.callCloudFunction(
                name: "cancelPgPayment",
                data: [
                    "orderId": cleanOrderId,
                    "paymentKey": resolvedKey,
                    "cancelReason": String(cancelReason.prefix(200))
                ]
            ) { ok, _ in
                completion?(ok)
            }
        }
        #if canImport(FirebaseFirestore)
        if isConfigured, AuthSecurityHelper.isSafeFirestoreDocumentId(cleanOrderId) {
            ensureAnonymousSession { _ in
                Firestore.firestore().collection("orders").document(cleanOrderId).getDocument { snap, _ in
                    let d = snap?.data() ?? [:]
                    let storedKey = ((d["pgPaymentKey"] as? String) ?? (d["paymentKey"] as? String) ?? "")
                        .trimmingCharacters(in: .whitespacesAndNewlines)
                    dispatchCancel(storedKey.isEmpty ? "SANDBOX_\(cleanOrderId)" : storedKey)
                }
            }
            return
        }
        #endif
        dispatchCancel("SANDBOX_\(cleanOrderId)")
    }

    /// 📱 서버 기반 본인확인 SMS OTP 발송 (Cloud Functions requestSmsVerification — Android SmsGatewayManager 1:1)
    func requestSmsVerification(
        phone: String,
        completion: @escaping (_ ok: Bool, _ isSandbox: Bool, _ devCode: String?, _ message: String) -> Void
    ) {
        let cleanPhone = phone.filter { $0.isNumber }
        guard cleanPhone.count >= 10 && cleanPhone.count <= 11 else {
            DispatchQueue.main.async {
                completion(false, false, nil, "올바른 휴대폰 번호(10~11자리)를 입력해 주세요.")
            }
            return
        }
        ensureAnonymousSession { _ in
            self.callCloudFunction(name: "requestSmsVerification", data: ["phone": cleanPhone]) { ok, result in
                DispatchQueue.main.async {
                    guard ok, let result = result, (result["ok"] as? Bool) != false else {
                        completion(false, false, nil, "서버 SMS 연결 불가")
                        return
                    }
                    let isSandbox = (result["isSandbox"] as? Bool) ?? false
                    let devCode = (result["devCode"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
                    let msg = (result["message"] as? String) ?? (isSandbox
                        ? "테스트 모드 인증번호가 발급되었습니다."
                        : "인증번호가 휴대폰 문자로 발송되었습니다.")
                    completion(true, isSandbox, (devCode?.isEmpty == false) ? devCode : nil, msg)
                }
            }
        }
    }

    /// ✅ 서버 기반 본인확인 SMS OTP 검증 (Cloud Functions verifySmsCode — Android 1:1)
    func verifySmsCode(
        phone: String,
        code: String,
        completion: @escaping (_ verified: Bool, _ reason: String?) -> Void
    ) {
        let cleanPhone = phone.filter { $0.isNumber }
        let cleanCode = code.trimmingCharacters(in: .whitespacesAndNewlines)
        guard cleanPhone.count >= 10 && cleanCode.count == 6 else {
            DispatchQueue.main.async {
                completion(false, "6자리 인증번호를 입력해 주세요.")
            }
            return
        }
        ensureAnonymousSession { _ in
            self.callCloudFunction(name: "verifySmsCode", data: ["phone": cleanPhone, "code": cleanCode]) { ok, result in
                DispatchQueue.main.async {
                    guard ok, let result = result else {
                        completion(false, nil)
                        return
                    }
                    let verified = (result["verified"] as? Bool) ?? false
                    let reason = result["reason"] as? String
                    completion(verified, reason)
                }
            }
        }
    }

    /// 🔑 서버 전용 도어락 복호화 & 열람 감사 로그 API (Cloud Functions decryptOrderDoorlock — Android 1:1)
    func decryptOrderDoorlock(
        orderId: String,
        completion: @escaping (_ ok: Bool, _ plaintext: String) -> Void
    ) {
        let cleanOrderId = orderId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanOrderId.isEmpty else {
            DispatchQueue.main.async { completion(false, "") }
            return
        }
        ensureAnonymousSession { _ in
            self.callCloudFunction(name: "decryptOrderDoorlock", data: ["orderId": cleanOrderId]) { ok, result in
                DispatchQueue.main.async {
                    guard ok, let result = result else {
                        completion(false, "")
                        return
                    }
                    let plaintext = ((result["plaintext"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    completion(true, plaintext)
                }
            }
        }
    }

    /// 📝 블로그 / 유튜브 포스팅 후기 (+10,000P) 관리자 검수 신청 (event_submissions — Android 1:1)
    func submitBlogYoutubeEvent(
        userId: String,
        userName: String,
        userPhone: String,
        postUrl: String,
        completion: @escaping (Bool) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        let trimmedUrl = postUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured, !trimmedUrl.isEmpty else {
            DispatchQueue.main.async { completion(false) }
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let resolvedUid = userId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ? userPhone.trimmingCharacters(in: .whitespacesAndNewlines)
                : userId.trimmingCharacters(in: .whitespacesAndNewlines)
            let cleanId = resolvedUid.replacingOccurrences(of: #"[^a-zA-Z0-9_@.-]"#, with: "_", options: .regularExpression)
            let docId = cleanId.isEmpty ? "blog_\(now)" : "blog_\(cleanId)_\(now)"
            let safeUrl = String(trimmedUrl.prefix(500))
            let data: [String: Any] = [
                "id": docId,
                "type": "BLOG_YOUTUBE",
                "category": "📝 네이버 블로그 / 유튜브 포스팅",
                "userId": resolvedUid,
                "userName": String(userName.prefix(60)),
                "userPhone": String(userPhone.prefix(30)),
                "postUrl": safeUrl,
                "url": safeUrl,
                "content": safeUrl,
                "rewardPoints": 10000,
                "status": "검토 대기",
                "submittedAt": now
            ]
            Firestore.firestore().collection("event_submissions").document(docId).setData(data) { err in
                DispatchQueue.main.async {
                    completion(err == nil)
                }
            }
        }
        #else
        DispatchQueue.main.async { completion(false) }
        #endif
    }

    /// 📸 어플 내 생생후기 (사진+글 작성) 3,000P 관리자 검수 신청 (event_submissions — Android 1:1)
    func submitPhotoReviewEvent(
        userId: String,
        userName: String,
        userPhone: String,
        petInfo: String,
        reviewContent: String,
        completion: ((Bool) -> Void)? = nil
    ) {
        #if canImport(FirebaseFirestore)
        let trimmedContent = reviewContent.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isConfigured, !trimmedContent.isEmpty else {
            DispatchQueue.main.async { completion?(false) }
            return
        }
        ensureAnonymousSession { _ in
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let resolvedUid = userId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ? userPhone.trimmingCharacters(in: .whitespacesAndNewlines)
                : userId.trimmingCharacters(in: .whitespacesAndNewlines)
            let cleanId = resolvedUid.replacingOccurrences(of: #"[^a-zA-Z0-9_@.-]"#, with: "_", options: .regularExpression)
            let docId = cleanId.isEmpty ? "review_\(now)" : "review_\(cleanId)_\(now)"
            let safeContent = String(trimmedContent.prefix(400))
            let data: [String: Any] = [
                "id": docId,
                "type": "PHOTO_REVIEW",
                "category": "📸 어플 내 생생후기 (사진+글 작성)",
                "userId": resolvedUid,
                "userName": String(userName.prefix(60)),
                "userPhone": String(userPhone.prefix(30)),
                "petInfo": String(petInfo.prefix(80)),
                "postUrl": "[앱 내 포토후기] \(safeContent)",
                "content": safeContent,
                "rewardPoints": 3000,
                "status": "검토 대기",
                "submittedAt": now
            ]
            Firestore.firestore().collection("event_submissions").document(docId).setData(data) { err in
                DispatchQueue.main.async {
                    completion?(err == nil)
                }
            }
        }
        #else
        DispatchQueue.main.async { completion?(false) }
        #endif
    }

    /// 📱 앱 필수 최소 버전 실시간 감지 (app_config/version_control — Android 1:1 강제 업데이트 연동)
    func listenAppVersionConfig(
        onConfig: @escaping (_ minVersionCode: Int, _ latestVersionName: String, _ updateMessage: String, _ iosStoreUrl: String) -> Void
    ) {
        #if canImport(FirebaseFirestore)
        guard isConfigured else { return }
        appVersionListener?.remove()
        appVersionListener = Firestore.firestore()
            .collection("app_config")
            .document("version_control")
            .addSnapshotListener { snap, err in
                guard err == nil, let d = snap?.data() else { return }
                let iosSpecific = Self.parseInt(d["iosMinVersionCode"])
                let sharedMin = Self.parseInt(d["minVersionCode"])
                let resolvedMin = iosSpecific > 0 ? iosSpecific : (sharedMin > 0 ? sharedMin : 1)
                let latestName = ((d["latestVersionName"] as? String) ?? "최신버전")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                let rawMsg = ((d["updateMessage"] as? String) ?? "원활한 실시간 예약 및 안심 케어 서비스 이용을 위해 최신 버전으로 업데이트해 주세요.")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                let iosMsg = rawMsg
                    .replacingOccurrences(of: "구글 플레이스토어로 이동하여", with: "App Store(또는 안내 페이지)로 이동하여")
                    .replacingOccurrences(of: "플레이스토어", with: "App Store")
                let storeUrl = ((d["iosAppStoreUrl"] as? String) ?? "")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                DispatchQueue.main.async {
                    onConfig(
                        resolvedMin,
                        latestName.isEmpty ? "최신버전" : latestName,
                        iosMsg,
                        storeUrl.isEmpty ? "https://baldong.com" : storeUrl
                    )
                }
            }
        #endif
    }

    // MARK: - 숫자 파싱 헬퍼
    private static func parseInt(_ raw: Any?) -> Int {
        if let v = raw as? Int { return v }
        if let v = raw as? Int64 { return Int(v) }
        if let v = raw as? Double { return Int(v) }
        if let v = raw as? NSNumber { return v.intValue }
        if let s = raw as? String, let parsed = Int(s.trimmingCharacters(in: .whitespacesAndNewlines)) { return parsed }
        return 0
    }

    private static func parseInt64(_ raw: Any?) -> Int64 {
        if let v = raw as? Int64 { return v }
        if let v = raw as? Int { return Int64(v) }
        if let v = raw as? Double { return Int64(v) }
        if let v = raw as? NSNumber { return v.int64Value }
        if let s = raw as? String, let parsed = Int64(s.trimmingCharacters(in: .whitespacesAndNewlines)) { return parsed }
        return 0
    }
}
