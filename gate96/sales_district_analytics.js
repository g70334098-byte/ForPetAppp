/**
 * 🗺️ 발자국동행 관리자 포털 — 매출/정산 구·군별 건수 & 매출 분석 모듈
 * - 부산 16개 구·군 + 인근 경남/울산 지역 자동 분류 (픽업 주소 우선, 미등록 시 병원명 폴백)
 * - 구별 건수 / 매출 합계 / 매출 비중(%) / 건당 평균 단가 실시간 카드 현황판
 * - 카드 또는 드롭다운 클릭 시 해당 구 매출 내역 즉시 필터링 + 월별 기간 필터 지원
 * - 구별 집계 엑셀(CSV) 다운로드 + 기존 매출 엑셀 보고서에 지역(구/군) 열 자동 추가
 */
(function () {
    'use strict';

    if (window.__baldongSalesDistrictLoaded) return;
    window.__baldongSalesDistrictLoaded = true;

    var BUSAN_DISTRICTS = [
        '강서구', '사하구', '사상구', '북구', '부산진구', '해운대구', '수영구', '남구',
        '동래구', '연제구', '금정구', '기장군', '동구', '서구', '중구', '영도구', '양산시'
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
        { name: '양산시', exact: ['양산시', '경남 양산', '경상남도 양산'], keywords: ['양산', '물금', '증산', '석산', '범어', '사송', '동면', '양주동', '남부동', '북부동', '중부동', '북정동', '신기동', '덕계', '평산', '서창', '웅상', '소주동', '주남동', '상북', '하북', '원동'] },
        { name: '김해시', exact: ['김해시'], keywords: ['김해', '장유', '율하', '내외동', '삼계동', '구산동'] },
        { name: '창원시', exact: ['창원시'], keywords: ['창원', '진해', '마산'] },
        { name: '울산시', exact: ['울산광역시', '울산시'], keywords: ['울산'] }
    ];

    var selectedDistrict = 'ALL';
    var selectedMonth = 'ALL';
    var showAllBusanDistricts = false;

    function esc(v) {
        if (typeof window.escapeHtml === 'function') return window.escapeHtml(v);
        return String(v == null ? '' : v)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function parseDistrictSingleText(rawText) {
        var text = String(rawText || '').trim();
        if (!text || text.indexOf('주소 미등록') !== -1) return '';

        var i, j, rule;
        for (i = 0; i < DISTRICT_RULES.length; i++) {
            rule = DISTRICT_RULES[i];
            for (j = 0; j < rule.exact.length; j++) {
                if (text.indexOf(rule.exact[j]) !== -1) return rule.name;
            }
        }

        var guMatch = text.match(/(?:부산광역시|부산시|부산|경상남도|경남|울산광역시|울산)?\s*([가-힣]{1,4}(?:구|군))(?:\s|$|,|\()/);
        if (guMatch && guMatch[1] && guMatch[1] !== '시구' && guMatch[1] !== '자치구') {
            return guMatch[1];
        }

        for (i = 0; i < DISTRICT_RULES.length; i++) {
            rule = DISTRICT_RULES[i];
            for (j = 0; j < rule.keywords.length; j++) {
                if (text.indexOf(rule.keywords[j]) !== -1) return rule.name;
            }
        }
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
        if (sale.district && sale.district !== '기타/미분류') return sale.district;

        var pickup = sale.pickup || '';
        var hospital = sale.hospital || '';
        var matched = findMatchedOrder(sale);
        if (matched) {
            if (!pickup || pickup.indexOf('주소 미등록') !== -1) pickup = matched.pickup || pickup;
            if (!hospital) hospital = matched.hospital || hospital;
        }

        var fromPickup = parseDistrictSingleText(pickup);
        if (fromPickup) return fromPickup;
        var fromHospital = parseDistrictSingleText(hospital);
        if (fromHospital) return fromHospital;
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

    function extractSaleYearMonth(sale) {
        if (!sale) return '';
        var dateStr = String(sale.date || '');
        var m = dateStr.match(/(20\d{2})[-./](\d{1,2})/);
        if (m) return m[1] + '-' + (m[2].length === 1 ? '0' + m[2] : m[2]);
        var ts = Number(sale.createdAt) || 0;
        if (ts > 0) {
            var dt = new Date(ts);
            if (!isNaN(dt.getTime())) {
                var mo = String(dt.getMonth() + 1);
                return dt.getFullYear() + '-' + (mo.length === 1 ? '0' + mo : mo);
            }
        }
        return '';
    }

    function injectStyles() {
        if (document.getElementById('baldong-sales-district-styles')) return;
        var style = document.createElement('style');
        style.id = 'baldong-sales-district-styles';
        style.textContent = [
            '.sales-filter-controls { display:flex; flex-wrap:wrap; align-items:center; gap:8px; }',
            '.sales-filter-select { padding:8px 12px; border:1px solid #cbd5e1; border-radius:10px; background:#ffffff; color:#0f172a; font-size:12.5px; font-weight:700; cursor:pointer; outline:none; }',
            '.sales-filter-select:focus { border-color:#0284c7; }',
            '.sales-district-section { background:#f8fafc; border:1px solid #e2e8f0; border-radius:14px; padding:14px 16px; margin-bottom:16px; }',
            '.sales-district-header { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:10px; margin-bottom:12px; }',
            '.sales-district-title-wrap { display:flex; flex-wrap:wrap; align-items:center; gap:8px; }',
            '.sales-district-title { font-size:14px; font-weight:800; color:#0f172a; }',
            '.sales-district-pill { display:inline-flex; align-items:center; gap:5px; padding:4px 10px; border-radius:999px; font-size:11.5px; font-weight:700; background:#e0f2fe; color:#0369a1; }',
            '.sales-district-pill.active-filter { background:#0284c7; color:#ffffff; }',
            '.sales-district-actions { display:flex; flex-wrap:wrap; align-items:center; gap:6px; }',
            '.sales-district-toggle-btn { padding:6px 11px; border-radius:8px; border:1px solid #cbd5e1; background:#ffffff; color:#334155; font-size:11.5px; font-weight:700; cursor:pointer; transition:all 0.15s ease; }',
            '.sales-district-toggle-btn:hover { border-color:#0284c7; color:#0284c7; }',
            '.sales-district-grid { display:grid; grid-template-columns:repeat(auto-fill, minmax(170px, 1fr)); gap:10px; }',
            '.district-stat-card { background:#ffffff; border:1.5px solid #e2e8f0; border-radius:12px; padding:11px 12px; cursor:pointer; transition:all 0.16s ease; text-align:left; display:flex; flex-direction:column; gap:5px; width:100%; }',
            '.district-stat-card:hover { border-color:#38bdf8; transform:translateY(-1px); box-shadow:0 4px 10px rgba(2,132,199,0.10); }',
            '.district-stat-card.active { border-color:#0284c7; background:#f0f9ff; box-shadow:0 4px 12px rgba(2,132,199,0.18); }',
            '.district-stat-card.is-empty { opacity:0.56; background:#f8fafc; }',
            '.district-stat-top { display:flex; justify-content:space-between; align-items:center; gap:6px; }',
            '.district-stat-name { font-size:13px; font-weight:800; color:#0f172a; }',
            '.district-stat-share { font-size:10.5px; font-weight:800; padding:2px 6px; border-radius:999px; background:#eff6ff; color:#1d4ed8; white-space:nowrap; }',
            '.district-stat-card.active .district-stat-share { background:#0284c7; color:#ffffff; }',
            '.district-stat-amount { font-size:15px; font-weight:800; color:#d97706; font-variant-numeric:tabular-nums; }',
            '.district-stat-meta { display:flex; justify-content:space-between; align-items:center; font-size:11px; color:#475569; font-weight:600; }',
            '.district-stat-count { color:#0f172a; font-weight:800; }',
            '.district-bar-track { width:100%; height:5px; background:#e2e8f0; border-radius:999px; overflow:hidden; margin-top:2px; }',
            '.district-bar-fill { height:100%; background:linear-gradient(90deg, #0284c7, #38bdf8); border-radius:999px; }',
            '.district-badge-cell { display:inline-block; padding:3px 8px; border-radius:999px; font-size:11px; font-weight:800; background:#e0f2fe; color:#0369a1; white-space:nowrap; }',
            '.district-badge-cell.is-etc { background:#f1f5f9; color:#64748b; }',
            '@media (max-width:768px) { .sales-district-grid { grid-template-columns:repeat(2, 1fr); gap:8px; } .district-stat-card { padding:9px 10px; } .district-stat-amount { font-size:13.5px; } }'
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
            distSelect.title = '구/군별 매출 필터';
            distSelect.innerHTML = '<option value="ALL">🗺️ 전체 구/군</option>';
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

        // 2) 구/군별 매출 요약 현황판 컨테이너 삽입
        var table = panel.querySelector('table');
        if (table && !document.getElementById('sales-district-summary')) {
            var summaryDiv = document.createElement('div');
            summaryDiv.id = 'sales-district-summary';
            summaryDiv.className = 'sales-district-section';
            table.parentNode.insertBefore(summaryDiv, table);
        }

        // 3) 테이블 헤더에 '지역 (구/군)' 열 추가 (오더 ID 바로 다음)
        if (table) {
            var headRow = table.querySelector('thead tr');
            if (headRow && !headRow.querySelector('th[data-district-col="1"]')) {
                var th = document.createElement('th');
                th.setAttribute('data-district-col', '1');
                th.textContent = '지역 (구/군)';
                var refTh = headRow.children[2] || null;
                headRow.insertBefore(th, refTh);
            }
        }
    }

    function computeBreakdown(monthFilter) {
        var list = (typeof salesData !== 'undefined' && Array.isArray(salesData)) ? salesData : [];
        var statsMap = {};
        var periodTotalAmount = 0;
        var periodTotalCount = 0;

        for (var i = 0; i < list.length; i++) {
            var sale = list[i];
            if (!sale) continue;
            if (monthFilter && monthFilter !== 'ALL') {
                if (extractSaleYearMonth(sale) !== monthFilter) continue;
            }
            var dist = resolveSaleDistrict(sale);
            var amt = parseSaleAmount(sale);
            periodTotalAmount += amt;
            periodTotalCount += 1;
            if (!statsMap[dist]) {
                statsMap[dist] = { name: dist, count: 0, amount: 0 };
            }
            statsMap[dist].count += 1;
            statsMap[dist].amount += amt;
        }
        return {
            statsMap: statsMap,
            periodTotalAmount: periodTotalAmount,
            periodTotalCount: periodTotalCount
        };
    }

    window.onSalesFilterChange = function () {
        var monthEl = document.getElementById('sales-month-filter');
        var distEl = document.getElementById('sales-district-filter');
        if (monthEl) selectedMonth = monthEl.value || 'ALL';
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
        showAllBusanDistricts = !showAllBusanDistricts;
        window.renderSalesTable();
    };

    function renderSalesTableWithDistricts() {
        ensureSalesPanelDom();
        var tbody = document.getElementById('sales-table-body');
        if (!tbody) return;
        tbody.innerHTML = '';

        var list = (typeof salesData !== 'undefined' && Array.isArray(salesData)) ? salesData : [];

        // 1) 전체 누적 매출 KPI 업데이트 (필터와 무관하게 전체 매출 유지)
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

        // 3) 선택 기간 기준 구/군별 매출 집계
        var bd = computeBreakdown(selectedMonth);
        var statsMap = bd.statsMap;
        var periodTotalAmount = bd.periodTotalAmount;
        var periodTotalCount = bd.periodTotalCount;

        var activeDistricts = Object.keys(statsMap).map(function (k) { return statsMap[k]; }).sort(function (a, b) {
            return (b.amount - a.amount) || (b.count - a.count) || a.name.localeCompare(b.name, 'ko');
        });

        var displayCards = activeDistricts.slice();
        if (showAllBusanDistricts || activeDistricts.length === 0) {
            for (var b = 0; b < BUSAN_DISTRICTS.length; b++) {
                var guName = BUSAN_DISTRICTS[b];
                if (!statsMap[guName]) {
                    displayCards.push({ name: guName, count: 0, amount: 0 });
                }
            }
        }

        // 4) 구/군 드롭다운 옵션 갱신
        var distEl = document.getElementById('sales-district-filter');
        if (distEl) {
            var optionNames = [];
            var seen = {};
            for (var a = 0; a < activeDistricts.length; a++) {
                optionNames.push(activeDistricts[a].name);
                seen[activeDistricts[a].name] = true;
            }
            for (var g = 0; g < BUSAN_DISTRICTS.length; g++) {
                if (!seen[BUSAN_DISTRICTS[g]]) {
                    optionNames.push(BUSAN_DISTRICTS[g]);
                    seen[BUSAN_DISTRICTS[g]] = true;
                }
            }
            if (selectedDistrict !== 'ALL' && !seen[selectedDistrict]) selectedDistrict = 'ALL';

            var distOpts = ['<option value="ALL">🗺️ 전체 구/군 (' + periodTotalCount + '건 · ' + periodTotalAmount.toLocaleString() + '원)</option>'];
            for (var o = 0; o < optionNames.length; o++) {
                var nm = optionNames[o];
                var st = statsMap[nm] || { count: 0, amount: 0 };
                distOpts.push('<option value="' + esc(nm) + '">' + esc(nm) + ' (' + st.count + '건 · ' + st.amount.toLocaleString() + '원)</option>');
            }
            distEl.innerHTML = distOpts.join('');
            distEl.value = selectedDistrict;
        }

        // 5) 구/군별 요약 현황판 카드 렌더링
        var summaryEl = document.getElementById('sales-district-summary');
        if (summaryEl) {
            var periodLabel = selectedMonth === 'ALL' ? '전체 기간' : (selectedMonth + '월');
            var activePillHtml;
            if (selectedDistrict === 'ALL') {
                activePillHtml = '<span class="sales-district-pill">📌 ' + esc(periodLabel) + ' 합계: ' + periodTotalCount.toLocaleString() + '건 · ' + periodTotalAmount.toLocaleString() + '원</span>';
            } else {
                var curSt = statsMap[selectedDistrict] || { count: 0, amount: 0 };
                activePillHtml = '<span class="sales-district-pill active-filter">🔍 ' + esc(selectedDistrict) + ' 필터 중: ' + curSt.count.toLocaleString() + '건 · ' + curSt.amount.toLocaleString() + '원</span>';
            }

            var cardsHtml = [
                '<button type="button" class="district-stat-card ' + (selectedDistrict === 'ALL' ? 'active' : '') + '" onclick="selectSalesDistrict(\'ALL\')">',
                '  <div class="district-stat-top">',
                '    <span class="district-stat-name">🗺️ 전체 구/군</span>',
                '    <span class="district-stat-share">100%</span>',
                '  </div>',
                '  <div class="district-stat-amount">' + periodTotalAmount.toLocaleString() + ' 원</div>',
                '  <div class="district-stat-meta">',
                '    <span class="district-stat-count">총 ' + periodTotalCount.toLocaleString() + '건</span>',
                '    <span>' + activeDistricts.length + '개 지역</span>',
                '  </div>',
                '  <div class="district-bar-track"><div class="district-bar-fill" style="width:100%;"></div></div>',
                '</button>'
            ].join('');

            var rankEmojis = ['🥇 ', '🥈 ', '🥉 '];
            for (var c = 0; c < displayCards.length; c++) {
                var cardSt = displayCards[c];
                var sharePct = periodTotalAmount > 0 ? ((cardSt.amount / periodTotalAmount) * 100) : 0;
                var shareText = sharePct > 0 ? (sharePct.toFixed(1) + '%') : '0%';
                var avgAmt = cardSt.count > 0 ? Math.round(cardSt.amount / cardSt.count) : 0;
                var rankTag = (cardSt.amount > 0 && c < 3) ? rankEmojis[c] : '';
                var isSelected = selectedDistrict === cardSt.name;
                var safeArg = cardSt.name.replace(/'/g, "\\'");
                cardsHtml += [
                    '<button type="button" class="district-stat-card ' + (isSelected ? 'active ' : '') + (cardSt.count === 0 ? 'is-empty' : '') + '" onclick="selectSalesDistrict(\'' + safeArg + '\')">',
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

            summaryEl.innerHTML = [
                '<div class="sales-district-header">',
                '  <div class="sales-district-title-wrap">',
                '    <span class="sales-district-title">🗺️ 지역별(부산·양산) 매출 · 건수 현황</span>',
                '    ' + activePillHtml,
                '  </div>',
                '  <div class="sales-district-actions">',
                (selectedDistrict !== 'ALL' ? '<button type="button" class="sales-district-toggle-btn" onclick="selectSalesDistrict(\'ALL\')">✕ 지역 필터 해제</button>' : ''),
                '    <button type="button" class="sales-district-toggle-btn" onclick="toggleShowAllBusanDistricts()">' + (showAllBusanDistricts ? '📊 매출 발생 지역만 보기' : '🗺️ 부산·양산 17개 지역 전체 보기') + '</button>',
                '  </div>',
                '</div>',
                '<div class="sales-district-grid">' + cardsHtml + '</div>'
            ].join('');
        }

        // 6) 필터 적용 테이블 렌더링 (원본 salesData 인덱스 origIdx 유지)
        var visibleCount = 0;
        var hasEditFn = typeof window.openEditSaleModal === 'function';
        for (var idx = 0; idx < list.length; idx++) {
            var sale = list[idx];
            if (!sale) continue;
            if (selectedMonth !== 'ALL' && extractSaleYearMonth(sale) !== selectedMonth) continue;
            var rowDist = resolveSaleDistrict(sale);
            if (selectedDistrict !== 'ALL' && rowDist !== selectedDistrict) continue;

            visibleCount += 1;
            var finalVal = parseSaleAmount(sale);
            var tip = resolveSalePickupTooltip(sale);
            var editBtnHtml = hasEditFn
                ? '<button type="button" class="btn-action btn-gold" style="padding:4px 8px; font-size:11px;" onclick="openEditSaleModal(' + idx + ')">✏️ 수정</button>'
                : '';

            var tr = document.createElement('tr');
            tr.innerHTML = [
                '<td>' + esc(sale.date || '-') + '</td>',
                '<td><b>' + esc(sale.id || 'ORD') + '</b></td>',
                '<td><span class="district-badge-cell ' + (rowDist === '기타/미분류' ? 'is-etc' : '') + '" title="' + esc(tip) + '">' + esc(rowDist) + '</span></td>',
                '<td>' + esc(sale.type || '🏥 병원 진료 동행') + '</td>',
                '<td><b>' + esc(sale.owner || '보호자') + '</b></td>',
                '<td>' + esc(sale.price || '33,000원') + '</td>',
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
            var emptyTr = document.createElement('tr');
            emptyTr.innerHTML = '<td colspan="10" style="text-align:center; padding:26px; color:#64748b; font-weight:600;">선택한 지역(' + esc(selectedDistrict === 'ALL' ? '전체' : selectedDistrict) + ') · 기간에 해당하는 매출 내역이 없습니다.</td>';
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
            if (selectedMonth !== 'ALL' && extractSaleYearMonth(s) !== selectedMonth) continue;
            if (selectedDistrict !== 'ALL' && resolveSaleDistrict(s) !== selectedDistrict) continue;
            filtered.push(s);
        }
        if (filtered.length === 0) {
            alert('내보낼 매출 정산 내역이 없습니다.');
            return;
        }
        var headers = ['결제 일시', '오더 ID', '지역(구/군)', '서비스 종류', '고객명/아이이름', '원래 가격', '포인트 차감', '최종 결제 금액(원)', '결제 수단', '정산 상태'];
        var rows = filtered.map(function (sale) {
            return [
                sale.date || '-',
                sale.id || '',
                resolveSaleDistrict(sale),
                sale.type || '병원 진료 동행',
                sale.owner || '',
                sale.price || '',
                sale.discount || '0 원',
                parseSaleAmount(sale),
                sale.method || '카드 자동 가결제',
                sale.status || '정산 완료'
            ];
        });
        var todayStr = new Date().toISOString().slice(0, 10).replace(/-/g, '');
        var monthTag = selectedMonth !== 'ALL' ? ('_' + selectedMonth) : '';
        var distTag = selectedDistrict !== 'ALL' ? ('_' + selectedDistrict) : '';
        downloadCsv('발자국동행_매출정산' + monthTag + distTag + '_' + todayStr + '.csv', headers, rows);
    };

    window.exportDistrictSalesCsvReport = function () {
        var bd = computeBreakdown(selectedMonth);
        if (bd.periodTotalCount === 0) {
            alert('집계할 매출 내역이 없습니다.');
            return;
        }
        var statsMap = bd.statsMap;
        var rowsData = [];
        var seen = {};
        Object.keys(statsMap)
            .map(function (k) { return statsMap[k]; })
            .sort(function (a, b) { return (b.amount - a.amount) || (b.count - a.count) || a.name.localeCompare(b.name, 'ko'); })
            .forEach(function (st) { rowsData.push(st); seen[st.name] = true; });
        BUSAN_DISTRICTS.forEach(function (gu) {
            if (!seen[gu]) rowsData.push({ name: gu, count: 0, amount: 0 });
        });

        var headers = ['순위', '지역(구/군)', '건수', '매출 합계(원)', '건당 평균(원)', '매출 비중(%)'];
        var rows = rowsData.map(function (st, idx) {
            var avg = st.count > 0 ? Math.round(st.amount / st.count) : 0;
            var pct = bd.periodTotalAmount > 0 ? ((st.amount / bd.periodTotalAmount) * 100).toFixed(1) : '0.0';
            return [st.count > 0 ? (idx + 1) : '-', st.name, st.count, st.amount, avg, pct + '%'];
        });
        var avgTotal = bd.periodTotalCount > 0 ? Math.round(bd.periodTotalAmount / bd.periodTotalCount) : 0;
        rows.push(['합계', '전체 구/군', bd.periodTotalCount, bd.periodTotalAmount, avgTotal, '100.0%']);

        var todayStr = new Date().toISOString().slice(0, 10).replace(/-/g, '');
        var monthTag = selectedMonth !== 'ALL' ? ('_' + selectedMonth) : '_전체기간';
        downloadCsv('발자국동행_구별매출집계' + monthTag + '_' + todayStr + '.csv', headers, rows);
    };

    function bootstrapSalesDistrictAnalytics() {
        injectStyles();
        ensureSalesPanelDom();
        window.renderSalesTable = renderSalesTableWithDistricts;
        window.renderSalesTable.__baldongMobileWrapped = true;
        window.renderSalesTable();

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
