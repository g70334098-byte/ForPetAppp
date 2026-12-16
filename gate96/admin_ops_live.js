/**
 * 🛡️ 발자국동행 웹 관리자 포털 실시간 관제 & PC↔모바일 동기화 확장 모듈 (v1.0.275)
 * - #1 🚨 가드 현장 응급 SOS 실시간 수신 배너 & 처리 완료
 * - #2 💸 가드 주간 정산 입금 신청 승인("입금 완료") / 반려("반려")
 * - #3 🟢 가드 출근/운행 가능 상태(ON/OFF) 실시간 표시
 * - #4 📱 PC↔모바일 Cloud DB(Firestore) 양방향 동기화 & 모바일 상단 1-tap DB 로그인
 * - #5 ✏️ 모바일 전 탭(오더·가드위치·가드관리·회원DB·회원포인트·매출정산·지출내역) 즉시 수정 지원 & 모달 터치 잠금 버그 수정
 */
(function () {
    'use strict';

    var sosAlertsCache = [];
    var settlementReqsCache = [];
    var guardOnlineMap = {};
    var listenersAttached = false;
    var lastDbState = 'signed_out';
    var lastDbDetail = '';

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

    function isCloudAdminSignedIn() {
        try {
            return (
                typeof firebase !== 'undefined' &&
                firebase.apps &&
                firebase.apps.length > 0 &&
                typeof firebase.auth === 'function' &&
                Boolean(firebase.auth().currentUser)
            );
        } catch (e) {
            return false;
        }
    }

    function detectCurrentDbUiState() {
        var statusEl = document.getElementById('db-status-text');
        var txt = statusEl ? String(statusEl.innerText || '') : '';
        if (txt.indexOf('실시간 연동 정상') !== -1) return 'connected';
        if (txt.indexOf('권한 확인 중') !== -1) return 'checking';
        if (txt.indexOf('관리자 권한 필요') !== -1) return 'permission_denied';
        return isCloudAdminSignedIn() ? 'checking' : 'signed_out';
    }

    function getCurrentAdminDisplayName() {
        try {
            var user = (typeof firebase !== 'undefined' && typeof firebase.auth === 'function')
                ? firebase.auth().currentUser
                : null;
            var email = user && user.email ? String(user.email).toLowerCase() : '';
            if (email === 'seonha2525@gmail.com') return '이선하 대표님';
            if (email === 'g70334098@gmail.com') return '최지훈 대표님';
            if (email) return email;
        } catch (e) {}
        return '관리자';
    }

    /**
     * ☁️ Cloud DB 쓰기 공통 헬퍼:
     * - Cloud DB 미로그인 시 로컬에만 저장되었음을 명확히 안내 (PC↔모바일 미동기화 혼선 방지)
     * - Cloud DB 로그인 상태면 실제 Firestore 쓰기 완료/실패 결과를 확인해 안내
     */
    function writeToCloudWithFeedback(promiseFactory, successMessage, silentOnSuccess) {
        if (typeof firebase === 'undefined' || !firebase.apps || !firebase.apps.length) {
            if (!silentOnSuccess) {
                alert('⚠️ [로컬 기기 저장 완료 / Cloud DB 미연결]\n\n네트워크 또는 Firebase 연결 상태를 확인한 뒤 다시 저장해 주세요.');
            }
            return;
        }
        if (!isCloudAdminSignedIn()) {
            alert(
                '⚠️ [현재 기기 임시 저장 / Cloud DB 미연동]\n\n' +
                '현재 화면에는 반영되었지만, 상단 [☁️ DB 로그인]이 되어 있지 않아\n' +
                'PC ↔ 모바일 간 실시간 동기화가 적용되지 않았습니다.\n\n' +
                '상단 [☁️ DB 로그인] 버튼으로 관리자 계정(g70334098 / seonha2525) 로그인 후 다시 저장해 주세요!'
            );
            return;
        }
        try {
            var p = promiseFactory(firebase.firestore());
            if (p && typeof p.then === 'function') {
                p.then(function () {
                    if (!silentOnSuccess && successMessage) {
                        alert(successMessage);
                    }
                }).catch(function (err) {
                    var msg = (err && err.message) ? err.message : String(err || '권한 오류');
                    alert(
                        '⚠️ 현재 화면에는 반영되었으나 Cloud DB(PC·모바일 연동) 저장에 실패했습니다.\n\n' +
                        '• 원인: ' + msg + '\n' +
                        '• 해결: 상단 [☁️ DB 로그인 / 계정 전환]에서 승인된 관리자 계정(g70334098@gmail.com 또는 seonha2525@gmail.com)으로 로그인해 주세요.'
                    );
                });
            }
        } catch (e) {
            alert('⚠️ Cloud DB 저장 중 오류가 발생했습니다: ' + (e && e.message ? e.message : e));
        }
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

    /* =========================================================================
     * 🎨 모바일 반응형 수정 UI & Cloud DB 배너 CSS 주입
     * ========================================================================= */
    function injectMobileAdminStyles() {
        if (document.getElementById('baldong-mobile-admin-enhancements')) return;
        var style = document.createElement('style');
        style.id = 'baldong-mobile-admin-enhancements';
        style.textContent = [
            '.mobile-inline-actions { display: none; }',
            '#mobile-cloud-sync-banner { display: none; }',
            '.mobile-topbar-right { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }',
            '#mobile-db-auth-btn { border: none; border-radius: 8px; padding: 6px 9px; font-size: 11px; font-weight: 800; color: #ffffff; background: #2563eb; cursor: pointer; white-space: nowrap; }',
            '@media (max-width: 1024px) {',
            '  .mobile-topbar { gap: 6px !important; }',
            '  .mobile-brand-label { font-size: 13px !important; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }',
            '  .mobile-inline-actions { display: flex !important; flex-wrap: wrap; gap: 4px; margin-top: 6px; }',
            '  .mobile-inline-actions .btn-action { padding: 5px 8px !important; font-size: 11px !important; border-radius: 6px !important; }',
            '  #mobile-cloud-sync-banner.visible { display: flex !important; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; background: #fffbeb; border: 1.5px solid #f59e0b; border-radius: 12px; padding: 10px 12px; margin-bottom: 12px; font-size: 12px; color: #92400e; font-weight: 700; }',
            '  .modal-overlay { padding: 10px !important; align-items: center !important; }',
            '  .modal-box { overflow-y: auto !important; -webkit-overflow-scrolling: touch !important; max-height: 88dvh !important; }',
            '  .modal-box input, .modal-box select, .modal-box textarea { font-size: 16px !important; }',
            '  #guard-form-modal [style*="grid-template-columns:repeat(3"], #guard-form-modal [style*="grid-template-columns: repeat(3"] { grid-template-columns: 1fr !important; gap: 8px !important; }',
            '  #panel-guards [style*="justify-content: space-between"], #panel-guard [style*="justify-content:space-between"] { flex-wrap: wrap !important; gap: 8px !important; }',
            '  .btn-group { flex-wrap: wrap !important; }',
            '  .btn-group .btn-action { flex: 1 1 auto; justify-content: center; }',
            '}',
            '@media (max-width: 600px) {',
            '  #user-detail-content [style*="grid-template-columns:1fr 1fr"] { grid-template-columns: 1fr !important; }',
            '  #user-detail-content [style*="grid-column:span 2"] { grid-column: span 1 !important; }',
            '}'
        ].join('\n');
        document.head.appendChild(style);
    }

    /* =========================================================================
     * 📱 모바일 상단 바 1-tap Cloud DB 버튼 & 미연동 안내 배너
     * ========================================================================= */
    function ensureMobileCloudControls() {
        var topbar = document.querySelector('.mobile-topbar');
        if (topbar && !document.getElementById('mobile-db-auth-btn')) {
            var lockBtn = topbar.querySelector('button[onclick*="lockAdminDashboard"]');
            var rightBox = document.createElement('div');
            rightBox.className = 'mobile-topbar-right';

            var dbBtn = document.createElement('button');
            dbBtn.type = 'button';
            dbBtn.id = 'mobile-db-auth-btn';
            dbBtn.textContent = '☁️ DB 로그인';
            dbBtn.setAttribute('onclick', 'signInAdminWithGoogle()');
            rightBox.appendChild(dbBtn);

            if (lockBtn) {
                lockBtn.parentNode.insertBefore(rightBox, lockBtn);
                rightBox.appendChild(lockBtn);
            } else {
                topbar.appendChild(rightBox);
            }
        }

        var mainEl = document.querySelector('main');
        if (mainEl && !document.getElementById('mobile-cloud-sync-banner')) {
            var banner = document.createElement('div');
            banner.id = 'mobile-cloud-sync-banner';
            banner.innerHTML =
                '<span id="mobile-cloud-sync-text">⚠️ PC·모바일 실시간 동기화를 위해 Cloud DB 로그인을 해주세요.</span>' +
                '<button type="button" id="mobile-cloud-sync-action" onclick="signInAdminWithGoogle()" style="background:#2563eb;color:#fff;border:none;border-radius:8px;padding:6px 12px;font-size:12px;font-weight:800;cursor:pointer;white-space:nowrap;">☁️ 지금 DB 로그인</button>';
            mainEl.insertBefore(banner, mainEl.firstChild);
        }
    }

    function syncMobileDbStatusControls(state, detail) {
        lastDbState = state || 'signed_out';
        lastDbDetail = detail || '';
        ensureMobileCloudControls();

        var mBtn = document.getElementById('mobile-db-auth-btn');
        var banner = document.getElementById('mobile-cloud-sync-banner');
        var bannerText = document.getElementById('mobile-cloud-sync-text');
        var bannerAction = document.getElementById('mobile-cloud-sync-action');

        if (state === 'connected') {
            if (mBtn) {
                mBtn.textContent = '🟢 DB연동';
                mBtn.style.background = '#047857';
                mBtn.setAttribute('onclick', "if(confirm('Cloud DB 로그아웃 하시겠습니까?')) signOutAdminAuth()");
            }
            if (banner) banner.classList.remove('visible');
        } else if (state === 'checking') {
            if (mBtn) {
                mBtn.textContent = '📡 확인중';
                mBtn.style.background = '#0284c7';
                mBtn.setAttribute('onclick', 'return false;');
            }
            if (banner) banner.classList.remove('visible');
        } else if (state === 'permission_denied') {
            if (mBtn) {
                mBtn.textContent = '🔄 계정전환';
                mBtn.style.background = '#ea580c';
                mBtn.setAttribute('onclick', 'signInAdminWithGoogle()');
            }
            if (banner) banner.classList.add('visible');
            if (bannerText) {
                bannerText.textContent = '🔒 관리자 권한 없는 Google 계정입니다. 승인 계정(g70334098 / seonha2525)으로 전환해 주세요.';
            }
            if (bannerAction) {
                bannerAction.textContent = '🔄 관리자 계정 전환';
                bannerAction.style.background = '#ea580c';
            }
        } else {
            if (mBtn) {
                mBtn.textContent = '☁️ DB 로그인';
                mBtn.style.background = '#2563eb';
                mBtn.setAttribute('onclick', 'signInAdminWithGoogle()');
            }
            if (banner) banner.classList.add('visible');
            if (bannerText) {
                bannerText.textContent = '⚠️ Cloud DB 미연동 — PC와 수정 내용을 실시간 동기화하려면 DB 로그인을 눌러 주세요.';
            }
            if (bannerAction) {
                bannerAction.textContent = '☁️ 지금 DB 로그인';
                bannerAction.style.background = '#2563eb';
            }
        }
    }

    function wrapDbStatusUpdater() {
        var origUpdate = window.updateDbStatusUI;
        if (typeof origUpdate === 'function' && !origUpdate.__baldongWrapped) {
            window.updateDbStatusUI = function (state, detail) {
                var res = origUpdate.apply(this, arguments);
                syncMobileDbStatusControls(state, detail);
                return res;
            };
            window.updateDbStatusUI.__baldongWrapped = true;
        }
    }

    /* =========================================================================
     * 🔓 모달 터치 잠금(pointerEvents: 'none') 버그 완전 수정
     * ========================================================================= */
    function fixAllModalOpeners() {
        window.openModal = function (id) {
            var el = document.getElementById(id);
            if (!el) return;
            el.classList.add('active');
            el.style.display = 'flex';
            el.style.pointerEvents = 'auto';
            var box = el.querySelector('.modal-box');
            if (box) box.scrollTop = 0;
        };

        window.closeModal = function (id) {
            var el = document.getElementById(id);
            if (!el) return;
            el.classList.remove('active');
            el.style.display = 'none';
            el.style.pointerEvents = '';
        };

        var modalMap = {
            openSelectedGuardBodycam: 'bodycam-modal',
            openBodycamModal: 'bodycam-modal',
            openPointAdjustModal: 'point-adjust-modal',
            openUserDetailModal: 'user-detail-modal',
            openReportModal: 'report-modal',
            openAddOrderModal: 'order-form-modal',
            openEditOrderModal: 'order-form-modal',
            openAddUserModal: 'user-form-modal',
            openEditUserModal: 'user-form-modal'
        };

        Object.keys(modalMap).forEach(function (fnName) {
            var targetId = modalMap[fnName];
            var orig = window[fnName];
            if (typeof orig === 'function' && !orig.__baldongModalWrapped) {
                window[fnName] = function () {
                    var res = orig.apply(this, arguments);
                    var el = document.getElementById(targetId);
                    if (el && el.style.display !== 'none') {
                        window.openModal(targetId);
                    }
                    return res;
                };
                window[fnName].__baldongModalWrapped = true;
            }
        });
    }

    /* =========================================================================
     * 🛠️ 가드관리 탭 가짜 "신규 가드 등록" 버튼 수정
     * ========================================================================= */
    function fixPanelGuardsAddButton() {
        var panel = document.getElementById('panel-guards');
        if (!panel) return;
        var btns = panel.querySelectorAll('button');
        for (var i = 0; i < btns.length; i++) {
            var oc = btns[i].getAttribute('onclick') || '';
            if (oc.indexOf('신규 가드 기사님 추가가 완료되었습니다') !== -1) {
                btns[i].setAttribute('onclick', 'openAddGuardModal()');
            }
        }
    }

    /* =========================================================================
     * 📊 매출/정산 수정 모달(#sale-form-modal) 추가 & Cloud DB 연동
     * ========================================================================= */
    function ensureSaleEditModal() {
        if (document.getElementById('sale-form-modal')) return;
        var wrapper = document.createElement('div');
        wrapper.className = 'modal-overlay';
        wrapper.id = 'sale-form-modal';
        wrapper.innerHTML = [
            '<div class="modal-box">',
            '  <div class="modal-header">',
            '    <h3>✏️ 매출 / 정산 내역 수정</h3>',
            '    <span class="modal-close" onclick="closeModal(\'sale-form-modal\')">✕</span>',
            '  </div>',
            '  <input type="hidden" id="edit-sale-index">',
            '  <div class="form-group">',
            '    <label>오더 ID</label>',
            '    <input type="text" id="form-sale-id" readonly style="background:#f1f5f9; font-weight:700;">',
            '  </div>',
            '  <div class="form-group">',
            '    <label>결제 일시</label>',
            '    <input type="text" id="form-sale-date" placeholder="예: 2026-12-16 14:00">',
            '  </div>',
            '  <div class="form-group">',
            '    <label>서비스 종류</label>',
            '    <input type="text" id="form-sale-type" placeholder="예: 🏥 병원 진료 동행">',
            '  </div>',
            '  <div class="form-group">',
            '    <label>고객명 / 아이이름</label>',
            '    <input type="text" id="form-sale-owner" placeholder="예: 홍길동 (초코)">',
            '  </div>',
            '  <div class="form-group">',
            '    <label>포인트 할인 차감액 (숫자, 원/P)</label>',
            '    <input type="number" id="form-sale-discount" min="0" step="100" placeholder="0">',
            '  </div>',
            '  <div class="form-group">',
            '    <label>최종 실 결제 금액 (원)</label>',
            '    <input type="number" id="form-sale-final" min="0" step="100" placeholder="35000">',
            '  </div>',
            '  <div class="form-group">',
            '    <label>결제 수단</label>',
            '    <select id="form-sale-method">',
            '      <option value="💳 카드 자동 가결제">💳 카드 자동 가결제</option>',
            '      <option value="🏦 계좌 이체">🏦 계좌 이체</option>',
            '      <option value="💵 현금 결제">💵 현금 결제</option>',
            '      <option value="🎁 포인트 전액 결제">🎁 포인트 전액 결제</option>',
            '    </select>',
            '  </div>',
            '  <div class="form-group">',
            '    <label>정산 상태</label>',
            '    <select id="form-sale-status">',
            '      <option value="정산 완료">정산 완료</option>',
            '      <option value="가결제 승인">가결제 승인</option>',
            '      <option value="정산 대기">정산 대기</option>',
            '      <option value="취소/환불">취소/환불</option>',
            '    </select>',
            '  </div>',
            '  <div class="btn-group">',
            '    <button type="button" class="btn-action btn-green" style="padding:10px 18px;" onclick="saveSaleForm()">💾 매출 수정 저장</button>',
            '    <button type="button" class="btn-action btn-danger" style="padding:10px 18px;" onclick="closeModal(\'sale-form-modal\')">취소</button>',
            '  </div>',
            '</div>'
        ].join('\n');
        document.body.appendChild(wrapper);
    }

    function parseDigitsNum(val) {
        if (typeof val === 'number' && !isNaN(val)) return Math.max(0, Math.round(val));
        var m = String(val || '').match(/([\d,]+)/);
        return m ? (parseInt(m[1].replace(/,/g, ''), 10) || 0) : 0;
    }

    window.openEditSaleModal = function (index) {
        ensureSaleEditModal();
        if (typeof salesData === 'undefined' || !salesData[index]) return;
        var sale = salesData[index];
        var finalNum = typeof sale.final === 'number' ? sale.final : parseDigitsNum(sale.final || sale.price);
        var discountNum = parseDigitsNum(sale.discount);

        document.getElementById('edit-sale-index').value = String(index);
        document.getElementById('form-sale-id').value = sale.id || '';
        document.getElementById('form-sale-date').value = sale.date || '';
        document.getElementById('form-sale-type').value = sale.type || '🏥 병원 진료 동행';
        document.getElementById('form-sale-owner').value = sale.owner || '';
        document.getElementById('form-sale-discount').value = String(discountNum);
        document.getElementById('form-sale-final').value = String(finalNum);

        var methodEl = document.getElementById('form-sale-method');
        if (methodEl) {
            var matchedMethod = false;
            for (var i = 0; i < methodEl.options.length; i++) {
                if (methodEl.options[i].value === sale.method) {
                    methodEl.selectedIndex = i;
                    matchedMethod = true;
                    break;
                }
            }
            if (!matchedMethod) methodEl.selectedIndex = 0;
        }
        var statusEl = document.getElementById('form-sale-status');
        if (statusEl) {
            statusEl.value = sale.status || '정산 완료';
            if (!statusEl.value) statusEl.value = '정산 완료';
        }
        window.openModal('sale-form-modal');
    };

    window.saveSaleForm = function () {
        var idx = parseInt(document.getElementById('edit-sale-index').value, 10);
        if (isNaN(idx) || typeof salesData === 'undefined' || !salesData[idx]) return;
        var sale = salesData[idx];

        var dateVal = document.getElementById('form-sale-date').value.trim() || sale.date || '-';
        var typeVal = document.getElementById('form-sale-type').value.trim() || '🏥 병원 진료 동행';
        var ownerVal = document.getElementById('form-sale-owner').value.trim() || sale.owner || '보호자';
        var discountNum = Math.max(0, parseInt(document.getElementById('form-sale-discount').value, 10) || 0);
        var finalNum = Math.max(0, parseInt(document.getElementById('form-sale-final').value, 10) || 0);
        var methodVal = document.getElementById('form-sale-method').value || '💳 카드 자동 가결제';
        var statusVal = document.getElementById('form-sale-status').value || '정산 완료';

        sale.date = dateVal;
        sale.type = typeVal;
        sale.owner = ownerVal;
        sale.discount = discountNum > 0 ? ('-' + discountNum.toLocaleString() + ' P') : '0 원';
        sale.price = finalNum.toLocaleString() + ' 원';
        sale.final = finalNum;
        sale.method = methodVal;
        sale.status = statusVal;

        if (typeof ordersData !== 'undefined' && Array.isArray(ordersData)) {
            var matchedOrder = ordersData.find(function (o) { return o && o.id === sale.id; });
            if (matchedOrder) {
                matchedOrder.time = dateVal;
                matchedOrder.price = finalNum.toLocaleString() + '원';
                if (statusVal === '취소/환불') {
                    matchedOrder.status = '❌ 예약 취소 (매출 정산 취소)';
                } else if (statusVal === '정산 완료') {
                    matchedOrder.status = '4. 진료 완료 & 리포트 전송 🎉';
                }
            }
        }

        if (typeof persistData === 'function') persistData();
        if (typeof renderExpensesTable === 'function') renderExpensesTable();
        window.closeModal('sale-form-modal');

        if (sale.id) {
            var payload = {
                time: dateVal,
                serviceType: typeVal,
                estimatedPrice: finalNum.toLocaleString() + '원',
                usedPoints: discountNum,
                paymentMethod: methodVal,
                isCompleted: statusVal === '정산 완료',
                updatedAt: Date.now()
            };
            if (statusVal === '취소/환불') {
                payload.dispatchStatus = 'CANCELLED';
                payload.status = '❌ 예약 취소 (매출 정산 취소)';
                payload.cancelReason = '관리자 매출 정산 취소';
            } else if (statusVal === '정산 완료') {
                payload.status = '4. 진료 완료 & 리포트 전송 🎉';
            }
            writeToCloudWithFeedback(
                function (db) {
                    return db.collection('orders').doc(String(sale.id)).set(payload, { merge: true });
                },
                '✅ 매출/정산 내역 [' + sale.id + '] (' + finalNum.toLocaleString() + '원)이 PC·모바일 Cloud DB에 실시간 반영되었습니다!'
            );
        } else {
            alert('✅ 매출/정산 내역이 수정되었습니다.');
        }
    };

    /* =========================================================================
     * 📱 모바일 인라인 빠른 수정 버튼(모든 테이블 첫 번째 열 자동 노출)
     * ========================================================================= */
    function getButtonPriority(btn) {
        var txt = (btn.textContent || '').trim();
        if (txt.indexOf('수정') !== -1) return 1;
        if (txt.indexOf('승인') !== -1 || txt.indexOf('지급/차감') !== -1 || txt.indexOf('포인트') !== -1) return 2;
        if (txt.indexOf('입금') !== -1 || txt.indexOf('리포트') !== -1 || txt.indexOf('처리') !== -1) return 3;
        if (txt.indexOf('삭제') !== -1 || txt.indexOf('반려') !== -1 || txt.indexOf('🗑') !== -1) return 9;
        return 5;
    }

    function enhanceTableWithMobileActions(tbodyId) {
        var tbody = document.getElementById(tbodyId);
        if (!tbody) return;
        var rows = tbody.querySelectorAll('tr');
        for (var r = 0; r < rows.length; r++) {
            var cells = rows[r].children;
            if (!cells || cells.length < 2) continue;
            var firstTd = cells[0];
            var lastTd = cells[cells.length - 1];
            if (!firstTd || !lastTd || firstTd.querySelector('.mobile-inline-actions')) continue;

            var origButtons = Array.prototype.slice.call(lastTd.querySelectorAll('button'));
            if (origButtons.length === 0) continue;

            var sorted = origButtons.slice().sort(function (a, b) {
                return getButtonPriority(a) - getButtonPriority(b);
            });

            var box = document.createElement('div');
            box.className = 'mobile-inline-actions';
            for (var b = 0; b < sorted.length; b++) {
                var clone = sorted[b].cloneNode(true);
                box.appendChild(clone);
            }
            firstTd.appendChild(box);
        }
    }

    function enhanceSalesTableWithEditButton() {
        var tbody = document.getElementById('sales-table-body');
        if (!tbody) return;
        var rows = tbody.querySelectorAll('tr');
        for (var r = 0; r < rows.length; r++) {
            var cells = rows[r].children;
            if (!cells || cells.length < 2) continue;
            var lastTd = cells[cells.length - 1];
            var delBtn = lastTd.querySelector('button[onclick*="deleteSaleItem"]');
            if (delBtn && !lastTd.querySelector('button[onclick*="openEditSaleModal"]')) {
                var m = (delBtn.getAttribute('onclick') || '').match(/deleteSaleItem\((\d+)\)/);
                if (m) {
                    var idx = m[1];
                    var editBtn = document.createElement('button');
                    editBtn.type = 'button';
                    editBtn.className = 'btn-action btn-gold';
                    editBtn.style.cssText = 'padding:4px 8px; font-size:11px;';
                    editBtn.setAttribute('onclick', 'openEditSaleModal(' + idx + ')');
                    editBtn.textContent = '✏️ 수정';
                    delBtn.parentNode.insertBefore(editBtn, delBtn);
                }
            }
        }
        enhanceTableWithMobileActions('sales-table-body');
    }

    function wrapAllTableRenderers() {
        var wrappers = [
            { fn: 'renderOrdersTable', tbody: 'order-table-body' },
            { fn: 'renderGuardsManagementTable', tbody: 'guards-management-table-body' },
            { fn: 'renderUsersTable', tbody: 'user-table-body' },
            { fn: 'renderExpensesTable', tbody: 'expenses-table-body' }
        ];

        wrappers.forEach(function (cfg) {
            var orig = window[cfg.fn];
            if (typeof orig === 'function' && !orig.__baldongMobileWrapped) {
                window[cfg.fn] = function () {
                    var res = orig.apply(this, arguments);
                    enhanceTableWithMobileActions(cfg.tbody);
                    return res;
                };
                window[cfg.fn].__baldongMobileWrapped = true;
            }
        });

        var origPoints = window.renderPointsDashboard;
        if (typeof origPoints === 'function' && !origPoints.__baldongMobileWrapped) {
            window.renderPointsDashboard = function () {
                var res = origPoints.apply(this, arguments);
                enhanceTableWithMobileActions('event-submissions-table-body');
                enhanceTableWithMobileActions('db-points-table-body');
                return res;
            };
            window.renderPointsDashboard.__baldongMobileWrapped = true;
        }

        var origSales = window.renderSalesTable;
        if (typeof origSales === 'function' && !origSales.__baldongMobileWrapped) {
            window.renderSalesTable = function () {
                var res = origSales.apply(this, arguments);
                enhanceSalesTableWithEditButton();
                return res;
            };
            window.renderSalesTable.__baldongMobileWrapped = true;
        }

        enhanceTableWithMobileActions('order-table-body');
        enhanceTableWithMobileActions('guards-management-table-body');
        enhanceTableWithMobileActions('user-table-body');
        enhanceTableWithMobileActions('event-submissions-table-body');
        enhanceTableWithMobileActions('db-points-table-body');
        enhanceSalesTableWithEditButton();
        enhanceTableWithMobileActions('expenses-table-body');
    }

    /* =========================================================================
     * ☁️ PC ↔ 모바일 실시간 동기화 CRUD 오버라이드 (가드·오더·회원·포인트·매출·지출)
     * ========================================================================= */
    function refreshAllGuardViews(targetGuardId) {
        if (typeof renderGuardsManagementTable === 'function') renderGuardsManagementTable();
        if (typeof renderGuardFleetBar === 'function') renderGuardFleetBar();
        if (typeof renderGuardMarkersOnMap === 'function') renderGuardMarkersOnMap();
        renderGuardDutyBar();

        if (typeof guardsData !== 'undefined' && Array.isArray(guardsData) && guardsData.length > 0) {
            var activeId = targetGuardId || (typeof selectedGuardId !== 'undefined' ? selectedGuardId : guardsData[0].id);
            var activeGuard = guardsData.find(function (g) { return g && g.id === activeId; }) || guardsData[0];
            if (activeGuard) {
                selectedGuardId = activeGuard.id;
                if (typeof updateGuardDetailPanel === 'function') updateGuardDetailPanel(activeGuard);
                if (typeof updateBodycamMonitor === 'function') updateBodycamMonitor(activeGuard);
            }
        }
    }

    function overrideCrudWithCloudSync() {
        // 1. 가드 저장 (이름/계정/연락처/차량/계좌/적립금/상태/좌표 전부 Firestore 동기화)
        window.saveGuardForm = function () {
            var idxStr = document.getElementById('edit-guard-id').value;
            var editIdx = idxStr !== '' ? parseInt(idxStr, 10) : -1;
            var existing = (editIdx >= 0 && typeof guardsData !== 'undefined' && guardsData[editIdx]) ? guardsData[editIdx] : null;
            var name = document.getElementById('form-guard-name').value.trim();
            var accountId = document.getElementById('form-guard-account-id').value.trim();
            var phone = document.getElementById('form-guard-phone').value.trim();
            var address = document.getElementById('form-guard-address').value.trim();
            var carPlate = document.getElementById('form-guard-car').value.trim();
            var bankAccount = document.getElementById('form-guard-bank').value.trim();
            var grossEl = document.getElementById('form-guard-gross');
            var feeEl = document.getElementById('form-guard-fee');
            var netEl = document.getElementById('form-guard-net');
            var grossVal = grossEl ? Math.max(0, parseInt(grossEl.value, 10) || 0) : (existing ? (existing.gross || 0) : 0);
            var feeVal = feeEl ? Math.max(0, parseInt(feeEl.value, 10) || 0) : (existing ? (existing.fee || 0) : 0);
            var netVal = netEl ? Math.max(0, parseInt(netEl.value, 10) || 0) : (existing ? (existing.net || 0) : 0);
            var twitchChannel = document.getElementById('form-guard-twitch').value.trim() || 'baldong001';
            var statusEl = document.getElementById('form-guard-status');
            var guardStatus = statusEl ? statusEl.value : (existing && existing.status ? existing.status : '🟢 LIVE 운행');
            var presetEl = document.getElementById('form-guard-location-preset');
            var presets = (typeof GUARD_PRESET_LOCATIONS !== 'undefined') ? GUARD_PRESET_LOCATIONS : {};
            var chosenLoc = (presetEl && presets[presetEl.value]) || presets.jakji || { lat: 35.083, lng: 128.895, name: '부산광역시' };

            if (!name) {
                alert('가드 성함을 입력해 주세요.');
                return;
            }

            var finalCar = carPlate || (existing && (existing.carPlate || existing.car)) || '발자국동행 케어카 (부산)';
            var plateMatch = finalCar.match(/\((.*?)\)/);
            var camNum = String((editIdx >= 0 ? editIdx : guardsData.length) + 1).padStart(2, '0');
            var guardItem = Object.assign({}, existing || {}, {
                id: existing ? existing.id : ('guard_' + Date.now()),
                name: name,
                accountId: accountId || ('guard' + Date.now()),
                phone: phone || '010-0000-0000',
                address: address || chosenLoc.name,
                locationName: address || chosenLoc.name,
                carPlate: finalCar,
                car: finalCar,
                plate: plateMatch ? plateMatch[1] : (existing && existing.plate ? existing.plate : finalCar),
                bankAccount: bankAccount || '미등록',
                twitchChannel: twitchChannel,
                status: guardStatus,
                statusBadge: guardStatus.indexOf('운행') !== -1 ? 'badge-active' : (guardStatus.indexOf('대기') !== -1 ? 'badge-pending' : 'badge-blue'),
                bodycamCam: 'CAM-' + camNum + ' [' + name + ' 전용 바디캠]',
                lat: existing && typeof existing.lat === 'number' ? existing.lat : chosenLoc.lat,
                lng: existing && typeof existing.lng === 'number' ? existing.lng : chosenLoc.lng,
                gross: grossVal,
                fee: feeVal,
                net: netVal
            });

            if (existing) {
                guardsData[editIdx] = guardItem;
            } else {
                guardsData.push(guardItem);
            }

            try {
                localStorage.setItem('baljaguk_guards_data', JSON.stringify(guardsData));
                localStorage.setItem('baljaguk_guards', JSON.stringify(guardsData));
            } catch (e) {}

            refreshAllGuardViews(guardItem.id);
            window.closeModal('guard-form-modal');

            writeToCloudWithFeedback(
                function (db) {
                    return db.collection('guard_accounts').doc(String(guardItem.id)).set({
                        guardName: guardItem.name,
                        accountId: guardItem.accountId,
                        phone: guardItem.phone,
                        address: guardItem.address,
                        carPlate: guardItem.carPlate,
                        bankAccount: guardItem.bankAccount,
                        twitchChannel: guardItem.twitchChannel,
                        status: guardItem.status,
                        lat: guardItem.lat,
                        lng: guardItem.lng,
                        netEarnings: guardItem.net,
                        companyFee: guardItem.fee,
                        grossRevenue: guardItem.gross,
                        deleted: false,
                        updatedAt: Date.now()
                    }, { merge: true });
                },
                '✅ [' + name + '] 가드 정보 및 적립금(' + netVal.toLocaleString() + '원)이 PC·모바일 Cloud DB에 실시간 반영되었습니다!'
            );
        };

        // 2. 가드 삭제 (가드관리 테이블 & 가드위치 패널 양쪽 모두 Firestore deleted:true 동기화)
        window.deleteGuard = function (idx) {
            var g = (typeof guardsData !== 'undefined') ? guardsData[idx] : null;
            if (!g) return;
            if (!confirm('정말로 [' + g.name + '] 가드 정보를 가드 관리 DB에서 삭제하시겠습니까?')) return;

            guardsData.splice(idx, 1);
            try {
                localStorage.setItem('baljaguk_guards_data', JSON.stringify(guardsData));
                localStorage.setItem('baljaguk_guards', JSON.stringify(guardsData));
            } catch (e) {}
            refreshAllGuardViews();

            if (g.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('guard_accounts').doc(String(g.id)).set({
                            deleted: true,
                            deletedAt: Date.now(),
                            updatedAt: Date.now()
                        }, { merge: true });
                    },
                    '🗑️ [' + g.name + '] 가드 정보가 PC·모바일 Cloud DB에서 삭제되었습니다.'
                );
            }
        };

        window.deleteSelectedGuard = function () {
            if (typeof guardsData === 'undefined' || guardsData.length <= 1) {
                alert('⚠️ 최소 1명 이상의 가드가 관제 시스템에 등록되어 있어야 합니다.');
                return;
            }
            var idx = guardsData.findIndex(function (g) { return g && g.id === selectedGuardId; });
            if (idx === -1) return;
            window.deleteGuard(idx);
        };

        // 3. 가드 정산 입금 처리
        window.processGuardPayout = function (idx) {
            var g = (typeof guardsData !== 'undefined') ? guardsData[idx] : null;
            if (!g) return;
            var payoutAmount = Number(g.net || 0);
            if (!confirm('정말로 [' + g.name + '] 님께 ' + payoutAmount.toLocaleString() + '원을 정산 입금 처리 완료하시겠습니까?')) return;

            g.net = 0;
            g.lastPayoutAmount = payoutAmount;
            g.lastPayoutAt = Date.now();
            try {
                localStorage.setItem('baljaguk_guards_data', JSON.stringify(guardsData));
                localStorage.setItem('baljaguk_guards', JSON.stringify(guardsData));
            } catch (e) {}
            if (typeof renderGuardsManagementTable === 'function') renderGuardsManagementTable();

            if (g.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('guard_accounts').doc(String(g.id)).set({
                            netEarnings: 0,
                            lastPayoutAmount: payoutAmount,
                            lastPayoutAt: Date.now(),
                            updatedAt: Date.now()
                        }, { merge: true });
                    },
                    '💸 [' + g.name + '] 님께 ' + payoutAmount.toLocaleString() + '원 입금 처리가 PC·모바일 Cloud DB에 반영되었습니다.'
                );
            }
        };

        // 4. 가드 지도 위치 변경(persistGuards) 시 선택 가드 좌표도 Cloud DB 반영
        var origPersistGuards = window.persistGuards;
        if (typeof origPersistGuards === 'function' && !origPersistGuards.__baldongWrapped) {
            window.persistGuards = function () {
                var res = origPersistGuards.apply(this, arguments);
                try {
                    if (isCloudAdminSignedIn() && typeof guardsData !== 'undefined') {
                        var g = guardsData.find(function (item) { return item && item.id === selectedGuardId; });
                        if (g && g.id) {
                            firebase.firestore().collection('guard_accounts').doc(String(g.id)).set({
                                lat: g.lat,
                                lng: g.lng,
                                address: g.locationName || g.address || '',
                                updatedAt: Date.now()
                            }, { merge: true }).catch(function (e) { console.warn('Guard GPS sync:', e); });
                        }
                    }
                } catch (e) {}
                return res;
            };
            window.persistGuards.__baldongWrapped = true;
        }

        // 5. 지출 저장 & 삭제
        window.saveExpenseForm = function () {
            var idxStr = document.getElementById('edit-expense-index').value;
            var date = document.getElementById('form-expense-date').value;
            var category = document.getElementById('form-expense-category').value;
            var title = document.getElementById('form-expense-title').value.trim();
            var amountStr = document.getElementById('form-expense-amount').value.trim();
            var payment = document.getElementById('form-expense-payment').value;

            if (!title || !amountStr) {
                alert('지출 항목명과 금액을 모두 입력해 주세요.');
                return;
            }

            var expItem = {
                id: idxStr !== '' ? expensesData[idxStr].id : ('exp_' + Date.now()),
                date: date || new Date().toISOString().substring(0, 10),
                category: category,
                title: title,
                amount: parseInt(amountStr, 10) || 0,
                payment: payment,
                author: getCurrentAdminDisplayName()
            };

            if (idxStr !== '') {
                expensesData[parseInt(idxStr, 10)] = expItem;
            } else {
                expensesData.unshift(expItem);
            }

            try { localStorage.setItem('baljaguk_expenses_data', JSON.stringify(expensesData)); } catch (e) {}
            if (typeof renderExpensesTable === 'function') renderExpensesTable();
            window.closeModal('expense-form-modal');

            writeToCloudWithFeedback(
                function (db) {
                    return db.collection('expenses').doc(String(expItem.id)).set(expItem, { merge: true });
                },
                '✅ [' + title + '] 지출 내역(' + expItem.amount.toLocaleString() + '원)이 PC·모바일 Cloud DB에 저장되었습니다!'
            );
        };

        window.deleteExpense = function (idx) {
            var exp = (typeof expensesData !== 'undefined') ? expensesData[idx] : null;
            if (!exp) return;
            if (!confirm('정말로 지출 항목 [' + exp.title + '] (' + Number(exp.amount).toLocaleString() + '원) 내역을 장부에서 삭제하시겠습니까?')) return;

            expensesData.splice(idx, 1);
            try { localStorage.setItem('baljaguk_expenses_data', JSON.stringify(expensesData)); } catch (e) {}
            if (typeof renderExpensesTable === 'function') renderExpensesTable();

            if (exp.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('expenses').doc(String(exp.id)).delete();
                    },
                    '🗑️ 지출 항목이 PC·모바일 Cloud DB에서 삭제되었습니다.'
                );
            }
        };

        // 6. 오더 저장 / 삭제 / 리포트 저장
        window.saveOrderForm = function () {
            var editIdx = document.getElementById('edit-order-id').value;
            var newOrder = {
                id: editIdx !== '' ? ordersData[editIdx].id : ('ORD-' + Date.now().toString().slice(-6)),
                trim: editIdx !== '' ? (ordersData[editIdx].trim || '📅 예약 진료') : '📅 예약 진료',
                type: document.getElementById('form-order-species').value,
                pet: document.getElementById('form-order-pet').value || '반려동물',
                owner: document.getElementById('form-order-owner').value || '보호자님',
                phone: document.getElementById('form-order-phone').value || '연락처 미등록',
                pickup: document.getElementById('form-order-pickup').value || '주소 미등록 (마이페이지 설정 필요)',
                hospital: document.getElementById('form-order-hospital').value || '동물병원',
                time: document.getElementById('form-order-time').value || '오늘 10:00',
                status: document.getElementById('form-order-status').value,
                guard: document.getElementById('form-order-guard').value || '담당 가드',
                price: document.getElementById('form-order-price').value || '35,000원',
                doctorNote: editIdx !== '' ? ordersData[editIdx].doctorNote : '',
                prescription: editIdx !== '' ? ordersData[editIdx].prescription : ''
            };

            if (editIdx !== '') {
                ordersData[editIdx] = newOrder;
            } else {
                ordersData.unshift(newOrder);
            }

            window.closeModal('order-form-modal');
            if (typeof persistData === 'function') persistData();

            writeToCloudWithFeedback(
                function (db) {
                    return db.collection('orders').doc(String(newOrder.id)).set({
                        id: newOrder.id,
                        serviceTrim: newOrder.trim,
                        species: newOrder.type,
                        petName: newOrder.pet,
                        ownerName: newOrder.owner,
                        ownerPhone: newOrder.phone,
                        pickupAddress: newOrder.pickup,
                        hospitalName: newOrder.hospital,
                        time: newOrder.time,
                        status: newOrder.status,
                        assignedGuardName: newOrder.guard,
                        estimatedPrice: newOrder.price,
                        doctorNote: newOrder.doctorNote || '',
                        prescription: newOrder.prescription || '',
                        updatedAt: Date.now()
                    }, { merge: true });
                },
                editIdx !== ''
                    ? '💾 오더 [' + newOrder.id + '] 정보가 수정되어 PC·모바일 Cloud DB에 실시간 반영되었습니다!'
                    : '➕ 신규 오더 [' + newOrder.id + '] 가 PC·모바일 Cloud DB에 실시간 등록되었습니다!'
            );
        };

        window.deleteOrder = function (index) {
            var item = (typeof ordersData !== 'undefined') ? ordersData[index] : null;
            if (!item) return;
            if (!confirm('정말로 고객 [' + item.owner + '] 님의 오더 [' + item.id + '] 항목을 삭제하시겠습니까?\nPC·모바일 및 Cloud DB에서 즉시 제거됩니다.')) return;

            ordersData.splice(index, 1);
            if (typeof persistData === 'function') persistData();

            if (item.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('orders').doc(String(item.id)).delete();
                    },
                    '🗑️ 오더 [' + item.id + '] 항목이 PC·모바일 Cloud DB에서 완전히 삭제되었습니다.'
                );
            }
        };

        window.saveReportFromModal = function () {
            var targetId = (typeof selectedReportOrderId !== 'undefined') ? selectedReportOrderId : null;
            var order = (typeof ordersData !== 'undefined' && targetId)
                ? ordersData.find(function (o) { return o && o.id === targetId; })
                : null;
            if (!order) return;
            order.doctorNote = document.getElementById('report-doctor-note').value.trim();
            order.prescription = document.getElementById('report-prescription').value.trim();
            order.price = document.getElementById('report-final-price').value.trim();
            order.status = '4. 진료 완료 & 리포트 전송 🎉';

            window.closeModal('report-modal');
            if (typeof persistData === 'function') persistData();

            if (order.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('orders').doc(String(order.id)).set({
                            doctorNote: order.doctorNote,
                            prescription: order.prescription,
                            estimatedPrice: order.price,
                            status: order.status,
                            isCompleted: true,
                            updatedAt: Date.now()
                        }, { merge: true });
                    },
                    '📤 [' + order.pet + '] 아이의 수의사 진료 리포트가 Cloud DB 및 고객 앱에 전송 완료되었습니다!'
                );
            }
        };

        // 7. 회원 저장 / 삭제 / 포인트 증감
        window.saveUserForm = function () {
            var editIdx = document.getElementById('edit-user-index').value;
            var phoneVal = (document.getElementById('form-user-phone').value || '010-0000-0000').trim();
            var realNameVal = (document.getElementById('form-user-name').value || '보호자님').trim();
            var roadAddrVal = (document.getElementById('form-user-address').value || '').trim();
            var detailAddrVal = (document.getElementById('form-user-detail-address').value || '').trim();
            var fullAddrVal = (roadAddrVal + ' ' + detailAddrVal).trim();
            var inputPts = parseInt(document.getElementById('form-user-points').value, 10);
            var finalPts = isNaN(inputPts) ? 1000 : inputPts;
            var existingUser = editIdx !== '' ? usersData[editIdx] : null;
            var existingLogs = (existingUser && Array.isArray(existingUser.pointLogs)) ? existingUser.pointLogs : [];

            if (existingUser && existingUser.points !== finalPts) {
                var diff = finalPts - (existingUser.points || 0);
                var dt = typeof getFormattedDateAndExpire === 'function' ? getFormattedDateAndExpire() : { nowStr: '', expStr: '' };
                existingLogs.unshift({
                    id: 'pt_' + Date.now(),
                    title: diff >= 0 ? '⚙️ 관리자 회원정보 수정 포인트 지급' : '⚙️ 관리자 회원정보 수정 포인트 차감',
                    amount: diff,
                    dateText: dt.nowStr,
                    expireDateText: diff >= 0 ? dt.expStr : ('수정 차감 완료 (잔여: ' + finalPts.toLocaleString() + 'P)'),
                    isEarned: diff >= 0
                });
            }

            var newUser = {
                docId: existingUser ? (existingUser.docId || phoneVal) : phoneVal,
                name: realNameVal,
                ownerRealName: realNameVal,
                provider: document.getElementById('form-user-provider').value || '🔴 Google 계정',
                phone: phoneVal,
                roadAddress: roadAddrVal,
                detailAddress: detailAddrVal,
                address: fullAddrVal || '주소 미등록 (마이페이지 설정 필요)',
                pet: document.getElementById('form-user-pet').value || '반려동물',
                points: finalPts,
                pointLogs: existingLogs
            };

            if (editIdx !== '') {
                usersData[editIdx] = newUser;
            } else {
                usersData.unshift(newUser);
            }

            window.closeModal('user-form-modal');
            if (typeof persistData === 'function') persistData();

            if (newUser.docId) {
                var nowTs = Date.now();
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('users').doc(String(newUser.docId)).set({
                            name: newUser.name,
                            ownerRealName: newUser.ownerRealName,
                            phone: newUser.phone,
                            address: newUser.roadAddress,
                            detailAddress: newUser.detailAddress,
                            fullAddress: fullAddrVal,
                            pet: newUser.pet,
                            points: newUser.points,
                            points_ts: nowTs,
                            point_logs_json: JSON.stringify(newUser.pointLogs),
                            point_logs_json_ts: nowTs,
                            updatedAt: nowTs
                        }, { merge: true });
                    },
                    editIdx !== ''
                        ? '💾 [' + realNameVal + '] 회원 정보 · 주소 · 포인트가 PC·모바일 Cloud DB에 저장되었습니다!'
                        : '➕ [' + realNameVal + '] 신규 회원이 PC·모바일 Cloud DB에 등록되었습니다!'
                );
            }
        };

        window.deleteUser = function (index) {
            var user = (typeof usersData !== 'undefined') ? usersData[index] : null;
            if (!user) return;
            if (!confirm('정말로 [' + user.name + ' (' + user.phone + ')] 회원 정보를 삭제(탈퇴 처리)하시겠습니까?\nPC·모바일 및 Firestore DB에서 즉시 제거됩니다.')) return;

            var targetDocId = user.docId || user.phone;
            usersData.splice(index, 1);
            if (typeof persistData === 'function') persistData();

            if (targetDocId) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('users').doc(String(targetDocId)).delete();
                    },
                    '🗑️ [' + user.name + '] 회원 정보가 PC·모바일 Cloud DB에서 삭제되었습니다.'
                );
            }
        };

        window.adjustUserDbPoints = function (index, deltaAmount, reasonTitle, silent) {
            var user = (typeof usersData !== 'undefined') ? usersData[index] : null;
            if (!user) return;
            var currentPts = typeof user.points === 'number' ? user.points : 1000;
            var newPts = Math.max(0, currentPts + deltaAmount);
            var isEarned = deltaAmount >= 0;
            var dt = typeof getFormattedDateAndExpire === 'function' ? getFormattedDateAndExpire() : { nowStr: '', expStr: '' };

            var newLogEntry = {
                id: 'pt_' + Date.now(),
                title: reasonTitle || (isEarned ? '🎁 관리자 포인트 적립' : '💳 포인트 사용 차감'),
                amount: deltaAmount,
                dateText: dt.nowStr,
                expireDateText: isEarned ? dt.expStr : ('사용/차감 완료 (잔여: ' + newPts.toLocaleString() + 'P)'),
                isEarned: isEarned
            };

            if (!Array.isArray(user.pointLogs)) user.pointLogs = [];
            user.pointLogs.unshift(newLogEntry);
            user.points = newPts;

            if (typeof persistData === 'function') persistData();

            var targetDocId = user.docId || user.phone;
            var sign = deltaAmount >= 0 ? ('+' + deltaAmount.toLocaleString() + ' P 지급') : (deltaAmount.toLocaleString() + ' P 차감');
            if (targetDocId) {
                var nowTs = Date.now();
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('users').doc(String(targetDocId)).set({
                            points: newPts,
                            points_ts: nowTs,
                            point_logs_json: JSON.stringify(user.pointLogs),
                            point_logs_json_ts: nowTs,
                            updatedAt: nowTs
                        }, { merge: true });
                    },
                    '💰 [' + user.name + '] 회원님 DB 포인트 ' + sign + ' 완료!\n\n• 사유: ' + newLogEntry.title + '\n• 변경 후 보유 포인트: ' + newPts.toLocaleString() + ' P\n• PC·모바일 및 고객 앱에 실시간 반영되었습니다.',
                    Boolean(silent)
                );
            }
        };

        // 8. 매출 정산 삭제 (Cloud DB 연동 반영)
        window.deleteSaleItem = function (index) {
            var sale = (typeof salesData !== 'undefined') ? salesData[index] : null;
            if (!sale) return;
            if (!confirm('정말로 매출 정산 내역 [' + sale.id + '] 항목을 삭제(매출 제외)하시겠습니까?')) return;

            salesData.splice(index, 1);
            if (typeof persistData === 'function') persistData();
            if (typeof renderExpensesTable === 'function') renderExpensesTable();

            if (sale.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('orders').doc(String(sale.id)).set({
                            dispatchStatus: 'CANCELLED',
                            status: '❌ 예약 취소 (매출 정산 제외)',
                            cancelReason: '매출/정산에서 삭제됨',
                            updatedAt: Date.now()
                        }, { merge: true });
                    },
                    '🗑️ 매출 정산 항목 [' + sale.id + '] 이 PC·모바일 Cloud DB에서 제외 처리되었습니다.'
                );
            }
        };
    }

    /* =========================================================================
     * 🚨 SOS / 💸 주간정산 / 🚘 가드 실시간 출근 현황 UI
     * ========================================================================= */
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
        var normItemId = itemId.replace(/_/g, '').toLowerCase();
        var itemAcct = String(item.accountId || '').trim().toLowerCase();
        var itemName = String(item.guardName || '').trim();
        var itemShort = itemName ? itemName.split(' ')[0] : '';
        var itemPlate = String(item.carPlate || '').replace(/\s+/g, '');

        if (itemId) {
            var byId = guardList.find(function (g) {
                return g && (String(g.id) === itemId || String(g.id || '').replace(/_/g, '').toLowerCase() === normItemId);
            });
            if (byId) return byId;
        }
        if (itemAcct) {
            var byAcct = guardList.find(function (g) {
                return g && g.accountId && String(g.accountId).trim().toLowerCase() === itemAcct;
            });
            if (byAcct) return byAcct;
        }
        if (itemPlate && itemPlate.length >= 4) {
            var byPlate = guardList.find(function (g) {
                if (!g) return false;
                var gp = String(g.carPlate || g.plate || g.car || '').replace(/\s+/g, '');
                return gp && (gp.indexOf(itemPlate) !== -1 || itemPlate.indexOf(gp) !== -1);
            });
            if (byPlate) return byPlate;
        }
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
            if (!item || item.deleted) return;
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
                    target.guardName = matchedGuard.name || target.guardName;
                }
            } else if (item.isOnline === true && item.guardName) {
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
                var mobileQuick = isPending ? ('<div class="mobile-inline-actions">' + actionBtns + '</div>') : '';

                return '<tr>' +
                    '<td><b>' + escHtml(req.guardName) + '</b><br><span style="font-size:11px;color:#64748b;">' + escHtml(req.carPlate) + '</span>' + mobileQuick + '</td>' +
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
                var mobileQuick = active ? ('<div class="mobile-inline-actions">' + action + '</div>') : '';

                return '<tr style="' + (active ? 'background:#fef2f2;' : '') + '">' +
                    '<td><b>' + escHtml(a.guardName) + '</b> (' + escHtml(a.carPlate) + ')' + mobileQuick + '</td>' +
                    '<td>' + escHtml(a.reason || '현장 긴급 호출') + '</td>' +
                    '<td>' + gpsText + '</td>' +
                    '<td><span class="badge ' + (active ? 'badge-red' : 'badge-active') + '">' + escHtml(a.status) + '</span><br><span style="font-size:10px;color:#94a3b8;">' + fmtTime(a.createdAt) + '</span></td>' +
                    '<td>' + action + '</td>' +
                    '</tr>';
            }).join('');
        }

        container.innerHTML =
            '<div style="background:#ffffff;border-radius:14px;padding:20px;border:1px solid #e2e8f0;box-shadow:0 4px 12px rgba(0,0,0,0.03);">' +
            '  <div style="font-weight:800;font-size:15px;color:#0f172a;margin-bottom:12px;display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;">' +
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

    /* =========================================================================
     * ☁️ Firestore guard_accounts 완전 양방향 동기화 (추가·수정·삭제·좌표·상태)
     * ========================================================================= */
    function reconcileGuardsFromCloudSnapshot(snap) {
        if (!snap || typeof guardsData === 'undefined' || !Array.isArray(guardsData)) return;
        var changed = false;

        if (typeof snap.docChanges === 'function') {
            snap.docChanges().forEach(function (change) {
                if (change.type === 'removed') {
                    var remId = String(change.doc.id || '').trim();
                    var idx = guardsData.findIndex(function (g) { return g && String(g.id) === remId; });
                    if (idx !== -1 && guardsData.length > 1) {
                        guardsData.splice(idx, 1);
                        changed = true;
                    }
                }
            });
        }

        snap.forEach(function (doc) {
            var d = doc.data() || {};
            var docId = String(doc.id || '').trim();
            var normDocId = docId.replace(/_/g, '').toLowerCase();
            var acctId = String(d.accountId || '').trim();
            var gName = String(d.guardName || '').trim();

            var foundIdx = guardsData.findIndex(function (g) {
                return g && (String(g.id) === docId || String(g.id || '').replace(/_/g, '').toLowerCase() === normDocId);
            });
            if (foundIdx === -1 && acctId) {
                foundIdx = guardsData.findIndex(function (g) {
                    return g && g.accountId && String(g.accountId).trim().toLowerCase() === acctId.toLowerCase();
                });
            }

            if (d.deleted === true) {
                if (foundIdx !== -1 && guardsData.length > 1) {
                    guardsData.splice(foundIdx, 1);
                    changed = true;
                }
                return;
            }

            if (foundIdx !== -1) {
                var target = guardsData[foundIdx];
                if (docId) target.id = docId;
                if (gName) {
                    target.name = gName;
                    var camNum = String(foundIdx + 1).padStart(2, '0');
                    target.bodycamCam = 'CAM-' + camNum + ' [' + gName + ' 전용 바디캠]';
                }
                if (acctId) target.accountId = acctId;
                if (d.phone) target.phone = d.phone;
                if (d.address) {
                    target.address = d.address;
                    target.locationName = d.address;
                }
                if (d.carPlate) {
                    target.carPlate = d.carPlate;
                    target.car = d.carPlate;
                    var pm = String(d.carPlate).match(/\((.*?)\)/);
                    if (pm) target.plate = pm[1];
                }
                if (d.bankAccount) target.bankAccount = d.bankAccount;
                if (d.twitchChannel) target.twitchChannel = d.twitchChannel;
                if (d.status) {
                    target.status = d.status;
                    target.statusBadge = String(d.status).indexOf('운행') !== -1
                        ? 'badge-active'
                        : (String(d.status).indexOf('대기') !== -1 ? 'badge-pending' : 'badge-blue');
                }
                if (typeof d.lat === 'number' && d.lat > 1) target.lat = d.lat;
                if (typeof d.lng === 'number' && d.lng > 1) target.lng = d.lng;
                if (typeof d.netEarnings === 'number') target.net = d.netEarnings;
                if (typeof d.companyFee === 'number') target.fee = d.companyFee;
                if (typeof d.grossRevenue === 'number') target.gross = d.grossRevenue;
                changed = true;
            } else if (gName) {
                var nextIdx = guardsData.length;
                var newCam = String(nextIdx + 1).padStart(2, '0');
                var carVal = d.carPlate || '발자국동행 케어카 (부산)';
                var pmNew = String(carVal).match(/\((.*?)\)/);
                var stVal = d.status || '🟢 LIVE 운행';
                var newGuard = {
                    id: docId,
                    name: gName,
                    title: (nextIdx + 1) + '호차 전담 케어가드',
                    accountId: acctId || docId,
                    phone: d.phone || '010-0000-0000',
                    address: d.address || '부산광역시',
                    locationName: d.address || '부산광역시',
                    carPlate: carVal,
                    car: carVal,
                    plate: pmNew ? pmNew[1] : carVal,
                    bankAccount: d.bankAccount || '미등록',
                    twitchChannel: d.twitchChannel || 'baldong001',
                    status: stVal,
                    statusBadge: stVal.indexOf('운행') !== -1 ? 'badge-active' : (stVal.indexOf('대기') !== -1 ? 'badge-pending' : 'badge-blue'),
                    color: '#0284c7',
                    temp: '22.5 ℃',
                    bodycamCam: 'CAM-' + newCam + ' [' + gName + ' 전용 바디캠]',
                    assignedPet: '실시간 배차 대기 중',
                    lat: (typeof d.lat === 'number' && d.lat > 1) ? d.lat : 35.1500,
                    lng: (typeof d.lng === 'number' && d.lng > 1) ? d.lng : 129.0500,
                    gross: typeof d.grossRevenue === 'number' ? d.grossRevenue : 0,
                    fee: typeof d.companyFee === 'number' ? d.companyFee : 0,
                    net: typeof d.netEarnings === 'number' ? d.netEarnings : 0
                };
                guardsData.push(newGuard);
                changed = true;
            }
        });

        if (changed) {
            try {
                localStorage.setItem('baljaguk_guards_data', JSON.stringify(guardsData));
                localStorage.setItem('baljaguk_guards', JSON.stringify(guardsData));
            } catch (e) {}
            refreshAllGuardViews();
        }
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

        // 3. 가드 프로필·이름·적립금·삭제 & 출근 상태 실시간 양방향 리스너 (guard_accounts + guard_live)
        authOpsUnsubscribers.push(
            db.collection('guard_accounts').onSnapshot(function (snap) {
                Object.keys(guardOnlineMap).forEach(function (k) {
                    if (k.indexOf('acct:') === 0) delete guardOnlineMap[k];
                });
                snap.forEach(function (doc) {
                    var d = doc.data() || {};
                    if (d.deleted === true) return;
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
                reconcileGuardsFromCloudSnapshot(snap);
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
        if (!isCloudAdminSignedIn()) {
            alert('🔐 먼저 상단 [☁️ DB 로그인] 버튼으로 관리자 계정에 로그인해 주세요.');
            return;
        }
        firebase.firestore().collection('guard_sos_alerts').doc(alertId).set({
            status: '처리 완료',
            resolvedAt: Date.now(),
            resolvedBy: getCurrentAdminDisplayName()
        }, { merge: true }).then(function () {
            alert('✅ SOS 긴급 호출이 확인 및 처리 완료되었습니다.');
        }).catch(function (err) {
            alert('❌ SOS 처리 실패: ' + (err && err.message ? err.message : err));
        });
    };

    window.processWebSettlement = function (reqId, newStatus) {
        if (!reqId || typeof firebase === 'undefined' || !firebase.apps.length) return;
        if (!isCloudAdminSignedIn()) {
            alert('🔐 먼저 상단 [☁️ DB 로그인] 버튼으로 관리자 계정에 로그인해 주세요.');
            return;
        }
        var label = newStatus === '입금 완료' ? '입금 완료 승인' : '반려';
        if (!confirm('해당 가드 정산 신청을 [' + label + '] 처리하시겠습니까?\n(처리 즉시 가드 앱 마이페이지에 실시간 반영됩니다.)')) return;
        firebase.firestore().collection('settlement_requests').doc(reqId).set({
            status: newStatus,
            processedAt: Date.now(),
            processedBy: getCurrentAdminDisplayName()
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

        if (typeof firebase.auth === 'function') {
            if (!authObserverAttached) {
                authObserverAttached = true;
                firebase.auth().onAuthStateChanged(function (user) {
                    if (user) {
                        attachAuthOpsListeners(db);
                    } else {
                        detachAuthOpsListeners();
                        syncMobileDbStatusControls('signed_out', '');
                    }
                });
            }
        } else {
            attachAuthOpsListeners(db);
        }
    }

    function bootstrapMobileAndSyncEnhancements() {
        injectMobileAdminStyles();
        ensureMobileCloudControls();
        wrapDbStatusUpdater();
        fixAllModalOpeners();
        fixPanelGuardsAddButton();
        ensureSaleEditModal();
        overrideCrudWithCloudSync();
        wrapAllTableRenderers();
        syncMobileDbStatusControls(detectCurrentDbUiState(), lastDbDetail);
        attachFirestoreOpsListeners();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', bootstrapMobileAndSyncEnhancements);
    } else {
        bootstrapMobileAndSyncEnhancements();
    }
})();
