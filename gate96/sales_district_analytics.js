/**
 * 🗺️ 발자국동행 관리자 포털 — 매출/정산 부산·양산 권역별 / 구별 건수 & 매출 분석 모듈
 * - 보기 모드 3종: 🗺️ 전체(부산+양산 같이보기) / 🌊 부산만 보기 / ⛰️ 양산만 보기
 * - 부산 16개 구·군 + 양산 2개 권역 [양산(물금·증산) / 양산(덕계·서창)] 자동 분류
 * - 구/권역별 건수 · 매출 합계 · 비중(%) · 건당 평균 단가 실시간 카드 현황판
 * - 카드/드롭다운 클릭 시 즉시 필터링 + 월별 기간 필터 + 구별 집계/상세 엑셀(CSV) 다운로드
 */
(function () {
    'use strict';

    if (window.__baldongSalesDistrictLoaded) return;
    window.__baldongSalesDistrictLoaded = true;

    var BUSAN_DISTRICTS = [
        '강서구', '사하구', '사상구', '북구', '부산진구', '해운대구', '수영구', '남구',
        '동래구', '연제구', '금정구', '기장군', '동구', '서구', '중구', '영도구'
    ];

    var YANGSAN_ZONES = [
        '양산(물금·증산)',
        '양산(덕계·서창)'
    ];

    var ALL_SERVICE_DISTRICTS = BUSAN_DISTRICTS.concat(YANGSAN_ZONES);

    var BUSAN_SET = {};
    BUSAN_DISTRICTS.forEach(function (d) { BUSAN_SET[d] = true; });
    var YANGSAN_SET = {};
    YANGSAN_ZONES.forEach(function (d) { YANGSAN_SET[d] = true; });

    // 양산 동부(웅상: 덕계·서창·사송) 고유 키워드 — 부산 남구 용당동 등과 겹치지 않게 엄격 분리
    var YANGSAN_EAST_UNIQUE = [
        '덕계', '서창', '사송', '평산동', '평산리', '평산', '웅상', '소주동', '주남동', '삼호동', '주진흥등'
    ];
    var YANGSAN_EAST_WITH_YANGSAN = ['용당', '명동', '백동', '매곡'];

    var YANGSAN_WEST_KEYWORDS = [
        '물금', '증산', '범어', '석산', '가촌', '동면',
        '양주동', '남부동', '북부동', '중부동', '북정동', '신기동',
        '교동', '유산동', '어곡동', '호계동', '다방동', '명곡동',
        '상북', '하북', '원동', '양산부산대', '양산역'
    ];

    var DISTRICT_RULES = [
        { name: '부산진구', exact: ['부산진구'], keywords: ['서면', '부전동', '양정동', '양정', '전포동', '전포', '당감', '개금', '초읍', '연지동', '범천', '가야동', '부암동'] },
        { name: '해운대구', exact: ['해운대구'], keywords: ['해운대', '센텀', '마린시티', '재송', '반여', '반송', '송정동', '좌동', '우동', '중동'] },
        { name: '강서구', exact: ['강서구'], keywords: ['명지', '신호동', '녹산', '대저', '가락동', '지사동', '에코델타', '강동동', '화전동'] },
        { name: '사하구', exact: ['사하구'], keywords: ['사하', '하단', '괴정', '다대', '당리', '신평', '장림', '감천', '구평'] },
        { name: '사상구', exact: ['사상구'], keywords: ['사상', '괘법', '엄궁', '주례', '학장', '모라', '덕포', '삼락', '감전'] },
        { name: '북구', exact: ['북구'], keywords: ['화명', '덕천', '만덕', '구포', '금곡동', '금곡대로'] },
        { name: '수영구', exact: ['수영구'], keywords: ['수영동', '광안', '남천', '망미', '민락'] },
        { name: '남구', exact: ['남구'], keywords: ['대연', '용호동', '용호', '문현', '감만', '우암', '용당'] },
        { name: '동래구', exact: ['동래구'], keywords: ['동래', '사직', '온천동', '온천장', '명륜', '안락', '명장', '복천', '수안', '낙민'] },
        { name: '연제구', exact: ['연제구'], keywords: ['연산', '거제동', '거제대로', '연제'] },
        { name: '금정구', exact: ['금정구'], keywords: ['장전', '구서', '부곡동', '남산동', '서동', '청룡', '노포', '두구', '금사', '회동'] },
        { name: '기장군', exact: ['기장군'], keywords: ['기장', '정관', '일광', '장안읍', '철마', '오시리아'] },
        { name: '영도구', exact: ['영도구'], keywords: ['영도', '남항', '봉래', '청학', '동삼', '신선동', '대교동'] },
        { name: '동구', exact: ['동구'], keywords: ['초량', '수정동', '좌천', '범일', '부산역'] },
        { name: '서구', exact: ['서구'], keywords: ['대신동', '토성', '충무동', '암남', '송도', '아미', '초장', '부민'] },
        { name: '중구', exact: ['중구'], keywords: ['남포', '광복동', '중앙동', '보수동', '부평동', '대청동', '영주동'] },
        { name: '김해시', exact: ['김해시'], keywords: ['김해', '장유', '율하', '내외동', '삼계동', '구산동'] },
        { name: '창원시', exact: ['창원시'], keywords: ['창원', '진해', '마산'] },
        { name: '울산시', exact: ['울산광역시', '울산시'], keywords: ['울산'] }
    ];

    var selectedRegionScope = 'ALL'; // 'ALL' (부산+양산 같이보기) | 'BUSAN' (부산만) | 'YANGSAN' (양산만)
    var selectedDistrict = 'ALL';
    var selectedMonth = 'ALL';
    var selectedPeriodPreset = 'ALL'; // 'ALL' | 'TODAY' | 'WEEK' | 'THIS_MONTH' | 'LAST_MONTH' | 'THIS_YEAR' | 'CUSTOM'
    var selectedDateStart = '';
    var selectedDateEnd = '';
    var showAllDistricts = false;

    function esc(v) {
        if (typeof window.escapeHtml === 'function') return window.escapeHtml(v);
        return String(v == null ? '' : v)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function getRegionGroupOfDistrict(distName) {
        if (YANGSAN_SET[distName] || String(distName || '').indexOf('양산') !== -1) return 'YANGSAN';
        if (BUSAN_SET[distName]) return 'BUSAN';
        return 'ETC';
    }

    function getRegionGroupLabel(groupCode) {
        if (groupCode === 'BUSAN') return '부산';
        if (groupCode === 'YANGSAN') return '양산';
        return '기타';
    }

    function matchesScope(distName, scope) {
        if (!scope || scope === 'ALL') return true;
        return getRegionGroupOfDistrict(distName) === scope;
    }

    function parseYangsanZone(text) {
        var i;
        var hasYangsanWord = text.indexOf('양산') !== -1;

        // 1) 덕계·서창(웅상) 고유 키워드 우선 검사
        for (i = 0; i < YANGSAN_EAST_UNIQUE.length; i++) {
            if (text.indexOf(YANGSAN_EAST_UNIQUE[i]) !== -1) {
                return '양산(덕계·서창)';
            }
        }
        // 2) '양산'이 함께 언급된 경우 동부 보조 동명 검사 (부산 남구 용당동 등과 충돌 방지)
        if (hasYangsanWord) {
            for (i = 0; i < YANGSAN_EAST_WITH_YANGSAN.length; i++) {
                if (text.indexOf(YANGSAN_EAST_WITH_YANGSAN[i]) !== -1) {
                    return '양산(덕계·서창)';
                }
            }
        }
        // 3) 물금·증산(서부·본도심) 키워드 검사
        for (i = 0; i < YANGSAN_WEST_KEYWORDS.length; i++) {
            if (text.indexOf(YANGSAN_WEST_KEYWORDS[i]) !== -1) {
                return '양산(물금·증산)';
            }
        }
        // 4) '양산시' 또는 '양산'만 적힌 경우 기본 권역(물금·증산)으로 분류
        if (hasYangsanWord) {
            return '양산(물금·증산)';
        }
        return '';
    }

    function parseDistrictSingleText(rawText) {
        var text = String(rawText || '').trim();
        if (!text || text.indexOf('주소 미등록') !== -1) return '';

        // 0) 양산시(덕계·서창 / 물금·증산) 우선 분기 (단, '부산' 명시 시 부산 구/군 우선)
        var hasBusanExplicit = text.indexOf('부산광역시') !== -1 || text.indexOf('부산시') !== -1;
        if (!hasBusanExplicit) {
            var yangsanHit = parseYangsanZone(text);
            if (yangsanHit) return yangsanHit;
        }

        // 1) 명시적 행정구역명(예: 강서구, 부산진구, 기장군, 김해시 등) 매칭
        var i, j, rule;
        for (i = 0; i < DISTRICT_RULES.length; i++) {
            rule = DISTRICT_RULES[i];
            for (j = 0; j < rule.exact.length; j++) {
                if (text.indexOf(rule.exact[j]) !== -1) return rule.name;
            }
        }

        // 2) 일반 정규식(OO구 / OO군)
        var guMatch = text.match(/(?:부산광역시|부산시|부산|경상남도|경남|울산광역시|울산)?\s*([가-힣]{1,4}(?:구|군))(?:\s|$|,|\()/);
        if (guMatch && guMatch[1] && guMatch[1] !== '시구' && guMatch[1] !== '자치구') {
            return guMatch[1];
        }

        // 3) 부산 구·동 생활권 키워드 매칭
        for (i = 0; i < DISTRICT_RULES.length; i++) {
            rule = DISTRICT_RULES[i];
            for (j = 0; j < rule.keywords.length; j++) {
                if (text.indexOf(rule.keywords[j]) !== -1) return rule.name;
            }
        }

        // 4) '부산'이 함께 적혔지만 양산 세부 지역(예: 양산부산대병원)인 경우 폴백
        var yangsanFallback = parseYangsanZone(text);
        if (yangsanFallback) return yangsanFallback;

        return '';
    }

    function findMatchedOrder(sale) {
        if (!sale || !sale.id || typeof ordersData === 'undefined' || !Array.isArray(ordersData)) return null;
        for (var i = 0; i < ordersData.length; i++) {
            if (ordersData[i] && String(ordersData[i].id) === String(sale.id)) {
                return ordersData[i];
            }
        }
        return null;
    }

    function resolveSaleDistrict(sale) {
        if (!sale) return '기타/미분류';

        var pickup = sale.pickup || '';
        var hospital = sale.hospital || '';
        var matched = findMatchedOrder(sale);
        if (matched) {
            if (!pickup || pickup.indexOf('주소 미등록') !== -1) pickup = matched.pickup || pickup;
            if (!hospital) hospital = matched.hospital || hospital;
        }

        // 항상 최신 규칙(양산 2권역 분리 포함)으로 주소·병원 재분류
        var fromPickup = parseDistrictSingleText(pickup);
        if (fromPickup) return fromPickup;
        var fromHospital = parseDistrictSingleText(hospital);
        if (fromHospital) return fromHospital;

        if (sale.district && sale.district !== '기타/미분류') {
            if (sale.district === '양산시') return '양산(물금·증산)';
            return sale.district;
        }
        return '기타/미분류';
    }

    function resolveSalePickupTooltip(sale) {
        if (!sale) return '';
        if (sale.pickup && sale.pickup.indexOf('주소 미등록') === -1) return sale.pickup;
        var matched = findMatchedOrder(sale);
        return (matched && matched.pickup) ? matched.pickup : (sale.hospital || '');
    }

    function parseSaleAmount(sale) {
        if (!sale) return 0;
        if (typeof sale.final === 'number' && !isNaN(sale.final)) return Math.max(0, Math.round(sale.final));
        var m = String(sale.final != null ? sale.final : (sale.price || 0)).match(/([\d,]+)/);
        return m ? (parseInt(m[1].replace(/,/g, ''), 10) || 0) : 0;
    }

    function formatLocalYmd(dt) {
        var y = dt.getFullYear();
        var m = String(dt.getMonth() + 1);
        var d = String(dt.getDate());
        return y + '-' + (m.length === 1 ? '0' + m : m) + '-' + (d.length === 1 ? '0' + d : d);
    }

    function extractSaleYmd(sale) {
        if (!sale) return '';
        var dateStr = String(sale.date || '');
        var m = dateStr.match(/(20\d{2})[-./](\d{1,2})[-./](\d{1,2})/);
        if (m) {
            var mo = m[2].length === 1 ? '0' + m[2] : m[2];
            var dy = m[3].length === 1 ? '0' + m[3] : m[3];
            return m[1] + '-' + mo + '-' + dy;
        }
        var ts = Number(sale.createdAt) || 0;
        if (ts > 0) {
            var dt = new Date(ts);
            if (!isNaN(dt.getTime())) return formatLocalYmd(dt);
        }
        return '';
    }

    function extractSaleYearMonth(sale) {
        if (!sale) return '';
        var ymd = extractSaleYmd(sale);
        if (ymd) return ymd.slice(0, 7);
        var dateStr = String(sale.date || '');
        var m = dateStr.match(/(20\d{2})[-./](\d{1,2})/);
        if (m) return m[1] + '-' + (m[2].length === 1 ? '0' + m[2] : m[2]);
        return '';
    }

    function matchesActivePeriod(sale) {
        if (!sale) return false;
        if (selectedDateStart || selectedDateEnd) {
            var ymd = extractSaleYmd(sale);
            if (!ymd) return false;
            if (selectedDateStart && ymd < selectedDateStart) return false;
            if (selectedDateEnd && ymd > selectedDateEnd) return false;
            return true;
        }
        if (selectedMonth && selectedMonth !== 'ALL') {
            return extractSaleYearMonth(sale) === selectedMonth;
        }
        return true;
    }

    function getActivePeriodLabel() {
        if (selectedDateStart || selectedDateEnd) {
            if (selectedDateStart && selectedDateEnd && selectedDateStart === selectedDateEnd) {
                return selectedDateStart;
            }
            return (selectedDateStart || '처음') + ' ~ ' + (selectedDateEnd || '현재');
        }
        if (selectedMonth && selectedMonth !== 'ALL') return selectedMonth + '월';
        return '전체 기간';
    }

    function getActivePeriodFilenameTag() {
        if (selectedDateStart || selectedDateEnd) {
            return '_' + (selectedDateStart || '시작') + '_' + (selectedDateEnd || '현재');
        }
        if (selectedMonth && selectedMonth !== 'ALL') return '_' + selectedMonth;
        return '_전체기간';
    }

    function injectStyles() {
        if (document.getElementById('baldong-sales-district-styles')) return;
        var style = document.createElement('style');
        style.id = 'baldong-sales-district-styles';
        style.textContent = [
            '.sales-filter-controls { display:flex; flex-wrap:wrap; align-items:center; gap:8px; }',
            '.sales-filter-select { padding:8px 12px; border:1px solid #cbd5e1; border-radius:10px; background:#ffffff; color:#0f172a; font-size:12.5px; font-weight:700; cursor:pointer; outline:none; }',
            '.sales-filter-select:focus { border-color:#0284c7; }',
            '.sales-period-bar { display:flex; flex-wrap:wrap; align-items:center; gap:6px; padding:10px 12px; background:#ffffff; border:1px solid #e2e8f0; border-radius:12px; margin-bottom:12px; }',
            '.sales-period-title { font-size:12px; font-weight:800; color:#334155; margin-right:4px; }',
            '.sales-period-chip { padding:5px 11px; border-radius:8px; border:1px solid #cbd5e1; background:#ffffff; color:#334155; font-size:11.5px; font-weight:700; cursor:pointer; transition:all 0.14s ease; }',
            '.sales-period-chip:hover { border-color:#0284c7; color:#0284c7; }',
            '.sales-period-chip.active { background:#0f172a; border-color:#0f172a; color:#ffffff; }',
            '.sales-date-input { padding:5px 8px; border:1px solid #cbd5e1; border-radius:8px; background:#ffffff; color:#0f172a; font-size:12px; font-weight:600; outline:none; }',
            '.sales-date-input:focus { border-color:#0284c7; }',
            '.sales-period-reset-btn { padding:5px 10px; border-radius:8px; border:1px solid #cbd5e1; background:#f8fafc; color:#475569; font-size:11.5px; font-weight:700; cursor:pointer; }',
            '.sales-period-reset-btn:hover { border-color:#ef4444; color:#dc2626; }',
            '.sales-district-section { background:#f8fafc; border:1px solid #e2e8f0; border-radius:14px; padding:14px 16px; margin-bottom:16px; }',
            '.sales-scope-tabs { display:grid; grid-template-columns:repeat(3, 1fr); gap:10px; margin-bottom:14px; }',
            '.sales-scope-tab { background:#ffffff; border:1.5px solid #cbd5e1; border-radius:12px; padding:10px 14px; cursor:pointer; text-align:left; transition:all 0.16s ease; display:flex; flex-direction:column; gap:3px; }',
            '.sales-scope-tab:hover { border-color:#38bdf8; transform:translateY(-1px); }',
            '.sales-scope-tab .scope-label { font-size:12.5px; font-weight:800; color:#334155; display:flex; justify-content:space-between; align-items:center; }',
            '.sales-scope-tab .scope-val { font-size:15.5px; font-weight:800; color:#0f172a; font-variant-numeric:tabular-nums; }',
            '.sales-scope-tab .scope-sub { font-size:11px; font-weight:600; color:#64748b; }',
            '.sales-scope-tab.active-all { border-color:#0f172a; background:#0f172a; box-shadow:0 4px 12px rgba(15,23,42,0.18); }',
            '.sales-scope-tab.active-all .scope-label { color:#e2e8f0; }',
            '.sales-scope-tab.active-all .scope-val { color:#fbbf24; }',
            '.sales-scope-tab.active-all .scope-sub { color:#94a3b8; }',
            '.sales-scope-tab.active-busan { border-color:#0284c7; background:#0284c7; box-shadow:0 4px 12px rgba(2,132,199,0.22); }',
            '.sales-scope-tab.active-busan .scope-label { color:#e0f2fe; }',
            '.sales-scope-tab.active-busan .scope-val { color:#ffffff; }',
            '.sales-scope-tab.active-busan .scope-sub { color:#bae6fd; }',
            '.sales-scope-tab.active-yangsan { border-color:#059669; background:#059669; box-shadow:0 4px 12px rgba(5,150,105,0.22); }',
            '.sales-scope-tab.active-yangsan .scope-label { color:#d1fae5; }',
            '.sales-scope-tab.active-yangsan .scope-val { color:#ffffff; }',
            '.sales-scope-tab.active-yangsan .scope-sub { color:#a7f3d0; }',
            '.sales-district-header { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:10px; margin-bottom:12px; }',
            '.sales-district-title-wrap { display:flex; flex-wrap:wrap; align-items:center; gap:8px; }',
            '.sales-district-title { font-size:14px; font-weight:800; color:#0f172a; }',
            '.sales-district-pill { display:inline-flex; align-items:center; gap:5px; padding:4px 10px; border-radius:999px; font-size:11.5px; font-weight:700; background:#e0f2fe; color:#0369a1; }',
            '.sales-district-pill.is-yangsan { background:#d1fae5; color:#047857; }',
            '.sales-district-pill.active-filter { background:#0284c7; color:#ffffff; }',
            '.sales-district-pill.active-filter.is-yangsan { background:#059669; color:#ffffff; }',
            '.sales-district-actions { display:flex; flex-wrap:wrap; align-items:center; gap:6px; }',
            '.sales-district-toggle-btn { padding:6px 11px; border-radius:8px; border:1px solid #cbd5e1; background:#ffffff; color:#334155; font-size:11.5px; font-weight:700; cursor:pointer; transition:all 0.15s ease; }',
            '.sales-district-toggle-btn:hover { border-color:#0284c7; color:#0284c7; }',
            '.sales-district-grid { display:grid; grid-template-columns:repeat(auto-fill, minmax(175px, 1fr)); gap:10px; }',
            '.district-stat-card { background:#ffffff; border:1.5px solid #e2e8f0; border-radius:12px; padding:11px 12px; cursor:pointer; transition:all 0.16s ease; text-align:left; display:flex; flex-direction:column; gap:5px; width:100%; }',
            '.district-stat-card:hover { border-color:#38bdf8; transform:translateY(-1px); box-shadow:0 4px 10px rgba(2,132,199,0.10); }',
            '.district-stat-card.active { border-color:#0284c7; background:#f0f9ff; box-shadow:0 4px 12px rgba(2,132,199,0.18); }',
            '.district-stat-card.is-yangsan { border-color:#a7f3d0; }',
            '.district-stat-card.is-yangsan:hover { border-color:#10b981; box-shadow:0 4px 10px rgba(5,150,105,0.12); }',
            '.district-stat-card.is-yangsan.active { border-color:#059669; background:#ecfdf5; box-shadow:0 4px 12px rgba(5,150,105,0.20); }',
            '.district-stat-card.is-empty { opacity:0.56; background:#f8fafc; }',
            '.district-stat-top { display:flex; justify-content:space-between; align-items:center; gap:6px; }',
            '.district-stat-name { font-size:12.8px; font-weight:800; color:#0f172a; }',
            '.district-stat-share { font-size:10.5px; font-weight:800; padding:2px 6px; border-radius:999px; background:#eff6ff; color:#1d4ed8; white-space:nowrap; }',
            '.district-stat-card.is-yangsan .district-stat-share { background:#ecfdf5; color:#047857; }',
            '.district-stat-card.active .district-stat-share { background:#0284c7; color:#ffffff; }',
            '.district-stat-card.is-yangsan.active .district-stat-share { background:#059669; color:#ffffff; }',
            '.district-stat-amount { font-size:15px; font-weight:800; color:#d97706; font-variant-numeric:tabular-nums; }',
            '.district-stat-meta { display:flex; justify-content:space-between; align-items:center; font-size:11px; color:#475569; font-weight:600; }',
            '.district-stat-count { color:#0f172a; font-weight:800; }',
            '.district-bar-track { width:100%; height:5px; background:#e2e8f0; border-radius:999px; overflow:hidden; margin-top:2px; }',
            '.district-bar-fill { height:100%; background:linear-gradient(90deg, #0284c7, #38bdf8); border-radius:999px; }',
            '.district-stat-card.is-yangsan .district-bar-fill { background:linear-gradient(90deg, #059669, #34d399); }',
            '.district-badge-cell { display:inline-block; padding:3px 8px; border-radius:999px; font-size:11px; font-weight:800; background:#e0f2fe; color:#0369a1; white-space:nowrap; }',
            '.district-badge-cell.is-yangsan { background:#d1fae5; color:#047857; }',
            '.district-badge-cell.is-etc { background:#f1f5f9; color:#64748b; }',
            '@media (max-width:768px) { .sales-scope-tabs { grid-template-columns:1fr; gap:7px; } .sales-district-grid { grid-template-columns:repeat(2, 1fr); gap:8px; } .district-stat-card { padding:9px 10px; } .district-stat-amount { font-size:13.5px; } }'
        ].join('\n');
        document.head.appendChild(style);
    }

    function ensureSalesPanelDom() {
        var panel = document.getElementById('panel-sales');
        if (!panel) return;

        // 1) 상단 필터 & 구별 집계 엑셀 버튼 삽입
        var searchBox = panel.querySelector('.panel-header .search-box');
        if (searchBox && !document.getElementById('sales-district-filter')) {
            searchBox.classList.add('sales-filter-controls');
            var firstBtn = searchBox.firstElementChild;

            var monthSelect = document.createElement('select');
            monthSelect.id = 'sales-month-filter';
            monthSelect.className = 'sales-filter-select';
            monthSelect.title = '기간(월) 필터';
            monthSelect.innerHTML = '<option value="ALL">📅 전체 기간</option>';
            monthSelect.onchange = window.onSalesFilterChange;

            var distSelect = document.createElement('select');
            distSelect.id = 'sales-district-filter';
            distSelect.className = 'sales-filter-select';
            distSelect.title = '구/권역별 매출 필터';
            distSelect.innerHTML = '<option value="ALL">🗺️ 전체 지역</option>';
            distSelect.onchange = window.onSalesFilterChange;

            var distCsvBtn = document.createElement('button');
            distCsvBtn.type = 'button';
            distCsvBtn.className = 'btn-action';
            distCsvBtn.style.cssText = 'background:#0284c7; color:#ffffff;';
            distCsvBtn.textContent = '🗺️ 구별 집계 엑셀';
            distCsvBtn.onclick = window.exportDistrictSalesCsvReport;

            searchBox.insertBefore(monthSelect, firstBtn);
            searchBox.insertBefore(distSelect, firstBtn);
            searchBox.insertBefore(distCsvBtn, firstBtn);
        }

        // 2) 지역별 매출 요약 현황판 컨테이너 삽입
        var table = panel.querySelector('table');
        if (table && !document.getElementById('sales-district-summary')) {
            var summaryDiv = document.createElement('div');
            summaryDiv.id = 'sales-district-summary';
            summaryDiv.className = 'sales-district-section';
            table.parentNode.insertBefore(summaryDiv, table);
        }

        // 3) 테이블 헤더에 '지역 (구/권역)' 열 추가
        if (table) {
            var headRow = table.querySelector('thead tr');
            if (headRow && !headRow.querySelector('th[data-district-col="1"]')) {
                var th = document.createElement('th');
                th.setAttribute('data-district-col', '1');
                th.textContent = '지역 (구/권역)';
                var refTh = headRow.children[2] || null;
                headRow.insertBefore(th, refTh);
            }
        }
    }

    function computeBreakdown(regionScope) {
        var list = (typeof salesData !== 'undefined' && Array.isArray(salesData)) ? salesData : [];
        var statsMap = {};
        var scopeTotalAmount = 0;
        var scopeTotalCount = 0;

        // 3개 탭(전체 / 부산만 / 양산만) 실시간 비교용 요약
        var totals = {
            ALL: { count: 0, amount: 0 },
            BUSAN: { count: 0, amount: 0 },
            YANGSAN: { count: 0, amount: 0 }
        };

        for (var i = 0; i < list.length; i++) {
            var sale = list[i];
            if (!sale) continue;
            if (!matchesActivePeriod(sale)) continue;
            var dist = resolveSaleDistrict(sale);
            var amt = parseSaleAmount(sale);
            var grp = getRegionGroupOfDistrict(dist);

            totals.ALL.count += 1;
            totals.ALL.amount += amt;
            if (grp === 'BUSAN') {
                totals.BUSAN.count += 1;
                totals.BUSAN.amount += amt;
            } else if (grp === 'YANGSAN') {
                totals.YANGSAN.count += 1;
                totals.YANGSAN.amount += amt;
            }

            if (!matchesScope(dist, regionScope)) continue;

            scopeTotalAmount += amt;
            scopeTotalCount += 1;
            if (!statsMap[dist]) {
                statsMap[dist] = { name: dist, group: grp, count: 0, amount: 0 };
            }
            statsMap[dist].count += 1;
            statsMap[dist].amount += amt;
        }

        return {
            statsMap: statsMap,
            scopeTotalAmount: scopeTotalAmount,
            scopeTotalCount: scopeTotalCount,
            totals: totals
        };
    }

    function getDefaultDistrictListForScope(scope) {
        if (scope === 'BUSAN') return BUSAN_DISTRICTS;
        if (scope === 'YANGSAN') return YANGSAN_ZONES;
        return ALL_SERVICE_DISTRICTS;
    }

    window.selectSalesRegionScope = function (scope) {
        var nextScope = (scope === 'BUSAN' || scope === 'YANGSAN') ? scope : 'ALL';
        selectedRegionScope = nextScope;
        if (selectedDistrict !== 'ALL' && !matchesScope(selectedDistrict, selectedRegionScope)) {
            selectedDistrict = 'ALL';
        }
        window.renderSalesTable();
    };

    window.selectSalesPeriodPreset = function (preset) {
        selectedPeriodPreset = preset || 'ALL';
        selectedMonth = 'ALL';
        var now = new Date();
        if (preset === 'TODAY') {
            selectedDateStart = formatLocalYmd(now);
            selectedDateEnd = selectedDateStart;
        } else if (preset === 'WEEK') {
            var s = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 6);
            selectedDateStart = formatLocalYmd(s);
            selectedDateEnd = formatLocalYmd(now);
        } else if (preset === 'THIS_MONTH') {
            selectedDateStart = formatLocalYmd(new Date(now.getFullYear(), now.getMonth(), 1));
            selectedDateEnd = formatLocalYmd(new Date(now.getFullYear(), now.getMonth() + 1, 0));
        } else if (preset === 'LAST_MONTH') {
            selectedDateStart = formatLocalYmd(new Date(now.getFullYear(), now.getMonth() - 1, 1));
            selectedDateEnd = formatLocalYmd(new Date(now.getFullYear(), now.getMonth(), 0));
        } else if (preset === 'THIS_YEAR') {
            selectedDateStart = now.getFullYear() + '-01-01';
            selectedDateEnd = now.getFullYear() + '-12-31';
        } else {
            selectedPeriodPreset = 'ALL';
            selectedDateStart = '';
            selectedDateEnd = '';
        }
        window.renderSalesTable();
    };

    window.onSalesDateRangeChange = function () {
        var sEl = document.getElementById('sales-date-start');
        var eEl = document.getElementById('sales-date-end');
        selectedDateStart = sEl ? (sEl.value || '') : '';
        selectedDateEnd = eEl ? (eEl.value || '') : '';
        selectedMonth = 'ALL';
        selectedPeriodPreset = (selectedDateStart || selectedDateEnd) ? 'CUSTOM' : 'ALL';
        window.renderSalesTable();
    };

    window.onSalesFilterChange = function () {
        var monthEl = document.getElementById('sales-month-filter');
        var distEl = document.getElementById('sales-district-filter');
        if (monthEl) {
            var nextMonth = monthEl.value || 'ALL';
            if (nextMonth !== selectedMonth) {
                selectedMonth = nextMonth;
                selectedDateStart = '';
                selectedDateEnd = '';
                selectedPeriodPreset = nextMonth === 'ALL' ? 'ALL' : 'MONTH';
            }
        }
        if (distEl) selectedDistrict = distEl.value || 'ALL';
        window.renderSalesTable();
    };

    window.selectSalesDistrict = function (district) {
        selectedDistrict = (selectedDistrict === district && district !== 'ALL') ? 'ALL' : district;
        var distEl = document.getElementById('sales-district-filter');
        if (distEl) distEl.value = selectedDistrict;
        window.renderSalesTable();
    };

    window.toggleShowAllBusanDistricts = function () {
        showAllDistricts = !showAllDistricts;
        window.renderSalesTable();
    };

    function renderSalesTableWithDistricts() {
        ensureSalesPanelDom();
        var tbody = document.getElementById('sales-table-body');
        if (!tbody) return;
        tbody.innerHTML = '';

        var list = (typeof salesData !== 'undefined' && Array.isArray(salesData)) ? salesData : [];

        // 1) 상단 전체 누적 매출 KPI 유지 (필터와 무관)
        var grandTotal = 0;
        var monthMap = {};
        for (var i = 0; i < list.length; i++) {
            grandTotal += parseSaleAmount(list[i]);
            var ym = extractSaleYearMonth(list[i]);
            if (ym) monthMap[ym] = true;
        }
        var kpiSales = document.getElementById('kpi-total-sales');
        if (kpiSales) kpiSales.innerText = grandTotal.toLocaleString() + ' 원';

        // 2) 월별 필터 옵션 갱신
        var monthEl = document.getElementById('sales-month-filter');
        if (monthEl) {
            var sortedMonths = Object.keys(monthMap).sort(function (a, b) { return b.localeCompare(a); });
            if (selectedMonth !== 'ALL' && !monthMap[selectedMonth]) selectedMonth = 'ALL';
            var monthOpts = ['<option value="ALL">📅 전체 기간 (' + list.length + '건)</option>'];
            for (var mIdx = 0; mIdx < sortedMonths.length; mIdx++) {
                var mVal = sortedMonths[mIdx];
                monthOpts.push('<option value="' + esc(mVal) + '">📅 ' + esc(mVal) + '월</option>');
            }
            monthEl.innerHTML = monthOpts.join('');
            monthEl.value = selectedMonth;
        }

        // 3) 선택 기간 + 선택 권역(전체 / 부산만 / 양산만) 집계
        var bd = computeBreakdown(selectedRegionScope);
        var statsMap = bd.statsMap;
        var scopeTotalAmount = bd.scopeTotalAmount;
        var scopeTotalCount = bd.scopeTotalCount;
        var totals = bd.totals;

        var activeDistricts = Object.keys(statsMap).map(function (k) { return statsMap[k]; }).sort(function (a, b) {
            return (b.amount - a.amount) || (b.count - a.count) || a.name.localeCompare(b.name, 'ko');
        });

        var baseList = getDefaultDistrictListForScope(selectedRegionScope);
        var displayCards = activeDistricts.slice();
        // 양산만 보기는 2개 권역(물금·증산 / 덕계·서창)을 항상 나란히 표시
        if (selectedRegionScope === 'YANGSAN' || showAllDistricts || activeDistricts.length === 0) {
            for (var b = 0; b < baseList.length; b++) {
                var guName = baseList[b];
                if (!statsMap[guName]) {
                    displayCards.push({
                        name: guName,
                        group: getRegionGroupOfDistrict(guName),
                        count: 0,
                        amount: 0
                    });
                }
            }
        }

        // 4) 구/권역 드롭다운 옵션 갱신
        var distEl = document.getElementById('sales-district-filter');
        if (distEl) {
            var optionNames = [];
            var seen = {};
            for (var a = 0; a < activeDistricts.length; a++) {
                optionNames.push(activeDistricts[a].name);
                seen[activeDistricts[a].name] = true;
            }
            for (var g = 0; g < baseList.length; g++) {
                if (!seen[baseList[g]]) {
                    optionNames.push(baseList[g]);
                    seen[baseList[g]] = true;
                }
            }
            if (selectedDistrict !== 'ALL' && !seen[selectedDistrict]) selectedDistrict = 'ALL';

            var scopeAllLabel = selectedRegionScope === 'BUSAN'
                ? '🌊 부산 전체'
                : (selectedRegionScope === 'YANGSAN' ? '⛰️ 양산 전체' : '🗺️ 전체 (부산+양산)');
            var distOpts = ['<option value="ALL">' + scopeAllLabel + ' (' + scopeTotalCount + '건 · ' + scopeTotalAmount.toLocaleString() + '원)</option>'];
            for (var o = 0; o < optionNames.length; o++) {
                var nm = optionNames[o];
                var st = statsMap[nm] || { count: 0, amount: 0 };
                distOpts.push('<option value="' + esc(nm) + '">' + esc(nm) + ' (' + st.count + '건 · ' + st.amount.toLocaleString() + '원)</option>');
            }
            distEl.innerHTML = distOpts.join('');
            distEl.value = selectedDistrict;
        }

        // 5) 3종 권역 탭(같이보기 / 부산만 / 양산만) + 구별 카드 현황판 렌더링
        var summaryEl = document.getElementById('sales-district-summary');
        if (summaryEl) {
            var allAmt = totals.ALL.amount;
            var busanShare = allAmt > 0 ? ((totals.BUSAN.amount / allAmt) * 100).toFixed(1) : '0.0';
            var yangsanShare = allAmt > 0 ? ((totals.YANGSAN.amount / allAmt) * 100).toFixed(1) : '0.0';

            var scopeTabsHtml = [
                '<div class="sales-scope-tabs">',
                '  <button type="button" class="sales-scope-tab ' + (selectedRegionScope === 'ALL' ? 'active-all' : '') + '" onclick="selectSalesRegionScope(\'ALL\')">',
                '    <span class="scope-label"><span>🗺️ 부산 + 양산 같이보기</span><span>100%</span></span>',
                '    <span class="scope-val">' + totals.ALL.amount.toLocaleString() + ' 원</span>',
                '    <span class="scope-sub">총 ' + totals.ALL.count.toLocaleString() + '건 · 전체 권역 합산</span>',
                '  </button>',
                '  <button type="button" class="sales-scope-tab ' + (selectedRegionScope === 'BUSAN' ? 'active-busan' : '') + '" onclick="selectSalesRegionScope(\'BUSAN\')">',
                '    <span class="scope-label"><span>🌊 부산만 따로보기</span><span>' + busanShare + '%</span></span>',
                '    <span class="scope-val">' + totals.BUSAN.amount.toLocaleString() + ' 원</span>',
                '    <span class="scope-sub">부산 ' + totals.BUSAN.count.toLocaleString() + '건 · 16개 구·군</span>',
                '  </button>',
                '  <button type="button" class="sales-scope-tab ' + (selectedRegionScope === 'YANGSAN' ? 'active-yangsan' : '') + '" onclick="selectSalesRegionScope(\'YANGSAN\')">',
                '    <span class="scope-label"><span>⛰️ 양산만 따로보기</span><span>' + yangsanShare + '%</span></span>',
                '    <span class="scope-val">' + totals.YANGSAN.amount.toLocaleString() + ' 원</span>',
                '    <span class="scope-sub">양산 ' + totals.YANGSAN.count.toLocaleString() + '건 · 물금·증산 / 덕계·서창</span>',
                '  </button>',
                '</div>'
            ].join('');

            var periodLabel = getActivePeriodLabel();
            var scopeTitle = selectedRegionScope === 'BUSAN'
                ? '🌊 부산 16개 구·군별 매출 현황'
                : (selectedRegionScope === 'YANGSAN'
                    ? '⛰️ 양산 권역별 매출 현황 (물금·증산 / 덕계·서창)'
                    : '🗺️ 부산·양산 지역별 매출 · 건수 현황');

            var periodPresets = [
                { id: 'ALL', label: '전체 기간' },
                { id: 'TODAY', label: '오늘' },
                { id: 'WEEK', label: '최근 7일' },
                { id: 'THIS_MONTH', label: '이번 달' },
                { id: 'LAST_MONTH', label: '지난 달' },
                { id: 'THIS_YEAR', label: '올해' }
            ];
            var periodChipsHtml = periodPresets.map(function (p) {
                var isAct = selectedPeriodPreset === p.id;
                return '<button type="button" class="sales-period-chip ' + (isAct ? 'active' : '') + '" onclick="selectSalesPeriodPreset(\'' + p.id + '\')">' + p.label + '</button>';
            }).join('');

            var periodBarHtml = [
                '<div class="sales-period-bar">',
                '  <span class="sales-period-title">📅 기간 필터:</span>',
                '  ' + periodChipsHtml,
                '  <span style="color:#cbd5e1; margin:0 2px;">|</span>',
                '  <input type="date" id="sales-date-start" class="sales-date-input" value="' + esc(selectedDateStart) + '" onchange="onSalesDateRangeChange()" title="시작일">',
                '  <span style="font-size:12px; color:#64748b; font-weight:700;">~</span>',
                '  <input type="date" id="sales-date-end" class="sales-date-input" value="' + esc(selectedDateEnd) + '" onchange="onSalesDateRangeChange()" title="종료일">',
                ((selectedDateStart || selectedDateEnd || selectedMonth !== 'ALL')
                    ? '<button type="button" class="sales-period-reset-btn" onclick="selectSalesPeriodPreset(\'ALL\')">✕ 초기화</button>'
                    : ''),
                '</div>'
            ].join('');

            var isYangsanPill = selectedRegionScope === 'YANGSAN' || (selectedDistrict !== 'ALL' && getRegionGroupOfDistrict(selectedDistrict) === 'YANGSAN');
            var activePillHtml;
            if (selectedDistrict === 'ALL') {
                activePillHtml = '<span class="sales-district-pill ' + (isYangsanPill ? 'is-yangsan' : '') + '">📌 ' + esc(periodLabel) + ' 합계: ' + scopeTotalCount.toLocaleString() + '건 · ' + scopeTotalAmount.toLocaleString() + '원</span>';
            } else {
                var curSt = statsMap[selectedDistrict] || { count: 0, amount: 0 };
                activePillHtml = '<span class="sales-district-pill active-filter ' + (isYangsanPill ? 'is-yangsan' : '') + '">🔍 ' + esc(selectedDistrict) + ' 필터 중: ' + curSt.count.toLocaleString() + '건 · ' + curSt.amount.toLocaleString() + '원</span>';
            }

            var allCardName = selectedRegionScope === 'BUSAN'
                ? '🌊 부산 전체'
                : (selectedRegionScope === 'YANGSAN' ? '⛰️ 양산 전체' : '🗺️ 전체 (부산+양산)');
            var allCardSub = selectedRegionScope === 'YANGSAN'
                ? '2개 권역 합계'
                : (activeDistricts.length + '개 지역 발생');

            var cardsHtml = [
                '<button type="button" class="district-stat-card ' + (selectedRegionScope === 'YANGSAN' ? 'is-yangsan ' : '') + (selectedDistrict === 'ALL' ? 'active' : '') + '" onclick="selectSalesDistrict(\'ALL\')">',
                '  <div class="district-stat-top">',
                '    <span class="district-stat-name">' + allCardName + '</span>',
                '    <span class="district-stat-share">100%</span>',
                '  </div>',
                '  <div class="district-stat-amount">' + scopeTotalAmount.toLocaleString() + ' 원</div>',
                '  <div class="district-stat-meta">',
                '    <span class="district-stat-count">총 ' + scopeTotalCount.toLocaleString() + '건</span>',
                '    <span>' + allCardSub + '</span>',
                '  </div>',
                '  <div class="district-bar-track"><div class="district-bar-fill" style="width:100%;"></div></div>',
                '</button>'
            ].join('');

            var rankEmojis = ['🥇 ', '🥈 ', '🥉 '];
            for (var c = 0; c < displayCards.length; c++) {
                var cardSt = displayCards[c];
                var sharePct = scopeTotalAmount > 0 ? ((cardSt.amount / scopeTotalAmount) * 100) : 0;
                var shareText = sharePct > 0 ? (sharePct.toFixed(1) + '%') : '0%';
                var avgAmt = cardSt.count > 0 ? Math.round(cardSt.amount / cardSt.count) : 0;
                var rankTag = (cardSt.amount > 0 && c < 3) ? rankEmojis[c] : '';
                var isSelected = selectedDistrict === cardSt.name;
                var isYsCard = getRegionGroupOfDistrict(cardSt.name) === 'YANGSAN';
                var safeArg = cardSt.name.replace(/'/g, "\\'");
                cardsHtml += [
                    '<button type="button" class="district-stat-card ' + (isYsCard ? 'is-yangsan ' : '') + (isSelected ? 'active ' : '') + (cardSt.count === 0 ? 'is-empty' : '') + '" onclick="selectSalesDistrict(\'' + safeArg + '\')">',
                    '  <div class="district-stat-top">',
                    '    <span class="district-stat-name">' + rankTag + esc(cardSt.name) + '</span>',
                    '    <span class="district-stat-share">' + shareText + '</span>',
                    '  </div>',
                    '  <div class="district-stat-amount">' + cardSt.amount.toLocaleString() + ' 원</div>',
                    '  <div class="district-stat-meta">',
                    '    <span class="district-stat-count">' + cardSt.count.toLocaleString() + '건</span>',
                    '    <span>' + (cardSt.count > 0 ? ('평균 ' + avgAmt.toLocaleString() + '원') : '매출 없음') + '</span>',
                    '  </div>',
                    '  <div class="district-bar-track"><div class="district-bar-fill" style="width:' + Math.min(100, sharePct).toFixed(1) + '%;"></div></div>',
                    '</button>'
                ].join('');
            }

            var toggleBtnHtml = '';
            if (selectedRegionScope !== 'YANGSAN') {
                var toggleLabel = showAllDistricts
                    ? '📊 매출 발생 지역만 보기'
                    : (selectedRegionScope === 'BUSAN' ? '🌊 부산 16개 구 전체 보기' : '🗺️ 부산·양산 18개 권역 전체 보기');
                toggleBtnHtml = '<button type="button" class="sales-district-toggle-btn" onclick="toggleShowAllBusanDistricts()">' + toggleLabel + '</button>';
            }

            summaryEl.innerHTML = [
                periodBarHtml,
                scopeTabsHtml,
                '<div class="sales-district-header">',
                '  <div class="sales-district-title-wrap">',
                '    <span class="sales-district-title">' + scopeTitle + '</span>',
                '    ' + activePillHtml,
                '  </div>',
                '  <div class="sales-district-actions">',
                (selectedDistrict !== 'ALL' ? '<button type="button" class="sales-district-toggle-btn" onclick="selectSalesDistrict(\'ALL\')">✕ 세부 지역 필터 해제</button>' : ''),
                '    ' + toggleBtnHtml,
                '  </div>',
                '</div>',
                '<div class="sales-district-grid">' + cardsHtml + '</div>'
            ].join('');
        }

        // 6) 선택된 기간 + 권역 + 세부 구/권역 필터 적용 테이블 렌더링 (원본 인덱스 origIdx 유지)
        var visibleCount = 0;
        var hasEditFn = typeof window.openEditSaleModal === 'function';
        for (var idx = 0; idx < list.length; idx++) {
            var sale = list[idx];
            if (!sale) continue;
            if (!matchesActivePeriod(sale)) continue;
            var rowDist = resolveSaleDistrict(sale);
            if (!matchesScope(rowDist, selectedRegionScope)) continue;
            if (selectedDistrict !== 'ALL' && rowDist !== selectedDistrict) continue;

            visibleCount += 1;
            var finalVal = parseSaleAmount(sale);
            var tip = resolveSalePickupTooltip(sale);
            var badgeCls = getRegionGroupOfDistrict(rowDist) === 'YANGSAN'
                ? 'is-yangsan'
                : (rowDist === '기타/미분류' ? 'is-etc' : '');
            var editBtnHtml = hasEditFn
                ? '<button type="button" class="btn-action btn-gold" style="padding:4px 8px; font-size:11px;" onclick="openEditSaleModal(' + idx + ')">✏️ 수정</button>'
                : '';

            var tr = document.createElement('tr');
            tr.innerHTML = [
                '<td>' + esc(sale.date || '-') + '</td>',
                '<td><b>' + esc(sale.id || 'ORD') + '</b></td>',
                '<td><span class="district-badge-cell ' + badgeCls + '" title="' + esc(tip) + '">' + esc(rowDist) + '</span></td>',
                '<td>' + esc(sale.type || '🏥 병원 진료 동행') + '</td>',
                '<td><b>' + esc(sale.owner || '보호자') + '</b></td>',
                '<td>' + esc(sale.price || '35,000원') + '</td>',
                '<td><span style="color:#ef4444; font-weight:bold;">' + esc(sale.discount || '0원') + '</span></td>',
                '<td><b style="color:#f59e0b;">' + finalVal.toLocaleString() + ' 원</b></td>',
                '<td>' + esc(sale.method || '💳 카드 가결제') + '</td>',
                '<td>',
                '  <div style="display:flex; align-items:center; gap:8px;">',
                '    <span class="badge badge-active">' + esc(sale.status || '정산 완료') + '</span>',
                '    ' + editBtnHtml,
                '    <button type="button" class="btn-action btn-danger" style="padding:4px 8px; font-size:11px;" onclick="deleteSaleItem(' + idx + ')">🗑️ 삭제</button>',
                '  </div>',
                '</td>'
            ].join('');
            tbody.appendChild(tr);
        }

        if (visibleCount === 0) {
            var scopeTxt = selectedRegionScope === 'BUSAN' ? '부산' : (selectedRegionScope === 'YANGSAN' ? '양산' : '전체');
            var emptyLabel = selectedDistrict === 'ALL' ? scopeTxt : selectedDistrict;
            var emptyTr = document.createElement('tr');
            emptyTr.innerHTML = '<td colspan="10" style="text-align:center; padding:26px; color:#64748b; font-weight:600;">선택한 지역(' + esc(emptyLabel) + ') · 기간에 해당하는 매출 내역이 없습니다.</td>';
            tbody.appendChild(emptyTr);
        }
    }

    function csvEscape(v) {
        return '"' + String(v == null ? '' : v).replace(/"/g, '""') + '"';
    }

    function downloadCsv(filename, headers, rows) {
        var lines = [headers.map(csvEscape).join(',')];
        for (var i = 0; i < rows.length; i++) {
            lines.push(rows[i].map(csvEscape).join(','));
        }
        var blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
        var url = URL.createObjectURL(blob);
        var a = document.createElement('a');
        a.href = url;
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
    }

    window.exportSalesCsvReport = function () {
        var list = (typeof salesData !== 'undefined' && Array.isArray(salesData)) ? salesData : [];
        var filtered = [];
        for (var i = 0; i < list.length; i++) {
            var s = list[i];
            if (!s) continue;
            if (!matchesActivePeriod(s)) continue;
            var d = resolveSaleDistrict(s);
            if (!matchesScope(d, selectedRegionScope)) continue;
            if (selectedDistrict !== 'ALL' && d !== selectedDistrict) continue;
            filtered.push({ sale: s, dist: d, matched: findMatchedOrder(s) });
        }
        if (filtered.length === 0) {
            alert('내보낼 매출 정산 내역이 없습니다.');
            return;
        }
        var headers = [
            '결제 일시', '오더 ID', '권역', '세부 지역(구/권역)', '픽업 주소', '목적지 병원',
            '서비스 종류', '고객명/아이이름', '원래 가격', '포인트 차감',
            '예상 왕복거리(km)', '거리요금(원)', '최종 결제 금액(원)', '결제 수단', '정산 상태'
        ];
        var sumFinal = 0;
        var sumDistFee = 0;
        var rows = filtered.map(function (entry) {
            var sale = entry.sale;
            var m = entry.matched || {};
            var amt = parseSaleAmount(sale);
            var distKm = Number(m.estimatedRoundTripKm) || 0;
            var distFee = Number(m.distanceSurcharge) || 0;
            sumFinal += amt;
            sumDistFee += distFee;
            return [
                sale.date || '-',
                sale.id || '',
                getRegionGroupLabel(getRegionGroupOfDistrict(entry.dist)),
                entry.dist,
                resolveSalePickupTooltip(sale) || '',
                m.hospital || sale.hospital || '',
                sale.type || '병원 진료 동행',
                sale.owner || '',
                sale.price || '',
                sale.discount || '0 원',
                distKm > 0 ? distKm.toFixed(1) : '',
                distFee,
                amt,
                sale.method || '카드 자동 가결제',
                sale.status || '정산 완료'
            ];
        });
        rows.push([
            '합계 (' + filtered.length + '건)',
            getActivePeriodLabel(),
            selectedRegionScope === 'BUSAN' ? '부산' : (selectedRegionScope === 'YANGSAN' ? '양산' : '부산+양산'),
            selectedDistrict === 'ALL' ? '전체' : selectedDistrict,
            '', '', '', '', '', '', '',
            sumDistFee,
            sumFinal,
            '', ''
        ]);
        var periodTag = getActivePeriodFilenameTag();
        var scopeTag = selectedRegionScope === 'BUSAN' ? '_부산' : (selectedRegionScope === 'YANGSAN' ? '_양산' : '');
        var distTag = selectedDistrict !== 'ALL' ? ('_' + selectedDistrict) : scopeTag;
        downloadCsv('발자국동행_매출정산' + periodTag + distTag + '.csv', headers, rows);
    };

    window.exportDistrictSalesCsvReport = function () {
        var bd = computeBreakdown(selectedRegionScope);
        if (bd.scopeTotalCount === 0) {
            alert('집계할 매출 내역이 없습니다.');
            return;
        }
        var statsMap = bd.statsMap;
        var baseList = getDefaultDistrictListForScope(selectedRegionScope);
        var rowsData = [];
        var seen = {};
        Object.keys(statsMap)
            .map(function (k) { return statsMap[k]; })
            .sort(function (a, b) { return (b.amount - a.amount) || (b.count - a.count) || a.name.localeCompare(b.name, 'ko'); })
            .forEach(function (st) { rowsData.push(st); seen[st.name] = true; });
        baseList.forEach(function (gu) {
            if (!seen[gu]) rowsData.push({ name: gu, group: getRegionGroupOfDistrict(gu), count: 0, amount: 0 });
        });

        var headers = ['순위', '권역', '세부 지역(구/권역)', '건수', '매출 합계(원)', '건당 평균(원)', '매출 비중(%)'];
        var rows = rowsData.map(function (st, idx) {
            var avg = st.count > 0 ? Math.round(st.amount / st.count) : 0;
            var pct = bd.scopeTotalAmount > 0 ? ((st.amount / bd.scopeTotalAmount) * 100).toFixed(1) : '0.0';
            return [
                st.count > 0 ? (idx + 1) : '-',
                getRegionGroupLabel(getRegionGroupOfDistrict(st.name)),
                st.name,
                st.count,
                st.amount,
                avg,
                pct + '%'
            ];
        });
        var avgTotal = bd.scopeTotalCount > 0 ? Math.round(bd.scopeTotalAmount / bd.scopeTotalCount) : 0;
        var totalScopeLabel = selectedRegionScope === 'BUSAN' ? '부산 전체' : (selectedRegionScope === 'YANGSAN' ? '양산 전체' : '부산+양산 전체');
        rows.push(['합계', totalScopeLabel, getActivePeriodLabel(), bd.scopeTotalCount, bd.scopeTotalAmount, avgTotal, '100.0%']);

        var periodTag = getActivePeriodFilenameTag();
        var scopeTag = selectedRegionScope === 'BUSAN' ? '_부산' : (selectedRegionScope === 'YANGSAN' ? '_양산' : '_부산양산전체');
        downloadCsv('발자국동행_지역별매출집계' + scopeTag + periodTag + '.csv', headers, rows);
    };

    function loadRemoteHospitalManagerScript() {
        if (window.__baldongHospitalRemoteManagerLoaded) return;
        if (document.querySelector('script[src*="hospital_remote_manager.js"]')) return;
        var s = document.createElement('script');
        s.src = 'hospital_remote_manager.js?v=1';
        s.async = false;
        document.body.appendChild(s);
    }

    function bootstrapSalesDistrictAnalytics() {
        injectStyles();
        ensureSalesPanelDom();
        window.renderSalesTable = renderSalesTableWithDistricts;
        window.renderSalesTable.__baldongMobileWrapped = true;
        window.renderSalesTable();
        loadRemoteHospitalManagerScript();

        window.addEventListener('baldong:orders-synced', function () {
            window.renderSalesTable();
        });
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', bootstrapSalesDistrictAnalytics);
    } else {
        bootstrapSalesDistrictAnalytics();
    }
})();
