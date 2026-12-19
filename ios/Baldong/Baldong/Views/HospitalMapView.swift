import SwiftUI
import UIKit
import MapKit

// MARK: - 186개 동물병원 Apple MapKit 뷰 (iOS 16+ 완벽 호환)
final class HospitalPinAnnotation: NSObject, MKAnnotation {
    let hospital: HospitalInfo
    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: hospital.lat, longitude: hospital.lng)
    }
    var title: String? { hospital.name }
    var subtitle: String? { "\(hospital.region) · \(hospital.type)" }

    init(hospital: HospitalInfo) {
        self.hospital = hospital
    }
}

struct BusanHospitalMKMapView: UIViewRepresentable {
    let hospitals: [HospitalInfo]
    var onSelect: (HospitalInfo) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onSelect: onSelect)
    }

    func makeUIView(context: Context) -> MKMapView {
        let map = MKMapView()
        map.delegate = context.coordinator
        map.showsUserLocation = true
        let busanCenter = CLLocationCoordinate2D(latitude: 35.1796, longitude: 129.0756)
        let region = MKCoordinateRegion(
            center: busanCenter,
            span: MKCoordinateSpan(latitudeDelta: 0.22, longitudeDelta: 0.22)
        )
        map.setRegion(region, animated: false)
        return map
    }

    func updateUIView(_ mapView: MKMapView, context: Context) {
        context.coordinator.onSelect = onSelect
        let existingIds = Set(mapView.annotations.compactMap { ($0 as? HospitalPinAnnotation)?.hospital.id })
        let targetIds = Set(hospitals.map { $0.id })
        guard existingIds != targetIds else { return }

        let oldPins = mapView.annotations.filter { $0 is HospitalPinAnnotation }
        mapView.removeAnnotations(oldPins)
        let newPins = hospitals.map { HospitalPinAnnotation(hospital: $0) }
        mapView.addAnnotations(newPins)

        if hospitals.count > 0 && hospitals.count < 40 {
            let avgLat = hospitals.map { $0.lat }.reduce(0, +) / Double(hospitals.count)
            let avgLng = hospitals.map { $0.lng }.reduce(0, +) / Double(hospitals.count)
            let region = MKCoordinateRegion(
                center: CLLocationCoordinate2D(latitude: avgLat, longitude: avgLng),
                span: MKCoordinateSpan(latitudeDelta: 0.08, longitudeDelta: 0.08)
            )
            mapView.setRegion(region, animated: true)
        }
    }

    final class Coordinator: NSObject, MKMapViewDelegate {
        var onSelect: (HospitalInfo) -> Void

        init(onSelect: @escaping (HospitalInfo) -> Void) {
            self.onSelect = onSelect
        }

        func mapView(_ mapView: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
            guard let pin = annotation as? HospitalPinAnnotation else { return nil }
            let id = "HospitalMarker"
            let view = (mapView.dequeueReusableAnnotationView(withIdentifier: id) as? MKMarkerAnnotationView)
                ?? MKMarkerAnnotationView(annotation: pin, reuseIdentifier: id)
            view.annotation = pin
            view.canShowCallout = true
            view.markerTintColor = pin.hospital.is24Hour ? UIColor.systemRed : UIColor(red: 0.01, green: 0.52, blue: 0.78, alpha: 1.0)
            view.glyphImage = UIImage(systemName: "cross.case.fill")
            view.rightCalloutAccessoryView = UIButton(type: .detailDisclosure)
            return view
        }

        func mapView(_ mapView: MKMapView, annotationView view: MKAnnotationView, calloutAccessoryControlTapped control: UIControl) {
            if let pin = view.annotation as? HospitalPinAnnotation {
                onSelect(pin.hospital)
            }
        }
    }
}

// MARK: - 병원 지도 & 검색 메인 화면
struct HospitalMapView: View {
    @EnvironmentObject private var store: BaldongAppStore
    @State private var searchText: String = ""
    @State private var only24Hour: Bool = false
    @State private var showMapMode: Bool = false
    @State private var selectedHospital: HospitalInfo? = nil

