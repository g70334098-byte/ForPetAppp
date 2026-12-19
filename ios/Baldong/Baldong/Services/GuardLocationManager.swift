import Foundation
import Combine
import CoreLocation

/// 전담 가드 실시간 GPS 매니저 (아이폰 SE2 실기기 위치 -> Firestore guard_live 송출)
final class GuardLocationManager: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var isBroadcasting: Bool = false
    @Published var currentLat: Double = 35.1796
    @Published var currentLng: Double = 129.0756
    @Published var authorizationStatus: CLAuthorizationStatus = .notDetermined
    @Published var lastSentTimeText: String = "대기 중"

    private let manager = CLLocationManager()
    private var activeSlot: GuardSlot = .guard1
    private var activeGuardName: String = GuardSlot.guard1.defaultGuardName
    private var activeCarPlate: String = GuardSlot.guard1.defaultCarPlate
    private var lastPublishDate: Date = .distantPast

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.distanceFilter = 10
        authorizationStatus = manager.authorizationStatus
    }

    func startBroadcast(slot: GuardSlot, guardName: String, carPlate: String) {
        activeSlot = slot
        activeGuardName = guardName
        activeCarPlate = carPlate
        isBroadcasting = true

        if manager.authorizationStatus == .notDetermined {
            manager.requestWhenInUseAuthorization()
        }
        manager.startUpdatingLocation()
        publishNow(lat: currentLat, lng: currentLng, isOnline: true)
    }

    func stopBroadcast() {
        isBroadcasting = false
        manager.stopUpdatingLocation()
        publishNow(lat: currentLat, lng: currentLng, isOnline: false)
    }

    private func publishNow(lat: Double, lng: Double, isOnline: Bool) {
        FirebaseSyncService.shared.publishGuardGps(
            slot: activeSlot,
            guardName: activeGuardName,
            carPlate: activeCarPlate,
            lat: lat,
            lng: lng,
            isOnline: isOnline
        )
        let f = DateFormatter()
        f.dateFormat = "HH:mm:ss"
        lastSentTimeText = isOnline ? "송출 중 (\(f.string(from: Date())))" : "운행 종료됨"
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        DispatchQueue.main.async {
            self.authorizationStatus = manager.authorizationStatus
            if self.isBroadcasting && (manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways) {
                manager.startUpdatingLocation()
            }
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last else { return }
        DispatchQueue.main.async {
            self.currentLat = loc.coordinate.latitude
            self.currentLng = loc.coordinate.longitude
            guard self.isBroadcasting else { return }
            let now = Date()
            if now.timeIntervalSince(self.lastPublishDate) >= 4.0 {
                self.lastPublishDate = now
                self.publishNow(lat: loc.coordinate.latitude, lng: loc.coordinate.longitude, isOnline: true)
            }
        }
    }
}
