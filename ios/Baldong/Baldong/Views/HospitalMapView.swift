import SwiftUI
import MapKit
import WebKit

// MARK: - 부산·양산 186개 제휴 동물병원 검색 & 한국어 Leaflet 지도 화면 (Android HospitalListScreen 100% 동일)
struct HospitalMapView: View {
    @EnvironmentObject var store: BaldongAppStore
    @Environment(\.dismiss) private var dismiss

    var isPresentedAsSheet: Bool = false
    var onSelectForBooking: ((HospitalInfo, ServiceTrim) -> Void)? = nil

    @State private var searchText: String = ""
    @State private var primaryFilter: String = "전체" // "전체" | "부산" | "양산" | "24시"
    @State private var subRegionFilter: String = "전체"
    @State private var viewMode: Int = 0 // 0: 리스트, 1: 한국어 Leaflet 지도
    @State private var selectedHospital: HospitalInfo? = nil
    @State private var pendingDetailBooking: (HospitalInfo, ServiceTrim)? = nil
    @State private var mapCenterLat: Double = 35.1576
    @State private var mapCenterLng: Double = 129.0591
    @State private var mapZoomLevel: Int = 12
    @State private var focusedHospitalName: String? = nil

    private let busanSubRegions = [
        "전체", "강서구", "금정구", "기장군", "남구", "동구", "동래구",
        "부산진구", "북구", "사상구", "사하구", "서구", "수영구", "연제구", "영도구", "중구", "해운대구"
    ]

    private let yangsanSubRegions = [
        "전체", "물금읍", "양주동", "중앙동", "삼성동", "평산동", "덕계동"
    ]

    private func distanceKm(to h: HospitalInfo) -> Double {
        HospitalDistanceEngine.straightDistanceKm(
            lat1: store.currentUserLat,
            lng1: store.currentUserLng,
            lat2: h.lat,
            lng2: h.lng
        )
    }

    private var filteredHospitals: [HospitalInfo] {
        let q = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        let list = store.hospitals.filter { h in
            let isYangsan = h.region.contains("양산") || h.address.contains("양산")
            let matchPrimary: Bool
            switch primaryFilter {
            case "부산":
                if isYangsan { return false }
                matchPrimary = (subRegionFilter == "전체") || h.region.contains(subRegionFilter) || h.address.contains(subRegionFilter)
            case "양산":
                if !isYangsan { return false }
                matchPrimary = (subRegionFilter == "전체") || h.address.contains(subRegionFilter) || h.region.contains(subRegionFilter)
            case "24시":
                matchPrimary = h.is24Hour
            default:
                matchPrimary = true
            }
            let matchQuery = q.isEmpty ||
                h.name.localizedCaseInsensitiveContains(q) ||
                h.address.localizedCaseInsensitiveContains(q) ||
                h.region.localizedCaseInsensitiveContains(q) ||
                h.departments.joined(separator: " ").localizedCaseInsensitiveContains(q)
            return matchPrimary && matchQuery
        }

        // GPS 거리 가까운 순 자동 정렬 (Android 동일)
        return list.sorted { distanceKm(to: $0) < distanceKm(to: $1) }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // 검색 & 2단 지역 필터 헤더 (Android HospitalListScreen 1:1)
                VStack(spacing: 9) {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("병원명, 구/군, 진료과목 검색 (\(store.hospitals.count)곳)", text: $searchText)
                            .font(.subheadline)
                            .textInputAutocapitalization(.never)
                            .disableAutocorrection(true)
                        if !searchText.isEmpty {
                            Button { searchText = "" } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                        }
                    }
                    .padding(10)
                    .background(BaldongTheme.surface)
                    .cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(BaldongTheme.warmBrown, lineWidth: 1))

                    // 리스트 / 한국어 지도 전환 세그먼트
                    Picker("보기", selection: $viewMode) {
                        Text("📋 리스트 (\(filteredHospitals.count))").tag(0)
                        Text("🗺️ 지도 보기").tag(1)
                    }
                    .pickerStyle(.segmented)

