/**
 * 🛡️ 발자국동행 웹 관리자 포털 실시간 관제 & PC↔모바일 동기화 확장 모듈 (v1.0.309+)
 * - #1 🚨 가드 현장 응급 SOS 실시간 수신 배너 & 처리 완료 + 실시간 알림음/토스트
 * - #2 💸 가드 주간 정산 입금 신청 승인(가드 적립금 자동 차감) / 반려(연결 오더 정산 잠금 롤백)
 * - #3 🟢 가드 출근/운행 가능 상태(ON/OFF) 실시간 표시 & 개별 PIN(SHA-256) 설정
 * - #4 📸 오더 통합 검수 모달 (픽업·귀가·멀티 영수증·멀티 처방전·도어락 프라이버시 모자이크·실시간 1:1 안심톡)
 * - #5 ⚡ 인라인 가드 즉시 재배정 & PC↔모바일 Cloud DB(Firestore) 양방향 동기화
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

    /**
     * 🔒 완료/취소/환불 오더 저장 시 도어락 비밀번호 영구 파기 + 바디캠 LIVE 자동 종료 패치 (Android·iOS 1:1)
     */
    function applyTerminalOrderSecurityPatch(payload) {
        if (!payload || typeof payload !== 'object') return payload;
        try {
            if (typeof firebase !== 'undefined' && firebase.firestore && firebase.firestore.FieldValue) {
                payload.encryptedDoorlock = firebase.firestore.FieldValue.delete();
                payload.doorlockPassword = firebase.firestore.FieldValue.delete();
            } else {
                payload.encryptedDoorlock = '';
            }
        } catch (e) {
            payload.encryptedDoorlock = '';
        }
        payload.doorlockPurged = true;
        payload.bodycamLiveUrl = '';
        payload.bodycamLiveActive = false;
        return payload;
    }

    /**
     * 💳 오더에 실제 PG 결제키(paymentKey / extraFeePaymentKey)가 존재하면 Cloud Functions cancelPgPayment 호출
     * - SANDBOX_ / point_full_ 결제키는 서버에서도 안전하게 감사 로그만 남기고 통과됩니다.
     * - 실결제 PG 취소 실패 시 Promise를 reject하여 관리자 화면에 오류 원인을 표시합니다.
     */
    function cancelOrderPgIfNeeded(db, orderId, cancelReason) {
        var cleanOrderId = String(orderId || '').trim();
        if (!cleanOrderId || !db) return Promise.resolve({ skipped: true });
        return db.collection('orders').doc(cleanOrderId).get().then(function (snap) {
            if (!snap || !snap.exists) return { skipped: true };
            var d = snap.data() || {};
            var keysToCancel = [];
            var mainKey = String(d.paymentKey || '').trim();
            if (mainKey && mainKey.indexOf('point_full_') !== 0) {
                keysToCancel.push({ paymentKey: mainKey, label: '기본 결제' });
            }
            var extraKey = String(d.extraFeePaymentKey || '').trim();
            if (d.extraFeePaid && extraKey && extraKey.indexOf('point_full_') !== 0 && extraKey !== mainKey) {
                keysToCancel.push({ paymentKey: extraKey, label: '추가 요금 결제' });
            }
            if (keysToCancel.length === 0) return { skipped: true };
            if (typeof firebase === 'undefined' || !firebase.app || typeof firebase.app().functions !== 'function') {
                return Promise.reject(new Error('Firebase Functions SDK가 로드되지 않아 PG 결제 취소를 호출할 수 없습니다. 페이지를 새로고침 후 다시 시도해 주세요.'));
            }
            var cancelCallable = firebase.app().functions('asia-northeast3').httpsCallable('cancelPgPayment');
            return keysToCancel.reduce(function (chain, item) {
                return chain.then(function () {
                    return cancelCallable({
                        orderId: cleanOrderId,
                        paymentKey: item.paymentKey,
                        cancelReason: String(cancelReason || '관리자 환불 취소')
                    });
                });
            }, Promise.resolve());
        });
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

    /**
     * 🔐 Android AuthSecurityHelper.sha256Salted("guard_common", pin)과 100% 동일한 Salted SHA-256 해시 생성
     */
    function sha256SaltedGuardPin(pin) {
        var cleanPin = String(pin || '').trim();
        if (!cleanPin) return Promise.resolve('');
        if (typeof window === 'undefined' || !window.crypto || !window.crypto.subtle || typeof TextEncoder === 'undefined') {
            return Promise.reject(new Error('보안 암호화(Web Crypto SHA-256)를 지원하지 않는 환경입니다. HTTPS(baldong.com/gate96)에서 접속해 주세요.'));
        }
        var raw = 'BaldongAuthSalt#2026!|guard_common|' + cleanPin;
        var bytes = new TextEncoder().encode(raw);
        return window.crypto.subtle.digest('SHA-256', bytes).then(function (buf) {
            var arr = new Uint8Array(buf);
            var hex = '';
            for (var i = 0; i < arr.length; i++) {
                hex += arr[i].toString(16).padStart(2, '0');
            }
            return hex;
        });
    }

    /**
     * 정산 신청서(req)에 해당하는 가드 프로필 조회 (ID -> 계정ID -> 이름 -> 차량번호 순)
     */
    function findGuardForSettlementRequest(req) {
        if (!req || typeof guardsData === 'undefined' || !Array.isArray(guardsData)) return null;
        var reqGuardId = String(req.guardId || '').trim().toLowerCase();
        var reqAccountId = String(req.accountId || '').trim().toLowerCase();
        var reqName = String(req.guardName || '').trim();
        var reqShortName = reqName.replace(/가드/g, '').trim();
        var reqPlate = String(req.carPlate || '').replace(/\s+/g, '');

        if (reqGuardId) {
            var byId = guardsData.find(function (g) { return g && String(g.id || '').trim().toLowerCase() === reqGuardId; });
            if (byId) return byId;
        }
        if (reqAccountId) {
            var byAcct = guardsData.find(function (g) { return g && String(g.accountId || '').trim().toLowerCase() === reqAccountId; });
            if (byAcct) return byAcct;
        }
        if (reqName) {
            var byExactName = guardsData.find(function (g) { return g && String(g.name || '').trim() === reqName; });
            if (byExactName) return byExactName;
            if (reqShortName) {
                var byShort = guardsData.find(function (g) {
                    if (!g || !g.name) return false;
                    var gs = String(g.name).replace(/가드/g, '').trim();
                    return gs && (gs === reqShortName || String(g.name).indexOf(reqShortName) !== -1 || reqName.indexOf(gs) !== -1);
                });
                if (byShort) return byShort;
            }
        }
        if (reqPlate) {
            var byPlate = guardsData.find(function (g) {
                if (!g) return false;
                var gp = String(g.carPlate || g.car || g.plate || '').replace(/\s+/g, '');
                return gp && (gp.indexOf(reqPlate) !== -1 || reqPlate.indexOf(gp) !== -1);
            });
            if (byPlate) return byPlate;
        }
        return null;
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
            '#order-inspect-modal .modal-box { max-width: 860px; width: 95%; max-height: 90vh; overflow-y: auto; }',
            '.inspect-summary-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 12px; margin-bottom: 14px; font-size: 12px; }',
            '.inspect-summary-item { display: flex; flex-direction: column; gap: 2px; min-width: 0; }',
            '.inspect-summary-label { font-size: 11px; color: #64748b; font-weight: 700; }',
            '.inspect-summary-val { font-size: 12.5px; color: #0f172a; font-weight: 800; word-break: break-word; }',
            '.inspect-section-title { font-size: 13.5px; font-weight: 800; color: #0f172a; margin: 14px 0 8px; display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; }',
            '.inspect-photo-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(145px, 1fr)); gap: 10px; }',
            '.inspect-photo-card { position: relative; border: 1px solid #e2e8f0; border-radius: 10px; overflow: hidden; background: #ffffff; box-shadow: 0 2px 6px rgba(15,23,42,0.05); }',
            '.inspect-photo-thumb-wrap { position: relative; width: 100%; height: 130px; background: #0f172a; overflow: hidden; cursor: pointer; display: flex; align-items: center; justify-content: center; }',
            '.inspect-photo-thumb { width: 100%; height: 100%; object-fit: cover; transition: filter 0.2s ease, transform 0.2s ease; display: block; }',
            '.inspect-photo-thumb.blurred { filter: blur(18px) brightness(0.7); transform: scale(1.08); }',
            '.inspect-doorlock-cover { position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px; padding: 10px; text-align: center; background: rgba(15,23,42,0.45); color: #ffffff; font-size: 11px; font-weight: 800; cursor: pointer; }',
            '.inspect-photo-caption { padding: 7px 8px; font-size: 11.5px; font-weight: 700; color: #334155; display: flex; align-items: center; justify-content: space-between; gap: 6px; background: #f8fafc; }',
            '.inspect-chat-box { max-height: 300px; overflow-y: auto; background: #f1f5f9; border: 1px solid #cbd5e1; border-radius: 12px; padding: 12px; display: flex; flex-direction: column; gap: 8px; }',
            '.inspect-chat-row { display: flex; flex-direction: column; max-width: 82%; }',
            '.inspect-chat-row.driver { align-self: flex-end; align-items: flex-end; }',
            '.inspect-chat-row.guardian { align-self: flex-start; align-items: flex-start; }',
            '.inspect-chat-meta { font-size: 10.5px; color: #64748b; margin-bottom: 3px; font-weight: 700; }',
            '.inspect-chat-bubble { padding: 8px 11px; border-radius: 12px; font-size: 12.5px; line-height: 1.45; word-break: break-word; white-space: pre-wrap; box-shadow: 0 1px 3px rgba(15,23,42,0.06); }',
            '.inspect-chat-row.driver .inspect-chat-bubble { background: #0284c7; color: #ffffff; border-bottom-right-radius: 3px; }',
            '.inspect-chat-row.guardian .inspect-chat-bubble { background: #ffffff; color: #0f172a; border: 1px solid #e2e8f0; border-bottom-left-radius: 3px; }',
            '.inspect-chat-photo { max-width: 200px; max-height: 180px; border-radius: 8px; margin-top: 6px; cursor: pointer; display: block; object-fit: cover; border: 1px solid rgba(255,255,255,0.35); }',
            '#admin-photo-lightbox { position: fixed; inset: 0; background: rgba(2,6,23,0.92); z-index: 99999; display: none; align-items: center; justify-content: center; flex-direction: column; gap: 12px; padding: 18px; }',
            '#admin-photo-lightbox.open { display: flex; }',
            '#admin-photo-lightbox img { max-width: 94vw; max-height: 78vh; border-radius: 10px; box-shadow: 0 12px 40px rgba(0,0,0,0.6); object-fit: contain; background: #0f172a; }',
            '#admin-live-toast-stack { position: fixed; top: 18px; right: 18px; z-index: 99990; display: flex; flex-direction: column; gap: 8px; max-width: 360px; width: calc(100vw - 28px); pointer-events: none; }',
            '.admin-live-toast { pointer-events: auto; background: #0f172a; color: #f8fafc; border-left: 5px solid #38bdf8; border-radius: 12px; padding: 12px 14px; box-shadow: 0 10px 28px rgba(15,23,42,0.32); display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; font-size: 12.5px; line-height: 1.4; }',
            '.admin-live-toast.toast-sos { background: #7f1d1d; border-left-color: #f87171; }',
            '.admin-live-toast.toast-settlement { background: #78350f; border-left-color: #fbbf24; }',
            '.admin-live-toast.toast-order { background: #0c4a6e; border-left-color: #38bdf8; }',
            '.admin-live-toast.toast-success { background: #064e3b; border-left-color: #34d399; }',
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
            '  .inspect-summary-grid { grid-template-columns: repeat(2, minmax(0, 1fr)) !important; }',
            '  #admin-live-toast-stack { top: 60px; right: 10px; left: 10px; width: auto; max-width: none; }',
            '}',
            '@media (max-width: 600px) {',
            '  #user-detail-content [style*="grid-template-columns:1fr 1fr"] { grid-template-columns: 1fr !important; }',
            '  #user-detail-content [style*="grid-column:span 2"] { grid-column: span 1 !important; }',
            '  .inspect-summary-grid { grid-template-columns: 1fr !important; }',
            '  .inspect-photo-grid { grid-template-columns: repeat(2, minmax(0, 1fr)) !important; }',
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

        // 모든 모달(.modal-overlay) 바깥 배경 클릭 & ESC 키 닫기 일괄 지원
        function closeAnyActiveModal(modalEl) {
            if (!modalEl) return;
            var id = modalEl.id;
            if (id === 'bodycam-modal' && typeof window.closeBodycamModalSafe === 'function') {
                window.closeBodycamModalSafe();
            } else if (id === 'order-inspect-modal' && typeof window.closeOrderInspectModal === 'function') {
                window.closeOrderInspectModal();
            } else if (id === 'fcm-broadcast-modal' && typeof window.closeFcmBroadcastModal === 'function') {
                window.closeFcmBroadcastModal();
            } else if (id && typeof window.closeModal === 'function') {
                window.closeModal(id);
            } else {
                modalEl.classList.remove('active');
                modalEl.style.display = 'none';
                modalEl.style.pointerEvents = '';
            }
        }

        if (!window.__baldongGlobalModalDismissBound) {
            window.__baldongGlobalModalDismissBound = true;
            document.addEventListener('click', function (e) {
                if (e.target && e.target.classList && e.target.classList.contains('modal-overlay')) {
                    closeAnyActiveModal(e.target);
                }
            });
            document.addEventListener('keydown', function (e) {
                if (e.key !== 'Escape') return;
                var lb = document.getElementById('admin-photo-lightbox');
                if (lb && lb.classList.contains('open')) {
                    if (typeof window.closeAdminPhotoLightbox === 'function') {
                        window.closeAdminPhotoLightbox();
                    }
                    return;
                }
                var overlays = document.querySelectorAll('.modal-overlay.active');
                if (overlays.length > 0) {
                    closeAnyActiveModal(overlays[overlays.length - 1]);
                }
            });
        }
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
                    matchedOrder.status = '환불 취소 완료 💳';
                    matchedOrder.dispatchStatus = 'REFUNDED';
                    matchedOrder.isCompleted = true;
                    matchedOrder.isCancelled = true;
                } else if (statusVal === '정산 완료') {
                    matchedOrder.status = '6. 동행 완료 (안전 귀가 완료 ✅)';
                    matchedOrder.isCompleted = true;
                    matchedOrder.isCancelled = false;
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
                isCompleted: statusVal === '정산 완료' || statusVal === '취소/환불',
                updatedAt: Date.now()
            };
            if (statusVal === '취소/환불') {
                payload.dispatchStatus = 'REFUNDED';
                payload.status = '환불 취소 완료 💳';
                payload.cancelReason = '관리자 매출 정산 환불 취소';
                applyTerminalOrderSecurityPatch(payload);
            } else if (statusVal === '정산 완료') {
                payload.status = '6. 동행 완료 (안전 귀가 완료 ✅)';
                applyTerminalOrderSecurityPatch(payload);
            }
            writeToCloudWithFeedback(
                function (db) {
                    var pgStep = (statusVal === '취소/환불')
                        ? cancelOrderPgIfNeeded(db, sale.id, '관리자 매출 정산 환불 취소')
                        : Promise.resolve();
                    return pgStep.then(function () {
                        return db.collection('orders').doc(String(sale.id)).set(payload, { merge: true });
                    });
                },
                statusVal === '취소/환불'
                    ? '💳 매출/정산 [' + sale.id + '] 환불 취소(PG 결제 취소 연동 + 도어락 파기)가 Cloud DB에 반영되었습니다!'
                    : '✅ 매출/정산 내역 [' + sale.id + '] (' + finalNum.toLocaleString() + '원)이 PC·모바일 Cloud DB에 실시간 반영되었습니다!'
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
        if (txt.indexOf('사진·채팅') !== -1 || txt.indexOf('사진·톡') !== -1) return 1;
        if (txt.indexOf('수정') !== -1) return 2;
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
    function refreshAllGuardViews(targetGuardId, skipMarkerRebuild) {
        if (typeof renderGuardsManagementTable === 'function') renderGuardsManagementTable();
        if (typeof renderGuardFleetBar === 'function') renderGuardFleetBar();
        if (!skipMarkerRebuild && typeof renderGuardMarkersOnMap === 'function') renderGuardMarkersOnMap();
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
            var pinEl = document.getElementById('form-guard-pin');
            var pinResetEl = document.getElementById('form-guard-pin-reset');
            var rawPin = pinEl ? pinEl.value.trim() : '';
            var resetPin = Boolean(pinResetEl && pinResetEl.checked);

            if (!name) {
                alert('가드 성함을 입력해 주세요.');
                return;
            }
            if (!resetPin && rawPin.length > 0 && rawPin.length < 4) {
                alert('가드 로그인 비밀번호(PIN)는 최소 4자 이상 입력해 주세요.');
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

            var pinPromise = (!resetPin && rawPin.length > 0)
                ? sha256SaltedGuardPin(rawPin)
                : Promise.resolve(null);

            pinPromise.then(function (hashedPin) {
                var cloudPayload = {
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
                };
                var pinNote = '';
                if (resetPin) {
                    cloudPayload.passwordHash = '';
                    cloudPayload.guardPin = '';
                    cloudPayload.password = '';
                    pinNote = '\n🔐 개별 비밀번호가 초기화되어 공통 비밀번호로 복원되었습니다.';
                } else if (hashedPin) {
                    cloudPayload.passwordHash = hashedPin;
                    cloudPayload.guardPin = '';
                    cloudPayload.password = '';
                    pinNote = '\n🔐 개별 로그인 비밀번호(SHA-256 암호화)가 안전하게 설정되었습니다.';
                }

                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('guard_accounts').doc(String(guardItem.id)).set(cloudPayload, { merge: true });
                    },
                    '✅ [' + name + '] 가드 정보 및 적립금(' + netVal.toLocaleString() + '원)이 PC·모바일 Cloud DB에 실시간 반영되었습니다!' + pinNote
                );
            }).catch(function (err) {
                alert('❌ 비밀번호 암호화 실패: ' + (err && err.message ? err.message : err));
            });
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

        function buildPublicTrackingToken(orderLike) {
            if (!orderLike) return '';
            var existingToken = String(orderLike.trackingToken || '').trim();
            if (existingToken.length >= 12) return existingToken;
            var cleanId = String(orderLike.id || '').replace(/[^a-zA-Z0-9]/g, '');
            if (!cleanId) return '';
            var generated = 'TRK_' + cleanId + '_BALDONG';
            return generated.length >= 12 ? generated : '';
        }

        function deriveOrderSyncFlags(statusStr, existingDispatch) {
            var st = String(statusStr || '').trim();
            var prev = String(existingDispatch || '').trim();
            if (st.indexOf('환불') !== -1) {
                return { isCompleted: true, isCancelled: true, dispatchStatus: 'REFUNDED' };
            }
            if (st.indexOf('취소') !== -1) {
                return { isCompleted: true, isCancelled: true, dispatchStatus: 'CANCELLED' };
            }
            // 6단계 최종 완료(동행 완료 / 귀가 완료 / 정산 완료)만 isCompleted: true (4단계 진료 완료는 아직 귀가 전!)
            if (st.indexOf('동행 완료') !== -1 || st.indexOf('귀가 완료') !== -1 || st.indexOf('정산 완료') !== -1 || st.indexOf('6.') === 0) {
                var doneDispatch = (prev && prev !== 'CANCELLED' && prev !== 'REFUNDED' && prev !== '배차 대기') ? prev : '배차 수락';
                return { isCompleted: true, isCancelled: false, dispatchStatus: doneDispatch };
            }
            if (st.indexOf('배차 대기') !== -1 || st.indexOf('접수 대기') !== -1) {
                return { isCompleted: false, isCancelled: false, dispatchStatus: '배차 대기' };
            }
            if (
                st.indexOf('픽업') !== -1 ||
                st.indexOf('병원') !== -1 ||
                st.indexOf('진료') !== -1 ||
                st.indexOf('귀가') !== -1 ||
                /^[1-5]\./.test(st)
            ) {
                var activeDispatch = (prev && prev !== 'CANCELLED' && prev !== 'REFUNDED' && prev !== '배차 대기') ? prev : '배차 수락';
                return { isCompleted: false, isCancelled: false, dispatchStatus: activeDispatch };
            }
            return { isCompleted: false, isCancelled: false, dispatchStatus: '배차 대기' };
        }

        function buildPublicTrackingPayload(orderLike, nowTs) {
            return {
                orderId: String(orderLike.id || '').slice(0, 80),
                petName: String(orderLike.pet || '반려동물').slice(0, 60),
                species: String(orderLike.type || '🐶 강아지').slice(0, 30),
                hospitalName: String(orderLike.hospital || '동물병원').slice(0, 120),
                status: String(orderLike.status || '접수 대기 (배차 대기)').slice(0, 80),
                dispatchStatus: String(orderLike.dispatchStatus || '배차 대기').slice(0, 40),
                vehicleInfo: String(orderLike.vehicleInfo || '발자국동행 케어카').slice(0, 80),
                guardName: String(orderLike.guard || '담당 가드').slice(0, 60),
                isCompleted: Boolean(orderLike.isCompleted),
                updatedAt: nowTs
            };
        }

        // 6. 오더 저장 / 삭제 / 리포트 저장 (createdAt · dispatchStatus · isCompleted · public_tracking 완전 동기화)
        window.saveOrderForm = function () {
            var editIdx = document.getElementById('edit-order-id').value;
            var existingOrder = (editIdx !== '' && typeof ordersData !== 'undefined') ? ordersData[editIdx] : null;
            var nowTs = Date.now();
            var preservedCreatedAt = (existingOrder && Number(existingOrder.createdAt) > 0)
                ? Number(existingOrder.createdAt)
                : nowTs;
            var statusVal = document.getElementById('form-order-status').value || '접수 대기 (배차 대기)';
            var guardInput = (document.getElementById('form-order-guard').value || '').trim() || '담당 가드';
            var flags = deriveOrderSyncFlags(statusVal, existingOrder ? existingOrder.dispatchStatus : '');

            var matchedGuard = null;
            if (typeof guardsData !== 'undefined' && Array.isArray(guardsData)) {
                matchedGuard = guardsData.find(function (g) {
                    return g && g.name && (g.name === guardInput || guardInput.indexOf(g.name) !== -1);
                }) || null;
            }
            var resolvedGuardId = matchedGuard
                ? String(matchedGuard.id || '')
                : (existingOrder && existingOrder.assignedGuardId ? String(existingOrder.assignedGuardId) : '');
            var resolvedVehicleInfo = matchedGuard
                ? (matchedGuard.carPlate || matchedGuard.car || '발자국동행 케어카')
                : (existingOrder && existingOrder.vehicleInfo ? existingOrder.vehicleInfo : '발자국동행 케어카');

            var orderId = existingOrder ? existingOrder.id : ('ORD-' + nowTs.toString().slice(-6));
            var trackingToken = buildPublicTrackingToken({
                id: orderId,
                trackingToken: existingOrder ? existingOrder.trackingToken : ''
            });

            var newOrder = Object.assign({}, existingOrder || {}, {
                id: orderId,
                trim: existingOrder ? (existingOrder.trim || '📅 예약 진료') : '📅 예약 진료',
                type: document.getElementById('form-order-species').value,
                pet: document.getElementById('form-order-pet').value || '반려동물',
                owner: document.getElementById('form-order-owner').value || '보호자님',
                phone: document.getElementById('form-order-phone').value || '연락처 미등록',
                pickup: document.getElementById('form-order-pickup').value || '주소 미등록 (마이페이지 설정 필요)',
                hospital: document.getElementById('form-order-hospital').value || '동물병원',
                time: document.getElementById('form-order-time').value || '오늘 10:00',
                status: statusVal,
                dispatchStatus: flags.dispatchStatus,
                isCompleted: flags.isCompleted,
                isCancelled: flags.isCancelled,
                guard: guardInput,
                assignedGuardId: resolvedGuardId,
                vehicleInfo: resolvedVehicleInfo,
                trackingToken: trackingToken,
                price: document.getElementById('form-order-price').value || '35,000원',
                doctorNote: existingOrder ? existingOrder.doctorNote : '',
                prescription: existingOrder ? existingOrder.prescription : '',
                createdAt: preservedCreatedAt,
                updatedAt: nowTs
            });

            if (editIdx !== '') {
                ordersData[editIdx] = newOrder;
            } else {
                ordersData.unshift(newOrder);
            }

            window.closeModal('order-form-modal');
            if (typeof persistData === 'function') persistData();

            var wasAlreadyCancelled = Boolean(existingOrder && existingOrder.isCancelled);
            var shouldCancelPg = Boolean(flags.isCancelled && !wasAlreadyCancelled && existingOrder && existingOrder.id);

            writeToCloudWithFeedback(
                function (db) {
                    var pgStep = shouldCancelPg
                        ? cancelOrderPgIfNeeded(db, newOrder.id, '관리자 오더 상태 변경 (' + statusVal + ')')
                        : Promise.resolve();
                    return pgStep.then(function () {
                        var batch = db.batch();
                        var orderPayload = {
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
                            dispatchStatus: newOrder.dispatchStatus,
                            isCompleted: newOrder.isCompleted,
                            assignedGuardName: newOrder.guard,
                            assignedGuardId: newOrder.assignedGuardId,
                            vehicleInfo: newOrder.vehicleInfo,
                            estimatedPrice: newOrder.price,
                            doctorNote: newOrder.doctorNote || '',
                            prescription: newOrder.prescription || '',
                            createdAt: preservedCreatedAt,
                            updatedAt: nowTs
                        };
                        if (trackingToken) {
                            orderPayload.trackingToken = trackingToken;
                        }
                        if (flags.isCompleted || flags.isCancelled) {
                            applyTerminalOrderSecurityPatch(orderPayload);
                        }
                        batch.set(db.collection('orders').doc(String(newOrder.id)), orderPayload, { merge: true });
                        if (trackingToken.length >= 12) {
                            batch.set(
                                db.collection('public_tracking').doc(trackingToken),
                                buildPublicTrackingPayload(newOrder, nowTs),
                                { merge: true }
                            );
                        }
                        return batch.commit();
                    });
                },
                editIdx !== ''
                    ? (shouldCancelPg
                        ? '💳 오더 [' + newOrder.id + '] 취소/환불(PG 연동 + 도어락 파기) 및 실시간 추적이 동기화되었습니다!'
                        : '💾 오더 [' + newOrder.id + '] 정보가 수정되어 앱·보호자 실시간 추적(Cloud DB)에 동기화되었습니다!')
                    : '➕ 신규 오더 [' + newOrder.id + '] 가 앱·Cloud DB에 실시간 등록되었습니다!'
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
            // 4단계 진료 리포트 전송은 아직 귀가 전(5단계 귀가 출발 · 6단계 동행 완료 대기)이므로 이미 완료된 오더가 아니면 isCompleted: false 유지
            var keepCompleted = Boolean(order.isCompleted);
            if (!keepCompleted) {
                order.status = '4. 진료 완료 (리포트/영수증 전송 완료 📄)';
            }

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
                            isCompleted: keepCompleted,
                            updatedAt: Date.now()
                        }, { merge: true });
                    },
                    '📤 [' + order.pet + '] 아이의 수의사 진료 리포트가 Cloud DB 및 고객 앱에 전송 완료되었습니다!'
                );
            }
        };

        window.deleteReportOnlyFromModal = function () {
            var targetId = (typeof selectedReportOrderId !== 'undefined') ? selectedReportOrderId : null;
            var order = (typeof ordersData !== 'undefined' && targetId)
                ? ordersData.find(function (o) { return o && o.id === targetId; })
                : null;
            if (!order) return;
            if (!confirm('[' + (order.pet || '아이') + '] 아이의 작성된 진료 소견 및 처방 리포트 내용만 삭제하시겠습니까?\n(예약 오더 자체는 유지됩니다.)')) return;
            order.doctorNote = '';
            order.prescription = '';
            var noteEl = document.getElementById('report-doctor-note');
            var rxEl = document.getElementById('report-prescription');
            if (noteEl) noteEl.value = '';
            if (rxEl) rxEl.value = '';
            window.closeModal('report-modal');
            if (typeof persistData === 'function') persistData();

            if (order.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('orders').doc(String(order.id)).set({
                            doctorNote: '',
                            prescription: '',
                            updatedAt: Date.now()
                        }, { merge: true });
                    },
                    '🗑️ [' + (order.pet || '아이') + '] 아이의 진료 리포트 내용이 Cloud DB에서 삭제되었습니다.'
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
                pets: existingUser && Array.isArray(existingUser.pets) ? existingUser.pets : [],
                profileImage: existingUser ? (existingUser.profileImage || '') : '',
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

        // 8. 매출 정산 삭제 (PG 환불 취소 연동 + 도어락 파기 + Cloud DB 반영)
        window.deleteSaleItem = function (index) {
            var sale = (typeof salesData !== 'undefined') ? salesData[index] : null;
            if (!sale) return;
            if (!confirm('정말로 매출 정산 내역 [' + sale.id + '] 항목을 삭제(취소/환불 제외)하시겠습니까?')) return;

            salesData.splice(index, 1);
            if (typeof persistData === 'function') persistData();
            if (typeof renderExpensesTable === 'function') renderExpensesTable();

            if (sale.id) {
                writeToCloudWithFeedback(
                    function (db) {
                        return cancelOrderPgIfNeeded(db, sale.id, '관리자 매출 정산 제외 취소').then(function () {
                            var payload = {
                                dispatchStatus: 'CANCELLED',
                                status: '❌ 예약 취소 (매출 정산 제외)',
                                cancelReason: '매출/정산에서 삭제됨',
                                isCompleted: true,
                                updatedAt: Date.now()
                            };
                            applyTerminalOrderSecurityPatch(payload);
                            return db.collection('orders').doc(String(sale.id)).set(payload, { merge: true });
                        });
                    },
                    '🗑️ 매출 정산 항목 [' + sale.id + '] 이 PG 취소 확인 및 도어락 파기와 함께 Cloud DB에서 제외 처리되었습니다.'
                );
            }
        };

        // 9. 이벤트/후기 검수 승인 · 삭제 (Cloud DB 로그인 확인 및 실패 알림 보장)
        window.approveEventSubmission = function (subIndex) {
            var sub = (typeof eventSubmissionsData !== 'undefined') ? eventSubmissionsData[subIndex] : null;
            if (!sub) return;
            if (!isCloudAdminSignedIn()) {
                alert('⚠️ 상단 [☁️ DB 로그인]으로 관리자 로그인 후 이벤트 승인 및 포인트 지급을 진행해 주세요.');
                return;
            }
            var reward = Number(sub.rewardPoints) || 10000;
            var isPhotoReview = sub.type === 'PHOTO_REVIEW' || reward === 3000;
            var eventLabel = isPhotoReview ? '📸 포토 후기 이벤트' : '🎉 블로그/유튜브 후기 이벤트';
            var doneStatus = isPhotoReview
                ? '✅ 관리자 확인 완료 (3,000P 지급 완료)'
                : '✅ 관리자 확인 완료 (10,000P 지급 완료)';
            var reasonTitle = isPhotoReview
                ? '📸 포토 후기 승인 (+3,000P)'
                : '🎉 블로그/유튜브 후기 승인 (+10,000P)';
            if (!confirm('[' + (sub.userName || '회원') + '] 님의 ' + eventLabel + ' 신청을 승인하고 +' + reward.toLocaleString() + 'P를 지급하시겠습니까?')) return;

            sub.status = doneStatus;
            var userIdx = -1;
            if (typeof usersData !== 'undefined' && Array.isArray(usersData)) {
                if (sub.userId) {
                    userIdx = usersData.findIndex(function (u) { return u && (u.docId === sub.userId || u.phone === sub.userId); });
                }
                if (userIdx === -1 && sub.userName) {
                    var cleanSubName = String(sub.userName || '').replace(/보호자님/g, '').trim();
                    userIdx = usersData.findIndex(function (u) {
                        var cleanUName = String((u && u.name) || '').replace(/보호자님/g, '').trim();
                        return cleanUName.length >= 2 && cleanUName === cleanSubName;
                    });
                }
            }

            if (typeof persistData === 'function') persistData();

            writeToCloudWithFeedback(
                function (db) {
                    var nowTs = Date.now();
                    var dt = (typeof getFormattedDateAndExpire === 'function') ? getFormattedDateAndExpire() : { nowStr: '', expStr: '' };
                    var newLog = {
                        id: 'pt_' + nowTs,
                        title: reasonTitle,
                        amount: reward,
                        dateText: dt.nowStr,
                        expireDateText: dt.expStr,
                        isEarned: true
                    };
                    var targetUserDocId = (userIdx !== -1 && usersData[userIdx])
                        ? (usersData[userIdx].docId || usersData[userIdx].phone || sub.userId)
                        : sub.userId;

                    var pointPromise = Promise.resolve();
                    if (targetUserDocId) {
                        var userRef = db.collection('users').doc(String(targetUserDocId));
                        pointPromise = userRef.get().then(function (doc) {
                            var curPts = (doc.exists && typeof doc.data().points === 'number') ? doc.data().points : 1000;
                            var logs = [];
                            if (doc.exists && doc.data().point_logs_json) {
                                try { logs = JSON.parse(doc.data().point_logs_json); } catch (e) { logs = []; }
                            }
                            logs.unshift(newLog);
                            var nextPts = curPts + reward;
                            if (userIdx !== -1 && usersData[userIdx]) {
                                usersData[userIdx].points = nextPts;
                                usersData[userIdx].pointLogs = logs;
                            }
                            return userRef.set({
                                points: nextPts,
                                points_ts: nowTs,
                                point_logs_json: JSON.stringify(logs),
                                point_logs_json_ts: nowTs,
                                updatedAt: nowTs
                            }, { merge: true });
                        });
                    }

                    return pointPromise.then(function () {
                        if (!sub.docId) return;
                        return db.collection('event_submissions').doc(String(sub.docId)).set({
                            status: doneStatus,
                            approvedAt: nowTs
                        }, { merge: true });
                    }).then(function () {
                        if (typeof persistData === 'function') persistData();
                    });
                },
                '✅ [' + (sub.userName || '회원') + '] 님의 검토 승인이 완료되어 +' + reward.toLocaleString() + ' P가 Cloud DB 및 고객 앱에 즉시 지급되었습니다!'
            );
        };

        window.deleteEventSubmission = function (subIndex) {
            var sub = (typeof eventSubmissionsData !== 'undefined') ? eventSubmissionsData[subIndex] : null;
            if (!sub) return;
            if (!confirm('정말로 [' + (sub.userName || '회원') + '] 님의 이벤트/후기 검수 신청 항목을 삭제하시겠습니까?')) return;
            eventSubmissionsData.splice(subIndex, 1);
            if (typeof persistData === 'function') persistData();
            if (sub.docId) {
                writeToCloudWithFeedback(
                    function (db) {
                        return db.collection('event_submissions').doc(String(sub.docId)).delete();
                    },
                    '🗑️ [' + (sub.userName || '회원') + '] 님의 이벤트 검수 신청 항목이 Cloud DB에서 삭제되었습니다.'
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
                isOnline: g.isOnDuty === true ? true : false,
                isOnDuty: typeof g.isOnDuty === 'boolean' ? g.isOnDuty : null,
                serviceDistricts: Array.isArray(g.serviceDistricts) && g.serviceDistricts.length > 0 ? g.serviceDistricts : ['부산 전체'],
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
                    if (Array.isArray(item.serviceDistricts) && item.serviceDistricts.length > 0) {
                        target.serviceDistricts = item.serviceDistricts;
                    }
                    if (typeof item.isOnDuty === 'boolean') {
                        target.isOnDuty = item.isOnDuty;
                    }
                    var effectiveOnline = (typeof item.isOnline === 'boolean')
                        ? item.isOnline
                        : (item.isOnDuty === true);
                    if (itemTs >= (target.updatedAt || 0)) {
                        target.isOnline = Boolean(effectiveOnline);
                        target.updatedAt = itemTs;
                    } else if (effectiveOnline === true && target.updatedAt === 0) {
                        target.isOnline = true;
                    }
                    target.guardName = matchedGuard.name || target.guardName;
                }
            } else if ((item.isOnline === true || item.isOnDuty === true) && item.guardName) {
                var extraKey = 'extra_' + (item.docId || item.guardName);
                if (!merged[extraKey]) {
                    merged[extraKey] = {
                        id: extraKey,
                        guardName: item.guardName,
                        carPlate: item.carPlate || '',
                        isOnline: true,
                        isOnDuty: typeof item.isOnDuty === 'boolean' ? item.isOnDuty : true,
                        serviceDistricts: Array.isArray(item.serviceDistricts) && item.serviceDistricts.length > 0 ? item.serviceDistricts : ['부산 전체'],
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
            var distList = Array.isArray(g.serviceDistricts) && g.serviceDistricts.length > 0 ? g.serviceDistricts : ['부산 전체'];
            var distSummary = distList.length <= 2 ? distList.join('·') : (distList.slice(0, 2).join('·') + ' 외 ' + (distList.length - 2));
            return '<span style="display:inline-flex;align-items:center;gap:6px;background:' + bg + ';border:1px solid ' + border + ';color:' + color + ';padding:5px 11px;border-radius:20px;font-size:12px;font-weight:700;">' +
                escHtml(g.guardName) + ' · ' + badge + ' <span style="opacity:0.85;font-size:10.5px;">📍' + escHtml(distSummary) + '</span>' + (g.updatedAt ? ' <span style="opacity:0.7;font-size:10px;">(' + fmtTime(g.updatedAt) + ')</span>' : '') +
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

    function isSettlementTax33Enabled() {
        try {
            return localStorage.getItem('baldong_settlement_apply_tax33') === 'true';
        } catch (e) {
            return false;
        }
    }

    function calcSettlementTaxBreakdown(netAmount) {
        var net = Math.max(0, Math.round(Number(netAmount) || 0));
        var incomeTax = Math.floor(net * 0.03);
        var localTax = Math.floor(net * 0.003);
        var totalTax = incomeTax + localTax;
        var finalPayout = Math.max(0, net - totalTax);
        return {
            net: net,
            incomeTax: incomeTax,
            localTax: localTax,
            totalTax: totalTax,
            finalPayout: finalPayout
        };
    }

    function parseBankAccountParts(rawAccount) {
        var text = String(rawAccount || '').trim();
        if (!text) return { bank: '', accountNo: '', holder: '' };
        var tokens = text.split(/\s+/);
        var bank = tokens[0] || '';
        var accountNo = '';
        var holderParts = [];
        for (var i = 1; i < tokens.length; i++) {
            if (!accountNo && /[0-9]{2,}[-0-9]{4,}/.test(tokens[i])) {
                accountNo = tokens[i];
            } else {
                holderParts.push(tokens[i]);
            }
        }
        return { bank: bank, accountNo: accountNo, holder: holderParts.join(' ') };
    }

    function escapeCsvCell(val) {
        var s = String(val === null || val === undefined ? '' : val);
        if (/[",\r\n]/.test(s)) {
            return '"' + s.replace(/"/g, '""') + '"';
        }
        return s;
    }

    window.toggleSettlementTax33 = function (checked) {
        try {
            localStorage.setItem('baldong_settlement_apply_tax33', checked ? 'true' : 'false');
        } catch (e) {}
        renderSettlementAndSosPanel();
    };

    window.exportSettlementCsv = function (scope) {
        var list = settlementReqsCache || [];
        var filtered = scope === 'PENDING'
            ? list.filter(function (r) { return r.status === '입금 대기'; })
            : list.slice();

        if (filtered.length === 0) {
            alert(scope === 'PENDING'
                ? '입금 대기 중인 정산 신청 건이 없습니다.'
                : '다운로드할 정산 신청 내역이 없습니다.');
            return;
        }

        var applyTax33 = isSettlementTax33Enabled();
        var header = [
            '신청ID',
            '가드명',
            '차량번호',
            '입금은행',
            '계좌번호',
            '예금주',
            '입금계좌(원본)',
            '완료건수',
            '총매출(원)',
            '가드정산액_80%(원)',
            '원천징수적용',
            '소득세_3%(원)',
            '지방소득세_0.3%(원)',
            '원천징수합계_3.3%(원)',
            '최종실입금액(원)',
            '상태',
            '신청일시'
        ];

        var lines = [header.map(escapeCsvCell).join(',')];
        filtered.forEach(function (req) {
            var tax = calcSettlementTaxBreakdown(req.netAmount);
            var bankParts = parseBankAccountParts(req.bankAccount);
            var row = [
                req.id || '',
                req.guardName || '',
                req.carPlate || '',
                bankParts.bank,
                bankParts.accountNo,
                bankParts.holder || req.guardName || '',
                req.bankAccount || '',
                Number(req.orderCount) || 0,
                Math.round(Number(req.grossAmount) || 0),
                tax.net,
                applyTax33 ? 'Y(3.3%)' : 'N',
                applyTax33 ? tax.incomeTax : 0,
                applyTax33 ? tax.localTax : 0,
                applyTax33 ? tax.totalTax : 0,
                applyTax33 ? tax.finalPayout : tax.net,
                req.status || '입금 대기',
                fmtTime(req.requestedAt)
            ];
            lines.push(row.map(escapeCsvCell).join(','));
        });

        var now = new Date();
        var stamp = now.getFullYear() +
            String(now.getMonth() + 1).padStart(2, '0') +
            String(now.getDate()).padStart(2, '0') + '_' +
            String(now.getHours()).padStart(2, '0') +
            String(now.getMinutes()).padStart(2, '0');
        var suffix = scope === 'PENDING' ? '입금대기' : '전체';
        var fileName = '발자국동행_가드정산_' + suffix + '_' + (applyTax33 ? '3.3공제_' : '') + stamp + '.csv';

        var csvBlob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
        var url = URL.createObjectURL(csvBlob);
        var a = document.createElement('a');
        a.href = url;
        a.download = fileName;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
    };

    function renderSettlementAndSosPanel() {
        var container = ensureSettlementAndSosPanel();
        if (!container) return;

        var applyTax33 = isSettlementTax33Enabled();
        var pendingReqs = settlementReqsCache.filter(function (r) { return r.status === '입금 대기'; });
        var pendingCount = pendingReqs.length;
        var pendingNetSum = 0;
        var pendingTaxSum = 0;
        var pendingFinalSum = 0;
        pendingReqs.forEach(function (r) {
            var t = calcSettlementTaxBreakdown(r.netAmount);
            pendingNetSum += t.net;
            pendingTaxSum += t.totalTax;
            pendingFinalSum += applyTax33 ? t.finalPayout : t.net;
        });

        var rowsHtml = '';
        if (settlementReqsCache.length === 0) {
            rowsHtml = '<tr><td colspan="8" style="text-align:center;color:#64748b;padding:18px;">접수된 가드 주간 정산 입금 신청이 없습니다.</td></tr>';
        } else {
            rowsHtml = settlementReqsCache.map(function (req) {
                var isPending = req.status === '입금 대기';
                var isDone = String(req.status || '').indexOf('완료') !== -1 || String(req.status || '').indexOf('승인') !== -1;
                var badgeClass = isDone ? 'badge-active' : (isPending ? 'badge-pending' : 'badge-red');
                var tax = calcSettlementTaxBreakdown(req.netAmount);
                var payoutCellHtml = applyTax33
                    ? '<div style="color:#059669;font-weight:800;">' + fmtMoney(tax.finalPayout) + '</div>' +
                      '<div style="font-size:10px;color:#dc2626;">3.3% 세액 -' + fmtMoney(tax.totalTax) + '</div>'
                    : '<div style="color:#0284c7;font-weight:800;">' + fmtMoney(tax.net) + '</div>' +
                      '<div style="font-size:10px;color:#94a3b8;">공제 미적용</div>';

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
                    '<td style="color:#334155;font-weight:700;">' + fmtMoney(tax.net) + '</td>' +
                    '<td>' + payoutCellHtml + '</td>' +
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

        var pendingSummaryBanner = pendingCount > 0
            ? '<div style="background:#f0fdf4;border:1px solid #bbf7d0;border-radius:10px;padding:10px 14px;margin-bottom:12px;font-size:12px;color:#166534;display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;">' +
              '  <span>💡 <b>입금 대기 합계 (' + pendingCount + '건)</b>: 80% 정산액 ' + fmtMoney(pendingNetSum) +
              (applyTax33 ? (' · 원천징수 3.3% (-' + fmtMoney(pendingTaxSum) + ') → <b style="color:#047857;">최종 실입금 합계 ' + fmtMoney(pendingFinalSum) + '</b>') : (' → <b style="color:#047857;">실입금 합계 ' + fmtMoney(pendingFinalSum) + '</b>')) +
              '</span>' +
              '</div>'
            : '';

        container.innerHTML =
            '<div style="background:#ffffff;border-radius:14px;padding:20px;border:1px solid #e2e8f0;box-shadow:0 4px 12px rgba(0,0,0,0.03);">' +
            '  <div style="font-weight:800;font-size:15px;color:#0f172a;margin-bottom:12px;display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;">' +
            '    <span>💸 가드 주간 정산 입금 신청 승인 센터 (Firestore 실시간 연동)</span>' +
            '    <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">' +
            '      <label style="display:inline-flex;align-items:center;gap:5px;font-size:12px;font-weight:700;color:#334155;background:#f8fafc;border:1px solid #cbd5e1;padding:5px 10px;border-radius:8px;cursor:pointer;">' +
            '        <input type="checkbox" ' + (applyTax33 ? 'checked' : '') + ' onchange="window.toggleSettlementTax33(this.checked)">' +
            '        <span>🧾 프리랜서 원천징수 3.3% 공제</span>' +
            '      </label>' +
            '      <button type="button" class="btn-action" style="background:#059669;color:#fff;padding:6px 10px;font-size:11px;" onclick="window.exportSettlementCsv(\'PENDING\')">📥 입금대기 CSV(엑셀)</button>' +
            '      <button type="button" class="btn-action" style="background:#334155;color:#fff;padding:6px 10px;font-size:11px;" onclick="window.exportSettlementCsv(\'ALL\')">📊 전체 CSV</button>' +
            '      <span class="badge ' + (pendingCount > 0 ? 'badge-pending' : 'badge-active') + '">대기 ' + pendingCount + '건 / 전체 ' + settlementReqsCache.length + '건</span>' +
            '    </div>' +
            '  </div>' +
            pendingSummaryBanner +
            '  <table><thead><tr><th>가드 / 차량</th><th>입금 계좌</th><th>완료 건수</th><th>총 매출</th><th>정산액 (80%)</th><th>최종 실입금액</th><th>신청 상태</th><th>승인 / 반려</th></tr></thead><tbody>' + rowsHtml + '</tbody></table>' +
            '</div>' +
            '<div style="background:#ffffff;border-radius:14px;padding:20px;border:1px solid #fecaca;box-shadow:0 4px 12px rgba(0,0,0,0.03);">' +
            '  <div style="font-weight:800;font-size:15px;color:#991b1b;margin-bottom:12px;">🚨 가드 현장 응급 SOS 수신 이력 (발생 시 관리자 앱 실시간 푸시 연동)</div>' +
            '  <table><thead><tr><th>호출 가드</th><th>긴급 사유</th><th>현장 GPS 위치</th><th>상태 / 시각</th><th>관제 조치</th></tr></thead><tbody>' + sosRowsHtml + '</tbody></table>' +
            '</div>';
    }

    /* =========================================================================
     * ☁️ Firestore guard_accounts 완전 양방향 동기화 (추가·수정·삭제·좌표·상태)
     * ========================================================================= */
    function reconcileGuardsFromCloudSnapshot(snap) {
        if (!snap || typeof guardsData === 'undefined' || !Array.isArray(guardsData)) return;
        var changed = false;
        var structureChanged = false;

        if (typeof snap.docChanges === 'function') {
            snap.docChanges().forEach(function (change) {
                if (change.type === 'removed') {
                    var remId = String(change.doc.id || '').trim();
                    var idx = guardsData.findIndex(function (g) { return g && String(g.id) === remId; });
                    if (idx !== -1 && guardsData.length > 1) {
                        guardsData.splice(idx, 1);
                        changed = true;
                        structureChanged = true;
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
                window._deletedGuardIds = window._deletedGuardIds || {};
                if (normDocId) window._deletedGuardIds[normDocId] = true;
                if (foundIdx !== -1 && guardsData.length > 1) {
                    guardsData.splice(foundIdx, 1);
                    changed = true;
                    structureChanged = true;
                }
                return;
            }
            if (window._deletedGuardIds && normDocId) delete window._deletedGuardIds[normDocId];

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
                if (typeof guardMarkers !== 'undefined' && guardMarkers && guardMarkers[target.id] && target.lat > 1 && target.lng > 1) {
                    try { guardMarkers[target.id].setLatLng([target.lat, target.lng]); } catch (e) {}
                }
                if (typeof d.netEarnings === 'number') target.net = d.netEarnings;
                if (typeof d.companyFee === 'number') target.fee = d.companyFee;
                if (typeof d.grossRevenue === 'number') target.gross = d.grossRevenue;
                if (typeof d.isOnDuty === 'boolean') target.isOnDuty = d.isOnDuty;
                if (Array.isArray(d.serviceDistricts) && d.serviceDistricts.length > 0) {
                    target.serviceDistricts = d.serviceDistricts.map(String);
                } else if (!Array.isArray(target.serviceDistricts) || target.serviceDistricts.length === 0) {
                    target.serviceDistricts = ['부산 전체'];
                }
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
                    net: typeof d.netEarnings === 'number' ? d.netEarnings : 0,
                    isOnDuty: typeof d.isOnDuty === 'boolean' ? d.isOnDuty : true,
                    serviceDistricts: (Array.isArray(d.serviceDistricts) && d.serviceDistricts.length > 0) ? d.serviceDistricts.map(String) : ['부산 전체']
                };
                guardsData.push(newGuard);
                changed = true;
                structureChanged = true;
            }
        });

        if (changed) {
            try {
                localStorage.setItem('baljaguk_guards_data', JSON.stringify(guardsData));
                localStorage.setItem('baljaguk_guards', JSON.stringify(guardsData));
            } catch (e) {}
            var markersMissing = (typeof guardMarkers === 'undefined' || !guardMarkers || Object.keys(guardMarkers).length !== guardsData.length);
            refreshAllGuardViews(undefined, !(structureChanged || markersMissing));
        }
    }

    var authOpsUnsubscribers = [];
    var publicOpsAttached = false;
    var authObserverAttached = false;
    var sosAlertInitialized = false;
    var settleAlertInitialized = false;
    var seenActiveSosIds = {};
    var seenPendingSettleIds = {};

    function detachAuthOpsListeners() {
        while (authOpsUnsubscribers.length > 0) {
            var fn = authOpsUnsubscribers.pop();
            try {
                if (typeof fn === 'function') fn();
            } catch (e) {}
        }
        sosAlertInitialized = false;
        settleAlertInitialized = false;
        seenActiveSosIds = {};
        seenPendingSettleIds = {};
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

                var activeList = list.filter(isSosActive);
                if (!sosAlertInitialized) {
                    activeList.forEach(function (a) { seenActiveSosIds[a.id] = true; });
                    sosAlertInitialized = true;
                } else {
                    var newlyAddedSos = activeList.filter(function (a) { return !seenActiveSosIds[a.id]; });
                    activeList.forEach(function (a) { seenActiveSosIds[a.id] = true; });
                    if (newlyAddedSos.length > 0) {
                        var firstSos = newlyAddedSos[0];
                        playAdminAlertTone('sos');
                        showAdminLiveToast(
                            '🚨 가드 현장 긴급 SOS 호출!',
                            firstSos.guardName + ' · ' + (firstSos.reason || '긴급 확인 필요') + (newlyAddedSos.length > 1 ? ' 외 ' + (newlyAddedSos.length - 1) + '건' : ''),
                            'sos',
                            function () {
                                if (typeof window.switchPanel === 'function') window.switchPanel('guards');
                                var banner = document.getElementById('live-sos-alert-banner') || document.getElementById('live-settlement-sos-section');
                                if (banner) banner.scrollIntoView({ behavior: 'smooth', block: 'center' });
                            }
                        );
                    }
                }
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
                    var orderIds = Array.isArray(d.orderIds)
                        ? d.orderIds.filter(function (x) { return typeof x === 'string' && x.trim().length > 0; })
                        : [];
                    list.push({
                        id: doc.id,
                        guardId: d.guardId || '',
                        accountId: d.accountId || '',
                        guardName: d.guardName || '담당 가드',
                        carPlate: d.carPlate || '',
                        bankAccount: d.bankAccount || '',
                        grossAmount: Number(d.grossAmount) || 0,
                        netAmount: Number(d.netAmount) || 0,
                        orderCount: Number(d.orderCount) || orderIds.length || 0,
                        orderIds: orderIds,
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

                var pendingList = list.filter(function (r) { return r.status === '입금 대기'; });
                if (!settleAlertInitialized) {
                    pendingList.forEach(function (r) { seenPendingSettleIds[r.id] = true; });
                    settleAlertInitialized = true;
                } else {
                    var newlyPending = pendingList.filter(function (r) { return !seenPendingSettleIds[r.id]; });
                    pendingList.forEach(function (r) { seenPendingSettleIds[r.id] = true; });
                    if (newlyPending.length > 0) {
                        var firstReq = newlyPending[0];
                        playAdminAlertTone('settlement');
                        showAdminLiveToast(
                            '💸 신규 가드 정산 신청 접수!',
                            firstReq.guardName + ' · ' + (firstReq.orderCount || 0) + '건 · 실지급 ' + fmtMoney(firstReq.netAmount),
                            'settlement',
                            function () {
                                if (typeof window.switchPanel === 'function') window.switchPanel('guards');
                            }
                        );
                    }
                }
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
                    var resolvedOnline = (typeof d.isOnline === 'boolean')
                        ? d.isOnline
                        : (typeof d.isOnDuty === 'boolean' ? d.isOnDuty : false);
                    guardOnlineMap[mapKey] = {
                        docId: doc.id,
                        accountId: d.accountId || '',
                        guardName: name,
                        carPlate: d.carPlate || '',
                        isOnline: resolvedOnline,
                        isOnDuty: typeof d.isOnDuty === 'boolean' ? d.isOnDuty : null,
                        serviceDistricts: (Array.isArray(d.serviceDistricts) && d.serviceDistricts.length > 0) ? d.serviceDistricts.map(String) : ['부산 전체'],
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
                    if (typeof window.applyMultiGuardLiveGps === 'function') {
                        window.applyMultiGuardLiveGps(doc.id, d);
                    }
                    var name = (d.guardName || '').trim();
                    if (!name) return;
                    var mapKey = 'live:' + doc.id;
                    guardOnlineMap[mapKey] = {
                        docId: d.guardId || doc.id || '',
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
        var req = settlementReqsCache.find(function (r) { return r && r.id === reqId; }) || null;
        if (req && req.status && req.status !== '입금 대기') {
            alert('⚠️ 이미 [' + req.status + '] 처리가 완료된 정산 신청입니다.');
            return;
        }

        var orderIds = (req && Array.isArray(req.orderIds)) ? req.orderIds : [];
        var matchedGuard = req ? findGuardForSettlementRequest(req) : null;
        var netAmt = req ? (Number(req.netAmount) || 0) : 0;

        var label = newStatus === '입금 완료' ? '입금 완료 승인' : '반려';
        var detailHint = '';
        if (newStatus === '반려') {
            detailHint = orderIds.length > 0
                ? '\n• 반려 시 연결된 오더 ' + orderIds.length + '건의 정산 잠금(isSettled)이 자동 해제되어 재신청이 가능합니다.'
                : '\n• 반려 처리 후 가드 앱에 즉시 반영됩니다.';
        } else if (newStatus === '입금 완료') {
            if (matchedGuard && netAmt > 0) {
                var afterNet = Math.max(0, (Number(matchedGuard.net) || 0) - netAmt);
                detailHint = '\n• [' + matchedGuard.name + '] 미지급 적립금 자동 차감: ' +
                    fmtMoney(matchedGuard.net) + ' ➔ ' + fmtMoney(afterNet) + ' (-' + fmtMoney(netAmt) + ')';
            } else {
                detailHint = '\n• 승인 즉시 가드 앱 마이페이지에 입금 완료로 반영됩니다.';
            }
        }

        if (!confirm('해당 가드 정산 신청을 [' + label + '] 처리하시겠습니까?' + detailHint)) return;

        var db = firebase.firestore();
        var now = Date.now();
        var batch = db.batch();
        var reqRef = db.collection('settlement_requests').doc(reqId);
        batch.set(reqRef, {
            status: newStatus,
            processedAt: now,
            processedBy: getCurrentAdminDisplayName()
        }, { merge: true });

        var nextGuardNet = null;
        if (newStatus === '반려' && orderIds.length > 0) {
            // 반려 시 해당 오더들의 isSettled=false 롤백하여 영구 잠금 방지
            orderIds.forEach(function (oid) {
                var cleanOid = String(oid || '').trim();
                if (!cleanOid) return;
                batch.set(db.collection('orders').doc(cleanOid), {
                    isSettled: false,
                    settledRequestId: '',
                    updatedAt: now
                }, { merge: true });
            });
        } else if (newStatus === '입금 완료' && matchedGuard && matchedGuard.id && netAmt > 0) {
            // 입금 완료 시 가드 계정 netEarnings에서 정산액 자동 차감 (최소 0원)
            nextGuardNet = Math.max(0, (Number(matchedGuard.net) || 0) - netAmt);
            batch.set(db.collection('guard_accounts').doc(String(matchedGuard.id)), {
                netEarnings: nextGuardNet,
                lastSettledAt: now,
                updatedAt: now
            }, { merge: true });
        }

        batch.commit().then(function () {
            if (newStatus === '입금 완료' && matchedGuard && nextGuardNet !== null) {
                matchedGuard.net = nextGuardNet;
                try {
                    localStorage.setItem('baljaguk_guards_data', JSON.stringify(guardsData));
                    localStorage.setItem('baljaguk_guards', JSON.stringify(guardsData));
                } catch (e) {}
                refreshAllGuardViews(matchedGuard.id);
                alert('✅ 정산 [' + newStatus + '] 처리 및 [' + matchedGuard.name + '] 적립금 차감(잔액 ' + fmtMoney(nextGuardNet) + ')이 완료되었습니다.');
            } else if (newStatus === '반려' && orderIds.length > 0) {
                alert('✅ 정산 [반려] 처리 및 연결 오더 ' + orderIds.length + '건의 정산 잠금 해제가 완료되었습니다.');
            } else {
                alert('✅ 정산 신청 [' + newStatus + '] 처리가 완료되었습니다.');
            }
        }).catch(function (err) {
            alert('❌ 정산 상태 변경 실패: ' + (err && err.message ? err.message : err));
        });
    };

    /* =========================================================================
     * ⚡ 인라인 가드 즉시 재배정 (오더 목록 드롭다운)
     * ========================================================================= */
    window.quickReassignOrderGuard = function (orderId, guardId) {
        if (!orderId || !guardId) return;
        if (typeof ordersData === 'undefined' || !Array.isArray(ordersData)) return;
        if (typeof guardsData === 'undefined' || !Array.isArray(guardsData)) return;

        var order = ordersData.find(function (o) { return o && String(o.id) === String(orderId); });
        var guard = guardsData.find(function (g) { return g && String(g.id) === String(guardId); });
        if (!order || !guard) return;

        if (order.guard === guard.name) return;

        if (!confirm('오더 [' + order.id + '] (' + (order.pet || '아이') + ')의 담당 가드를\n[' + guard.name + ']으로 배정(변경)하시겠습니까?')) {
            if (typeof renderOrdersTable === 'function') renderOrdersTable();
            return;
        }

        var carInfo = guard.carPlate || guard.car || '발자국동행 케어카';
        var curDispatch = String(order.dispatchStatus || '').trim();
        var shouldSetWaiting = !order.isCompleted && !order.isCancelled && (
            !curDispatch || curDispatch === '결제 완료' || curDispatch === '접수 대기' || curDispatch === '배차 대기'
        );

        var nowTs = Date.now();
        order.guard = guard.name;
        order.assignedGuardId = String(guard.id || '');
        order.vehicleInfo = carInfo;
        if (shouldSetWaiting) {
            order.dispatchStatus = '배차 대기';
        }
        order.updatedAt = nowTs;

        try {
            localStorage.setItem('baljaguk_orders', JSON.stringify(ordersData));
        } catch (e) {}
        if (typeof renderOrdersTable === 'function') renderOrdersTable();

        var cloudPatch = {
            assignedGuardName: guard.name,
            assignedGuardId: String(guard.id || ''),
            vehicleInfo: carInfo,
            updatedAt: nowTs
        };
        if (shouldSetWaiting) {
            cloudPatch.dispatchStatus = '배차 대기';
        }

        var existingToken = String(order.trackingToken || '').trim();
        var cleanOrderId = String(order.id || '').replace(/[^a-zA-Z0-9]/g, '');
        var trackingToken = existingToken.length >= 12
            ? existingToken
            : (cleanOrderId ? ('TRK_' + cleanOrderId + '_BALDONG') : '');

        writeToCloudWithFeedback(
            function (db) {
                var batch = db.batch();
                batch.set(db.collection('orders').doc(String(order.id)), cloudPatch, { merge: true });
                if (trackingToken.length >= 12) {
                    var trackPatch = {
                        orderId: String(order.id || '').slice(0, 80),
                        petName: String(order.pet || '반려동물').slice(0, 60),
                        species: String(order.type || '🐶 강아지').slice(0, 30),
                        hospitalName: String(order.hospital || '동물병원').slice(0, 120),
                        status: String(order.status || '접수 대기 (배차 대기)').slice(0, 80),
                        dispatchStatus: String(order.dispatchStatus || '배차 대기').slice(0, 40),
                        guardName: String(guard.name || '담당 가드').slice(0, 60),
                        vehicleInfo: String(carInfo || '발자국동행 케어카').slice(0, 80),
                        isCompleted: Boolean(order.isCompleted),
                        updatedAt: nowTs
                    };
                    batch.set(db.collection('public_tracking').doc(trackingToken), trackPatch, { merge: true });
                }
                return batch.commit();
            },
            '✅ 오더 [' + order.id + '] 담당 가드가 [' + guard.name + ']으로 실시간 재배정되었습니다.\n(보호자 실시간 추적 링크에도 즉시 반영됨)'
        );
    };

    /* =========================================================================
     * 📸 라이트박스 & 오더 첨부 사진(픽업·귀가·멀티영수증·멀티처방전·도어락) 검수
     * ========================================================================= */
    function isWebRenderablePhoto(uri) {
        var s = String(uri || '').trim();
        return s.indexOf('https://') === 0 || s.indexOf('http://') === 0 || s.indexOf('data:image/') === 0;
    }

    function collectOrderPhotos(order) {
        if (!order) return [];
        var list = [];
        var seen = {};
        function pushOne(category, label, rawUri, isDoorlock) {
            var u = String(rawUri || '').trim();
            if (!u) return;
            var dedupKey = category + '|' + u;
            if (seen[dedupKey]) return;
            seen[dedupKey] = true;
            list.push({
                category: category,
                label: label,
                src: u,
                isDoorlock: Boolean(isDoorlock),
                renderable: isWebRenderablePhoto(u)
            });
        }

        if (order.pickupPhotoUri) pushOne('pickup', '🚪 픽업 인증', order.pickupPhotoUri, false);
        if (order.returnPhotoUri) pushOne('return', '🏠 귀가 완료', order.returnPhotoUri, false);

        var receipts = [];
        if (order.receiptImageUri) receipts.push(order.receiptImageUri);
        if (Array.isArray(order.extraReceiptImageUris)) {
            order.extraReceiptImageUris.forEach(function (u) {
                if (u && receipts.indexOf(u) === -1) receipts.push(u);
            });
        }
        receipts.forEach(function (u, idx) {
            pushOne('receipt', '🧾 영수증' + (receipts.length > 1 ? ' #' + (idx + 1) : ''), u, false);
        });

        var prescriptions = [];
        if (order.prescriptionImageUri) prescriptions.push(order.prescriptionImageUri);
        if (Array.isArray(order.extraPrescriptionImageUris)) {
            order.extraPrescriptionImageUris.forEach(function (u) {
                if (u && prescriptions.indexOf(u) === -1) prescriptions.push(u);
            });
        }
        prescriptions.forEach(function (u, idx) {
            pushOne('prescription', '💊 처방전/약봉투' + (prescriptions.length > 1 ? ' #' + (idx + 1) : ''), u, false);
        });

        if (order.doorlockPhotoUri) pushOne('doorlock', '🔐 도어락/출입 사진', order.doorlockPhotoUri, true);
        return list;
    }

    function ensureAdminPhotoLightbox() {
        var box = document.getElementById('admin-photo-lightbox');
        if (box) return box;
        box = document.createElement('div');
        box.id = 'admin-photo-lightbox';
        box.innerHTML =
            '<div style="display:flex;align-items:center;justify-content:space-between;width:100%;max-width:960px;color:#f8fafc;gap:12px;">' +
            '  <div id="admin-lightbox-caption" style="font-size:14px;font-weight:800;"></div>' +
            '  <div style="display:flex;align-items:center;gap:8px;">' +
            '    <a id="admin-lightbox-open-tab" href="#" target="_blank" rel="noopener" style="display:none;background:#1e293b;color:#38bdf8;border:1px solid #334155;border-radius:8px;padding:6px 11px;font-size:12px;font-weight:700;text-decoration:none;">↗ 원본 열기</a>' +
            '    <button type="button" id="admin-lightbox-close" style="background:#ef4444;color:#ffffff;border:none;border-radius:8px;padding:6px 12px;font-size:13px;font-weight:800;cursor:pointer;">✕ 닫기</button>' +
            '  </div>' +
            '</div>' +
            '<img id="admin-lightbox-img" alt="첨부 사진 확대 보기">';
        box.addEventListener('click', function (e) {
            if (e.target === box) window.closeAdminPhotoLightbox();
        });
        document.body.appendChild(box);
        var closeBtn = document.getElementById('admin-lightbox-close');
        if (closeBtn) closeBtn.addEventListener('click', window.closeAdminPhotoLightbox);
        return box;
    }

    window.openAdminPhotoLightbox = function (src, caption) {
        if (!isWebRenderablePhoto(src)) return;
        var box = ensureAdminPhotoLightbox();
        var img = document.getElementById('admin-lightbox-img');
        var cap = document.getElementById('admin-lightbox-caption');
        var openTab = document.getElementById('admin-lightbox-open-tab');
        if (img) img.src = src;
        if (cap) cap.textContent = caption || '첨부 사진';
        if (openTab) {
            if (String(src).indexOf('http') === 0) {
                openTab.href = src;
                openTab.style.display = 'inline-block';
            } else {
                openTab.style.display = 'none';
            }
        }
        box.classList.add('open');
    };

    window.closeAdminPhotoLightbox = function () {
        var box = document.getElementById('admin-photo-lightbox');
        if (box) box.classList.remove('open');
    };

    function createPhotoCardElement(photoItem) {
        var card = document.createElement('div');
        card.className = 'inspect-photo-card';

        var wrap = document.createElement('div');
        wrap.className = 'inspect-photo-thumb-wrap';

        var cap = document.createElement('div');
        cap.className = 'inspect-photo-caption';
        var capLabel = document.createElement('span');
        capLabel.textContent = photoItem.label;
        cap.appendChild(capLabel);

        if (!photoItem.renderable) {
            wrap.style.background = '#f1f5f9';
            wrap.style.cursor = 'default';
            wrap.innerHTML = '<div style="padding:10px;text-align:center;font-size:11px;color:#64748b;font-weight:700;">📱 기기 로컬 경로<br><span style="font-size:10px;font-weight:500;">(클라우드 동기화 대기)</span></div>';
            card.appendChild(wrap);
            card.appendChild(cap);
            return card;
        }

        var img = document.createElement('img');
        img.className = 'inspect-photo-thumb' + (photoItem.isDoorlock ? ' blurred' : '');
        img.src = photoItem.src;
        img.alt = photoItem.label;
        img.loading = 'lazy';
        wrap.appendChild(img);

        if (photoItem.isDoorlock) {
            var revealed = false;
            var cover = document.createElement('div');
            cover.className = 'inspect-doorlock-cover';
            cover.innerHTML = '<span>🔒 개인정보 보호</span><span style="background:#f59e0b;color:#0f172a;padding:3px 8px;border-radius:12px;font-size:10.5px;">클릭하여 열람</span>';
            wrap.appendChild(cover);

            var toggleBtn = document.createElement('button');
            toggleBtn.type = 'button';
            toggleBtn.style.cssText = 'border:none;background:#e2e8f0;color:#334155;border-radius:6px;padding:2px 6px;font-size:10px;font-weight:800;cursor:pointer;display:none;';
            toggleBtn.textContent = '🙈 가리기';
            cap.appendChild(toggleBtn);

            cover.addEventListener('click', function (e) {
                e.stopPropagation();
                revealed = true;
                img.classList.remove('blurred');
                cover.style.display = 'none';
                toggleBtn.style.display = 'inline-block';
            });
            toggleBtn.addEventListener('click', function (e) {
                e.stopPropagation();
                revealed = false;
                img.classList.add('blurred');
                cover.style.display = 'flex';
                toggleBtn.style.display = 'none';
            });
            wrap.addEventListener('click', function () {
                if (revealed) {
                    window.openAdminPhotoLightbox(photoItem.src, photoItem.label);
                }
            });
        } else {
            var zoomHint = document.createElement('span');
            zoomHint.style.cssText = 'font-size:10px;color:#0284c7;font-weight:800;';
            zoomHint.textContent = '확대 🔍';
            cap.appendChild(zoomHint);
            wrap.addEventListener('click', function () {
                window.openAdminPhotoLightbox(photoItem.src, photoItem.label);
            });
        }

        card.appendChild(wrap);
        card.appendChild(cap);
        return card;
    }

    /**
     * 📄 리포트 모달 하단 첨부 사진(픽업·귀가·영수증·처방전) 미리보기
     */
    window.renderReportAttachedPhotos = function (order) {
        var box = document.getElementById('report-attached-photos-preview');
        if (!box) return;
        box.innerHTML = '';

        var photos = collectOrderPhotos(order).filter(function (p) { return !p.isDoorlock; });
        var wrapper = document.createElement('div');
        wrapper.style.cssText = 'background:#f8fafc;border:1px solid #e2e8f0;border-radius:10px;padding:10px 12px;';

        var title = document.createElement('div');
        title.style.cssText = 'font-size:12px;font-weight:800;color:#0f172a;margin-bottom:8px;display:flex;justify-content:space-between;align-items:center;';
        title.innerHTML = '<span>📸 가드 첨부 현장 사진 · 영수증 · 처방전 (' + photos.length + '장)</span>' +
            '<span style="font-size:11px;color:#64748b;font-weight:600;">클릭 시 크게 보기</span>';
        wrapper.appendChild(title);

        if (photos.length === 0) {
            var empty = document.createElement('div');
            empty.style.cssText = 'font-size:12px;color:#64748b;padding:8px 0;';
            empty.textContent = '아직 가드 앱에서 업로드된 픽업·영수증·처방전·귀가 사진이 없습니다.';
            wrapper.appendChild(empty);
        } else {
            var grid = document.createElement('div');
            grid.className = 'inspect-photo-grid';
            photos.forEach(function (p) {
                grid.appendChild(createPhotoCardElement(p));
            });
            wrapper.appendChild(grid);
        }

        box.appendChild(wrapper);
    };

    /* =========================================================================
     * 🔎 오더 통합 검수 모달 (사진 갤러리 + 도어락 프라이버시 + 실시간 1:1 안심톡)
     * ========================================================================= */
    var orderInspectChatUnsub = null;
    var activeInspectOrderId = null;

    function detachInspectChatListener() {
        if (typeof orderInspectChatUnsub === 'function') {
            try { orderInspectChatUnsub(); } catch (e) {}
        }
        orderInspectChatUnsub = null;
    }

    function ensureOrderInspectModal() {
        var modal = document.getElementById('order-inspect-modal');
        if (modal) return modal;

        modal = document.createElement('div');
        modal.id = 'order-inspect-modal';
        modal.className = 'modal-overlay';
        modal.style.display = 'none';
        modal.innerHTML =
            '<div class="modal-box">' +
            '  <div class="modal-header">' +
            '    <h3 id="inspect-modal-title">📸 오더 현장 사진 & 1:1 안심톡 관제</h3>' +
            '    <span class="modal-close" id="inspect-modal-close-x">✕</span>' +
            '  </div>' +
            '  <div id="inspect-modal-badges" style="display:flex;flex-wrap:wrap;gap:6px;margin-bottom:10px;"></div>' +
            '  <div id="inspect-modal-summary" class="inspect-summary-grid"></div>' +
            '  <div id="inspect-proxy-container" style="margin-bottom:12px;"></div>' +
            '  <div class="inspect-section-title">' +
            '    <span>📸 현장 인증 사진 · 영수증 · 처방전 · 도어락</span>' +
            '    <span id="inspect-photo-count" style="font-size:12px;color:#0284c7;">0장</span>' +
            '  </div>' +
            '  <div id="inspect-photo-container"></div>' +
            '  <div class="inspect-section-title">' +
            '    <span>💬 보호자 ↔ 가드 실시간 1:1 안심톡 관제 (읽기 전용)</span>' +
            '    <span id="inspect-chat-status" style="font-size:11.5px;color:#64748b;font-weight:700;">연결 대기 중...</span>' +
            '  </div>' +
            '  <div id="inspect-chat-box" class="inspect-chat-box"></div>' +
            '  <div class="btn-group" style="margin-top:14px;justify-content:flex-end;">' +
            '    <button type="button" class="btn-action" style="background:#0284c7;" id="inspect-open-report-btn">📄 리포트 열기</button>' +
            '    <button type="button" class="btn-action" style="background:#475569;" id="inspect-modal-close-btn">닫기</button>' +
            '  </div>' +
            '</div>';

        modal.addEventListener('click', function (e) {
            if (e.target === modal) window.closeOrderInspectModal();
        });
        document.body.appendChild(modal);

        var closeX = document.getElementById('inspect-modal-close-x');
        var closeBtn = document.getElementById('inspect-modal-close-btn');
        var repBtn = document.getElementById('inspect-open-report-btn');
        if (closeX) closeX.addEventListener('click', window.closeOrderInspectModal);
        if (closeBtn) closeBtn.addEventListener('click', window.closeOrderInspectModal);
        if (repBtn) {
            repBtn.addEventListener('click', function () {
                var oid = activeInspectOrderId;
                window.closeOrderInspectModal();
                if (oid && typeof window.openReportModal === 'function') {
                    window.openReportModal(oid);
                }
            });
        }
        return modal;
    }

    window.closeOrderInspectModal = function () {
        detachInspectChatListener();
        activeInspectOrderId = null;
        var modal = document.getElementById('order-inspect-modal');
        if (modal) {
            modal.classList.remove('active');
            modal.style.display = 'none';
            modal.style.pointerEvents = '';
        }
    };

    window.openOrderInspectModal = function (orderId) {
        if (!orderId || typeof ordersData === 'undefined' || !Array.isArray(ordersData)) return;
        var order = ordersData.find(function (o) { return o && String(o.id) === String(orderId); });
        if (!order) {
            alert('해당 오더 정보를 찾을 수 없습니다: ' + orderId);
            return;
        }

        detachInspectChatListener();
        activeInspectOrderId = String(order.id);
        var modal = ensureOrderInspectModal();

        var titleEl = document.getElementById('inspect-modal-title');
        if (titleEl) {
            titleEl.textContent = '📸 [' + order.id + '] ' + (order.pet || '아이') + ' (' + (order.owner || '보호자') + ') 검수·안심톡';
        }

        // 배지 영역
        var badgesEl = document.getElementById('inspect-modal-badges');
        if (badgesEl) {
            var bHtml = [];
            bHtml.push('<span class="badge ' + (order.isCancelled ? 'badge-red' : (order.isCompleted ? 'badge-active' : 'badge-pending')) + '">' + escHtml(order.status || '진행중') + '</span>');
            if (order.isTestOrder) bHtml.push('<span class="badge" style="background:#f3e8ff;color:#7e22ce;border:1px solid #d8b4fe;">🧪 테스트(0원)</span>');
            if (Number(order.extraWaitingMinutes) > 0) bHtml.push('<span class="badge" style="background:#fef3c7;color:#92400e;">⏱️ 초과대기 +' + Number(order.extraWaitingMinutes) + '분</span>');
            if (Number(order.extraFeeAmount) > 0) {
                bHtml.push(order.extraFeePaid
                    ? '<span class="badge" style="background:#dcfce7;color:#15803d;border:1px solid #86efac;">💳 추가금 +' + Number(order.extraFeeAmount).toLocaleString() + '원 결제완료</span>'
                    : '<span class="badge" style="background:#fee2e2;color:#b91c1c;border:1px solid #fca5a5;">⏳ 추가금 +' + Number(order.extraFeeAmount).toLocaleString() + '원 결제대기</span>');
            }
            if (Number(order.distanceSurcharge) > 0) bHtml.push('<span class="badge" style="background:#e0f2fe;color:#0369a1;">📏 거리요금 +' + Number(order.distanceSurcharge).toLocaleString() + '원</span>');
            if (order.proxyConsentAgreed || order.proxySignatureDataUrl) bHtml.push('<span class="badge" style="background:#eef2ff;color:#3730a3;border:1px solid #c7d2fe;">📋 위임장 전자서명 완료</span>');
            if (order.pickupSafetyChecklist) {
                var hasSafetyWarn = String(order.pickupSafetyChecklist).indexOf('⚠️') !== -1 || Boolean(order.pickupSafetyNote);
                bHtml.push(hasSafetyWarn
                    ? '<span class="badge" style="background:#fef3c7;color:#92400e;border:1px solid #fcd34d;">🛡️ 픽업안전점검 (특이사항)</span>'
                    : '<span class="badge" style="background:#dcfce7;color:#166534;border:1px solid #86efac;">🛡️ 픽업안전점검 완료</span>');
            }
            if (order.isSettled) bHtml.push('<span class="badge" style="background:#dcfce7;color:#166534;">✓ 정산완료' + (order.settledRequestId ? ' (' + escHtml(order.settledRequestId) + ')' : '') + '</span>');
            badgesEl.innerHTML = bHtml.join('');
        }

        // 요약 메타 정보
        var sumEl = document.getElementById('inspect-modal-summary');
        if (sumEl) {
            var phoneDigits = String(order.phone || '').replace(/[^0-9+]/g, '');
            var phoneHtml = phoneDigits.length >= 9
                ? '<a href="tel:' + escHtml(phoneDigits) + '" style="color:#0284c7;text-decoration:none;">' + escHtml(order.phone) + ' 📞</a>'
                : escHtml(order.phone || '-');
            var arrivedText = Number(order.hospitalArrivedAt) > 0 ? fmtTime(order.hospitalArrivedAt) : '미도착/미기록';
            var extraWaitText = Number(order.extraWaitingMinutes) > 0 ? ('+' + Number(order.extraWaitingMinutes) + '분') : '없음 (기본 30분 내)';
            var distKm = Number(order.estimatedRoundTripKm) || 0;
            var distFee = Number(order.distanceSurcharge) || 0;
            var distText = distKm > 0
                ? ('왕복 약 ' + distKm.toFixed(1) + 'km · ' + (distFee > 0 ? ('+' + distFee.toLocaleString() + '원') : '무료 10km 이내'))
                : '미측정';
            var extraFeeAmt = Number(order.extraFeeAmount) || 0;
            var extraFeeHtml = extraFeeAmt > 0
                ? ('<span style="color:' + (order.extraFeePaid ? '#15803d' : '#dc2626') + ';font-weight:800;">+' + extraFeeAmt.toLocaleString() + '원 (' + (order.extraFeePaid ? ('✅ 결제완료' + (Number(order.extraFeePaidAt) > 0 ? ' · ' + fmtTime(order.extraFeePaidAt) : '')) : '⏳ 결제 대기중') + ')</span>' + (order.extraFeeReason ? ' — ' + escHtml(order.extraFeeReason) : ''))
                : '없음';
            sumEl.innerHTML =
                '<div class="inspect-summary-item"><span class="inspect-summary-label">보호자 연락처</span><span class="inspect-summary-val">' + phoneHtml + '</span></div>' +
                '<div class="inspect-summary-item"><span class="inspect-summary-label">배차 가드 / 차량</span><span class="inspect-summary-val">' + escHtml(order.guard || '-') + (order.vehicleInfo ? ' · ' + escHtml(order.vehicleInfo) : '') + '</span></div>' +
                '<div class="inspect-summary-item"><span class="inspect-summary-label">예약 시각 / 금액</span><span class="inspect-summary-val">' + escHtml(order.time || '-') + ' · ' + escHtml(order.price || '-') + '</span></div>' +
                '<div class="inspect-summary-item"><span class="inspect-summary-label">목적지 (병원)</span><span class="inspect-summary-val">' + escHtml(order.hospital || '-') + '</span></div>' +
                '<div class="inspect-summary-item"><span class="inspect-summary-label">병원 도착 / 초과대기</span><span class="inspect-summary-val">' + escHtml(arrivedText) + ' / ' + escHtml(extraWaitText) + '</span></div>' +
                '<div class="inspect-summary-item"><span class="inspect-summary-label">예상 왕복거리 / 추가요금</span><span class="inspect-summary-val">' + escHtml(distText) + '</span></div>' +
                '<div class="inspect-summary-item" style="grid-column:1 / -1;"><span class="inspect-summary-label">현장 추가 요금 청구·결제</span><span class="inspect-summary-val">' + extraFeeHtml + '</span></div>' +
                '<div class="inspect-summary-item" style="grid-column:1 / -1;"><span class="inspect-summary-label">픽업 출발지</span><span class="inspect-summary-val">' + escHtml(order.pickup || '-') + '</span></div>';
        }

        // 📋 대리 수속 위임장 · 진료비 사전승인 & 🛡️ 가드 픽업 사전 외관·안전 체크리스트 영역
        var proxyEl = document.getElementById('inspect-proxy-container');
        if (proxyEl) {
            proxyEl.innerHTML = '';
            if (order.proxyConsentAgreed || order.vetFeeApprovalLimit || order.proxySignatureDataUrl) {
                var signedStr = Number(order.proxySignedAt) > 0 ? fmtTime(order.proxySignedAt) : '서명 시각 미기록';
                var box = document.createElement('div');
                box.style.cssText = 'background:#eef2ff;border:1px solid #c7d2fe;border-radius:10px;padding:12px 14px;display:flex;flex-wrap:wrap;gap:12px;align-items:center;justify-content:space-between;margin-bottom:8px;';
                var infoDiv = document.createElement('div');
                infoDiv.style.cssText = 'flex:1;min-width:220px;';
                infoDiv.innerHTML =
                    '<div style="font-size:12.5px;font-weight:800;color:#312e81;margin-bottom:4px;">📋 동물병원 대리 수속 위임장 & 진료비 사전 승인</div>' +
                    '<div style="font-size:12px;color:#1e293b;margin-bottom:2px;"><b>진료비 사전 승인 상한:</b> ' + escHtml(order.vetFeeApprovalLimit || '보호자 전화 확인 후 진행') + '</div>' +
                    '<div style="font-size:11px;color:#475569;">위임 동의: ' + (order.proxyConsentAgreed ? '✅ 동의 완료' : '미동의') + ' · 서명일시: ' + escHtml(signedStr) + '</div>';
                box.appendChild(infoDiv);
                if (order.proxySignatureDataUrl && isWebRenderablePhoto(order.proxySignatureDataUrl)) {
                    var sigWrap = document.createElement('div');
                    sigWrap.style.cssText = 'background:#ffffff;border:1px solid #cbd5e1;border-radius:8px;padding:4px 8px;text-align:center;cursor:pointer;';
                    sigWrap.title = '클릭하여 서명 확대 보기';
                    var sigImg = document.createElement('img');
                    sigImg.src = order.proxySignatureDataUrl;
                    sigImg.alt = '보호자 전자서명';
                    sigImg.style.cssText = 'height:54px;max-width:160px;object-fit:contain;display:block;';
                    sigWrap.appendChild(sigImg);
                    var sigCap = document.createElement('div');
                    sigCap.style.cssText = 'font-size:10px;color:#64748b;margin-top:2px;';
                    sigCap.textContent = '보호자 전자서명 (클릭 확대)';
                    sigWrap.appendChild(sigCap);
                    sigWrap.addEventListener('click', function () {
                        window.openAdminPhotoLightbox(order.proxySignatureDataUrl, '📋 ' + (order.owner || '보호자') + ' 대리 수속 위임장 전자서명');
                    });
                    box.appendChild(sigWrap);
                }
                proxyEl.appendChild(box);
            }
            if (order.pickupSafetyChecklist) {
                var hasWarn = String(order.pickupSafetyChecklist).indexOf('⚠️') !== -1 || Boolean(order.pickupSafetyNote);
                var checkedStr = Number(order.pickupSafetyCheckedAt) > 0 ? fmtTime(order.pickupSafetyCheckedAt) : '점검 시각 미기록';
                var safetyBox = document.createElement('div');
                safetyBox.style.cssText = hasWarn
                    ? 'background:#fffbeb;border:1px solid #fcd34d;border-radius:10px;padding:11px 14px;'
                    : 'background:#f0fdf4;border:1px solid #86efac;border-radius:10px;padding:11px 14px;';
                var itemsHtml = String(order.pickupSafetyChecklist).split(' | ').map(function (s) {
                    return '<span style="display:inline-block;background:#ffffff;border:1px solid #e2e8f0;border-radius:6px;padding:3px 8px;font-size:11.5px;color:#1e293b;font-weight:700;">' + escHtml(s) + '</span>';
                }).join(' ');
                var noteHtml = order.pickupSafetyNote
                    ? '<div style="margin-top:6px;font-size:12px;font-weight:800;color:#b45309;">📝 가드 사전 메모: ' + escHtml(order.pickupSafetyNote) + '</div>'
                    : '';
                safetyBox.innerHTML =
                    '<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px;gap:8px;flex-wrap:wrap;">' +
                    '  <span style="font-size:12.5px;font-weight:800;color:' + (hasWarn ? '#92400e' : '#166534') + ';">🛡️ 가드 픽업 전 사전 외관·안전 체크리스트 ' + (hasWarn ? '(⚠️ 사전 특이사항 기록)' : '(이상 없음)') + '</span>' +
                    '  <span style="font-size:11px;color:#64748b;font-weight:600;">점검 일시: ' + escHtml(checkedStr) + '</span>' +
                    '</div>' +
                    '<div style="display:flex;flex-wrap:wrap;gap:6px;">' + itemsHtml + '</div>' +
                    noteHtml;
                proxyEl.appendChild(safetyBox);
            }
        }

        // 사진 갤러리
        var photos = collectOrderPhotos(order);
        var countEl = document.getElementById('inspect-photo-count');
        if (countEl) countEl.textContent = photos.length + '장 첨부됨';

        var photoContainer = document.getElementById('inspect-photo-container');
        if (photoContainer) {
            photoContainer.innerHTML = '';
            if (photos.length === 0) {
                photoContainer.innerHTML = '<div style="padding:18px;text-align:center;background:#f8fafc;border:1px dashed #cbd5e1;border-radius:10px;color:#64748b;font-size:12.5px;">아직 첨부된 현장 인증 사진·영수증·처방전·도어락 사진이 없습니다.</div>';
            } else {
                var grid = document.createElement('div');
                grid.className = 'inspect-photo-grid';
                photos.forEach(function (p) {
                    grid.appendChild(createPhotoCardElement(p));
                });
                photoContainer.appendChild(grid);
            }
        }

        // 실시간 1:1 안심톡 관제 구독
        var chatBox = document.getElementById('inspect-chat-box');
        var chatStatus = document.getElementById('inspect-chat-status');
        if (chatBox) {
            chatBox.innerHTML = '<div style="text-align:center;color:#64748b;font-size:12px;padding:18px;">💬 실시간 안심톡 대화 내역을 불러오는 중...</div>';
        }
        if (chatStatus) chatStatus.textContent = '실시간 구독 연결 중...';

        if (typeof firebase === 'undefined' || !firebase.apps || !firebase.apps.length) {
            if (chatStatus) chatStatus.textContent = 'Firebase 미연결';
            if (chatBox) chatBox.innerHTML = '<div style="text-align:center;color:#94a3b8;font-size:12px;padding:16px;">Cloud DB 연결 후 대화 내역을 볼 수 있습니다.</div>';
        } else if (!isCloudAdminSignedIn()) {
            if (chatStatus) chatStatus.textContent = '🔒 DB 로그인 필요';
            if (chatBox) chatBox.innerHTML = '<div style="text-align:center;color:#b45309;font-size:12px;padding:16px;">상단 [☁️ DB 로그인] 후 1:1 안심톡 대화 내역을 실시간으로 열람할 수 있습니다.</div>';
        } else {
            try {
                var db = firebase.firestore();
                orderInspectChatUnsub = db.collection('orders')
                    .doc(String(order.id))
                    .collection('chats')
                    .orderBy('createdAt')
                    .onSnapshot(function (snap) {
                        if (!chatBox) return;
                        chatBox.innerHTML = '';
                        if (snap.empty) {
                            if (chatStatus) chatStatus.textContent = '🟢 실시간 감시 중 (대화 0건)';
                            chatBox.innerHTML = '<div style="text-align:center;color:#64748b;font-size:12px;padding:22px;">아직 주고받은 1:1 안심톡 메시지가 없습니다.</div>';
                            return;
                        }
                        if (chatStatus) chatStatus.textContent = '🟢 실시간 감시 중 (' + snap.size + '건)';
                        snap.forEach(function (doc) {
                            var m = doc.data() || {};
                            var isDriver = Boolean(m.isDriver);
                            var row = document.createElement('div');
                            row.className = 'inspect-chat-row ' + (isDriver ? 'driver' : 'guardian');

                            var meta = document.createElement('div');
                            meta.className = 'inspect-chat-meta';
                            var roleTag = isDriver ? '🚗 가드' : '👤 보호자';
                            var timeLabel = m.timestamp || (m.createdAt ? fmtTime(m.createdAt) : '');
                            meta.textContent = roleTag + ' · ' + (m.senderName || (isDriver ? '담당 가드' : '보호자')) + (timeLabel ? ' (' + timeLabel + ')' : '');
                            row.appendChild(meta);

                            var bubble = document.createElement('div');
                            bubble.className = 'inspect-chat-bubble';
                            if (m.messageText) {
                                var textSpan = document.createElement('div');
                                textSpan.textContent = String(m.messageText);
                                bubble.appendChild(textSpan);
                            }
                            if (m.photoUri && isWebRenderablePhoto(m.photoUri)) {
                                var cImg = document.createElement('img');
                                cImg.className = 'inspect-chat-photo';
                                cImg.src = m.photoUri;
                                cImg.alt = '안심톡 첨부 사진';
                                cImg.addEventListener('click', function () {
                                    window.openAdminPhotoLightbox(m.photoUri, (m.senderName || '안심톡') + ' 첨부 사진');
                                });
                                bubble.appendChild(cImg);
                            }
                            row.appendChild(bubble);
                            chatBox.appendChild(row);
                        });
                        chatBox.scrollTop = chatBox.scrollHeight;
                    }, function (err) {
                        if (chatStatus) chatStatus.textContent = '⚠️ 구독 오류';
                        if (chatBox) {
                            chatBox.innerHTML = '<div style="text-align:center;color:#dc2626;font-size:12px;padding:16px;">안심톡 불러오기 실패: ' + escHtml(err && err.message ? err.message : err) + '</div>';
                        }
                    });
            } catch (e) {
                if (chatStatus) chatStatus.textContent = '⚠️ 오류';
            }
        }

        modal.classList.add('active');
        modal.style.display = 'flex';
        modal.style.pointerEvents = 'auto';
        var box = modal.querySelector('.modal-box');
        if (box) box.scrollTop = 0;
    };

    // (ESC 키 닫기는 fixAllModalOpeners 전역 핸들러에서 라이트박스 + 모든 활성 모달을 일괄 처리)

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
            ['guard1', 'guard2', 'guard3', 'ray_care_car'].forEach(function (liveDocId) {
                db.collection('guard_live').doc(liveDocId).onSnapshot(function (doc) {
                    if (!doc.exists) return;
                    var d = doc.data() || {};
                    if (typeof window.applyMultiGuardLiveGps === 'function') {
                        window.applyMultiGuardLiveGps(doc.id, d);
                    }
                    var name = (d.guardName || '').trim();
                    if (!name) return;
                    var mapKey = 'live:' + doc.id;
                    guardOnlineMap[mapKey] = {
                        docId: d.guardId || (doc.id === 'ray_care_car' ? '' : doc.id),
                        accountId: d.accountId || '',
                        guardName: name,
                        carPlate: d.carPlate || '',
                        isOnline: typeof d.isOnline === 'boolean' ? d.isOnline : false,
                        updatedAt: Number(d.updatedAt) || Date.now()
                    };
                    renderGuardDutyBar();
                }, function (err) {
                    console.warn('[admin_ops_live] guard_live [' + liveDocId + '] listener error:', err);
                });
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

    /* =========================================================================
     * 🔔 실시간 관제 알림음 (Web Audio API) & 플로팅 토스트 배너
     * ========================================================================= */
    var SOUND_PREF_KEY = 'baldong_admin_sound_enabled';
    var adminAudioCtx = null;
    var ordersAlertInitialized = false;
    var seenOrderIds = {};
    var ordersEventAttached = false;

    function isAdminSoundEnabled() {
        try {
            var v = localStorage.getItem(SOUND_PREF_KEY);
            return v === null ? true : (v !== 'false');
        } catch (e) {
            return true;
        }
    }

    function ensureAudioContext() {
        try {
            var Ctx = window.AudioContext || window.webkitAudioContext;
            if (!Ctx) return null;
            if (!adminAudioCtx) adminAudioCtx = new Ctx();
            if (adminAudioCtx.state === 'suspended' && typeof adminAudioCtx.resume === 'function') {
                adminAudioCtx.resume().catch(function () {});
            }
            return adminAudioCtx;
        } catch (e) {
            return null;
        }
    }

    function playAdminAlertTone(kind) {
        if (!isAdminSoundEnabled()) return;
        var ctx = ensureAudioContext();
        if (!ctx) return;
        try {
            var now = ctx.currentTime;
            var pattern;
            if (kind === 'sos') {
                pattern = [
                    { f: 880, t: 0.00, d: 0.14, g: 0.24, type: 'sawtooth' },
                    { f: 660, t: 0.16, d: 0.14, g: 0.24, type: 'sawtooth' },
                    { f: 880, t: 0.32, d: 0.18, g: 0.26, type: 'sawtooth' }
                ];
            } else if (kind === 'settlement') {
                pattern = [
                    { f: 784, t: 0.00, d: 0.12, g: 0.18, type: 'triangle' },
                    { f: 1046.5, t: 0.14, d: 0.22, g: 0.20, type: 'triangle' }
                ];
            } else if (kind === 'ping') {
                pattern = [
                    { f: 660, t: 0.00, d: 0.11, g: 0.14, type: 'sine' }
                ];
            } else {
                // 신규 오더 접수: 밝은 2음 차임벨
                pattern = [
                    { f: 587.33, t: 0.00, d: 0.13, g: 0.18, type: 'sine' },
                    { f: 880.0, t: 0.14, d: 0.24, g: 0.20, type: 'sine' }
                ];
            }

            pattern.forEach(function (note) {
                var osc = ctx.createOscillator();
                var gain = ctx.createGain();
                osc.type = note.type || 'sine';
                osc.frequency.setValueAtTime(note.f, now + note.t);
                gain.gain.setValueAtTime(0.001, now + note.t);
                gain.gain.exponentialRampToValueAtTime(note.g || 0.18, now + note.t + 0.02);
                gain.gain.exponentialRampToValueAtTime(0.001, now + note.t + note.d);
                osc.connect(gain);
                gain.connect(ctx.destination);
                osc.start(now + note.t);
                osc.stop(now + note.t + note.d + 0.02);
            });
        } catch (e) {}
    }

    function ensureToastStack() {
        var stack = document.getElementById('admin-live-toast-stack');
        if (stack) return stack;
        stack = document.createElement('div');
        stack.id = 'admin-live-toast-stack';
        document.body.appendChild(stack);
        return stack;
    }

    function showAdminLiveToast(title, body, kind, onClickAction) {
        var stack = ensureToastStack();
        var toast = document.createElement('div');
        var cls = 'admin-live-toast';
        if (kind === 'sos') cls += ' toast-sos';
        else if (kind === 'settlement') cls += ' toast-settlement';
        else if (kind === 'success') cls += ' toast-success';
        else cls += ' toast-order';
        toast.className = cls;

        var content = document.createElement('div');
        content.style.cssText = 'flex:1;min-width:0;' + (typeof onClickAction === 'function' ? 'cursor:pointer;' : '');
        content.innerHTML =
            '<div style="font-weight:900;font-size:13px;margin-bottom:2px;">' + escHtml(title) + '</div>' +
            '<div style="font-size:12px;opacity:0.92;word-break:break-word;">' + escHtml(body) + '</div>';
        if (typeof onClickAction === 'function') {
            content.addEventListener('click', function () {
                try { onClickAction(); } catch (e) {}
                if (toast.parentNode) toast.parentNode.removeChild(toast);
            });
        }

        var closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.textContent = '✕';
        closeBtn.style.cssText = 'background:transparent;border:none;color:#ffffff;opacity:0.8;font-size:14px;font-weight:800;cursor:pointer;padding:0 2px;line-height:1;';
        closeBtn.addEventListener('click', function () {
            if (toast.parentNode) toast.parentNode.removeChild(toast);
        });

        toast.appendChild(content);
        toast.appendChild(closeBtn);
        stack.appendChild(toast);

        var ttl = (kind === 'sos') ? 16000 : 8500;
        setTimeout(function () {
            if (toast.parentNode) toast.parentNode.removeChild(toast);
        }, ttl);
    }

    function syncSoundToggleButtonUi() {
        var btn = document.getElementById('admin-sound-toggle-btn');
        if (!btn) return;
        var enabled = isAdminSoundEnabled();
        btn.textContent = enabled ? '🔔 알림음 ON' : '🔕 알림음 OFF';
        btn.style.background = enabled ? '#0f172a' : '#94a3b8';
        btn.style.color = '#ffffff';
    }

    window.toggleAdminAlertSound = function () {
        var next = !isAdminSoundEnabled();
        try {
            localStorage.setItem(SOUND_PREF_KEY, next ? 'true' : 'false');
        } catch (e) {}
        syncSoundToggleButtonUi();
        if (next) {
            playAdminAlertTone('ping');
            showAdminLiveToast('🔔 실시간 관제 알림음 켜짐', '신규 오더 · 긴급 SOS · 정산 신청 시 즉시 알림음이 울립니다.', 'success');
        } else {
            showAdminLiveToast('🔕 실시간 관제 알림음 꺼짐', '소리 알림이 꺼졌습니다. (화면 배너는 계속 표시됩니다.)', 'order');
        }
    };

    function initAdminLiveAlerts() {
        syncSoundToggleButtonUi();

        // 최초 사용자 클릭/터치 시 AudioContext 사전 활성화 (브라우저 자동재생 정책 대응)
        var unlockOnce = function () {
            if (isAdminSoundEnabled()) ensureAudioContext();
            document.removeEventListener('pointerdown', unlockOnce);
            document.removeEventListener('keydown', unlockOnce);
        };
        document.addEventListener('pointerdown', unlockOnce, { passive: true });
        document.addEventListener('keydown', unlockOnce, { passive: true });

        if (!ordersEventAttached) {
            ordersEventAttached = true;
            window.addEventListener('baldong:orders-synced', function (ev) {
                var list = (ev && Array.isArray(ev.detail)) ? ev.detail : [];
                if (!ordersAlertInitialized) {
                    list.forEach(function (o) { if (o && o.id) seenOrderIds[String(o.id)] = true; });
                    ordersAlertInitialized = true;
                    return;
                }
                var newOrders = list.filter(function (o) {
                    return o && o.id && !seenOrderIds[String(o.id)];
                });
                list.forEach(function (o) { if (o && o.id) seenOrderIds[String(o.id)] = true; });

                if (newOrders.length > 0) {
                    var newest = newOrders[0];
                    playAdminAlertTone('order');
                    var titlePrefix = newest.isTestOrder ? '🧪 신규 테스트 오더 접수' : '🆕 신규 오더 실시간 접수!';
                    var bodyText = '[' + newest.id + '] ' + (newest.pet || '아이') + ' (' + (newest.owner || '보호자') + ') · ' +
                        (newest.hospital || '동물병원') + ' · ' + (newest.price || '') +
                        (newOrders.length > 1 ? (' 외 ' + (newOrders.length - 1) + '건') : '');
                    showAdminLiveToast(titlePrefix, bodyText, 'order', function () {
                        if (typeof window.switchPanel === 'function') window.switchPanel('orders');
                        if (typeof window.openOrderInspectModal === 'function') window.openOrderInspectModal(newest.id);
                    });
                }
            });
        }
    }

    /* =========================================================================
     * 📣 웹 관리자 전체 공지 원격 FCM 푸시 발송 모달 (fcm_broadcasts)
     * ========================================================================= */
    var fcmBroadcastHistoryUnsub = null;

    function ensureFcmBroadcastModal() {
        var modal = document.getElementById('fcm-broadcast-modal');
        if (modal) return modal;

        modal = document.createElement('div');
        modal.id = 'fcm-broadcast-modal';
        modal.className = 'modal-overlay';
        modal.innerHTML = [
            '<div class="modal-box" style="max-width:580px; width:94%; max-height:90vh; overflow-y:auto;">',
            '  <div class="modal-header">',
            '    <h3>📣 전체 푸시 공지 발송 (FCM 원격 알림)</h3>',
            '    <span class="modal-close" onclick="window.closeFcmBroadcastModal()">✕</span>',
            '  </div>',
            '  <div style="background:#f5f3ff; border:1px solid #ddd6fe; border-radius:10px; padding:10px 12px; margin-bottom:14px; font-size:12px; color:#5b21b6; line-height:1.5;">',
            '    💡 발송 즉시 Cloud Functions(<code>onFcmBroadcastCreated</code>)가 대상 앱 사용자에게 실시간 푸시 알림을 전송합니다.',
            '  </div>',
            '  <div class="form-group">',
            '    <label>발송 대상</label>',
            '    <select id="fcm-broadcast-audience">',
            '      <option value="전체 가입 회원">👥 전체 가입 회원 (all_users)</option>',
            '      <option value="전담 가드 전체">🚘 전담 가드 전체 (guards)</option>',
            '    </select>',
            '  </div>',
            '  <div class="form-group">',
            '    <label>푸시 알림 제목</label>',
            '    <input type="text" id="fcm-broadcast-title" maxlength="80" placeholder="예: 🐾 [발자국동행] 이번 주말 운영 안내">',
            '  </div>',
            '  <div class="form-group">',
            '    <label>푸시 알림 내용</label>',
            '    <textarea id="fcm-broadcast-body" rows="4" maxlength="400" placeholder="회원 또는 가드에게 전달할 공지 내용을 입력해 주세요." style="width:100%; padding:10px; border:1px solid #cbd5e1; border-radius:8px; font-size:13px; resize:vertical; box-sizing:border-box;"></textarea>',
            '  </div>',
            '  <div class="btn-group" style="margin-bottom:16px;">',
            '    <button type="button" id="fcm-broadcast-submit-btn" class="btn-action" style="background:#7c3aed; color:#ffffff; padding:10px 18px;" onclick="window.submitWebFcmBroadcast()">📣 즉시 푸시 발송</button>',
            '    <button type="button" class="btn-action btn-danger" style="padding:10px 18px;" onclick="window.closeFcmBroadcastModal()">닫기</button>',
            '  </div>',
            '  <div style="border-top:1px solid #e2e8f0; padding-top:12px;">',
            '    <div style="font-size:13px; font-weight:800; color:#0f172a; margin-bottom:8px;">📜 최근 발송 이력 (실시간 동기화)</div>',
            '    <div id="fcm-broadcast-history-list" style="display:flex; flex-direction:column; gap:8px; max-height:240px; overflow-y:auto;">',
            '      <div style="font-size:12px; color:#64748b; text-align:center; padding:14px;">이력을 불러오는 중...</div>',
            '    </div>',
            '  </div>',
            '</div>'
        ].join('');
        document.body.appendChild(modal);
        return modal;
    }

    function detachFcmBroadcastHistoryListener() {
        if (fcmBroadcastHistoryUnsub) {
            try { fcmBroadcastHistoryUnsub(); } catch (e) {}
            fcmBroadcastHistoryUnsub = null;
        }
    }

    function renderFcmBroadcastHistory(docs) {
        var box = document.getElementById('fcm-broadcast-history-list');
        if (!box) return;
        if (!docs || docs.length === 0) {
            box.innerHTML = '<div style="font-size:12px; color:#64748b; text-align:center; padding:14px;">아직 발송된 전체 공지 푸시가 없습니다.</div>';
            return;
        }
        box.innerHTML = docs.map(function (item) {
            var isGuardTarget = String(item.targetAudience || '').indexOf('가드') !== -1;
            var badgeBg = isGuardTarget ? '#fef3c7' : '#e0f2fe';
            var badgeColor = isGuardTarget ? '#b45309' : '#0369a1';
            var statusStr = String(item.status || '처리 중');
            var statusColor = statusStr.indexOf('완료') !== -1 ? '#15803d' : '#b45309';
            return (
                '<div style="background:#f8fafc; border:1px solid #e2e8f0; border-radius:10px; padding:10px 12px;">' +
                    '<div style="display:flex; justify-content:space-between; align-items:center; gap:6px; margin-bottom:4px; flex-wrap:wrap;">' +
                        '<span style="font-size:11px; font-weight:800; padding:2px 7px; border-radius:999px; background:' + badgeBg + '; color:' + badgeColor + ';">' + escHtml(item.targetAudience || '전체 가입 회원') + '</span>' +
                        '<span style="font-size:11px; color:#64748b;">' + escHtml(fmtTime(item.sentAt || item.deliveredAt)) + (item.sentBy ? (' · ' + escHtml(item.sentBy)) : '') + '</span>' +
                    '</div>' +
                    '<div style="font-size:13px; font-weight:800; color:#0f172a; margin-bottom:2px;">' + escHtml(item.title || '(제목 없음)') + '</div>' +
                    '<div style="font-size:12px; color:#334155; white-space:pre-wrap; word-break:break-word; margin-bottom:4px;">' + escHtml(item.body || '') + '</div>' +
                    '<div style="font-size:11px; font-weight:700; color:' + statusColor + ';">' + escHtml(statusStr) + '</div>' +
                '</div>'
            );
        }).join('');
    }

    function subscribeFcmBroadcastHistory() {
        detachFcmBroadcastHistoryListener();
        var box = document.getElementById('fcm-broadcast-history-list');
        if (!isCloudAdminSignedIn()) {
            if (box) {
                box.innerHTML = '<div style="font-size:12px; color:#b45309; background:#fffbeb; border:1px solid #fde68a; border-radius:8px; padding:10px; text-align:center;">🔐 상단 [Google 관리자 로그인] 후 전체 공지 발송 및 이력 조회가 가능합니다.</div>';
            }
            return;
        }
        try {
            var db = firebase.firestore();
            fcmBroadcastHistoryUnsub = db.collection('fcm_broadcasts')
                .orderBy('sentAt', 'desc')
                .limit(15)
                .onSnapshot(function (snap) {
                    var items = [];
                    snap.forEach(function (doc) {
                        var d = doc.data() || {};
                        items.push(Object.assign({ id: doc.id }, d));
                    });
                    renderFcmBroadcastHistory(items);
                }, function (err) {
                    console.warn('[admin_ops_live] fcm_broadcasts history error:', err);
                    if (box) {
                        box.innerHTML = '<div style="font-size:12px; color:#b91c1c; padding:10px;">이력 조회 오류: ' + escHtml(err && err.message ? err.message : String(err)) + '</div>';
                    }
                });
        } catch (e) {
            console.warn('[admin_ops_live] subscribeFcmBroadcastHistory error:', e);
        }
    }

    window.openFcmBroadcastModal = function () {
        ensureFcmBroadcastModal();
        if (typeof window.openModal === 'function') {
            window.openModal('fcm-broadcast-modal');
        } else {
            var m = document.getElementById('fcm-broadcast-modal');
            if (m) {
                m.classList.add('active');
                m.style.display = 'flex';
                m.style.pointerEvents = 'auto';
            }
        }
        subscribeFcmBroadcastHistory();
    };

    window.closeFcmBroadcastModal = function () {
        detachFcmBroadcastHistoryListener();
        if (typeof window.closeModal === 'function') {
            window.closeModal('fcm-broadcast-modal');
        } else {
            var m = document.getElementById('fcm-broadcast-modal');
            if (m) m.style.display = 'none';
        }
    };

    window.submitWebFcmBroadcast = function () {
        if (!isCloudAdminSignedIn()) {
            alert('🔐 먼저 상단 [Google 관리자 로그인] 버튼으로 관리자 계정에 로그인해 주세요.');
            return;
        }
        var audienceEl = document.getElementById('fcm-broadcast-audience');
        var titleEl = document.getElementById('fcm-broadcast-title');
        var bodyEl = document.getElementById('fcm-broadcast-body');
        var btn = document.getElementById('fcm-broadcast-submit-btn');

        var targetAudience = audienceEl ? String(audienceEl.value || '전체 가입 회원').trim() : '전체 가입 회원';
        var title = titleEl ? String(titleEl.value || '').trim() : '';
        var body = bodyEl ? String(bodyEl.value || '').trim() : '';

        if (!title) {
            alert('푸시 알림 제목을 입력해 주세요.');
            if (titleEl) titleEl.focus();
            return;
        }
        if (!body) {
            alert('푸시 알림 내용을 입력해 주세요.');
            if (bodyEl) bodyEl.focus();
            return;
        }

        var topicLabel = targetAudience.indexOf('가드') !== -1 ? 'guards (전담 가드 전체)' : 'all_users (전체 가입 회원)';
        if (!confirm(
            '[📣 원격 FCM 푸시 발송 확인]\n\n' +
            '• 대상: ' + topicLabel + '\n' +
            '• 제목: ' + title + '\n' +
            '• 내용: ' + body + '\n\n' +
            '지금 즉시 발송하시겠습니까?'
        )) {
            return;
        }

        if (btn) {
            btn.disabled = true;
            btn.textContent = '⏳ 발송 요청 중...';
        }

        firebase.firestore().collection('fcm_broadcasts').add({
            title: title,
            body: body,
            targetAudience: targetAudience,
            sentAt: Date.now(),
            sentBy: getCurrentAdminDisplayName(),
            status: '발송 요청됨 (Cloud Functions 전송 대기)'
        }).then(function () {
            if (titleEl) titleEl.value = '';
            if (bodyEl) bodyEl.value = '';
            showAdminLiveToast('📣 전체 푸시 공지 발송 요청 완료', '[' + targetAudience + '] ' + title, 'success');
            alert('✅ 푸시 공지 발송이 요청되었습니다!\n잠시 후 아래 발송 이력에서 Cloud Functions 전송 완료 상태를 확인할 수 있습니다.');
        }).catch(function (err) {
            alert('❌ 푸시 발송 실패: ' + (err && err.message ? err.message : String(err)));
        }).finally(function () {
            if (btn) {
                btn.disabled = false;
                btn.textContent = '📣 즉시 푸시 발송';
            }
        });
    };

    function bootstrapMobileAndSyncEnhancements() {
        injectMobileAdminStyles();
        ensureMobileCloudControls();
        wrapDbStatusUpdater();
        fixAllModalOpeners();
        fixPanelGuardsAddButton();
        ensureSaleEditModal();
        ensureFcmBroadcastModal();
        overrideCrudWithCloudSync();
        wrapAllTableRenderers();
        syncMobileDbStatusControls(detectCurrentDbUiState(), lastDbDetail);
        initAdminLiveAlerts();
        attachFirestoreOpsListeners();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', bootstrapMobileAndSyncEnhancements);
    } else {
        bootstrapMobileAndSyncEnhancements();
    }
})();
