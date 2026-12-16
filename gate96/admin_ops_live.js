/**
 * 🛡️ 발자국동행 웹 관리자 포털 실시간 관제 확장 모듈 (v1.0.271)
 * - #1 🚨 가드 현장 응급 SOS 실시간 수신 배너 & 처리 완료
 * - #2 💸 가드 주간 정산 입금 신청 승인("입금 완료") / 반려("반려")
 * - #3 🟢 가드 출근/운행 가능 상태(ON/OFF) 실시간 표시
 */
(function () {
    'use strict';

    var sosAlertsCache = [];
    var settlementReqsCache = [];
    var guardOnlineMap = {};
    var listenersAttached = false;

    function escHtml(str) {
        return String(str || '')
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function fmtMoney(n) {
        var num = Number(n) || 0;
        return num.toLocaleString('ko-KR') + '원';
    }

    function fmtTime(ms) {
        if (!ms) return '-';
        try {
            var d = new Date(Number(ms));
            var mm = String(d.getMonth() + 1).padStart(2, '0');
            var dd = String(d.getDate()).padStart(2, '0');
            var hh = String(d.getHours()).padStart(2, '0');
            var mi = String(d.getMinutes()).padStart(2, '0');
            return mm + '/' + dd + ' ' + hh + ':' + mi;
        } catch (e) {
            return '-';
        }
    }

    function isSosActive(alert) {
        var st = String(alert.status || '');
        return st.indexOf('완료') === -1 && st.indexOf('해제') === -1 && st.toUpperCase() !== 'RESOLVED';
    }

    function resolveGuardPhoneDigits(guardName) {
        var fallback = '01037865394';
        try {
            if (typeof guardsData !== 'undefined' && Array.isArray(guardsData) && guardName) {
                var shortName = String(guardName).split(' ')[0];
                var found = guardsData.find(function (g) {
                    return g && g.name && (g.name === guardName || g.name.indexOf(shortName) !== -1);
                });
                if (found && found.phone) {
                    var digits = String(found.phone).replace(/[^0-9+]/g, '');
                    if (digits.length >= 9) return digits;
                }
            }
        } catch (e) {}
        return fallback;
    }

    function ensureSosBannerContainer() {
        var el = document.getElementById('live-sos-alert-banner');
        if (el) return el;
        var mainEl = document.querySelector('main');
        if (!mainEl) return null;
        el = document.createElement('div');
        el.id = 'live-sos-alert-banner';
        el.style.cssText = 'display:none; margin-bottom:16px;';
        mainEl.insertBefore(el, mainEl.firstChild);
        return el;
    }

    function ensureGuardDutyBar() {
        var el = document.getElementById('live-guard-duty-bar');
        if (el) return el;
        var kpiGrid = document.querySelector('.kpi-grid');
        if (!kpiGrid || !kpiGrid.parentNode) return null;
        el = document.createElement('div');
        el.id = 'live-guard-duty-bar';
        el.style.cssText =
            'margin-bottom:16px; background:#0f172a; color:#f8fafc; border-radius:14px; padding:12px 16px;' +
            'display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:10px;' +
            'box-shadow:0 4px 12px rgba(15,23,42,0.12);';
        kpiGrid.parentNode.insertBefore(el, kpiGrid.nextSibling);
        return el;
    }

    function ensureSettlementAndSosPanel() {
        var el = document.getElementById('live-settlement-sos-section');
        if (el) return el;
        var guardsPanel = document.getElementById('panel-guards');
        if (!guardsPanel) return null;
        el = document.createElement('div');
        el.id = 'live-settlement-sos-section';
        el.style.cssText = 'margin-top:20px; display:flex; flex-direction:column; gap:18px;';
        guardsPanel.appendChild(el);
        return el;
    }

    function renderSosBanner() {
        var container = ensureSosBannerContainer();
        if (!container) return;
        var active = sosAlertsCache.filter(isSosActive);
        if (active.length === 0) {
            container.style.display = 'none';
            container.innerHTML = '';
            return;
        }
        var top = active[0];
        var hasGps = Number(top.lat) > 1 && Number(top.lng) > 1;
        var naverCoords = Number(top.lat).toFixed(6) + ',' + Number(top.lng).toFixed(6);
        var mapBtn = hasGps
            ? '<a href="https://map.naver.com/v5/search/' + naverCoords +
              '" target="_blank" rel="noopener" style="background:#7f1d1d;color:#fff;padding:7px 12px;border-radius:8px;font-size:12px;font-weight:700;text-decoration:none;">📍 현장 지도</a>'
            : '';
        var dialDigits = resolveGuardPhoneDigits(top.guardName);

        container.style.display = 'block';
        container.innerHTML =
            '<div style="background:linear-gradient(135deg,#dc2626,#991b1b);color:#fff;border:2px solid #fca5a5;border-radius:14px;padding:14px 18px;box-shadow:0 8px 20px rgba(220,38,38,0.3);display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:12px;">' +
            '  <div>' +
            '    <div style="font-size:15px;font-weight:800;margin-bottom:4px;">🚨 가드 현장 응급 SOS 수신 (' + active.length + '건 미처리) · ' + fmtTime(top.createdAt) + '</div>' +
            '    <div style="font-size:13px;font-weight:600;">👨‍✈️ ' + escHtml(top.guardName) + (top.carPlate ? ' (' + escHtml(top.carPlate) + ')' : '') + ' — ' + escHtml(top.reason || '현장 긴급 호출') + '</div>' +
            (hasGps ? '    <div style="font-size:11px;color:#fecaca;margin-top:3px;">📍 GPS: ' + Number(top.lat).toFixed(5) + ', ' + Number(top.lng).toFixed(5) + '</div>' : '') +
            '  </div>' +
            '  <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center;">' +
            '    <a href="tel:' + escHtml(dialDigits) + '" style="background:#ffffff;color:#b91c1c;padding:7px 12px;border-radius:8px;font-size:12px;font-weight:800;text-decoration:none;">📞 가드 직통 전화</a>' +
            mapBtn +
            '    <button type="button" onclick="window.resolveWebSosAlert(\'' + escHtml(top.id) + '\')" style="background:#16a34a;color:#fff;border:none;padding:7px 14px;border-radius:8px;font-size:12px;font-weight:800;cursor:pointer;">✅ 확인 / 처리 완료</button>' +
            '  </div>' +
            '</div>';
    }

    function findMatchingGuardMeta(item, guardList) {
        if (!item || !Array.isArray(guardList)) return null;
        var itemId = String(item.docId || item.id || '').trim();
        var itemAcct = String(item.accountId || '').trim().toLowerCase();
        var itemName = String(item.guardName || '').trim();
        var itemShort = itemName ? itemName.split(' ')[0] : '';
        var itemPlate = String(item.carPlate || '').replace(/\s+/g, '');

        // 1. 문서 ID(guard1, guard2, ...) 우선 매칭 (이름 변경 시에도 정확히 동일 가드로 매칭)
        if (itemId) {
            var byId = guardList.find(function (g) { return g && String(g.id) === itemId; });
            if (byId) return byId;
        }
        // 2. 로그인 계정 ID 매칭
        if (itemAcct) {
            var byAcct = guardList.find(function (g) {
                return g && g.accountId && String(g.accountId).trim().toLowerCase() === itemAcct;
            });
            if (byAcct) return byAcct;
        }
        // 3. 차량번호 매칭
        if (itemPlate && itemPlate.length >= 4) {
            var byPlate = guardList.find(function (g) {
                if (!g) return false;
                var gp = String(g.carPlate || g.plate || g.car || '').replace(/\s+/g, '');
                return gp && (gp.indexOf(itemPlate) !== -1 || itemPlate.indexOf(gp) !== -1);
            });
            if (byPlate) return byPlate;
        }
        // 4. 이름 매칭
        if (itemName) {
            var byName = guardList.find(function (g) {
                if (!g || !g.name) return false;
                var gn = String(g.name).trim();
                var gShort = gn.split(' ')[0];
                return gn === itemName || (itemShort && gShort === itemShort) || gn.indexOf(itemName) !== -1 || itemName.indexOf(gn) !== -1;
            });
            if (byName) return byName;
        }
        return null;
    }

    function renderGuardDutyBar() {
        var bar = ensureGuardDutyBar();
        if (!bar) return;

        var fallbackGuards = [
            { id: 'guard1', name: '박찬헌 가드', accountId: 'driver', carPlate: '부산 38가 5394' },
            { id: 'guard2', name: '김민수 가드', accountId: 'guard2', carPlate: '부산 38가 5395' },
            { id: 'guard3', name: '이지은 가드', accountId: 'guard3', carPlate: '부산 38가 5396' }
        ];

        var activeGuardsList = (typeof guardsData !== 'undefined' && Array.isArray(guardsData) && guardsData.length > 0)
            ? guardsData
            : fallbackGuards;

        var merged = {};
        var orderedKeys = [];
        activeGuardsList.forEach(function (g, idx) {
            if (!g) return;
            var key = String(g.id || ('guard_' + (idx + 1)));
            merged[key] = {
                id: key,
                accountId: g.accountId || '',
                guardName: g.name || '전담 가드',
                carPlate: g.carPlate || g.plate || g.car || '',
                isOnline: false,
                updatedAt: 0
            };
            orderedKeys.push(key);
        });

        Object.keys(guardOnlineMap).forEach(function (k) {
            var item = guardOnlineMap[k];
            if (!item) return;
            var matchedGuard = findMatchingGuardMeta(item, activeGuardsList);
            if (matchedGuard) {
                var key = String(matchedGuard.id);
                var target = merged[key];
                if (target) {
                    var itemTs = Number(item.updatedAt) || 0;
                    if (itemTs >= (target.updatedAt || 0)) {
                        target.isOnline = Boolean(item.isOnline);
                        target.updatedAt = itemTs;
                    } else if (item.isOnline === true && target.updatedAt === 0) {
                        target.isOnline = true;
                    }
                    // 이름은 항상 가드 관리(guardsData)의 최신 이름을 유지
                    target.guardName = matchedGuard.name || target.guardName;
                }
            } else if (item.isOnline === true && item.guardName) {
                // 가드 관리 목록에 없지만 실제로 실시간 운행 중인 신규 가드만 예외 노출
                var extraKey = 'extra_' + (item.docId || item.guardName);
                if (!merged[extraKey]) {
                    merged[extraKey] = {
                        id: extraKey,
                        guardName: item.guardName,
                        carPlate: item.carPlate || '',
                        isOnline: true,
                        updatedAt: Number(item.updatedAt) || 0
                    };
                    orderedKeys.push(extraKey);
                }
            }
        });

        var list = orderedKeys.map(function (k) { return merged[k]; });
        var onlineCount = list.filter(function (g) { return g.isOnline === true; }).length;

        var pillsHtml = list.map(function (g) {
            var on = g.isOnline === true;
            var bg = on ? '#14532d' : '#1e293b';
            var border = on ? '#22c55e' : '#475569';
            var color = on ? '#86efac' : '#cbd5e1';
            var badge = on ? '🟢 출근·운행 중' : '⚫ 퇴근/대기';
            return '<span style="display:inline-flex;align-items:center;gap:6px;background:' + bg + ';border:1px solid ' + border + ';color:' + color + ';padding:5px 11px;border-radius:20px;font-size:12px;font-weight:700;">' +
                escHtml(g.guardName) + ' · ' + badge + (g.updatedAt ? ' <span style="opacity:0.7;font-size:10px;">(' + fmtTime(g.updatedAt) + ')</span>' : '') +
                '</span>';
        }).join('');

        var pendingSettle = settlementReqsCache.filter(function (r) { return r.status === '입금 대기'; }).length;
        var settleShortcut = pendingSettle > 0
            ? '<button type="button" onclick="if(window.switchPanel) window.switchPanel(\'guards\')" style="background:#f59e0b;color:#0f172a;border:none;padding:6px 12px;border-radius:8px;font-size:12px;font-weight:800;cursor:pointer;">💸 정산 신청 대기 ' + pendingSettle + '건 확인 ➔</button>'
            : '';

        bar.innerHTML =
            '<div style="display:flex;flex-wrap:wrap;align-items:center;gap:8px;">' +
            '  <span style="font-size:12.5px;font-weight:800;color:#38bdf8;">🚘 가드 실시간 출근 현황 (' + onlineCount + '/' + list.length + '명 운행 중)</span>' +
            pillsHtml +
            '</div>' +
            settleShortcut;

        var kpiSub = document.getElementById('kpi-guard-sub');
        if (kpiSub) {
            kpiSub.innerText = '🟢 실시간 출근/운행 중 ' + onlineCount + '명 / 전체 ' + list.length + '명';
        }
    }

    window.refreshGuardDutyBar = renderGuardDutyBar;

    function renderSettlementAndSosPanel() {
        var container = ensureSettlementAndSosPanel();
        if (!container) return;

        var pendingCount = settlementReqsCache.filter(function (r) { return r.status === '입금 대기'; }).length;

        var rowsHtml = '';
        if (settlementReqsCache.length === 0) {
            rowsHtml = '<tr><td colspan="7" style="text-align:center;color:#64748b;padding:18px;">접수된 가드 주간 정산 입금 신청이 없습니다.</td></tr>';
        } else {
            rowsHtml = settlementReqsCache.map(function (req) {
                var isPending = req.status === '입금 대기';
                var isDone = String(req.status || '').indexOf('완료') !== -1 || String(req.status || '').indexOf('승인') !== -1;
                var badgeClass = isDone ? 'badge-active' : (isPending ? 'badge-pending' : 'badge-red');
                var actionBtns = isPending
                    ? '<button type="button" class="btn-action btn-green" style="padding:5px 10px;font-size:11px;" onclick="window.processWebSettlement(\'' + escHtml(req.id) + '\', \'입금 완료\')">✅ 입금 완료</button> ' +
                      '<button type="button" class="btn-action btn-danger" style="padding:5px 10px;font-size:11px;" onclick="window.processWebSettlement(\'' + escHtml(req.id) + '\', \'반려\')">❌ 반려</button>'
                    : '<span style="color:#64748b;font-size:11px;">처리 완료 (' + fmtTime(req.processedAt || req.requestedAt) + ')</span>';

                return '<tr>' +
                    '<td><b>' + escHtml(req.guardName) + '</b><br><span style="font-size:11px;color:#64748b;">' + escHtml(req.carPlate) + '</span></td>' +
                    '<td>' + escHtml(req.bankAccount || '미입력') + '</td>' +
                    '<td>' + (Number(req.orderCount) || 0) + '건</td>' +
                    '<td>' + fmtMoney(req.grossAmount) + '</td>' +
                    '<td style="color:#0284c7;font-weight:800;">' + fmtMoney(req.netAmount) + '</td>' +
                    '<td><span class="badge ' + badgeClass + '">' + escHtml(req.status || '입금 대기') + '</span><br><span style="font-size:10px;color:#94a3b8;">' + fmtTime(req.requestedAt) + '</span></td>' +
                    '<td>' + actionBtns + '</td>' +
                    '</tr>';
            }).join('');
        }

        var sosRowsHtml = '';
        if (sosAlertsCache.length === 0) {
            sosRowsHtml = '<tr><td colspan="5" style="text-align:center;color:#16a34a;padding:16px;">접수된 현장 응급 SOS 이력이 없습니다. (정상 안전 운행 중)</td></tr>';
        } else {
            sosRowsHtml = sosAlertsCache.map(function (a) {
                var active = isSosActive(a);
                var coords = Number(a.lat).toFixed(6) + ',' + Number(a.lng).toFixed(6);
                var gpsText = (Number(a.lat) > 1 && Number(a.lng) > 1)
                    ? '<a href="https://map.naver.com/v5/search/' + coords + '" target="_blank" rel="noopener" style="color:#0284c7;font-weight:700;">' + Number(a.lat).toFixed(4) + ', ' + Number(a.lng).toFixed(4) + ' 🗺️</a>'
                    : '-';
                var action = active
                    ? '<button type="button" class="btn-action btn-green" style="padding:5px 10px;font-size:11px;" onclick="window.resolveWebSosAlert(\'' + escHtml(a.id) + '\')">✅ 처리 완료</button>'
                    : '<span style="color:#64748b;font-size:11px;">해제 완료 (' + fmtTime(a.resolvedAt) + ')</span>';
                return '<tr style="' + (active ? 'background:#fef2f2;' : '') + '">' +
                    '<td><b>' + escHtml(a.guardName) + '</b> (' + escHtml(a.carPlate) + ')</td>' +
                    '<td>' + escHtml(a.reason || '현장 긴급 호출') + '</td>' +
                    '<td>' + gpsText + '</td>' +
                    '<td><span class="badge ' + (active ? 'badge-red' : 'badge-active') + '">' + escHtml(a.status) + '</span><br><span style="font-size:10px;color:#94a3b8;">' + fmtTime(a.createdAt) + '</span></td>' +
                    '<td>' + action + '</td>' +
                    '</tr>';
            }).join('');
        }

        container.innerHTML =
            '<div style="background:#ffffff;border-radius:14px;padding:20px;border:1px solid #e2e8f0;box-shadow:0 4px 12px rgba(0,0,0,0.03);">' +
            '  <div style="font-weight:800;font-size:15px;color:#0f172a;margin-bottom:12px;display:flex;justify-content:space-between;align-items:center;">' +
            '    <span>💸 가드 주간 정산 입금 신청 승인 센터 (Firestore 실시간 연동)</span>' +
            '    <span class="badge ' + (pendingCount > 0 ? 'badge-pending' : 'badge-active') + '">대기 ' + pendingCount + '건 / 전체 ' + settlementReqsCache.length + '건</span>' +
            '  </div>' +
            '  <table><thead><tr><th>가드 / 차량</th><th>입금 계좌</th><th>완료 건수</th><th>총 매출</th><th>실지급액 (85%)</th><th>신청 상태</th><th>승인 / 반려</th></tr></thead><tbody>' + rowsHtml + '</tbody></table>' +
            '</div>' +
            '<div style="background:#ffffff;border-radius:14px;padding:20px;border:1px solid #fecaca;box-shadow:0 4px 12px rgba(0,0,0,0.03);">' +
            '  <div style="font-weight:800;font-size:15px;color:#991b1b;margin-bottom:12px;">🚨 가드 현장 응급 SOS 수신 이력</div>' +
            '  <table><thead><tr><th>호출 가드</th><th>긴급 사유</th><th>현장 GPS 위치</th><th>상태 / 시각</th><th>관제 조치</th></tr></thead><tbody>' + sosRowsHtml + '</tbody></table>' +
            '</div>';
    }

    var authOpsUnsubscribers = [];
    var publicOpsAttached = false;
    var authObserverAttached = false;

    function detachAuthOpsListeners() {
        while (authOpsUnsubscribers.length > 0) {
            var fn = authOpsUnsubscribers.pop();
            try {
                if (typeof fn === 'function') fn();
            } catch (e) {}
        }
    }

    function attachAuthOpsListeners(db) {
        detachAuthOpsListeners();

        // 1. SOS 실시간 리스너
        authOpsUnsubscribers.push(
            db.collection('guard_sos_alerts').onSnapshot(function (snap) {
                var list = [];
                snap.forEach(function (doc) {
                    var d = doc.data() || {};
                    list.push({
                        id: doc.id,
                        guardName: d.guardName || '담당 가드',
                        carPlate: d.carPlate || '',
                        lat: Number(d.lat) || 0,
                        lng: Number(d.lng) || 0,
                        reason: d.reason || '현장 긴급 호출',
                        status: d.status || '긴급 접수',
                        createdAt: Number(d.createdAt) || 0,
                        resolvedAt: Number(d.resolvedAt) || 0
                    });
                });
                list.sort(function (a, b) {
                    var actDiff = (isSosActive(b) ? 1 : 0) - (isSosActive(a) ? 1 : 0);
                    return actDiff !== 0 ? actDiff : (b.createdAt - a.createdAt);
                });
                sosAlertsCache = list;
                renderSosBanner();
                renderSettlementAndSosPanel();
            }, function (err) {
                console.warn('[admin_ops_live] guard_sos_alerts listener error:', err);
            })
        );

        // 2. 가드 주간 정산 신청 실시간 리스너
        authOpsUnsubscribers.push(
            db.collection('settlement_requests').onSnapshot(function (snap) {
                var list = [];
                snap.forEach(function (doc) {
                    var d = doc.data() || {};
                    list.push({
                        id: doc.id,
                        guardName: d.guardName || '담당 가드',
                        carPlate: d.carPlate || '',
                        bankAccount: d.bankAccount || '',
                        grossAmount: Number(d.grossAmount) || 0,
                        netAmount: Number(d.netAmount) || 0,
                        orderCount: Number(d.orderCount) || 0,
                        status: d.status || '입금 대기',
                        requestedAt: Number(d.requestedAt) || 0,
                        processedAt: Number(d.processedAt) || 0
                    });
                });
                list.sort(function (a, b) {
                    var pDiff = (b.status === '입금 대기' ? 1 : 0) - (a.status === '입금 대기' ? 1 : 0);
                    return pDiff !== 0 ? pDiff : (b.requestedAt - a.requestedAt);
                });
                settlementReqsCache = list;
                renderGuardDutyBar();
                renderSettlementAndSosPanel();
            }, function (err) {
                console.warn('[admin_ops_live] settlement_requests listener error:', err);
            })
        );

        // 3. 가드 출근/운행 가능 상태 실시간 리스너 (guard_accounts + 전체 guard_live)
        authOpsUnsubscribers.push(
            db.collection('guard_accounts').onSnapshot(function (snap) {
                Object.keys(guardOnlineMap).forEach(function (k) {
                    if (k.indexOf('acct:') === 0) delete guardOnlineMap[k];
                });
                snap.forEach(function (doc) {
                    var d = doc.data() || {};
                    var name = (d.guardName || '').trim();
                    var mapKey = 'acct:' + doc.id;
                    guardOnlineMap[mapKey] = {
                        docId: doc.id,
                        accountId: d.accountId || '',
                        guardName: name,
                        carPlate: d.carPlate || '',
                        isOnline: typeof d.isOnline === 'boolean' ? d.isOnline : false,
                        updatedAt: Number(d.updatedAt) || 0
                    };
                });
                renderGuardDutyBar();
            }, function (err) {
                console.warn('[admin_ops_live] guard_accounts listener error:', err);
            })
        );

        authOpsUnsubscribers.push(
            db.collection('guard_live').onSnapshot(function (snap) {
                Object.keys(guardOnlineMap).forEach(function (k) {
                    if (k.indexOf('live:') === 0 && k !== 'live:ray_care_car') delete guardOnlineMap[k];
                });
                snap.forEach(function (doc) {
                    var d = doc.data() || {};
                    var name = (d.guardName || '').trim();
                    if (!name) return;
                    var mapKey = 'live:' + doc.id;
                    guardOnlineMap[mapKey] = {
                        docId: d.guardId || '',
                        accountId: d.accountId || '',
                        guardName: name,
                        carPlate: d.carPlate || '',
                        isOnline: typeof d.isOnline === 'boolean' ? d.isOnline : false,
                        updatedAt: Number(d.updatedAt) || 0
                    };
                });
                renderGuardDutyBar();
            }, function (err) {
                console.warn('[admin_ops_live] guard_live collection listener error:', err);
            })
        );
    }

    window.resolveWebSosAlert = function (alertId) {
        if (!alertId || typeof firebase === 'undefined' || !firebase.apps.length) return;
        if (typeof firebase.auth === 'function' && !firebase.auth().currentUser) {
            alert('🔐 먼저 상단 [Google 관리자 로그인] 버튼으로 관리자 계정에 로그인해 주세요.');
            return;
        }
        firebase.firestore().collection('guard_sos_alerts').doc(alertId).set({
            status: '처리 완료',
            resolvedAt: Date.now(),
            resolvedBy: '웹 총괄 관리자'
        }, { merge: true }).then(function () {
            alert('✅ SOS 긴급 호출이 확인 및 처리 완료되었습니다.');
        }).catch(function (err) {
            alert('❌ SOS 처리 실패: ' + (err && err.message ? err.message : err));
        });
    };

    window.processWebSettlement = function (reqId, newStatus) {
        if (!reqId || typeof firebase === 'undefined' || !firebase.apps.length) return;
        if (typeof firebase.auth === 'function' && !firebase.auth().currentUser) {
            alert('🔐 먼저 상단 [Google 관리자 로그인] 버튼으로 관리자 계정에 로그인해 주세요.');
            return;
        }
        var label = newStatus === '입금 완료' ? '입금 완료 승인' : '반려';
        if (!confirm('해당 가드 정산 신청을 [' + label + '] 처리하시겠습니까?\n(처리 즉시 가드 앱 마이페이지에 실시간 반영됩니다.)')) return;
        firebase.firestore().collection('settlement_requests').doc(reqId).set({
            status: newStatus,
            processedAt: Date.now(),
            processedBy: '웹 총괄 관리자'
        }, { merge: true }).then(function () {
            alert('✅ 정산 신청 [' + newStatus + '] 처리가 완료되었습니다.');
        }).catch(function (err) {
            alert('❌ 정산 상태 변경 실패: ' + (err && err.message ? err.message : err));
        });
    };

    function attachFirestoreOpsListeners() {
        if (listenersAttached) return;
        if (typeof firebase === 'undefined' || !firebase.apps || !firebase.apps.length) {
            setTimeout(attachFirestoreOpsListeners, 800);
            return;
        }
        listenersAttached = true;
        var db = firebase.firestore();

        // 공개 읽기 허용 문서: 실시간 차량 상태(guard_live)
        if (!publicOpsAttached) {
            publicOpsAttached = true;
            db.collection('guard_live').doc('ray_care_car').onSnapshot(function (doc) {
                if (!doc.exists) return;
                var d = doc.data() || {};
                var name = (d.guardName || '').trim();
                if (!name) return;
                var mapKey = 'live:ray_care_car';
                guardOnlineMap[mapKey] = {
                    docId: d.guardId || '',
                    accountId: d.accountId || '',
                    guardName: name,
                    carPlate: d.carPlate || '',
                    isOnline: typeof d.isOnline === 'boolean' ? d.isOnline : false,
                    updatedAt: Number(d.updatedAt) || Date.now()
                };
                renderGuardDutyBar();
            }, function (err) {
                console.warn('[admin_ops_live] guard_live listener error:', err);
            });
            renderGuardDutyBar();
            renderSettlementAndSosPanel();
        }

        // 인증 필수 컬렉션은 Firebase Auth 로그인 이후에만 구독
        if (typeof firebase.auth === 'function') {
            if (!authObserverAttached) {
                authObserverAttached = true;
                firebase.auth().onAuthStateChanged(function (user) {
                    if (user) {
                        attachAuthOpsListeners(db);
                    } else {
                        detachAuthOpsListeners();
                    }
                });
            }
        } else {
            attachAuthOpsListeners(db);
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', attachFirestoreOpsListeners);
    } else {
        attachFirestoreOpsListeners();
    }
})();