                    // 1단 대분류 필터: 전체(가까운순) / 🌊 부산 / ⛰️ 양산 / 🚨 24시
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            primaryFilterChip(key: "전체", label: "📍 전체 (가까운순)", activeColor: BaldongTheme.accentSky)
                            primaryFilterChip(key: "부산", label: "🌊 부산", activeColor: BaldongTheme.accentSky)
                            primaryFilterChip(key: "양산", label: "⛰️ 양산", activeColor: BaldongTheme.accentGreen)
                            primaryFilterChip(key: "24시", label: "🚨 24시 응급", activeColor: BaldongTheme.accentRed)
                        }
                    }

                    // 2단 세부 구/읍/동 필터 (부산 16구군 / 양산 6읍동)
                    if primaryFilter == "부산" || primaryFilter == "양산" {
                        let subList = (primaryFilter == "부산") ? busanSubRegions : yangsanSubRegions
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(subList, id: \.self) { sub in
                                    let isSel = (subRegionFilter == sub)
                                    Button {
                                        subRegionFilter = sub
                                        if let first = filteredHospitals.first, viewMode == 1 {
                                            mapCenterLat = first.lat
                                            mapCenterLng = first.lng
                                            mapZoomLevel = 13
                                        }
                                    } label: {
                                        Text(sub == "전체" ? "\(primaryFilter) 전체" : sub)
                                            .font(.caption2.bold())
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 5)
                                            .background(isSel ? BaldongTheme.accentTeal : BaldongTheme.surface)
                                            .foregroundColor(isSel ? .white : BaldongTheme.textBody)
                                            .cornerRadius(12)
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 12)
                                                    .stroke(isSel ? BaldongTheme.accentTeal : BaldongTheme.border, lineWidth: 1)
                                            )
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(BaldongTheme.background)

                Divider()

                if viewMode == 0 {
                    if filteredHospitals.isEmpty {
                        VStack(spacing: 10) {
                            Spacer()
                            Text("🏥").font(.system(size: 42))
                            Text("조건에 맞는 병원이 없습니다.")
                                .font(.subheadline.bold())
                                .foregroundColor(BaldongTheme.textPrimary)
                            Text("검색어나 지역 필터를 초기화해 보세요.")
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)
                            Spacer()
                        }
                        .frame(maxWidth: .infinity)
                        .background(BaldongTheme.background)
                    } else {
                        ScrollView {
                            LazyVStack(spacing: 10) {
                                ForEach(filteredHospitals) { h in
                                    HospitalListCard(
                                        hospital: h,
                                        distanceKm: distanceKm(to: h),
                                        onTapDetail: { selectedHospital = h },
                                        onShowOnMap: {
                                            focusedHospitalName = h.name
                                            mapCenterLat = h.lat
                                            mapCenterLng = h.lng
                                            mapZoomLevel = 15
                                            viewMode = 1
                                        },
                                        onBook: {
                                            let trim: ServiceTrim = h.is24Hour ? .emergency : .reserved
                                            if let onSelectForBooking = onSelectForBooking {
                                                onSelectForBooking(h, trim)
                                            } else if isPresentedAsSheet {
                                                dismiss()
                                                store.openBooking(hospital: h, trim: trim)
                                            } else {
                                                store.openBooking(hospital: h, trim: trim)
                                            }
                                        }
                                    )
                                }
                            }
                            .padding(14)
                        }
                        .background(BaldongTheme.background)
                    }
                } else {
                    // ✅ Android 동일: 한국어 Google 타일 Leaflet 186개 병원 지도!
                    ZStack(alignment: .bottom) {
                        BaldongLeafletMapView(
                            bookedHospitalName: focusedHospitalName,
                            homeLat: store.currentUserLat,
                            homeLng: store.currentUserLng,
                            homeAddress: store.locationStatusText,
                            centerLat: mapCenterLat,
                            centerLng: mapCenterLng,
                            zoomLevel: mapZoomLevel,
                            filterMode: .hospitalOnly,
                            showFilterBar: true
                        )
                        .ignoresSafeArea(edges: .bottom)

                        // 하단 빠른 컨트롤 바
                        HStack(spacing: 8) {
                            Button {
                                focusedHospitalName = nil
                                mapCenterLat = store.currentUserLat
                                mapCenterLng = store.currentUserLng
                                mapZoomLevel = 13
                            } label: {
                                Text("📍 내 주변 전체 보기")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 9)
                                    .background(BaldongTheme.textPrimary.opacity(0.9))
                                    .foregroundColor(.white)
                                    .cornerRadius(18)
                            }

                            if let first = filteredHospitals.first {
                                Button {
                                    let trim: ServiceTrim = first.is24Hour ? .emergency : .reserved
                                    if let onSelectForBooking = onSelectForBooking {
                                        onSelectForBooking(first, trim)
                                    } else if isPresentedAsSheet {
                                        dismiss()
                                        store.openBooking(hospital: first, trim: trim)
                                    } else {
                                        store.openBooking(hospital: first, trim: trim)
                                    }
                                } label: {
                                    Text("🚘 가장 가까운 병원 바로 예약")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 9)
                                        .background(BaldongTheme.accentSky)
                                        .foregroundColor(.white)
                                        .cornerRadius(18)
                                }
                            }
                        }
                        .padding(.bottom, 16)
                    }
                }
            }
            .navigationTitle("🏥 부산·양산 제휴 병원 (\(store.hospitals.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if isPresentedAsSheet {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("닫기") { dismiss() }
                    }
                }
            }
            .onAppear {
                mapCenterLat = store.currentUserLat
                mapCenterLng = store.currentUserLng
            }
            .sheet(item: $selectedHospital, onDismiss: {
                if let pending = pendingDetailBooking {
                    pendingDetailBooking = nil
                    if let onSelectForBooking = onSelectForBooking {
                        onSelectForBooking(pending.0, pending.1)
                    } else if isPresentedAsSheet {
                        dismiss()
                        store.openBooking(hospital: pending.0, trim: pending.1)
                    } else {
                        store.openBooking(hospital: pending.0, trim: pending.1)
                    }
                }
            }) { h in
                HospitalDetailSheet(hospital: h, distanceKm: distanceKm(to: h)) {
                    pendingDetailBooking = (h, h.is24Hour ? .emergency : .reserved)
                    selectedHospital = nil
                }
            }
        }
    }

    private func primaryFilterChip(key: String, label: String, activeColor: Color) -> some View {
        let isSelected = (primaryFilter == key)
        return Button {
            primaryFilter = key
            subRegionFilter = "전체"
            focusedHospitalName = nil
            if key == "양산" {
                mapCenterLat = 35.3350
                mapCenterLng = 129.0372
                mapZoomLevel = 12
            } else if key == "부산" || key == "전체" {
                mapCenterLat = store.currentUserLat
                mapCenterLng = store.currentUserLng
                mapZoomLevel = 12
            }
        } label: {
            Text(label)
                .font(.caption.bold())
                .padding(.horizontal, 11)
                .padding(.vertical, 7)
                .background(isSelected ? activeColor : BaldongTheme.surface)
                .foregroundColor(isSelected ? .white : BaldongTheme.textPrimary)
                .cornerRadius(14)
                .overlay(
                    RoundedRectangle(cornerRadius: 14)
                        .stroke(isSelected ? activeColor : BaldongTheme.border, lineWidth: 1)
                )
        }
    }
}