    private var filteredHospitals: [HospitalInfo] {
        store.hospitals.filter { h in
            if store.selectedDistrictFilter != "전체" && h.region != store.selectedDistrictFilter {
                return false
            }
            if only24Hour && !h.is24Hour {
                return false
            }
            let q = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
            if q.isEmpty { return true }
            return h.name.localizedCaseInsensitiveContains(q)
                || h.address.localizedCaseInsensitiveContains(q)
                || h.region.localizedCaseInsensitiveContains(q)
                || h.departments.joined(separator: " ").localizedCaseInsensitiveContains(q)
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // 검색바 & 지도/목록 토글
                VStack(spacing: 10) {
                    HStack(spacing: 8) {
                        HStack(spacing: 6) {
                            Image(systemName: "magnifyingglass")
                                .foregroundColor(BaldongTheme.textSecondary)
                            TextField("병원명, 구/동, 진료과목 검색...", text: $searchText)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                            if !searchText.isEmpty {
                                Button(action: { searchText = "" }) {
                                    Image(systemName: "xmark.circle.fill")
                                        .foregroundColor(BaldongTheme.textSecondary)
                                }
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .background(BaldongTheme.surface)
                        .cornerRadius(12)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.border, lineWidth: 1))

                        Button(action: { showMapMode.toggle() }) {
                            Label(showMapMode ? "목록" : "지도", systemImage: showMapMode ? "list.bullet" : "map.fill")
                                .font(.subheadline.bold())
                                .padding(.horizontal, 12)
                                .padding(.vertical, 10)
                                .background(BaldongTheme.accentSky)
                                .foregroundColor(.white)
                                .cornerRadius(12)
                        }
                    }

                    // 구/시 필터 칩 + 24시 응급 토글
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            Button(action: { only24Hour.toggle() }) {
                                Text("🚨 24시 응급")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 11)
                                    .padding(.vertical, 7)
                                    .background(only24Hour ? BaldongTheme.accentRed : BaldongTheme.surface)
                                    .foregroundColor(only24Hour ? .white : BaldongTheme.accentRed)
                                    .cornerRadius(18)
                                    .overlay(RoundedRectangle(cornerRadius: 18).stroke(BaldongTheme.accentRed.opacity(0.4), lineWidth: 1))
                            }

                            ForEach(store.allDistricts, id: \.self) { district in
                                let isSelected = store.selectedDistrictFilter == district
                                Button(action: { store.selectedDistrictFilter = district }) {
                                    Text(district.replacingOccurrences(of: "부산 ", with: ""))
                                        .font(.caption.bold())
                                        .padding(.horizontal, 11)
                                        .padding(.vertical, 7)
                                        .background(isSelected ? BaldongTheme.accentOrange : BaldongTheme.surface)
                                        .foregroundColor(isSelected ? .white : BaldongTheme.textPrimary)
                                        .cornerRadius(18)
                                        .overlay(RoundedRectangle(cornerRadius: 18).stroke(isSelected ? BaldongTheme.accentOrange : BaldongTheme.border, lineWidth: 1))
                                }
                            }
                        }
                    }

                    HStack {
                        Text("검색 결과 \(filteredHospitals.count)곳 (전체 \(store.hospitals.count)곳)")
                            .font(.caption.bold())
                            .foregroundColor(BaldongTheme.textSecondary)
                        Spacer()
                        if showMapMode {
                            Text("핀 터치 후 (i) 버튼으로 상세 확인")
                                .font(.caption2)
                                .foregroundColor(BaldongTheme.textSecondary)
                        }
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(BaldongTheme.background)

                if showMapMode {
                    BusanHospitalMKMapView(hospitals: filteredHospitals) { hospital in
                        selectedHospital = hospital
                    }
                    .ignoresSafeArea(edges: .bottom)
                } else {
                    ScrollView {
                        LazyVStack(spacing: 10) {
                            ForEach(filteredHospitals) { hospital in
                                HospitalCardRow(hospital: hospital) {
                                    selectedHospital = hospital
                                } onBook: {
                                    store.startBooking(hospital: hospital)
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                    }
                    .background(BaldongTheme.background)
                }
            }
            .background(BaldongTheme.background)
            .navigationTitle("🏥 부산·양산 병원 (\(store.hospitals.count))")
            .navigationBarTitleDisplayMode(.inline)
            .sheet(item: $selectedHospital) { hospital in
                HospitalDetailSheet(hospital: hospital) {
                    selectedHospital = nil
                    store.startBooking(hospital: hospital)
                }
            }
        }
    }
}

struct HospitalCardRow: View {
    let hospital: HospitalInfo
    let onTap: () -> Void
    let onBook: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(hospital.region)
                            .font(.caption2.bold())
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(BaldongTheme.softSkyBg)
                            .foregroundColor(BaldongTheme.accentSky)
                            .cornerRadius(6)

