import Foundation
import SwiftUI

/// 🤖 AI 수의사 보조 '보듬이' 상담 엔진 (Android GeminiAiManager.kt 1:1)
enum BaldongAiManager {
    static func fetchResponse(prompt: String, locationText: String = "부산광역시") -> String {
        let q = prompt.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let displayLoc = locationText.replacingOccurrences(of: "📍 ", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let loc = displayLoc.isEmpty ? "부산광역시" : displayLoc

        // 1. 인사 및 정체성
        if q.contains("안녕") || q.contains("하이") || q.contains("반가") || q.contains("누구") || q.contains("소개") {
            return "안녕하세요 보호자님! 🐾 발자국동행 **AI 수의사 보조 '보듬이'**입니다.\n\n현재 위치(\(loc)) 기준으로 우리 아이의 증상 체크, 응급 대처, 24시 제휴 병원 안내, 동행 요금 문의까지 바로 도와드릴게요!"
        }

        // 2. 회사 / 고객센터 / 브랜드
        if q.contains("회사") || q.contains("대표") || q.contains("최지훈") || q.contains("이선하") || q.contains("전화") || q.contains("고객센터") || q.contains("발자국") {
            return "🏢 **[발자국동행 공식 브랜드 및 고객센터 안내]**\n\n• 상호명: 발자국동행 (반려동물과 함께 걷는 따뜻한 길)\n• 대표자: 최지훈, 이선하\n• 고객센터 직통: 📞 010-3786-5394\n• 운영시간: 연중무휴 09:00 ~ 19:00 (긴급출동 운영시간 내 지원)\n• 서비스 지역: 부산·양산 전 지역\n• 핵심 서비스: 1:1 수석가드 밀착 동행, 발동 케어카, 실시간 유튜브 바디캠, 수의사 리포트 및 펫보험 영수증 사진 전송"
        }

        // 3. 요금표 & 가격
        if q.contains("요금") || q.contains("가격") || q.contains("얼마") || q.contains("비용") || q.contains("트림") || q.contains("수수료") {
            return "💰 **[발자국동행 3가지 서비스 트림 투명 정찰 요금표]**\n\n1. 🚨 긴급출동 (55,000원): 운영시간(09:00~19:00) 내 응급실 직통 수속 연결 & 최우선 즉시 배차\n2. 🚗 미예약 당일 이동 (38,500원): 당일 급한 스케줄 & 현장 수속 이동 동행\n3. 📅 예약 진료 (33,000원): 사전 지정 일시 1:1 수석가드 안심 동행\n\n• ⏱️ 대기시간: 기본 30분 무료 포함 / 초과 시 30분당 7,000원 (10분당 2,800원) · 패키지 2시간 28,000원 / 3시간 40,000원\n• ⚖️ 체중 구간: 5kg 이하 무료 / 5.1~8kg +3,000원 / 8.1~12kg +5,000원 / 12.1kg 이상 +10,000원\n• 📏 이동 거리: 왕복 10km 무료 (초과 시 1km당 400원)"
        }

        // 4. 안과 질환
        if q.contains("눈") || q.contains("안구") || q.contains("충혈") || q.contains("눈곱") || q.contains("결막") || q.contains("각막") || q.contains("윙크") || q.contains("눈물") || q.contains("비벼") {
            let petType = (q.contains("고양이") || q.contains("야옹") || q.contains("냥")) ? "고양이" : "아이"
            return "🩺 **[AI 수의사 보듬이의 안과 정밀 안내]**\n\n\(petType)가 눈을 아파하거나 눈곱·충혈·눈물이 늘고 눈을 잘 못 뜨는 증상은 결막염, 각막 상처(궤양), 녹내장, 고양이 허피스 등의 신호일 수 있습니다.\n\n💡 **지금 바로 해주실 응급 처치**:\n• 발로 눈을 긁지 못하도록 넥카라를 즉시 착용해 주세요.\n• 사람용 안약은 절대 넣지 마시고, 안과 진료가 가능한 병원으로 빠르게 내원해 주세요."
        }

        // 5. 소화기 / 구토 / 설사 / 식욕부진
        if q.contains("토") || q.contains("구토") || q.contains("설사") || q.contains("변") || q.contains("혈변") || q.contains("안먹") || q.contains("식욕") || q.contains("배") {
            return "🩺 **[AI 수의사 보듬이의 소화기 증상 안내]**\n\n반복적인 구토, 묽은 설사, 혈변 또는 무기력 증상은 급성 위장염, 췌장염, 이물 섭취 위험이 있습니다.\n\n💡 **응급 체크포인트**:\n• 구토 직후에는 2~4시간 금식 후 소량의 물만 급여하며 관찰해 주세요.\n• 하루 2회 이상 구토하거나 혈변·심한 무기력이 동반되면 지체 없이 동물병원 진료가 필요합니다."
        }

        // 6. 중독 / 초콜릿 / 포도 / 이물 섭취
        if q.contains("초콜릿") || q.contains("포도") || q.contains("양파") || q.contains("약") || q.contains("삼켰") || q.contains("먹었") || q.contains("이물") || q.contains("중독") {
            return "🚨 **[AI 수의사 보듬이의 긴급 중독·이물 경고]**\n\n초콜릿·포도·양파·사람 약·이물 섭취는 골든타임(1~2시간 이내) 내 구토 유발 및 해독 처치가 생명을 좌우합니다!\n\n• 집에서 임의로 소금물이나 과산화수소를 먹이지 마세요.\n• 섭취한 물질의 성분표/포장지 사진을 찍어 두시고 즉시 🚨 긴급출동(55,000원) 또는 24시 응급 동물병원으로 내원하세요!"
        }

        // 7. 피부 / 귀 / 발 핥기
        if q.contains("피부") || q.contains("긁") || q.contains("귀") || q.contains("귓병") || q.contains("발") || q.contains("핥") || q.contains("두드러기") || q.contains("털") {
            return "🩺 **[AI 수의사 보듬이의 피부·귓병 안내]**\n\n귀를 자주 털거나 발을 계속 핥고 피부가 붉어지는 증상은 외이염, 알레르기 피부염, 곰팡이성 피부병 가능성이 높습니다.\n\n• 2차 감염 방지를 위해 넥카라 착용을 권장하며, 정확한 현미경 검진 후 맞춤 연고/약욕 처방을 받으시는 것이 안전합니다."
        }

        // 8. 관절 / 다리 절뚝거림 / 슬개골
        if q.contains("다리") || q.contains("절뚝") || q.contains("슬개골") || q.contains("관절") || q.contains("삐었") || q.contains("넘어") || q.contains("허리") || q.contains("디스크") {
            return "🩺 **[AI 수의사 보듬이의 정형외과 안내]**\n\n갑작스런 다리 절뚝거림이나 통증 호소는 슬개골 탈구, 십자인대 손상, 디스크 신호일 수 있습니다.\n\n• 계단·침대 점프를 즉시 중단시키고 이동장(캐리어)에서 안정을 취하게 해 주세요.\n• 발자국동행 케어카는 펫 전용 충격완화 시트로 안전하게 병원까지 이송해 드립니다."
        }

        // 9. 호흡기 / 기침 / 기관지
        if q.contains("기침") || q.contains("쌕쌕") || q.contains("호흡") || q.contains("숨") || q.contains("컥컥") {
            return "🚨 **[AI 수의사 보듬이의 응급 호흡기 경고]**\n\n지속적인 기침, 쌕쌕거림, 개구호흡(입 벌리고 숨쉬기)은 기관지 협착증, 켄넬코프, 심장질환 위험 신호입니다.\n\n🚨 '긴급출동 (55,000원 · 운영시간 09:00~19:00)'을 선택하시면 응급실 직통 연결 및 케어카가 최우선 즉시 배차됩니다!"
        }

        // 10. 치과 / 입냄새 / 스케일링
        if q.contains("이빨") || q.contains("치아") || q.contains("입냄새") || q.contains("스케일링") || q.contains("잇몸") {
            return "🩺 **[AI 수의사 보듬이의 치과 안내]**\n\n치석, 심한 입냄새, 잇몸 출혈은 치주염 가능성이 높습니다. 안전한 마취를 위해 사전 혈액검사 후 스케일링 진행을 권장합니다."
        }

        // 11. 병원 추천 / 24시 응급실
        if q.contains("병원") || q.contains("근처") || q.contains("어디") || q.contains("24시") || q.contains("응급실") || q.contains("추천") {
            return "📍 **[위치기반 제휴 동물병원 추천]**\n현재 위치 [\(loc)] 인근 대표 24시 응급 & 주요 제휴 병원입니다:\n\n• 명지24시온누리메디컬센터: 부산 강서구 명지오션시티4로 80 (📞 051-271-2475)\n• 하단24시웰니스동물병원: 부산 사하구 낙동대로 550 (📞 051-208-2400)\n• 사상24시응급메디컬센터: 부산 사상구 괘법동 사상역 인근 (📞 051-315-2475)\n• 서면24시아이엔동물메디컬센터: 부산 부산진구 중앙대로 680 (📞 051-808-2475)\n\n원하시는 병원으로 전담 가드가 안전하게 픽업 동행해 드립니다!"
        }

        // 12. 감사 / 긍정
        if q.contains("고마") || q.contains("감사") || q.contains("수고") || q.contains("좋아") || q.contains("네") || q.contains("응") || q.contains("알겠") {
            return "네 보호자님! 소중한 아이가 항상 건강하고 행복하길 진심으로 바랍니다. 😊\n\n언제든 도움이 필요하시면 AI 수의사 보듬이를 찾아주세요. 발자국동행이 함께하겠습니다! 🐾"
        }

        // 13. 범용 종합 안내
        return "🩺 **[AI 수의사 보듬이의 안심 종합 안내]**\n\n보호자님, [\(loc)] 인근 소중한 아이의 상황에 대해 문의해 주셔서 감사합니다. 🐾\n\n아이의 증상 변화나 정밀 검진이 필요하시다면 아래 3가지 트림으로 안전하게 병원 동행이 가능합니다:\n• 🚨 긴급출동 (55,000원): 운영시간 내 응급실 직통 수속 & 최우선 출동\n• 🚗 미예약 당일 이동 (38,500원): 당일 현장 접수 & 즉시 픽업\n• 📅 예약 진료 (33,000원): 지정 일시 1:1 수석가드 안심 동행\n\n눈·구토·기침·다리·피부·24시 병원·요금 등 궁금하신 키워드를 편하게 입력해 주세요!"
    }
}

struct AiChatEntry: Identifiable {
    let id = UUID().uuidString
    let isAi: Bool
    let text: String
    let timeText: String
}

/// 🤖 AI 수의사 보조 '보듬이' 상담 시트 (Android BookingAndGalleryScreens.kt AI 상담 1:1)
struct AiVetChatSheet: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var store: BaldongAppStore
    var onRequestBooking: ((ServiceTrim) -> Void)? = nil