private struct HospitalListCard: View {
    let hospital: HospitalInfo
    let distanceKm: Double
    let onTapDetail: () -> Void
    let onShowOnMap: () -> Void
    let onBook: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 8) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(hospital.region)
                            .font(.system(size: 10, weight: .bold))
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(BaldongTheme.softSkyBg)
                            .foregroundColor(BaldongTheme.accentSkyDark)
                            .cornerRadius(6)

                        if distanceKm > 0 {
                            Text("📍 \(String(format: "%.1f", distanceKm))km")
                                .font(.system(size: 10, weight: .bold))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(BaldongTheme.softGreenBg)
                                .foregroundColor(BaldongTheme.accentGreenDark)
                                .cornerRadius(6)
                        }

                        if hospital.is24Hour {
                            Text("🚨 24시 응급")
                                .font(.system(size: 10, weight: .bold))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(BaldongTheme.softRedBg)
                                .foregroundColor(BaldongTheme.accentRed)
                                .cornerRadius(6)
                        }
                    }

                    Text(hospital.name)
                        .font(.system(size: 15, weight: .heavy))
                        .foregroundColor(BaldongTheme.textPrimary)
                }

                Spacer()

                if hospital.telURL != nil {
                    Button {
                        PhoneDialHelper.dial(hospital.phone)
                    } label: {
                        Image(systemName: "phone.fill")
                            .font(.subheadline)
                            .foregroundColor(.white)
                            .padding(9)
                            .background(BaldongTheme.accentGreen)
                            .clipShape(Circle())
                    }
                }
            }

            Text("📍 \(hospital.address)")
                .font(.caption)
                .foregroundColor(BaldongTheme.textBody)
                .lineLimit(2)

            if !hospital.businessHours.isEmpty {
                Text("🕒 \(hospital.businessHours)")
                    .font(.caption2)
                    .foregroundColor(BaldongTheme.textSecondary)
                    .lineLimit(1)
            }

            HStack(spacing: 6) {
                Button(action: onShowOnMap) {
                    Text("🗺️ 지도")
                        .font(.caption.bold())
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.softSkyBg)
                        .foregroundColor(BaldongTheme.accentSkyDark)
                        .cornerRadius(10)
                }

                Button(action: onTapDetail) {
                    Text("상세 정보")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.softSlateBg)
                        .foregroundColor(BaldongTheme.textPrimary)
                        .cornerRadius(10)
                }

                Button(action: onBook) {
                    Text("🚘 동행 예약")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(BaldongTheme.accentSky)
                        .foregroundColor(.white)
                        .cornerRadius(10)
                }
            }
        }
        .baldongCard()
    }
}

