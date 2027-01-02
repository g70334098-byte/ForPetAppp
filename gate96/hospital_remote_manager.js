/**
 * 🏥 발자국동행 관리자 포털 — 제휴 동물병원 원격 관리 모듈 (Firestore `hospitals` 실시간 동기화)
 * - 앱 스토어 업데이트 없이 신규 병원 추가 / 전화번호·진료시간·좌표 수정 / 폐업 병원 숨김(soft-delete) 즉시 반영
 * - Android(FirebaseSyncManager + PersistentStorageManager) & iOS(FirebaseSyncService + BaldongAppStore) 1:1 자동 병합
 */
(function () {
    'use strict';

    if (window.__baldongHospitalRemoteManagerLoaded) return;
    window.__baldongHospitalRemoteManagerLoaded = true;

    var remoteHospitalsMap = {}; // docId -> data
    var remoteListenerAttached = false;
    var filterQuery = '';
    var filterSource = 'ALL'; // ALL | REMOTE | BUNDLED | DELETED

    function esc(v) {
        if (typeof window.escapeHtml === 'function') return window.escapeHtml(v);
        return String(v == null ? '' : v)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function normalizeKey(name) {
        return String(name || '').trim().toLowerCase().replace(/\s+/g, '');
    }

    function slugDocId(name) {
        var clean = String(name || '').trim().replace(/[^a-zA-Z0-9가-힣_-]/g, '_').replace(/_+/g, '_');
        return 'hosp_remote_' + (clean.slice(0, 48) || String(Date.now()));
    }

    function isCloudAdminReady() {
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

    function getBundledHospitals() {
        var list = Array.isArray(window.ALL_ADMIN_HOSPITALS) ? window.ALL_ADMIN_HOSPITALS : [];
        return list.map(function (h) {
            return {
                id: h.key || slugDocId(h.name),
                name: h.name || '',
                region: inferRegion(h.addr || ''),
                type: h.badge || (h.is24h ? '24시 응급' : '주간 진료'),
                address: h.addr || '',
                phone: h.phone || '',
                targetSpecies: '강아지, 고양이',
                departments: h.is24h ? '24시 응급, 내과, 외과' : '내과, 외과, 예방접종',
                additionalServices: h.badge || '',
                businessHours: h.is24h ? '연중무휴 24시간' : '평일 09:30 ~ 19:00',
                parkingInfo: '병원 문의',
                lat: Number(h.lat) || 0,
                lng: Number(h.lng) || 0,
                isDeleted: false,
                source: 'BUNDLED'
            };
        });
    }

    function inferRegion(addr) {
        var s = String(addr || '');
        if (s.indexOf('양산') !== -1) return '양산시';
        var districts = [
            '강서구', '사하구', '사상구', '북구', '부산진구', '해운대구', '수영구', '남구',
            '동래구', '연제구', '금정구', '기장군', '동구', '서구', '중구', '영도구'
        ];
        for (var i = 0; i < districts.length; i++) {
            if (s.indexOf(districts[i]) !== -1) return '부산 ' + districts[i];
        }
        return '부산광역시';
    }

    function buildMergedHospitals() {
        var byKey = {};
        var ordered = [];

        getBundledHospitals().forEach(function (item) {
            var k = normalizeKey(item.name);
            byKey[k] = Object.assign({}, item);
            ordered.push(k);
        });

        Object.keys(remoteHospitalsMap).forEach(function (docId) {
            var r = remoteHospitalsMap[docId];
            if (!r || !r.name) return;
            var k = normalizeKey(r.name);
            var existing = byKey[k];
            var merged = {
                id: docId,
                name: r.name,
                region: r.region || (existing ? existing.region : inferRegion(r.address || '')),
                type: r.type || (existing ? existing.type : '주간 진료'),
                address: r.address || (existing ? existing.address : ''),
                phone: r.phone || (existing ? existing.phone : ''),
                targetSpecies: r.targetSpecies || (existing ? existing.targetSpecies : '강아지, 고양이'),
                departments: r.departments || (existing ? existing.departments : '내과, 외과'),
                additionalServices: r.additionalServices || (existing ? existing.additionalServices : ''),
                businessHours: r.businessHours || (existing ? existing.businessHours : ''),
                parkingInfo: r.parkingInfo || (existing ? existing.parkingInfo : ''),
                lat: Number(r.lat) || (existing ? existing.lat : 0),
                lng: Number(r.lng) || (existing ? existing.lng : 0),
                isDeleted: Boolean(r.isDeleted),
                updatedAt: Number(r.updatedAt) || 0,
                source: existing ? 'OVERRIDDEN' : 'REMOTE_NEW'
            };
            byKey[k] = merged;
            if (!existing) {
                ordered.unshift(k);
            }
        });

        return ordered.map(function (k) { return byKey[k]; });
    }

    function injectUiOnce() {
        if (document.getElementById('panel-hospitals')) return;

        // 1) 모바일 빠른 탭 추가
        var mqNav = document.querySelector('.mobile-quick-tabs, nav');
        if (mqNav && mqNav.querySelector('#mqtab-expenses') && !document.getElementById('mqtab-hospitals')) {
            var mqBtn = document.createElement('button');
            mqBtn.type = 'button';
            mqBtn.className = 'mobile-qtab';
            mqBtn.id = 'mqtab-hospitals';
            mqBtn.textContent = '🏥 병원DB';
            mqBtn.setAttribute('onclick', "switchPanel('hospitals')");
            mqNav.appendChild(mqBtn);
        }

        // 2) PC 사이드바 메뉴 추가
        var navMenu = document.querySelector('.sidebar .nav-menu');
        if (navMenu && !document.getElementById('menu-hospitals')) {
            var sideBtn = document.createElement('button');
            sideBtn.type = 'button';
            sideBtn.className = 'nav-item';
            sideBtn.id = 'menu-hospitals';
            sideBtn.textContent = '🏥 제휴 병원 원격 관리';
            sideBtn.setAttribute('onclick', "switchPanel('hospitals')");
            navMenu.appendChild(sideBtn);
        }

        // 3) 메인 패널 삽입
        var mainEl = document.querySelector('main');
        if (!mainEl) return;

        var panel = document.createElement('div');
        panel.id = 'panel-hospitals';
        panel.className = 'content-panel';
        panel.innerHTML = [
            '<div class="panel-header" style="flex-wrap:wrap; gap:10px;">',
            '  <div>',
            '    <div class="panel-title">🏥 제휴 동물병원 원격 관리 (Android · iOS 실시간 동기화)</div>',
            '    <div style="font-size:12px; color:#64748b; margin-top:4px;">앱 스토어 업데이트 없이 신규 병원 추가, 전화번호·진료시간·좌표 수정, 폐업 병원 숨김을 즉시 반영합니다.</div>',
            '  </div>',
            '  <div class="search-box" style="flex-wrap:wrap; gap:8px;">',
            '    <input type="text" id="hosp-remote-search" placeholder="병원명, 지역, 주소, 전화번호 검색..." style="min-width:220px;">',
            '    <select id="hosp-remote-filter">',
            '      <option value="ALL">전체 병원 보기</option>',
            '      <option value="REMOTE">☁️ 원격 등록·수정만</option>',
            '      <option value="BUNDLED">📦 기본 186개 번들</option>',
            '      <option value="DELETED">🚫 숨김(폐업) 처리됨</option>',
            '    </select>',
            '    <button type="button" class="btn-action btn-green" id="btn-open-add-hosp">➕ 신규 제휴병원 원격 등록</button>',
            '  </div>',
            '</div>',
            '<div style="display:grid; grid-template-columns:repeat(3, 1fr); gap:12px; margin-bottom:16px;">',
            '  <div style="background:#f0f9ff; border:1px solid #bae6fd; border-radius:12px; padding:12px 14px;">',
            '    <div style="font-size:11px; color:#0369a1; font-weight:700;">📱 앱 실시간 노출 병원</div>',
            '    <div id="hosp-stat-active" style="font-size:22px; font-weight:800; color:#0c4a6e; margin-top:2px;">186 개</div>',
            '  </div>',
            '  <div style="background:#f0fdf4; border:1px solid #bbf7d0; border-radius:12px; padding:12px 14px;">',
            '    <div style="font-size:11px; color:#15803d; font-weight:700;">☁️ 원격 등록 · 수정 오버라이드</div>',
            '    <div id="hosp-stat-remote" style="font-size:22px; font-weight:800; color:#14532d; margin-top:2px;">0 개</div>',
            '  </div>',
            '  <div style="background:#fef2f2; border:1px solid #fecaca; border-radius:12px; padding:12px 14px;">',
            '    <div style="font-size:11px; color:#b91c1c; font-weight:700;">🚫 숨김(폐업·비활성) 병원</div>',
            '    <div id="hosp-stat-deleted" style="font-size:22px; font-weight:800; color:#7f1d1d; margin-top:2px;">0 개</div>',
            '  </div>',
            '</div>',
            '<div style="overflow-x:auto;">',
            '  <table style="width:100%; border-collapse:collapse;">',
            '    <thead>',
            '      <tr>',
            '        <th>상태</th>',
            '        <th>병원명 / 유형</th>',
            '        <th>지역</th>',
            '        <th>주소</th>',
            '        <th>연락처</th>',
            '        <th>GPS 좌표</th>',
            '        <th>관리</th>',
            '      </tr>',
            '    </thead>',
            '    <tbody id="hosp-remote-tbody"></tbody>',
            '  </table>',
            '</div>'
        ].join('\n');
        mainEl.appendChild(panel);

        // 4) 신규/수정 모달 삽입
        var modal = document.createElement('div');
        modal.id = 'hospital-remote-modal';
        modal.className = 'modal-overlay';
        modal.style.display = 'none';
        modal.innerHTML = [
            '<div class="modal-box" style="max-width:560px; width:94%;">',
            '  <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:14px;">',
            '    <h3 id="hosp-modal-title" style="margin:0; font-size:17px; font-weight:800; color:#0f172a;">🏥 신규 제휴 동물병원 원격 등록</h3>',
            '    <button type="button" onclick="closeModal(\'hospital-remote-modal\')" style="background:none; border:none; font-size:20px; cursor:pointer; color:#64748b;">✕</button>',
            '  </div>',
            '  <input type="hidden" id="hosp-form-doc-id">',
            '  <div style="display:grid; grid-template-columns:1fr 1fr; gap:10px; margin-bottom:10px;">',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">병원명 *</label>',
            '      <input type="text" id="hosp-form-name" placeholder="예: 부산 24시 튼튼동물의료센터" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">지역 (구/시) *</label>',
            '      <input type="text" id="hosp-form-region" placeholder="예: 부산 해운대구 / 양산시" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '  </div>',
            '  <div style="display:grid; grid-template-columns:1fr 1fr; gap:10px; margin-bottom:10px;">',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">병원 유형 / 배지</label>',
            '      <input type="text" id="hosp-form-type" placeholder="예: 24시 응급 / 고양이 전문 / 주간 진료" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">대표 전화번호</label>',
            '      <input type="text" id="hosp-form-phone" placeholder="예: 051-700-7582" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '  </div>',
            '  <div style="margin-bottom:10px;">',
            '    <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">도로명 / 지번 주소 *</label>',
            '    <input type="text" id="hosp-form-address" placeholder="예: 부산 해운대구 좌동 1476-1" style="width:100%; box-sizing:border-box;">',
            '  </div>',
            '  <div style="display:grid; grid-template-columns:1fr 1fr; gap:10px; margin-bottom:10px;">',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">진료 시간</label>',
            '      <input type="text" id="hosp-form-hours" placeholder="예: 평일 09:30~19:00 / 24시간 연중무휴" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">진료 대상 / 과목</label>',
            '      <input type="text" id="hosp-form-depts" placeholder="예: 강아지·고양이 · 내과/외과/치과" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '  </div>',
            '  <div style="display:grid; grid-template-columns:1fr 1fr; gap:10px; margin-bottom:14px;">',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">위도 (lat, 선택)</label>',
            '      <input type="number" step="0.000001" id="hosp-form-lat" placeholder="35.1587" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '    <div>',
            '      <label style="font-size:12px; font-weight:700; color:#334155; display:block; margin-bottom:4px;">경도 (lng, 선택)</label>',
            '      <input type="number" step="0.000001" id="hosp-form-lng" placeholder="129.0604" style="width:100%; box-sizing:border-box;">',
            '    </div>',
            '  </div>',
            '  <div style="background:#fefce8; border:1px solid #fde047; border-radius:10px; padding:10px 12px; font-size:11.5px; color:#713f12; margin-bottom:14px;">',
            '    ☁️ 저장 즉시 Firestore <b>hospitals</b> 컬렉션에 기록되며, 모든 Android·iOS 앱의 병원 선택 목록 및 카카오내비 거리 계산에 실시간 반영됩니다.',
            '  </div>',
            '  <div style="display:flex; gap:8px; justify-content:flex-end;">',
            '    <button type="button" class="btn-action" style="background:#e2e8f0; color:#334155;" onclick="closeModal(\'hospital-remote-modal\')">취소</button>',
            '    <button type="button" class="btn-action btn-green" id="btn-save-hosp-remote">☁️ Firestore 원격 저장</button>',
            '  </div>',
            '</div>'
        ].join('\n');
        document.body.appendChild(modal);

        // 이벤트 바인딩
        var searchEl = document.getElementById('hosp-remote-search');
        var filterEl = document.getElementById('hosp-remote-filter');
        var addBtn = document.getElementById('btn-open-add-hosp');
        var saveBtn = document.getElementById('btn-save-hosp-remote');

        if (searchEl) {
            searchEl.addEventListener('input', function () {
                filterQuery = searchEl.value.trim().toLowerCase();
                renderHospitalsTable();
            });
        }
        if (filterEl) {
            filterEl.addEventListener('change', function () {
                filterSource = filterEl.value;
                renderHospitalsTable();
            });
        }
        if (addBtn) {
            addBtn.addEventListener('click', function () { openHospitalModal(null); });
        }
        if (saveBtn) {
            saveBtn.addEventListener('click', saveHospitalToFirestore);
        }
    }

    function openHospitalModal(item) {
        document.getElementById('hosp-modal-title').textContent = item
            ? ('✏️ 병원 정보 원격 수정 — ' + item.name)
            : '🏥 신규 제휴 동물병원 원격 등록';
        document.getElementById('hosp-form-doc-id').value = item ? item.id : '';
        document.getElementById('hosp-form-name').value = item ? (item.name || '') : '';
        document.getElementById('hosp-form-region').value = item ? (item.region || '') : '부산 ';
        document.getElementById('hosp-form-type').value = item ? (item.type || '') : '주간 진료';
        document.getElementById('hosp-form-phone').value = item ? (item.phone || '') : '';
        document.getElementById('hosp-form-address').value = item ? (item.address || '') : '';
        document.getElementById('hosp-form-hours').value = item ? (item.businessHours || '') : '평일 09:30 ~ 19:00';
        document.getElementById('hosp-form-depts').value = item ? (item.departments || '') : '내과, 외과, 예방접종';
        document.getElementById('hosp-form-lat').value = (item && item.lat) ? String(item.lat) : '';
        document.getElementById('hosp-form-lng').value = (item && item.lng) ? String(item.lng) : '';

        if (typeof window.openModal === 'function') {
            window.openModal('hospital-remote-modal');
        } else {
            var m = document.getElementById('hospital-remote-modal');
            if (m) m.style.display = 'flex';
        }
    }

    function saveHospitalToFirestore() {
        var name = (document.getElementById('hosp-form-name').value || '').trim();
        var region = (document.getElementById('hosp-form-region').value || '').trim() || '부산광역시';
        var type = (document.getElementById('hosp-form-type').value || '').trim() || '주간 진료';
        var phone = (document.getElementById('hosp-form-phone').value || '').trim();
        var address = (document.getElementById('hosp-form-address').value || '').trim();
        var businessHours = (document.getElementById('hosp-form-hours').value || '').trim();
        var departments = (document.getElementById('hosp-form-depts').value || '').trim();
        var lat = parseFloat(document.getElementById('hosp-form-lat').value);
        var lng = parseFloat(document.getElementById('hosp-form-lng').value);

        if (!name || !address) {
            alert('병원명과 주소를 입력해 주세요.');
            return;
        }
        if (!isCloudAdminReady()) {
            alert('⚠️ 상단 [🔐 Google 관리자 로그인] 완료 후 원격 병원 DB를 저장할 수 있습니다.');
            return;
        }

        var docId = (document.getElementById('hosp-form-doc-id').value || '').trim() || slugDocId(name);
        var payload = {
            id: docId,
            name: name,
            region: region,
            type: type,
            address: address,
            phone: phone,
            targetSpecies: '강아지, 고양이',
            departments: departments || '내과, 외과',
            additionalServices: type,
            businessHours: businessHours || '병원 문의',
            parkingInfo: '병원 문의',
            isDeleted: false,
            updatedAt: Date.now()
        };
        if (isFinite(lat) && lat >= 33 && lat <= 39 && isFinite(lng) && lng >= 124 && lng <= 132) {
            payload.lat = lat;
            payload.lng = lng;
        }

        firebase.firestore().collection('hospitals').doc(docId).set(payload, { merge: true })
            .then(function () {
                if (payload.lat && payload.lng) {
                    var safePinDocId = String(name).replace(/[\/\\#?\[\]]+/g, '_').trim() || docId;
                    firebase.firestore().collection('hospital_pin_coords').doc(safePinDocId).set({
                        name: name,
                        hospitalName: name,
                        lat: payload.lat,
                        lng: payload.lng,
                        updatedAt: Date.now()
                    }, { merge: true }).catch(function () {});
                }
                if (typeof window.closeModal === 'function') window.closeModal('hospital-remote-modal');
                alert('✅ [' + name + '] 병원 정보가 Firestore 원격 DB에 저장되어 모든 Android·iOS 앱에 즉시 반영됩니다!');
            })
            .catch(function (err) {
                alert('❌ 저장 실패: ' + (err && err.message ? err.message : String(err)));
            });
    }

    function toggleHospitalDeleted(item, makeDeleted) {
        if (!isCloudAdminReady()) {
            alert('⚠️ 상단 [🔐 Google 관리자 로그인] 완료 후 원격 병원 DB를 수정할 수 있습니다.');
            return;
        }
        var label = makeDeleted ? '숨김(폐업/비활성)' : '다시 노출(복구)';
        if (!confirm('[' + item.name + '] 병원을 ' + label + ' 처리하시겠습니까?\n즉시 모든 Android·iOS 앱에 반영됩니다.')) {
            return;
        }
        var docId = item.id || slugDocId(item.name);
        firebase.firestore().collection('hospitals').doc(docId).set({
            id: docId,
            name: item.name,
            region: item.region || '부산광역시',
            type: item.type || '주간 진료',
            address: item.address || '',
            phone: item.phone || '',
            isDeleted: Boolean(makeDeleted),
            updatedAt: Date.now()
        }, { merge: true })
            .then(function () {
                alert('✅ [' + item.name + '] ' + label + ' 처리가 완료되었습니다.');
            })
            .catch(function (err) {
                alert('❌ 처리 실패: ' + (err && err.message ? err.message : String(err)));
            });
    }

    function renderHospitalsTable() {
        var tbody = document.getElementById('hosp-remote-tbody');
        if (!tbody) return;

        var merged = buildMergedHospitals();
        var activeCount = 0;
        var remoteCount = 0;
        var deletedCount = 0;

        merged.forEach(function (h) {
            if (h.isDeleted) deletedCount++;
            else activeCount++;
            if (h.source !== 'BUNDLED') remoteCount++;
        });

        var statActive = document.getElementById('hosp-stat-active');
        var statRemote = document.getElementById('hosp-stat-remote');
        var statDeleted = document.getElementById('hosp-stat-deleted');
        if (statActive) statActive.textContent = activeCount + ' 개';
        if (statRemote) statRemote.textContent = remoteCount + ' 개';
        if (statDeleted) statDeleted.textContent = deletedCount + ' 개';

        var filtered = merged.filter(function (h) {
            if (filterSource === 'REMOTE' && h.source === 'BUNDLED') return false;
            if (filterSource === 'BUNDLED' && h.source !== 'BUNDLED') return false;
            if (filterSource === 'DELETED' && !h.isDeleted) return false;
            if (filterSource !== 'DELETED' && h.isDeleted) return false;
            if (filterQuery) {
                var hay = (h.name + ' ' + h.region + ' ' + h.address + ' ' + h.phone + ' ' + h.type).toLowerCase();
                if (hay.indexOf(filterQuery) === -1) return false;
            }
            return true;
        });

        window.__baldongMergedHospitalsCache = filtered;

        if (!filtered.length) {
            tbody.innerHTML = '<tr><td colspan="7" style="text-align:center; padding:28px; color:#64748b;">조건에 맞는 제휴 병원이 없습니다.</td></tr>';
            return;
        }

        tbody.innerHTML = filtered.slice(0, 250).map(function (h, idx) {
            var badgeHtml = h.isDeleted
                ? '<span style="background:#fee2e2;color:#b91c1c;padding:3px 8px;border-radius:999px;font-size:11px;font-weight:700;">🚫 숨김</span>'
                : (h.source === 'REMOTE_NEW'
                    ? '<span style="background:#dcfce7;color:#15803d;padding:3px 8px;border-radius:999px;font-size:11px;font-weight:700;">☁️ 원격신규</span>'
                    : (h.source === 'OVERRIDDEN'
                        ? '<span style="background:#e0f2fe;color:#0369a1;padding:3px 8px;border-radius:999px;font-size:11px;font-weight:700;">☁️ 원격수정</span>'
                        : '<span style="background:#f1f5f9;color:#475569;padding:3px 8px;border-radius:999px;font-size:11px;font-weight:700;">📦 기본번들</span>'));
            var coordText = (h.lat && h.lng) ? (h.lat.toFixed(4) + ', ' + h.lng.toFixed(4)) : '-';
            var actionBtns = '<button type="button" class="btn-action" style="padding:4px 8px;font-size:11px;background:#e0f2fe;color:#0369a1;" onclick="window.__editRemoteHospital(' + idx + ')">✏️ 수정</button> ' +
                (h.isDeleted
                    ? '<button type="button" class="btn-action" style="padding:4px 8px;font-size:11px;background:#dcfce7;color:#15803d;" onclick="window.__toggleRemoteHospital(' + idx + ', false)">♻️ 복구</button>'
                    : '<button type="button" class="btn-action" style="padding:4px 8px;font-size:11px;background:#fee2e2;color:#b91c1c;" onclick="window.__toggleRemoteHospital(' + idx + ', true)">🗑️ 숨김</button>');

            return '<tr>' +
                '<td>' + badgeHtml + '</td>' +
                '<td><b>' + esc(h.name) + '</b><br><span style="font-size:11px;color:#64748b;">' + esc(h.type) + '</span></td>' +
                '<td>' + esc(h.region) + '</td>' +
                '<td style="max-width:240px;white-space:normal;">' + esc(h.address) + '</td>' +
                '<td>' + esc(h.phone || '-') + '</td>' +
                '<td style="font-family:monospace;font-size:11px;color:#475569;">' + esc(coordText) + '</td>' +
                '<td>' + actionBtns + '</td>' +
                '</tr>';
        }).join('');
    }

    window.renderRemoteHospitalsTable = renderHospitalsTable;
    window.__editRemoteHospital = function (idx) {
        var list = window.__baldongMergedHospitalsCache || [];
        if (list[idx]) openHospitalModal(list[idx]);
    };
    window.__toggleRemoteHospital = function (idx, makeDeleted) {
        var list = window.__baldongMergedHospitalsCache || [];
        if (list[idx]) toggleHospitalDeleted(list[idx], makeDeleted);
    };

    function attachFirestoreListener() {
        if (remoteListenerAttached) return;
        if (typeof firebase === 'undefined' || !firebase.apps || !firebase.apps.length) return;
        remoteListenerAttached = true;
        try {
            firebase.firestore().collection('hospitals').onSnapshot(function (snap) {
                var next = {};
                snap.forEach(function (doc) {
                    next[doc.id] = doc.data() || {};
                });
                remoteHospitalsMap = next;
                renderHospitalsTable();
            }, function (err) {
                console.warn('hospitals remote snapshot warning:', err);
            });
        } catch (e) {
            console.warn('hospitals listener error:', e);
        }
    }

    function boot() {
        injectUiOnce();
        renderHospitalsTable();
        attachFirestoreListener();
        setTimeout(attachFirestoreListener, 1500);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', boot);
    } else {
        boot();
    }
})();
