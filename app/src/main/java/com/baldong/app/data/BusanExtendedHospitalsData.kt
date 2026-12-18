package com.baldong.app.data

import com.baldong.app.data.model.HospitalInfo

/**
 * 🏥 부산광역시 전역 주차가능 동물병원 2차 확장 데이터 (총 72곳)
 * - 동구(+2), 서구(+3), 영도구(+2), 부산진구(+12), 연제구(+7), 북구(+8),
 *   동래구(+10), 남구(+6), 수영구(+8), 금정구(+6), 강서구(+2), 사상구(+2), 사하구(+4)
 * - 기존 114곳(부산 97 + 양산 17)과 100% 중복 배제 · 합계 186곳 (부산 169 + 양산 17)
 * - 지번주소 · 주차안내 · 진료과목 · 결제(동백전/간편페이) · BookingScheduleValidator 표준 영업시간 포맷 적용
 */
object BusanExtendedHospitalsData {

    val hospitals: List<HospitalInfo> = listOf(
        // ==========================================
        // 1. 부산 동구 (+2곳)
        // ==========================================
        HospitalInfo(
            name = "성경완동물병원",
            region = "부산 동구",
            type = "평일 20시 야간진료 / 원도심 대표",
            address = "부산 동구 초량동 1145-9 신화하니엘 더시티 1동 103호",
            phone = "051-465-7582",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "치과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 790+ 원도심 대표 동물병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 20:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 14:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (신화하니엘 더시티 건물 주차장 이용)"
        ),
        HospitalInfo(
            name = "구구동물병원",
            region = "부산 동구",
            type = "일반/종합 진료",
            address = "부산 동구 범일동 110-8 코드코 빌딩 2층",
            phone = "051-638-9977",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 160+ 좌천·범일동 지역 주치의",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 18:50 (휴게 12:00 - 13:00)\n⏰ 토: 10:00 - 14:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (건물 내 주차장 이용)"
        ),

        // ==========================================
        // 2. 부산 서구 (+3곳)
        // ==========================================
        HospitalInfo(
            name = "만박동물병원",
            region = "부산 서구",
            type = "평일 야간 / 일·공휴일 진료",
            address = "부산 서구 토성동1가 8-25 1층",
            phone = "051-254-7744 / 051-241-7975",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "📅 남포동·자갈치역 인접(서구·중구 접경) · 일요일·공휴일 정상 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:00 - 20:00 (휴게 13:00 - 14:00)\n⏰ 토,일: 09:30 - 18:00 (공휴일 정상 진료)",
            parkingInfo = "🚗 주차 가능 (병원 바로 옆 의령주차장 유료 기계식주차장 이용 가능)"
        ),
        HospitalInfo(
            name = "대호동물병원",
            region = "부산 서구",
            type = "일반/종합 진료",
            address = "부산 서구 토성동5가 34-3 해오름상가 1층",
            phone = "051-256-1188",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 130+ 자갈치·토성역 지역 장수 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (해오름상가 주차장 이용)"
        ),
        HospitalInfo(
            name = "베이시티 동물병원",
            region = "부산 서구",
            type = "일반/종합 진료",
            address = "부산 서구 암남동 775 송도힐스테이트이진베이시티 상가 B동 2층 210호",
            phone = "051-710-0719",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 70+ 송도 대단지 신축 상가 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 16:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (송도힐스테이트이진베이시티 대형 상가 주차장)"
        ),

        // ==========================================
        // 3. 부산 영도구 (+2곳)
        // ==========================================
        HospitalInfo(
            name = "영도동물병원",
            region = "부산 영도구",
            type = "일반/종합 진료",
            address = "부산 영도구 영선동1가 20-4",
            phone = "051-415-2566",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "치과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 490+ 영도구 대표 종합 동물병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:30 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 14:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "천동물병원",
            region = "부산 영도구",
            type = "일반/종합 진료",
            address = "부산 영도구 청학동 62-60 한라청학아파트 2층",
            phone = "051-414-7588",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 청학동 지역 아파트 상가 주치의 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 18:00 (휴게 12:30 - 14:00)\n⏰ 토: 10:00 - 15:30 (휴게 12:30 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (한라청학아파트 상가 주차장)"
        ),

        // ==========================================
        // 4. 부산 부산진구 (+12곳)
        // ==========================================
        HospitalInfo(
            name = "24시 온동물의료센터",
            region = "부산 부산진구",
            type = "24시 응급 / CT·MRI 2차 협진",
            address = "부산 부산진구 전포동 876-7",
            phone = "051-819-6061",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "영상의학과(CT/MRI)", "정형외과", "응급의학과"),
            additionalServices = listOf(
                "🔬 1~3층 대형 2차급 협진 (CT·MRI · 예약 우선 · 09~10시 입원처치 시간 응급만 가능)",
                "💳 결제: 제로페이 · 카드 지원 (동백전 캐시백 여부 확인 권장)"
            ),
            businessHours = "⏰ 매일 00:00 - 24:00 (24시간 연중무휴 응급 진료)",
            parkingInfo = "🚗 전용 주차장 완비 (주차 편의성 우수)"
        ),
        HospitalInfo(
            name = "스타동물병원",
            region = "부산 부산진구",
            type = "외과/종합 진료",
            address = "부산 부산진구 전포동 362-3 유성해네스타워 B1층 104호",
            phone = "051-819-7588",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("외과", "정형외과(슬개골)", "내과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 500+ 슬개골·중성화 수술 호평",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:30 (휴게 13:00 - 14:00 / 마감 18:00)\n⏰ 토: 09:30 - 14:00 (마감 13:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (유성해네스타워 건물 주차장)"
        ),
        HospitalInfo(
            name = "서면Q 외과 동물병원",
            region = "부산 부산진구",
            type = "외과 특화 진료",
            address = "부산 부산진구 전포동 667-16 이오스프라자 201호",
            phone = "051-818-5975",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("외과", "정형외과", "내과", "영상의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 120+ 정형·일반외과 특화",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 15:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (이오스프라자 상가 주차장)"
        ),
        HospitalInfo(
            name = "미소동물치과병원",
            region = "부산 부산진구",
            type = "치과 전문 특화",
            address = "부산 부산진구 부전동 505-6 한솔폴라리스 2층 201호",
            phone = "051-894-5433",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("치과 전문", "구강외과", "스케일링", "치주치료"),
            additionalServices = listOf(
                "🦷 부산 대표 반려동물 치과 특화 전문 병원 (네이버 예약 지원)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 18:00 (휴게 14:00 - 15:00)\n⏰ 토: 10:00 - 14:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (한솔폴라리스 주차장)"
        ),
        HospitalInfo(
            name = "올케어 동물의료센터",
            region = "부산 부산진구",
            type = "메디컬 / 고양이 분리",
            address = "부산 부산진구 양정동 511-2 1층",
            phone = "051-714-0011",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "심장내과", "외과", "치과"),
            additionalServices = listOf(
                "🐱 고양이 전용 대기실·진료실·입원실 분리 (서울 2차병원 출신)",
                "⭐ 네이버 방문자 리뷰 200+ 노령·심장·치과 전발치 특화",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:30 (휴게 13:00 - 14:00 / 마감 19:10)\n⏰ 토: 10:00 - 17:00 (휴게 13:00 - 14:00 / 마감 16:40)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "하이동물병원",
            region = "부산 부산진구",
            type = "일요일 진료 / 전용주차",
            address = "부산 부산진구 양정동 401-12 1~2층",
            phone = "051-852-7570",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "📅 양정동 일요일 정상 진료 병원 (수·목 정기휴무)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,금,토,일: 10:00 - 19:00 (휴게 13:00 - 14:00)\n🚫 수,목요일 정기휴무",
            parkingInfo = "🚗 무료 전용 주차장('하이주차장') 완비"
        ),
        HospitalInfo(
            name = "부산종합동물병원",
            region = "부산 부산진구",
            type = "24시 응급 / 특수동물",
            address = "부산 부산진구 양정동 519-16 오성빌딩 2층",
            phone = "051-817-4626",
            targetSpecies = listOf("개", "고양이", "특수동물"),
            departments = listOf("24시 응급", "내과", "외과", "특수동물 진료"),
            additionalServices = listOf(
                "🦜 1991년 개원 24시 응급 및 특수동물 진료 가능",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 매일 00:00 - 24:00 (24시간 연중무휴 응급 진료)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "정원동물병원",
            region = "부산 부산진구",
            type = "평일 20시 야간 / 고양이 분리",
            address = "부산 부산진구 연지동 31-26 2층",
            phone = "051-934-7575",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과(노령질환)", "피부과", "치과", "예방의학과"),
            additionalServices = listOf(
                "🐱 고양이 전용 진료실 분리 · 네이버 리뷰 230+",
                "💳 결제: 네이버 간편결제 · 카카오페이 · 카드 지원"
            ),
            businessHours = "⏰ 월~금: 10:00 - 20:00 (휴게 13:00 - 14:00 / 마감 19:30)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00 / 마감 17:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (건물 뒤 주차장 및 옆 이디야 지하주차장)"
        ),
        HospitalInfo(
            name = "풍경동물병원",
            region = "부산 부산진구",
            type = "평일 20:30 야간 / 일요일 진료",
            address = "부산 부산진구 초읍동 203-17",
            phone = "051-818-1101",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🌙 초읍동 평일 야간(20:30) 및 일요일 정상 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:30 - 20:30 (휴게 13:00 - 14:00)\n⏰ 토,일: 10:30 - 16:00 (휴게 13:00 - 14:00)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "더원동물의료센터",
            region = "부산 부산진구",
            type = "메디컬 / 수술 진료",
            address = "부산 부산진구 초읍동 263-36",
            phone = "051-808-5550",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과(수술)", "피부과", "예방의학과"),
            additionalServices = listOf(
                "🏥 초읍동 대로변 1층 접근성 우수",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:30 (휴게 13:00 - 14:00 / 마감 18:00)\n⏰ 토: 09:30 - 15:00 (휴게 13:00 - 14:00 / 마감 14:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "위드동물병원",
            region = "부산 부산진구",
            type = "일반/종합 진료",
            address = "부산 부산진구 당감동 351",
            phone = "051-891-7597",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 2008년 개원 당감동 단골 주치의 (토요일 18시 운영)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~토: 09:30 - 18:00 (휴게 12:30 - 13:30 / 마감 17:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "리치동물병원",
            region = "부산 부산진구",
            type = "일반/종합 진료",
            address = "부산 부산진구 당감동 738-3 아시아드빌딩상가 204호",
            phone = "051-892-0280",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 당감동 주간 일반 진료 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:00 (휴게 12:30 - 13:30 / 마감 17:30)\n⏰ 토: 09:30 - 13:00 (마감 12:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (아시아드빌딩상가 주차장)"
        ),

        // ==========================================
        // 5. 부산 연제구 (+7곳)
        // ==========================================
        HospitalInfo(
            name = "부산동물메디컬센터",
            region = "부산 연제구",
            type = "24시 응급 / 2차 대형센터",
            address = "부산 연제구 거제동 2-7",
            phone = "051-868-7591",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("24시 응급", "내과", "외과", "영상의학과(CT/MRI)", "중환자실"),
            additionalServices = listOf(
                "🔬 부산 대표 2차 24시 의료센터 (CT·MRI · 중환자실 집중케어·수혈)",
                "💳 결제: 카드 지원 (대형 2차센터 동백전 캐시백 여부 확인 필요)"
            ),
            businessHours = "⏰ 매일 00:00 - 24:00 (24시간 연중무휴 응급 진료)",
            parkingInfo = "🚗 무료 전용 주차장 완비 (병원 우측 입구 건물 뒤편)"
        ),
        HospitalInfo(
            name = "뉴로동물의료센터24시",
            region = "부산 연제구",
            type = "24시 응급 / 신경·종양 2차",
            address = "부산 연제구 연산동 702-10 진도사옥 2~3층",
            phone = "051-711-8253",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("신경과", "외과", "내과", "영상의학과(CT/MRI)", "재활센터", "종양암센터"),
            additionalServices = listOf(
                "🔬 부산 대표 신경·외과·종양(1층 뉴로동물암센터) 2차 24시 센터",
                "💳 결제: 카드 지원 (대형센터 동백전 캐시백 여부 확인 필요)"
            ),
            businessHours = "⏰ 매일 00:00 - 24:00 (365일 24시간 연중무휴 응급 진료)",
            parkingInfo = "🚗 주차 지원 (진도빌딩 뒤편 주차장 또는 인근 현대민영주차장 주차권 지원)"
        ),
        HospitalInfo(
            name = "온천천동물병원",
            region = "부산 연제구",
            type = "수요일 20시 야간 / 고양이 분리",
            address = "부산 연제구 거제동 1466-24",
            phone = "051-868-7579",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "고양이 전문", "예방의학과"),
            additionalServices = listOf(
                "🐱 고양이 전용 대기실·진료실·입원실 분리 (서울 2차병원 원장 출신)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,목,금: 09:30 - 18:30 (휴게 13:00 - 14:00)\n⏰ 수: 09:30 - 20:00 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 17:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "피정현 동물병원",
            region = "부산 연제구",
            type = "수요일 21시 야간 / 협진",
            address = "부산 연제구 연산동 581-4 월드빌스포츠센터 1층",
            phone = "051-864-7582",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과(심장·내분비)", "고양이 비뇨기", "외과(관절)", "치과"),
            additionalServices = listOf(
                "🩺 서울 2차병원 출신 남매 수의사 협진 · 수요일 21시 야간 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,목,금: 10:00 - 19:00 (휴게 12:00 - 13:00)\n⏰ 수: 10:00 - 21:00 (휴게 12:00 - 13:00)\n⏰ 토: 10:00 - 17:00 (휴게 12:00 - 13:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (월드빌스포츠센터 건물 지하주차장)"
        ),
        HospitalInfo(
            name = "진석범동물병원",
            region = "부산 연제구",
            type = "피부·내과 / 건강검진",
            address = "부산 연제구 연산동 417-20",
            phone = "051-997-8275",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("피부과", "이비인후과", "내과(심혈관·내분비)", "건강검진"),
            additionalServices = listOf(
                "🩺 피부·귀질환 및 심혈관·소화기 정밀 내과 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 10:00 - 17:00 (휴게 13:00 - 14:00 / 마감 16:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "이룸동물병원",
            region = "부산 연제구",
            type = "일반/종합 진료",
            address = "부산 연제구 연산동 1948-7",
            phone = "051-868-0075",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "📅 물만골역 인근 · 대체공휴일 정상 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 17:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "MS동물병원",
            region = "부산 연제구",
            type = "내과·피부·치과",
            address = "부산 연제구 연산동 306-28 1층",
            phone = "051-868-6631",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과(호흡기·노령견)", "피부과", "외과", "치과"),
            additionalServices = listOf(
                "🦷 호흡기·노령견 내과 및 스케일링 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,목,금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 수: 13:00 - 19:00 (점심시간 없음 / 마감 18:30)\n⏰ 토: 10:00 - 17:00 (휴게 13:00 - 14:00 / 마감 16:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),

        // ==========================================
        // 6. 부산 북구 (+8곳)
        // ==========================================
        HospitalInfo(
            name = "허그동물의료센터",
            region = "부산 북구",
            type = "연중무휴 / 야간 20시 / 고양이 분리",
            address = "부산 북구 화명동 190-2 대진빌딩 1층",
            phone = "051-714-5251",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("외과(골절·슬개골)", "내과(심장·노령)", "치과", "예방의학과"),
            additionalServices = listOf(
                "🐱 강아지·고양이 전용 대기·처치·입원실 완전 분리",
                "📅 명절 당일 외 365일 연중무휴(일·공휴일 정상 진료)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 20:00 (휴게 13:00 - 14:00 / 마감 19:00)\n⏰ 토,일: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:00)",
            parkingInfo = "🚗 무료 주차 가능 (건물 지하주차장 10대 + 건물 옆 전용 1대)"
        ),
        HospitalInfo(
            name = "토브동물병원",
            region = "부산 북구",
            type = "피부·치과 / 고양이 분리",
            address = "부산 북구 화명동 2275-2 대성빌딩 101호",
            phone = "051-361-9975",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("피부과", "귀질환·알레르기", "내과", "치과"),
            additionalServices = listOf(
                "🐱 고양이 전용 대기실·진료실·입원실 구비 (화명역 인근)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 10:00 - 16:00 (휴게 13:00 - 14:00 / 마감 15:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (바로 옆 메트로프라자 지하주차장)"
        ),
        HospitalInfo(
            name = "원 동물병원",
            region = "부산 북구",
            type = "수요일 20:30 야간진료",
            address = "부산 북구 화명동 2277-4 삼한골든뷰 2층 202·203호",
            phone = "051-333-7584",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🌙 매주 수요일 20:30 야간 연장 진료 운영",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,목,금: 09:30 - 19:00 (휴게 12:30 - 13:30)\n⏰ 수: 13:30 - 20:30 (점심시간 없음)\n⏰ 토: 09:30 - 16:00 (휴게 12:30 - 13:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (삼한골든뷰 주차장)"
        ),
        HospitalInfo(
            name = "화명 행복한동물병원",
            region = "부산 북구",
            type = "노령질환·치과·종양수술",
            address = "부산 북구 화명동 1528-5 화명빌딩 202호",
            phone = "051-363-7593",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과(신장·심장·당뇨)", "치과", "외과(종양·결석)"),
            additionalServices = listOf(
                "🐱 고양이 전용 공간 구비 · 노령성 만성질환 특화",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 18:00 (휴게 12:30 - 14:00)\n⏰ 토: 10:00 - 15:00 (휴게 12:30 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (건물 뒤 주차장 및 주차타워)"
        ),
        HospitalInfo(
            name = "차동물병원",
            region = "부산 북구",
            type = "일반/종합 진료",
            address = "부산 북구 화명동 1469-4",
            phone = "051-331-7582",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🚇 화명역 2번 출구 앞 접근성 우수",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:30 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 16:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (인근 한마음메디컬센터 주차타워 이용)"
        ),
        HospitalInfo(
            name = "카이저동물치과병원",
            region = "부산 북구",
            type = "치과·관절 특화",
            address = "부산 북구 화명동 898-19 1층",
            phone = "051-361-7582",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("치과 특화", "정형외과(슬개골·관절)", "내과"),
            additionalServices = listOf(
                "🦷 정밀 구강검진·치주질환·스케일링 및 관절 진료 특화",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 12:30 - 14:00 / 마감 18:30)\n⏰ 토: 09:30 - 16:00 (휴게 12:30 - 14:00 / 마감 15:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "베이직 동물병원",
            region = "부산 북구",
            type = "일반/종합 진료",
            address = "부산 북구 만덕동 918-13 2층",
            phone = "051-342-5999",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 만덕동 대표 주차 가능 주간 진료 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00\n⏰ 토: 10:00 - 17:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "더힐동물병원",
            region = "부산 북구",
            type = "일반/종합 진료",
            address = "부산 북구 덕천동 373-1 삼정그린코아아파트 3동 105호",
            phone = "051-341-3344",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🚇 남산정역 4번 출구 인근 (수요일 진료 여부 사전 문의 권장)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,목,금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:40)\n⏰ 토: 10:00 - 16:00 (휴게 13:00 - 14:00 / 마감 15:40)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (삼정그린코아 단지 상가 주차장)"
        ),

        // ==========================================
        // 7. 부산 동래구 (+10곳)
        // ==========================================
        HospitalInfo(
            name = "사직동물의료센터",
            region = "부산 동래구",
            type = "21시 야간 / 일요일 진료",
            address = "부산 동래구 온천동 1250-8 지영아이니드빌 2층",
            phone = "051-505-7578",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("외과", "정형외과(슬개골·고관절)", "영상의학과", "내과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 860+ 연중무휴·월~목 21시 야간·일요일 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~목: 09:30 - 21:00 (휴게 12:00 - 13:00)\n⏰ 금,토: 09:30 - 19:00 (휴게 12:00 - 13:00)\n⏰ 일: 10:00 - 15:00 (휴게 12:00 - 13:00)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "스카이동물병원",
            region = "부산 동래구",
            type = "일반/종합 진료",
            address = "부산 동래구 온천동 1440-1 1층",
            phone = "051-506-8875",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "🏥 2014년 개원 동래역 인근 장수 인기 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:30 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "온마음동물병원",
            region = "부산 동래구",
            type = "평일 20시 야간 / 공휴일 진료",
            address = "부산 동래구 온천동 180-14 온천장역삼정그린코아더시티 상가동 109~110호",
            phone = "051-552-6800",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "고양이 진료", "예방의학과"),
            additionalServices = listOf(
                "🐱 온천장역 인근 고양이 진료 호평 · 평일 20시 야간·공휴일 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 20:00 (휴게 12:30 - 13:30 / 마감 19:30)\n⏰ 토: 10:00 - 17:00 (휴게 12:30 - 13:30 / 마감 16:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (삼정그린코아더시티 상가 주차장)"
        ),
        HospitalInfo(
            name = "린동물병원",
            region = "부산 동래구",
            type = "일반/종합 진료",
            address = "부산 동래구 온천동 777-49 2층",
            phone = "051-514-2470",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "🩺 명륜역 인근 부부 수의사 친절 상담 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 15:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "귀나은 귀전문 동물의료센터",
            region = "부산 동래구",
            type = "이비인후과(귀질환) 전문",
            address = "부산 동래구 사직동 100-2 2층",
            phone = "051-506-8492",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("이비인후과(외이염·귓병 전문)", "피부과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 200+ 만성 외이염·귓병 특화 전문 센터",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 화~금: 10:00 - 18:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 15:00 (휴게 13:00 - 14:00)\n🚫 일,월요일 정기휴무",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "사직삼보동물병원",
            region = "부산 동래구",
            type = "21시 야간 / 일요일 진료",
            address = "부산 동래구 사직동 28-15",
            phone = "051-504-1813",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🌙 1992년 개원 사직동 21시 야간 및 일요일 정상 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~토: 09:40 - 21:00 (휴게 12:30 - 13:30)\n⏰ 일: 12:00 - 17:00",
            parkingInfo = "🚗 주차 가능 (인근 국민시장 내 국민가든 앞 유료 공영주차장)"
        ),
        HospitalInfo(
            name = "노블동물병원",
            region = "부산 동래구",
            type = "일반/종합 진료",
            address = "부산 동래구 사직동 64-24 1층",
            phone = "051-982-2580",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🩺 대학병원·2차병원 출신 의료진 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,목,금,토: 09:30 - 19:00 (휴게 12:30 - 14:00)\n⏰ 수: 13:00 - 19:00 (점심시간 없음)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "자연동물병원",
            region = "부산 동래구",
            type = "일반/종합 진료",
            address = "부산 동래구 사직동 42-1",
            phone = "051-506-7975",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 사직동 지역 단골 주간 진료 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:30 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 13:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "뉴욕동물병원",
            region = "부산 동래구",
            type = "일반/종합 진료",
            address = "부산 동래구 수안동 4-17 1층",
            phone = "051-555-2119",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 350+ 수안동 대표 인기 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 화~목: 09:00 - 18:00 (휴게 12:00 - 13:30)\n⏰ 금: 09:00 - 18:00 (휴게 12:00 - 14:30)\n⏰ 토: 09:00 - 13:00\n🚫 일,월요일 정기휴무",
            parkingInfo = "🚗 무료 주차 가능 (인근 '수안세차장' 주차장 이용)"
        ),
        HospitalInfo(
            name = "유성준동물병원",
            region = "부산 동래구",
            type = "심장·노령·조류 특수동물",
            address = "부산 동래구 수안동 568 호원메디컬빌딩 1층",
            phone = "051-555-4813",
            targetSpecies = listOf("개", "고양이", "조류"),
            departments = listOf("심장내과", "내분비내과", "노령동물 치과", "조류(특수동물)"),
            additionalServices = listOf(
                "🦜 수안역 대표 심장·내분비·노령 치과 및 조류(특수동물) 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 09:00 - 13:30 (마감 13:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (병원 뒤편 및 동래농협 맞은편 '기장주차장')"
        ),

        // ==========================================
        // 8. 부산 남구 (+6곳)
        // ==========================================
        HospitalInfo(
            name = "부산다솜동물메디컬센터 본원",
            region = "부산 남구",
            type = "24시 응급 / 강아지 2차 본원",
            address = "부산 남구 문현동 403-7",
            phone = "051-632-7580",
            targetSpecies = listOf("개"),
            departments = listOf("24시 응급", "영상의학과(CT/MRI)", "심장내과", "내과", "정형외과", "치과"),
            additionalServices = listOf(
                "🔬 부산·경남 최상위 2차 본원 (강아지 전문 · 평일 22시 야간 + 심야 24시 응급)",
                "💳 결제: 카드 지원 (대형센터 동백전 캐시백 여부 확인 필요)"
            ),
            businessHours = "⏰ 매일 00:00 - 24:00 (24시간 연중무휴 응급 / 일반 월~금 09:30-22:00, 주말 09:30-18:00)",
            parkingInfo = "🚗 전용 주차장 완비"
        ),
        HospitalInfo(
            name = "부산다솜고양이메디컬센터 본원",
            region = "부산 남구",
            type = "고양이 전용 / 24시 응급 연계",
            address = "부산 남구 문현동 403-7",
            phone = "051-636-7582",
            targetSpecies = listOf("고양이"),
            departments = listOf("고양이 심장·신장내과", "고양이 치과", "고양이 외과", "영상의학과(CT/MRI)"),
            additionalServices = listOf(
                "🐱 네이버 리뷰 1,900+ 부산 최다급 고양이 전용 단독 메디컬센터",
                "💳 결제: 카드 지원 (대형센터 동백전 캐시백 여부 확인 필요)"
            ),
            businessHours = "⏰ 월~목: 09:30 - 22:00 (휴게 13:00 - 14:00)\n⏰ 금: 09:30 - 22:00 (휴게 13:00 - 14:30)\n⏰ 토,일: 09:30 - 18:00 (24시 응급 연계)",
            parkingInfo = "🚗 전용 주차장 완비"
        ),
        HospitalInfo(
            name = "W동물의료센터",
            region = "부산 남구",
            type = "평일 20시 야간 / 한방·재활",
            address = "부산 남구 용호동 164 2층",
            phone = "051-626-5050",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "한방·재활", "피부과", "척추관절"),
            additionalServices = listOf(
                "🌿 용호동 최대 규모 · 한방·재활·척추관절 특화 & 고양이 친화 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 20:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 17:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 전용 주차장 및 발렛파킹 지원"
        ),
        HospitalInfo(
            name = "메트로동물병원",
            region = "부산 남구",
            type = "일반/종합 진료",
            address = "부산 남구 용호동 958 빌리브센트로 B동 B227·B228호",
            phone = "051-623-7588",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "🏥 남구 용호동 신축 주상복합 상가 내 쾌적한 시설",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~토: 09:30 - 18:30\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (빌리브센트로 상가 주차장)"
        ),
        HospitalInfo(
            name = "헬로동물병원",
            region = "부산 남구",
            type = "일반/종합 진료",
            address = "부산 남구 용호동 957-1 힐탑탑플레이스 A동 403호",
            phone = "051-627-1275",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 2013년 개원 용호동 지역 주치의 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~토: 09:30 - 19:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (힐탑탑플레이스 대형 상가 주차장)"
        ),
        HospitalInfo(
            name = "지경희동물병원",
            region = "부산 남구",
            type = "일반/종합 진료",
            address = "부산 남구 용호동 532-19",
            phone = "051-704-0220",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 2013년 개원 용호동 지역 친절 주치의",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00\n⏰ 토: 09:30 - 18:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),

        // ==========================================
        // 9. 부산 수영구 (+8곳)
        // ==========================================
        HospitalInfo(
            name = "더프라임동물의료원",
            region = "부산 수영구",
            type = "일요일 진료 / 안과·대형견·고양이층분리",
            address = "부산 수영구 남천동 69-20 2~4층",
            phone = "051-625-2345",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("안과", "대형견 진료", "정형외과(관절)", "내과", "외과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 310+ 강아지·고양이 층 분리 & 일요일 정상 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 매일 10:00 - 19:00 (일요일 정상 진료)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "더에스동물병원",
            region = "부산 수영구",
            type = "평일 20시 야간 / 공휴일 진료",
            address = "부산 수영구 남천동 29-19 목원빌딩 3층 302호",
            phone = "051-913-7582",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🌙 남천동 평일 20시 야간 및 공휴일 정상 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:00 - 20:00 (휴게 12:00 - 13:00)\n⏰ 토: 09:00 - 19:00 (휴게 12:00 - 13:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (목원빌딩 건물 주차 여건 사전 확인 권장)"
        ),
        HospitalInfo(
            name = "남천동물병원",
            region = "부산 수영구",
            type = "일반/종합 진료",
            address = "부산 수영구 남천동 556-11 1층",
            phone = "051-626-8182",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 1989년 개원 남천동 35년 장수 주치의 (공휴일 진료)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 17:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "차이 동물병원",
            region = "부산 수영구",
            type = "고양이 친화 골드 인증",
            address = "부산 수영구 광안동 776-18 위어뮤즈디광안 203·204호",
            phone = "051-627-7542",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "고양이 전문"),
            additionalServices = listOf(
                "🐱 ISFM 고양이 친화병원 골드 등급 인증 · 네이버 리뷰 160+",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 12:00 - 13:00 / 마감 18:00)\n⏰ 토: 09:30 - 17:00 (휴게 12:00 - 13:00 / 마감 16:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (위어뮤즈디광안 상가 주차장)"
        ),
        HospitalInfo(
            name = "바다동물병원",
            region = "부산 수영구",
            type = "목요일 20:30 야간진료",
            address = "부산 수영구 광안동 174-5 1층",
            phone = "051-756-0075",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🌙 광안동 매주 목요일 20:30 야간 연장 진료",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,수,금: 10:00 - 18:30 (휴게 12:30 - 14:00)\n⏰ 목: 14:00 - 20:30 (점심시간 없음)\n⏰ 토: 10:00 - 16:30\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "광안동물병원",
            region = "부산 수영구",
            type = "일반/종합 진료",
            address = "부산 수영구 광안동 744-28 2층",
            phone = "유선 확인 필요",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 광안동 지역 주간 종합 진료 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 17:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "알로하 동물병원",
            region = "부산 수영구",
            type = "일반/종합 진료",
            address = "부산 수영구 광안동 141-10 1층",
            phone = "051-757-7845",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 광안동 1층 접근성 우수 일반 진료 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 18:00\n⏰ 토: 10:00 - 17:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "베스트프렌드 동물병원",
            region = "부산 수영구",
            type = "일반/종합 진료",
            address = "부산 수영구 망미동 803-10",
            phone = "051-753-2966",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 160+ 망미동 대표 주차 가능 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 12:30 - 14:00)\n⏰ 토: 10:00 - 17:00 (휴게 12:30 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),

        // ==========================================
        // 10. 부산 금정구 (+6곳)
        // ==========================================
        HospitalInfo(
            name = "금빛동물수술센터",
            region = "부산 금정구",
            type = "정형외과·고양이 수술 특화",
            address = "부산 금정구 장전동 615-6 주현빌딩 2층",
            phone = "051-515-5179",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("정형외과(슬개골·십자인대·골절)", "고양이 구내염·치과", "외과"),
            additionalServices = listOf(
                "🩺 2011년 개원 정형외과·고양이 치과/수술 특화 센터 (구 금빛동물의료센터)",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:10 - 18:30 (휴게 12:30 - 14:00 / 마감 18:10)\n⏰ 토: 09:10 - 13:30 (마감 13:10)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (건물 뒤편 주차장 + 오전 09~13시 인근 '지대루' 주차장)"
        ),
        HospitalInfo(
            name = "수종합동물병원",
            region = "부산 금정구",
            type = "일반/종합 진료",
            address = "부산 금정구 장전동 219-6",
            phone = "051-582-9335",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 1999년 개원 장전역 인근 장수 동물병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:00 (휴게 12:00 - 13:00 / 마감 17:30)\n⏰ 토: 09:00 - 14:00 (휴게 12:00 - 12:30 / 마감 13:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "쿨펫동물병원 이마트금정점",
            region = "부산 금정구",
            type = "대형마트 입점 / 미용 연계",
            address = "부산 금정구 구서동 368 이마트 금정점 1층",
            phone = "051-518-1360",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 180+ 이마트 금정점 입점 (미용/용품 연계 · 마트 의무휴업일 휴무)",
                "💳 결제: 카드 · SSG페이 간편결제 지원 (대형마트 입점으로 동백전 제외 가능)"
            ),
            businessHours = "⏰ 월~토: 10:00 - 19:00\n🚫 일요일 정기휴무 (일요일 및 마트 의무휴업일 휴무)",
            parkingInfo = "🚗 주차 매우 편리 (이마트 금정점 대형 주차장 이용)"
        ),
        HospitalInfo(
            name = "구서동물병원",
            region = "부산 금정구",
            type = "일반/종합 진료",
            address = "부산 금정구 구서동 258-22",
            phone = "051-512-1661",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 170+ 2005년 개원 구서역 단골 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 09:30 - 14:00 (마감 13:30)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (방문 전 진입 위치 확인 권장)"
        ),
        HospitalInfo(
            name = "웰동물병원",
            region = "부산 금정구",
            type = "일반 진료 / 애견미용",
            address = "부산 금정구 구서동 471-8 2층",
            phone = "051-515-7272",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "✂️ 애견미용실 병행 운영",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "드림동물병원",
            region = "부산 금정구",
            type = "일반/종합 진료",
            address = "부산 금정구 구서동 742-48",
            phone = "051-517-8575",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 2015년 개원 두실역·구서2동 아파트 단지 인근",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월,화,목,금: 09:30 - 19:00\n⏰ 수,토: 10:00 - 18:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),

        // ==========================================
        // 11. 부산 강서구 (+2곳)
        // ==========================================
        HospitalInfo(
            name = "명지 수동물병원",
            region = "부산 강서구",
            type = "평일 20:30 야간진료",
            address = "부산 강서구 명지동 3597-5 성광타워 2층 203호",
            phone = "051-710-7574",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "🌙 명지국제신도시 평일 20:30 야간 연장 진료 인기 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 20:30\n⏰ 토: 10:00 - 18:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (성광타워 건물 주차장)"
        ),
        HospitalInfo(
            name = "명지오션시티동물병원",
            region = "부산 강서구",
            type = "일반/종합 진료",
            address = "부산 강서구 명지동 3238 G타워 203호",
            phone = "051-271-7582",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "📞 명지오션시티 권역 · 야간·휴일 응급 전화상담 운영",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 10:00 - 19:00\n⏰ 토: 10:00 - 17:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (G타워 건물 주차장)"
        ),

        // ==========================================
        // 12. 부산 사상구 (+2곳 · 2차 조사 추가)
        // ==========================================
        HospitalInfo(
            name = "쿨펫동물병원 롯데마트엄궁점",
            region = "부산 사상구",
            type = "대형마트 입점 / 일요일 진료",
            address = "부산 사상구 엄궁동 690 롯데마트 엄궁점 2층",
            phone = "051-314-7582",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 120+ 롯데마트 엄궁점 입점 (마트 의무휴업일 휴무)",
                "💳 결제: 카드 · 엘페이 간편결제 지원 (대형마트 입점으로 동백전 제외 가능)"
            ),
            businessHours = "⏰ 매일 11:30 - 19:30 (마트 의무휴업일 제외 정상 진료)",
            parkingInfo = "🚗 주차 매우 편리 (롯데마트 엄궁점 대형 주차장 이용)"
        ),
        HospitalInfo(
            name = "엄궁종합동물병원",
            region = "부산 사상구",
            type = "일반/종합 진료",
            address = "부산 사상구 엄궁동 25-25",
            phone = "051-316-7597",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "⭐ 네이버 방문자 리뷰 50+ 엄궁동 지역 단골 종합 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:40 - 19:00\n⏰ 토: 09:40 - 15:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 지정주차 가능 (병원 건너편 기아·현대차 대리점 뒤편)"
        ),

        // ==========================================
        // 13. 부산 사하구 (+4곳 · 2차 조사 추가)
        // ==========================================
        HospitalInfo(
            name = "더바른 동물병원",
            region = "부산 사하구",
            type = "일반/종합 진료",
            address = "부산 사하구 다대동 1548-47 2층",
            phone = "051-717-2316",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "피부과", "예방의학과"),
            additionalServices = listOf(
                "🏥 다대동 지역 친절 진료 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:40 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능 (건물 1층 무료주차 및 맞은편 공영주차장)"
        ),
        HospitalInfo(
            name = "다대 스마트동물병원",
            region = "부산 사하구",
            type = "일반/종합 진료",
            address = "부산 사하구 다대동 1551-39",
            phone = "051-261-1891",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 다대동 지역 주차 가능 주치의 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00\n⏰ 토: 09:30 - 16:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 무료 주차 가능"
        ),
        HospitalInfo(
            name = "라온동물병원",
            region = "부산 사하구",
            type = "일반/종합 진료",
            address = "부산 사하구 하단동 505-8",
            phone = "051-291-7900",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🏥 하단동 지역 주간 종합 진료 병원",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 18:30\n⏰ 토: 09:30 - 17:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능"
        ),
        HospitalInfo(
            name = "참조은 동물병원",
            region = "부산 사하구",
            type = "일반/종합 진료",
            address = "부산 사하구 괴정동 1284 사하역 비스타 동원 303동 104호",
            phone = "051-292-0141",
            targetSpecies = listOf("개", "고양이"),
            departments = listOf("내과", "외과", "예방의학과"),
            additionalServices = listOf(
                "🚇 사하역 비스타 동원 단지 상가 1층 위치",
                "💳 결제: 카드 / 동백전·간편페이(가맹 여부 현장 확인 권장)"
            ),
            businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 15:00\n🚫 일요일 정기휴무 (매주 일요일)",
            parkingInfo = "🚗 주차 가능 (사하역 비스타 동원 아파트 상가 주차장)"
        )
    )

    /**
     * 📍 72개 신규 부산 동물병원 정밀 GPS 위경도 매핑 (지번·건물 기준)
     * - PersistentStorageManager.getHospitalLatLng()에서 기존 부분문자열 when 분기보다 먼저 조회하여
     *   '만박동물병원' vs '박동물병원', '라온동물병원' vs '온동물병원', '더힐동물병원' vs '힐동물병원',
     *   '명지 수동물병원' vs '수동물병원', '다대 스마트동물병원' vs '스마트동물병원' 등 오매칭을 100% 차단합니다.
     */
    val coordsByName: Map<String, Pair<Double, Double>> = mapOf(
        // 부산 동구 (2)
        "성경완동물병원" to (35.1235997 to 129.0436285),
        "구구동물병원" to (35.1380990 to 129.0568636),
        // 부산 서구 (3)
        "만박동물병원" to (35.0996701 to 129.0239688),
        "대호동물병원" to (35.0969714 to 129.0221652),
        "베이시티 동물병원" to (35.0776854 to 129.0233466),
        // 부산 영도구 (2)
        "영도동물병원" to (35.0911170 to 129.0430411),
        "천동물병원" to (35.0893324 to 129.0679240),
        // 부산 부산진구 (12)
        "24시 온동물의료센터" to (35.1615991 to 129.0628213),
        "스타동물병원" to (35.1518052 to 129.0657866),
        "서면Q 외과 동물병원" to (35.1579597 to 129.0625363),
        "미소동물치과병원" to (35.1571227 to 129.0538816),
        "올케어 동물의료센터" to (35.1745829 to 129.0640998),
        "하이동물병원" to (35.1701849 to 129.0676070),
        "부산종합동물병원" to (35.1685758 to 129.0667947),
        "정원동물병원" to (35.1737069 to 129.0550429),
        "풍경동물병원" to (35.1799604 to 129.0520481),
        "더원동물의료센터" to (35.1756106 to 129.0488502),
        "위드동물병원" to (35.1648780 to 129.0353704),
        "리치동물병원" to (35.1676962 to 129.0371768),
        // 부산 연제구 (7)
        "부산동물메디컬센터" to (35.1908366 to 129.0779847),
        "뉴로동물의료센터24시" to (35.1844278 to 129.0808554),
        "온천천동물병원" to (35.1957651 to 129.0827474),
        "피정현 동물병원" to (35.1916063 to 129.0852572),
        "진석범동물병원" to (35.1847621 to 129.1068038),
        "이룸동물병원" to (35.1745169 to 129.0860377),
        "MS동물병원" to (35.1909914 to 129.0903964),
        // 부산 북구 (8)
        "허그동물의료센터" to (35.2410601 to 129.0143287),
        "토브동물병원" to (35.2347833 to 129.0102776),
        "원 동물병원" to (35.2341904 to 129.0133131),
        "화명 행복한동물병원" to (35.2391206 to 129.0144543),
        "차동물병원" to (35.2354867 to 129.0140437),
        "카이저동물치과병원" to (35.2250328 to 129.0101699),
        "베이직 동물병원" to (35.2111746 to 129.0297201),
        "더힐동물병원" to (35.2133774 to 129.0207576),
        // 부산 동래구 (10)
        "사직동물의료센터" to (35.2028819 to 129.0659500),
        "스카이동물병원" to (35.2043640 to 129.0773940),
        "온마음동물병원" to (35.2180770 to 129.0825751),
        "린동물병원" to (35.2110285 to 129.0755259),
        "귀나은 귀전문 동물의료센터" to (35.1961911 to 129.0656181),
        "사직삼보동물병원" to (35.1997557 to 129.0576511),
        "노블동물병원" to (35.1986731 to 129.0654493),
        "자연동물병원" to (35.1975063 to 129.0576602),
        "뉴욕동물병원" to (35.1999474 to 129.0841563),
        "유성준동물병원" to (35.2022542 to 129.0841691),
        // 부산 남구 (6)
        "부산다솜동물메디컬센터 본원" to (35.1374315 to 129.0692849),
        "부산다솜고양이메디컬센터 본원" to (35.1375215 to 129.0693585),
        "W동물의료센터" to (35.1254612 to 129.1110268),
        "메트로동물병원" to (35.1314920 to 129.1127182),
        "헬로동물병원" to (35.1321382 to 129.1128183),
        "지경희동물병원" to (35.1145184 to 129.1111831),
        // 부산 수영구 (8)
        "더프라임동물의료원" to (35.1426153 to 129.1081961),
        "더에스동물병원" to (35.1471758 to 129.1105410),
        "남천동물병원" to (35.1376169 to 129.1089031),
        "차이 동물병원" to (35.1527589 to 129.1114467),
        "바다동물병원" to (35.1527945 to 129.1162227),
        "광안동물병원" to (35.1565119 to 129.1126497),
        "알로하 동물병원" to (35.1593083 to 129.1137272),
        "베스트프렌드 동물병원" to (35.1726625 to 129.1031167),
        // 부산 금정구 (6)
        "금빛동물수술센터" to (35.2250398 to 129.0843257),
        "수종합동물병원" to (35.2384965 to 129.0865813),
        "쿨펫동물병원 이마트금정점" to (35.2501957 to 129.0906206),
        "구서동물병원" to (35.2480652 to 129.0887511),
        "웰동물병원" to (35.2437456 to 129.0873144),
        "드림동물병원" to (35.2555215 to 129.0875890),
        // 부산 강서구 (2)
        "명지 수동물병원" to (35.0941224 to 128.9068209),
        "명지오션시티동물병원" to (35.0840326 to 128.9031478),
        // 부산 사상구 (2)
        "쿨펫동물병원 롯데마트엄궁점" to (35.1275982 to 128.9683587),
        "엄궁종합동물병원" to (35.1325912 to 128.9735349),
        // 부산 사하구 (4)
        "더바른 동물병원" to (35.0486826 to 128.9649319),
        "다대 스마트동물병원" to (35.0508698 to 128.9703180),
        "라온동물병원" to (35.1097943 to 128.9658060),
        "참조은 동물병원" to (35.1000120 to 128.9847395)
    )

    private val normalizedCoordsByName: Map<String, Pair<Double, Double>> =
        coordsByName.entries.associate { (k, v) -> k.replace(" ", "").lowercase() to v }

    fun findLatLng(name: String): Pair<Double, Double>? {
        coordsByName[name]?.let { return it }
        val normalized = name.replace(" ", "").lowercase()
        return normalizedCoordsByName[normalized]
    }
}