private struct HospitalDetailSheet: View {
    @Environment(\.dismiss) private var dismiss
    let hospital: HospitalInfo
    let distanceKm: Double
    let onBook: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 6) {
                            Text(hospital.region)
                                .font(.caption.bold())
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(BaldongTheme.softSkyBg)
                                .foregroundColor(BaldongTheme.accentSkyDark)
                                .cornerRadius(6)
                            if distanceKm > 0 {
                                Text("📍 내 위치에서 약 \(String(format: "%.1f", distanceKm))km")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(BaldongTheme.softGreenBg)
                                    .foregroundColor(BaldongTheme.accentGreenDark)
                                    .cornerRadius(6)
                            }
                            if hospital.is24Hour {
                                Text("🚨 24시간 응급")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(BaldongTheme.softRedBg)
                                    .foregroundColor(BaldongTheme.accentRed)
                                    .cornerRadius(6)
                            }
                        }

                        Text(hospital.name)
                            .font(.title3.bold())
                            .foregroundColor(BaldongTheme.textPrimary)

                        Text(hospital.address)
                            .font(.subheadline)
                            .foregroundColor(BaldongTheme.textBody)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .baldongCard()

                    // 병원 위치 한국어 지도 미리보기
                    BaldongLeafletMapView(
                        bookedHospitalName: hospital.name,
                        centerLat: hospital.lat,
                        centerLng: hospital.lng,
                        zoomLevel: 15,
                        filterMode: .hospitalOnly,
                        showFilterBar: false
                    )
                    .frame(height: 200)
                    .cornerRadius(14)
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.warmBrown, lineWidth: 1))

                    VStack(alignment: .leading, spacing: 8) {
                        detailRow("📞 전화번호", hospital.phone.isEmpty ? "정보 없음" : hospital.phone)
                        detailRow("🕒 진료시간", hospital.businessHours.isEmpty ? "병원 문의" : hospital.businessHours)
                        detailRow("🅿️ 주차 안내", hospital.parkingInfo.isEmpty ? "방문 전 확인" : hospital.parkingInfo)
                        if !hospital.departments.isEmpty {
                            detailRow("🩺 진료 과목", hospital.departments.joined(separator: ", "))
                        }
                        if !hospital.targetSpecies.isEmpty {
                            detailRow("🐾 진료 대상", hospital.targetSpecies.joined(separator: ", "))
                        }
                    }
                    .baldongCard()

                    HStack(spacing: 10) {
                        if hospital.telURL != nil {
                            Button {
                                PhoneDialHelper.dial(hospital.phone)
                            } label: {
                                Text("📞 전화 걸기")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 13)
                                    .background(BaldongTheme.accentGreen)
                                    .foregroundColor(.white)
                                    .cornerRadius(12)
                            }
                        }

                        Button {
                            let coord = CLLocationCoordinate2D(latitude: hospital.lat, longitude: hospital.lng)
                            let placemark = MKPlacemark(coordinate: coord)
                            let item = MKMapItem(placemark: placemark)
                            item.name = hospital.name
                            item.openInMaps()
                        } label: {
                            Text("🗺️ 길찾기")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 13)
                                .background(BaldongTheme.softSlateBg)
                                .foregroundColor(BaldongTheme.textPrimary)
                                .cornerRadius(12)
                        }
                    }

                    Button(action: onBook) {
                        Text("🚘 이 병원으로 발자국동행 예약하기")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 15)
                            .background(BaldongTheme.accentSky)
                            .foregroundColor(.white)
                            .cornerRadius(14)
                    }
                }
                .padding(16)
            }
            .background(BaldongTheme.background.ignoresSafeArea())
            .navigationTitle("병원 상세 정보")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }

    private func detailRow(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption.bold())
                .foregroundColor(BaldongTheme.textSecondary)
            Text(value)
                .font(.subheadline)
                .foregroundColor(BaldongTheme.textPrimary)
        }
    }
}