                        if hospital.is24Hour {
                            Text("24시 응급")
                                .font(.caption2.bold())
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(Color.red.opacity(0.12))
                                .foregroundColor(BaldongTheme.accentRed)
                                .cornerRadius(6)
                        }
                    }

                    Text(hospital.name)
                        .font(.headline)
                        .foregroundColor(BaldongTheme.textPrimary)
                }
                Spacer()
                Button(action: onBook) {
                    Text("동행 예약")
                        .font(.caption.bold())
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(BaldongTheme.accentOrange)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }
            }

            Text("📍 \(hospital.address)")
                .font(.caption)
                .foregroundColor(BaldongTheme.textSecondary)

            HStack(spacing: 12) {
                if !hospital.phone.isEmpty {
                    Text("📞 \(hospital.phone)")
                        .font(.caption.bold())
                        .foregroundColor(BaldongTheme.accentSky)
                }
                if !hospital.parkingInfo.isEmpty {
                    Text(hospital.parkingInfo)
                        .font(.caption2)
                        .foregroundColor(BaldongTheme.textSecondary)
                        .lineLimit(1)
                }
            }
        }
        .baldongCard()
        .contentShape(Rectangle())
        .onTapGesture(perform: onTap)
    }
}

struct HospitalDetailSheet: View {
    let hospital: HospitalInfo
    let onBook: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text(hospital.region)
                                .font(.caption.bold())
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(BaldongTheme.softSkyBg)
                                .foregroundColor(BaldongTheme.accentSky)
                                .cornerRadius(8)
                            Text(hospital.type)
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.accentOrange)
                        }
                        Text(hospital.name)
                            .font(.title2.bold())
                            .foregroundColor(BaldongTheme.textPrimary)
                    }

                    VStack(alignment: .leading, spacing: 10) {
                        Label(hospital.address, systemImage: "mappin.and.ellipse")
                            .font(.subheadline)
                        if !hospital.phone.isEmpty {
                            Label(hospital.phone, systemImage: "phone.fill")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.accentSky)
                        }
                        if !hospital.businessHours.isEmpty {
                            Divider()
                            Text("진료 시간")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textSecondary)
                            Text(hospital.businessHours)
                                .font(.subheadline)
                                .foregroundColor(BaldongTheme.textPrimary)
                        }
                        if !hospital.parkingInfo.isEmpty {
                            Divider()
                            Text("주차 안내")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textSecondary)
                            Text(hospital.parkingInfo)
                                .font(.subheadline)
                                .foregroundColor(BaldongTheme.textPrimary)
                        }
                        if !hospital.departments.isEmpty {
                            Divider()
                            Text("진료 과목")
                                .font(.caption.bold())
                                .foregroundColor(BaldongTheme.textSecondary)
                            Text(hospital.departments.joined(separator: " · "))
                                .font(.subheadline)
                                .foregroundColor(BaldongTheme.textPrimary)
                        }
                    }
                    .baldongCard()

                    HStack(spacing: 10) {
                        if let telURL = hospital.telURL {
                            Link(destination: telURL) {
                                Label("전화 걸기", systemImage: "phone.fill")
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(BaldongTheme.accentSky)
                                    .foregroundColor(.white)
                                    .cornerRadius(14)
                            }
                        }

                        Button(action: onBook) {
                            Label("이 병원 동행 예약", systemImage: "car.fill")
                                .font(.headline)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(BaldongTheme.accentOrange)
                                .foregroundColor(.white)
                                .cornerRadius(14)
                        }
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background)
            .navigationTitle("병원 상세 정보")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}