    @State private var inputText: String = ""
    @State private var messages: [AiChatEntry] = []

    private let quickPrompts = [
        "눈곱이 많이 끼고 충혈됐어요",
        "강아지가 토하고 설사를 해요",
        "기침을 컥컥거려요",
        "근처 24시 응급 병원 추천",
        "동행 요금표 알려주세요"
    ]

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // 의료 정책 면책 배너 (Android 동일)
                Text("※ 본 AI 보듬이는 수의사 진료를 보조하는 안내 시스템이며, 정확한 질환 진단 및 처방은 반드시 동물병원 수의사 직통 진료를 받아야 합니다.")
                    .font(.system(size: 10.5, weight: .medium))
                    .foregroundColor(BaldongTheme.accentAmberDark)
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(BaldongTheme.softAmberBg)
                    .overlay(Rectangle().frame(height: 1).foregroundColor(BaldongTheme.softAmberBorder), alignment: .bottom)

                // 빠른 질문 칩
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(quickPrompts, id: \.self) { q in
                            Button {
                                sendPrompt(q)
                            } label: {
                                Text(q)
                                    .font(.caption.bold())
                                    .foregroundColor(BaldongTheme.accentSkyDark)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(BaldongTheme.softSkyBg)
                                    .cornerRadius(14)
                                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                }
                .background(Color.white)

                // 채팅 목록
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 10) {
                            ForEach(messages) { msg in
                                HStack {
                                    if !msg.isAi { Spacer(minLength: 40) }
                                    VStack(alignment: msg.isAi ? .leading : .trailing, spacing: 3) {
                                        Text(msg.isAi ? "🤖 AI 보듬이 · \(msg.timeText)" : "보호자님 · \(msg.timeText)")
                                            .font(.caption2)
                                            .foregroundColor(BaldongTheme.textSecondary)
                                        Text(msg.text)
                                            .font(.system(size: 13))
                                            .foregroundColor(msg.isAi ? BaldongTheme.textPrimary : .white)
                                            .padding(11)
                                            .background(msg.isAi ? Color.white : BaldongTheme.accentSky)
                                            .cornerRadius(13)
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 13)
                                                    .stroke(msg.isAi ? BaldongTheme.border : Color.clear, lineWidth: 1)
                                            )
                                    }
                                    if msg.isAi { Spacer(minLength: 40) }
                                }
                                .id(msg.id)
                            }
                        }
                        .padding(12)
                    }
                    .background(BaldongTheme.background)
                    .onChange(of: messages.count) { _ in
                        if let last = messages.last?.id {
                            withAnimation { proxy.scrollTo(last, anchor: .bottom) }
                        }
                    }
                }

                // 하단 빠른 예약 액션 + 입력창
                VStack(spacing: 8) {
                    if let onRequestBooking = onRequestBooking {
                        HStack(spacing: 8) {
                            Button {
                                dismiss()
                                onRequestBooking(.emergency)
                            } label: {
                                Text("🚨 긴급출동 바로 예약")
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(BaldongTheme.softRedBg)
                                    .foregroundColor(BaldongTheme.accentRed)
                                    .cornerRadius(8)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softRedBorder, lineWidth: 1))
                            }
                            Button {
                                dismiss()
                                onRequestBooking(.reserved)
                            } label: {
                                Text("📅 예약 진료 신청")
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(BaldongTheme.softSkyBg)
                                    .foregroundColor(BaldongTheme.accentSkyDark)
                                    .cornerRadius(8)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(BaldongTheme.softSkyBorder, lineWidth: 1))
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.top, 8)
                    }

                    HStack(spacing: 8) {
                        TextField("우리 아이 증상이나 궁금한 점을 입력하세요", text: $inputText)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .background(Color.white)
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(BaldongTheme.border, lineWidth: 1))
                            .submitLabel(.send)
                            .onSubmit { sendPrompt(inputText) }

                        Button {
                            sendPrompt(inputText)
                        } label: {
                            Text("전송")
                                .font(.subheadline.bold())
                                .foregroundColor(.white)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 10)
                                .background(inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Color.gray : BaldongTheme.accentSky)
                                .cornerRadius(10)
                        }
                        .disabled(inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                    .padding(.horizontal, 12)
                    .padding(.bottom, 10)
                }
                .background(Color.white)
            }
            .navigationTitle("🤖 AI 수의사 보조 '보듬이'")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("닫기") { dismiss() }
                }
            }
            .onAppear {
                if messages.isEmpty {
                    messages.append(AiChatEntry(
                        isAi: true,
                        text: BaldongAiManager.fetchResponse(prompt: "안녕", locationText: store.locationStatusText),
                        timeText: currentTimeText()
                    ))
                }
            }
        }
    }

    private func sendPrompt(_ raw: String) {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let nowText = currentTimeText()
        messages.append(AiChatEntry(isAi: false, text: trimmed, timeText: nowText))
        inputText = ""
        let reply = BaldongAiManager.fetchResponse(prompt: trimmed, locationText: store.locationStatusText)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
            messages.append(AiChatEntry(isAi: true, text: reply, timeText: currentTimeText()))
        }
    }

    private func currentTimeText() -> String {
        let f = DateFormatter()
        f.dateFormat = "HH:mm"
        return f.string(from: Date())
    }
}
