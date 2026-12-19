import SwiftUI

@main
struct BaldongApp: App {
    @StateObject private var store: BaldongAppStore

    init() {
        FirebaseSyncService.shared.configureIfAvailable()
        _store = StateObject(wrappedValue: BaldongAppStore())
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(store)
                .tint(BaldongTheme.accentOrange)
        }
    }
}

struct ContentView: View {
    @EnvironmentObject private var store: BaldongAppStore

    var body: some View {
        TabView(selection: $store.selectedTab) {
            HomeView()
                .tabItem {
                    Label("홈", systemImage: "house.fill")
                }
                .tag(MainTab.home)

            HospitalMapView()
                .tabItem {
                    Label("병원지도", systemImage: "map.fill")
                }
                .tag(MainTab.hospitals)

            BookingView()
                .tabItem {
                    Label("예약하기", systemImage: "calendar.badge.plus")
                }
                .tag(MainTab.booking)

            OrdersView()
                .tabItem {
                    Label("이용내역", systemImage: "list.bullet.rectangle.portrait.fill")
                }
                .tag(MainTab.orders)

            MyPageView()
                .tabItem {
                    Label("마이페이지", systemImage: "person.crop.circle.fill")
                }
                .tag(MainTab.myPage)
        }
        .fullScreenCover(isPresented: $store.isGuardModePresented) {
            GuardModeView()
                .environmentObject(store)
        }
    }
}