// MARK: - 동물병원 리스트 체크 선택 시트 (Android 내 반려동물 & 예약 병원 체크 선택 100% 동일)
struct HospitalPickerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let hospitals: [HospitalInfo]
    let selectedHospitalName: String
    let onSelect: (HospitalInfo) -> Void

    @State private var searchText: String = ""
    @State private var selectedDistrict: String = "전체"
    @State private var only24Hours: Bool = false

    private var districts: [String] {
        ["전체"] + Array(Set(hospitals.map { $0.region })).sorted()
    }

    private var filtered: [HospitalInfo] {
        hospitals.filter { h in
            let matchDist = selectedDistrict == "전체" || h.region == selectedDistrict
            let match24 = !only24Hours || h.is24Hour
            let q = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
            let matchQ = q.isEmpty ||
                h.name.localizedCaseInsensitiveContains(q) ||
                h.address.localizedCaseInsensitiveContains(q) ||
                h.region.localizedCaseInsensitiveContains(q)
            return matchDist && match24 && matchQ
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                VStack(spacing: 8) {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .foregroundColor(BaldongTheme.textSecondary)
                        TextField("병원명, 구/군, 주소로 검색...", text: $searchText)
                            .font(.subheadline)
                            .textInputAutocapitalization(.never)
                            .disableAutocorrection(true)
                        if !searchText.isEmpty {
                            Button { searchText = "" } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .foregroundColor(BaldongTheme.textSecondary)
                            }
                        }
                    }
                    .padding(10)
                    .background(BaldongTheme.surface)
                    .cornerRadius(10)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.warmBrown, lineWidth: 1))

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            Button {
                                only24Hours.toggle()
                            } label: {
                                Text("🚨 24시")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(only24Hours ? BaldongTheme.accentRed : BaldongTheme.surface)
                                    .foregroundColor(only24Hours ? .white : BaldongTheme.accentRed)
                                    .cornerRadius(14)
                                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.accentRed.opacity(0.6), lineWidth: 1))
                            }

                            ForEach(districts, id: \.self) { dist in
                                let isSelected = selectedDistrict == dist
                                Button {
                                    selectedDistrict = dist
                                } label: {
                                    Text(dist)
                                        .font(.caption.bold())
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(isSelected ? BaldongTheme.accentSky : BaldongTheme.surface)
                                        .foregroundColor(isSelected ? .white : BaldongTheme.textPrimary)
                                        .cornerRadius(14)
                                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(isSelected ? BaldongTheme.accentSky : BaldongTheme.border, lineWidth: 1))
                                }
                            }
                        }
                    }
                }
                .padding(12)
                .background(BaldongTheme.background)

                Divider()

                List(filtered) { h in
                    let isChecked = !selectedHospitalName.isEmpty &&
                        (h.name == selectedHospitalName || selectedHospitalName.contains(h.name))
                    Button {
                        onSelect(h)
                        dismiss()
                    } label: {
                        HStack(spacing: 12) {
                            Image(systemName: isChecked ? "checkmark.circle.fill" : "circle")
                                .font(.title3)
                                .foregroundColor(isChecked ? BaldongTheme.accentSky : BaldongTheme.border)

                            VStack(alignment: .leading, spacing: 3) {
                                HStack(spacing: 6) {
                                    Text(h.name)
                                        .font(.subheadline.bold())
                                        .foregroundColor(BaldongTheme.textPrimary)
                                    if h.is24Hour {
                                        Text("24시")
                                            .font(.system(size: 10, weight: .bold))
                                            .padding(.horizontal, 5)
                                            .padding(.vertical, 2)
                                            .background(BaldongTheme.softRedBg)
                                            .foregroundColor(BaldongTheme.accentRed)
                                            .cornerRadius(4)
                                    }
                                }
                                Text("\(h.region) · \(h.address)")
                                    .font(.caption)
                                    .foregroundColor(BaldongTheme.textSecondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                        }
                        .padding(.vertical, 4)
                    }
                }
                .listStyle(.plain)
            }
            .navigationTitle("🏥 동물병원 선택 (\(filtered.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

// MARK: - 카카오 도로명 주소 검색 시트 (WKWebView + 직접 입력 폴백)
struct KakaoAddressSearchSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onSelect: (String, String) -> Void

    @State private var mode: Int = 0 // 0: 카카오 우편번호 검색, 1: 직접 입력
    @State private var manualRoad: String = "부산광역시 "
    @State private var manualZip: String = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("입력 방식", selection: $mode) {
                    Text("🔍 카카오 도로명 검색").tag(0)
                    Text("✍️ 직접 입력").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(12)
                .background(BaldongTheme.background)

                if mode == 0 {
                    KakaoPostcodeWebView { zip, road in
                        onSelect(zip, road)
                        dismiss()
                    }
                } else {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 14) {
                            Text("부산·양산 픽업 도로명 주소를 직접 입력해 주세요.")
                                .font(.caption)
                                .foregroundColor(BaldongTheme.textSecondary)

                            VStack(alignment: .leading, spacing: 6) {
                                Text("도로명 주소")
                                    .font(.caption.bold())
                                    .foregroundColor(BaldongTheme.textPrimary)
                                TextField("예: 부산광역시 해운대구 센텀중앙로 78", text: $manualRoad)
                                    .textFieldStyle(.roundedBorder)
                            }

                            VStack(alignment: .leading, spacing: 6) {
                                Text("우편번호 (선택)")
                                    .font(.caption.bold())
                                    .foregroundColor(BaldongTheme.textPrimary)
                                TextField("예: 48058", text: $manualZip)
                                    .keyboardType(.numberPad)
                                    .textFieldStyle(.roundedBorder)
                            }

                            Button {
                                let clean = manualRoad.trimmingCharacters(in: .whitespacesAndNewlines)
                                guard !clean.isEmpty else { return }
                                onSelect(manualZip, clean)
                                dismiss()
                            } label: {
                                Text("이 주소로 적용하기")
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(BaldongTheme.accentSky)
                                    .foregroundColor(.white)
                                    .cornerRadius(12)
                            }
                        }
                        .padding(16)
                    }
                    .scrollDismissesKeyboard(.interactively)
                    .baldongKeyboardDoneToolbar()
                    .background(BaldongTheme.background.ignoresSafeArea())
                }
            }
            .navigationTitle("📍 도로명 주소 검색")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
        }
    }
}

