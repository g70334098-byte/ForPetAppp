import Foundation
import Combine
import SwiftUI

enum MainTab: Int, Hashable {
    case home = 0
    case hospitals = 1
    case booking = 2
    case orders = 3
    case myPage = 4
}

final class BaldongAppStore: ObservableObject {
    @Published var hospitals: [HospitalInfo] = []
    @Published var orders: [BookingItem] = []
    @Published var profile: GuardianProfile = GuardianProfile()
    @Published var selectedTab: MainTab = .home
    @Published var selectedHospitalForBooking: HospitalInfo? = nil
    @Published var selectedTrimForBooking: ServiceTrim = .reserved
    @Published var selectedDistrictFilter: String = "전체"
    @Published var isGuardModePresented: Bool = false
    @Published var isCloudConnected: Bool = false
    @Published var cloudStatusText: String = ""

    private let ordersKey = "baldong_ios_orders_v1"
    private let profileKey = "baldong_ios_profile_v1"

    init() {
        FirebaseSyncService.shared.configureIfAvailable()
        hospitals = HospitalRepository.loadBundledHospitals()
        loadLocalState()
        refreshCloudState()
        startCloudListeners()
    }

    var allDistricts: [String] {
        let unique = Array(Set(hospitals.map { $0.region })).sorted()
        return ["전체"] + unique
    }

    func refreshCloudState() {
        isCloudConnected = FirebaseSyncService.shared.isConfigured
        cloudStatusText = FirebaseSyncService.shared.statusDescription
    }

    func startCloudListeners() {
        FirebaseSyncService.shared.listenToOrders { [weak self] cloudOrders in
            DispatchQueue.main.async {
                guard let self = self else { return }
                self.orders = cloudOrders
                self.saveLocalOrders()
            }
        }
    }

    func startBooking(hospital: HospitalInfo? = nil, trim: ServiceTrim? = nil) {
        if let h = hospital { selectedHospitalForBooking = h }
        if let t = trim { selectedTrimForBooking = t }
        selectedTab = .booking
    }

    func browseDistrict(_ district: String) {
        selectedDistrictFilter = district
        selectedTab = .hospitals
    }

    func submitOrder(_ order: BookingItem, completion: @escaping (Bool) -> Void) {
        orders.insert(order, at: 0)
        saveLocalOrders()
        FirebaseSyncService.shared.createOrder(order) { synced in
            DispatchQueue.main.async {
                completion(synced)
            }
        }
    }

    func cancelOrder(_ order: BookingItem, reason: String = "보호자 직접 무료 취소") {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].status = "예약 취소 ❌"
            orders[idx].dispatchStatus = "CANCELLED"
            orders[idx].isCompleted = true
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.updateOrderStatus(
            order: order,
            newStatus: "예약 취소 ❌",
            dispatchStatus: "CANCELLED",
            isCompleted: true,
            cancelReason: reason
        ) { _ in }
    }

    func updateOrderAsGuard(
        order: BookingItem,
        newStatus: String,
        dispatchStatus: String,
        guardName: String,
        vehicleInfo: String,
        isCompleted: Bool
    ) {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = orders.firstIndex(where: { $0.id == order.id }) {
            orders[idx].status = newStatus
            orders[idx].dispatchStatus = dispatchStatus
            orders[idx].assignedGuardName = guardName
            orders[idx].vehicleInfo = vehicleInfo
            orders[idx].isCompleted = isCompleted
            orders[idx].updatedAt = now
            saveLocalOrders()
        }
        FirebaseSyncService.shared.updateOrderStatus(
            order: order,
            newStatus: newStatus,
            dispatchStatus: dispatchStatus,
            assignedGuardName: guardName,
            vehicleInfo: vehicleInfo,
            isCompleted: isCompleted
        ) { _ in }
    }

    func saveProfile() {
        if let data = try? JSONEncoder().encode(profile) {
            UserDefaults.standard.set(data, forKey: profileKey)
        }
    }

    private func saveLocalOrders() {
        if let data = try? JSONEncoder().encode(orders) {
            UserDefaults.standard.set(data, forKey: ordersKey)
        }
    }

    private func loadLocalState() {
        if let data = UserDefaults.standard.data(forKey: ordersKey),
           let decoded = try? JSONDecoder().decode([BookingItem].self, from: data) {
            orders = decoded
        }
        if let data = UserDefaults.standard.data(forKey: profileKey),
           let decoded = try? JSONDecoder().decode(GuardianProfile.self, from: data) {
            profile = decoded
        }
    }
}