private struct KakaoPostcodeWebView: UIViewRepresentable {
    let onAddressSelected: (String, String) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onAddressSelected: onAddressSelected)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.userContentController.add(context.coordinator, name: "baldongAddress")
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.backgroundColor = .white

        let html = """
        <!DOCTYPE html>
        <html lang="ko">
        <head>
        <meta charset="utf-8"/>
        <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no"/>
        <style>html,body,#wrap{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:#ffffff;}</style>
        </head>
        <body>
        <div id="wrap"></div>
        <script src="https://t1.kakaocdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js"></script>
        <script>
        window.onload = function() {
            var PostcodeCtor = (window.kakao && window.kakao.Postcode)
                ? window.kakao.Postcode
                : ((window.daum && window.daum.Postcode) ? window.daum.Postcode : null);
            if (!PostcodeCtor) {
                document.getElementById('wrap').innerHTML = '<div style="padding:24px;font-family:sans-serif;color:#475569;text-align:center;">네트워크 연결을 확인하거나 상단의 [직접 입력] 탭을 이용해 주세요.</div>';
                return;
            }
            new PostcodeCtor({
                oncomplete: function(data) {
                    var road = data.roadAddress || data.jibunAddress || '';
                    var bname = data.buildingName ? ' (' + data.buildingName + ')' : '';
                    window.webkit.messageHandlers.baldongAddress.postMessage({
                        zip: data.zonecode || '',
                        road: road + bname
                    });
                },
                width: '100%',
                height: '100%'
            }).embed(document.getElementById('wrap'));
        };
        </script>
        </body>
        </html>
        """
        webView.loadHTMLString(html, baseURL: URL(string: "https://postcode.map.kakao.com/"))
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.configuration.userContentController.removeScriptMessageHandler(forName: "baldongAddress")
    }

    final class Coordinator: NSObject, WKScriptMessageHandler {
        let onAddressSelected: (String, String) -> Void

        init(onAddressSelected: @escaping (String, String) -> Void) {
            self.onAddressSelected = onAddressSelected
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            guard message.name == "baldongAddress",
                  let dict = message.body as? [String: Any] else { return }
            let zip = (dict["zip"] as? String) ?? ""
            let road = (dict["road"] as? String) ?? ""
            if !road.isEmpty {
                DispatchQueue.main.async {
                    self.onAddressSelected(zip, road)
                }
            }
        }
    }
}
