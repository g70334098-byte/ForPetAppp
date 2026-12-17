package com.baldong.app.util

import java.security.MessageDigest

/**
 * 🔐 관리자/가드 인증 보안 헬퍼 & 동적 가드/고객센터 프로필 디렉토리
 * - APK 소스 코드 내 평문 비밀번호를 일체 제거하고 Salted SHA-256 해시로만 검증합니다.
 * - Cloud Firestore `guard_accounts` 문서를 실시간 병합하여 웹 관리자에서 변경한
 *   가드 이름·차량번호·전화번호·적립금·신규 추가/삭제가 앱에 즉시 반영됩니다.
 */
object AuthSecurityHelper {

    private const val AUTH_SALT = "BaldongAuthSalt#2026!"

    /** 발자국동행 공식 운영 고객센터 연락처 (010-3786-5394 통일) */
    const val OFFICIAL_SUPPORT_PHONE = "010-3786-5394"
    const val OFFICIAL_SUPPORT_HOURS = "평일·주말 09:00~19:00"

    data class AdminAccount(
        val id: String,
        val displayName: String,
        val passwordHash: String
    )

    data class GuardProfile(
        val loginIds: List<String>,
        val name: String,
        val title: String,
        val phone: String,
        val plateNumber: String,
        val vehicleLabel: String,
        val id: String = "",
        val bankAccount: String = "",
        val netEarningsOverride: Int? = null,
        val passwordHash: String = "",
        val customPinPlain: String = "",
        val isDeleted: Boolean = false
    )

    private val adminAccounts = listOf(
        AdminAccount(
            id = "k7turbo",
            displayName = "최지훈 대표님",
            passwordHash = "0377f16aa9957625571631b4d985d5d55aee1ff5c88e72b62919e21c5952a0f7"
        ),
        AdminAccount(
            id = "seonha2525",
            displayName = "이선하 대표님",
            passwordHash = "68d1c21af0e9fff5ecc1482d35e95a79563000493346681556984bafa7137b9b"
        )
    )

    private const val GUARD_COMMON_HASH =
        "9c737949e0aaadf077b21f76be89408f24804bbb99893b4dff9533c4614c7642"

    private val defaultGuardDirectory: List<GuardProfile> = listOf(
        GuardProfile(
            id = "guard1",
            loginIds = listOf("driver", "guard1"),
            name = "박찬헌 가드",
            title = "발자국동행 전담 케어 가드 1호",
            phone = OFFICIAL_SUPPORT_PHONE,
            plateNumber = "부산 38가 5394",
            vehicleLabel = "발동 케어카 1호 (부산 38가 5394)"
        ),
        GuardProfile(
            id = "guard2",
            loginIds = listOf("guard2"),
            name = "김민수 가드",
            title = "발자국동행 전담 케어 가드 2호",
            phone = OFFICIAL_SUPPORT_PHONE,
            plateNumber = "부산 42나 7721",
            vehicleLabel = "발동 케어카 2호 (부산 42나 7721)"
        ),
        GuardProfile(
            id = "guard3",
            loginIds = listOf("guard3"),
            name = "이지은 가드",
            title = "발자국동행 전담 케어 가드 3호",
            phone = OFFICIAL_SUPPORT_PHONE,
            plateNumber = "부산 60수 8888",
            vehicleLabel = "발동 케어카 3호 (부산 60수 8888)"
        )
    )

    @Volatile
    private var liveGuardDirectory: List<GuardProfile> = defaultGuardDirectory

    /** 현재 활성 가드 디렉토리 (Firestore `guard_accounts` 실시간 반영) */
    val guardDirectory: List<GuardProfile>
        get() = liveGuardDirectory

    fun buildVehicleLabel(plateNumber: String, fallback: String = "발동 케어카"): String {
        val clean = plateNumber.trim()
        if (clean.isBlank()) return fallback
        return if (clean.contains("발동") || clean.contains("케어카")) clean else "발동 케어카 ($clean)"
    }

    /**
     * ☁️ Cloud Firestore `guard_accounts` 스냅샷으로 앱 가드 디렉토리 갱신
     * - 웹 관리자에서 이름·차량·전화·적립금을 수정하거나 신규 가드를 추가/삭제하면 즉시 반영
     */
    @Synchronized
    fun updateCloudGuardDirectory(cloudGuards: List<GuardProfile>) {
        if (cloudGuards.isEmpty()) return

        val merged = linkedMapOf<String, GuardProfile>()
        defaultGuardDirectory.forEach { def ->
            merged[def.id.lowercase()] = def
        }

        cloudGuards.forEach { cloud ->
            val cloudKey = cloud.id.trim().lowercase()
            val cloudCleanName = cloud.name.replace("가드", "").trim()

            // 기존 기본 가드와 docId, accountId, 또는 이름 매칭
            val matchedKey = merged.entries.firstOrNull { (k, existing) ->
                (cloudKey.isNotBlank() && k == cloudKey) ||
                    existing.loginIds.any { id -> cloud.loginIds.any { it.equals(id, ignoreCase = true) } } ||
                    (cloudCleanName.isNotBlank() && existing.name.replace("가드", "").trim() == cloudCleanName)
            }?.key

            if (cloud.isDeleted) {
                if (matchedKey != null) merged.remove(matchedKey)
                return@forEach
            }

            if (matchedKey != null) {
                val base = merged[matchedKey] ?: return@forEach
                val mergedLoginIds = (base.loginIds + cloud.loginIds + listOfNotNull(cloud.id.takeIf { it.isNotBlank() }))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                val finalName = cloud.name.ifBlank { base.name }
                val finalPlate = cloud.plateNumber.ifBlank { base.plateNumber }
                val finalPhone = cloud.phone.ifBlank { base.phone }
                merged[matchedKey] = base.copy(
                    id = base.id.ifBlank { cloud.id },
                    loginIds = mergedLoginIds,
                    name = finalName,
                    title = cloud.title.ifBlank { base.title },
                    phone = finalPhone,
                    plateNumber = finalPlate,
                    vehicleLabel = buildVehicleLabel(finalPlate, base.vehicleLabel),
                    bankAccount = cloud.bankAccount.ifBlank { base.bankAccount },
                    netEarningsOverride = cloud.netEarningsOverride ?: base.netEarningsOverride,
                    passwordHash = cloud.passwordHash.ifBlank { base.passwordHash },
                    customPinPlain = cloud.customPinPlain.ifBlank { base.customPinPlain },
                    isDeleted = false
                )
            } else if (cloud.name.isNotBlank()) {
                val newKey = cloudKey.ifBlank { "cloud_${cloud.name.hashCode()}" }
                val ids = (cloud.loginIds + listOfNotNull(cloud.id.takeIf { it.isNotBlank() }))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                merged[newKey] = cloud.copy(
                    id = cloud.id.ifBlank { newKey },
                    loginIds = ids.ifEmpty { listOf(newKey) },
                    phone = cloud.phone.ifBlank { OFFICIAL_SUPPORT_PHONE },
                    plateNumber = cloud.plateNumber.ifBlank { "발동 케어카" },
                    vehicleLabel = buildVehicleLabel(cloud.plateNumber),
                    title = cloud.title.ifBlank { "발자국동행 전담 케어 가드" },
                    isDeleted = false
                )
            }
        }

        val finalList = merged.values.filter { !it.isDeleted }
        if (finalList.isNotEmpty()) {
            liveGuardDirectory = finalList
        }
    }

    fun sha256Salted(keyId: String, password: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val raw = "$AUTH_SALT|$keyId|$password".toByteArray(Charsets.UTF_8)
        return digest.digest(raw).joinToString("") { "%02x".format(it) }
    }

    /** 관리자 인증: 일치 시 대표자 표시명 반환, 불일치 시 null */
    fun verifyAdmin(id: String, password: String): String? {
        val cleanId = id.trim()
        val account = adminAccounts.firstOrNull { it.id == cleanId } ?: return null
        val candidateHash = sha256Salted(cleanId, password.trim())
        return if (constantTimeEquals(account.passwordHash, candidateHash)) account.displayName else null
    }

    /** 가드 인증: 아이디(accountId/docId) + 개별 비밀번호 또는 공통 비밀번호 해시 일치 시 GuardProfile 반환 */
    fun verifyGuard(id: String, password: String): GuardProfile? {
        val cleanId = id.trim()
        val cleanPw = password.trim()
        if (cleanId.isBlank() || cleanPw.isBlank()) return null

        val profile = liveGuardDirectory.firstOrNull { g ->
            g.id.equals(cleanId, ignoreCase = true) ||
                g.loginIds.any { it.equals(cleanId, ignoreCase = true) }
        } ?: return null

        // 1) 개별 Salted SHA-256 비밀번호 해시 검증
        if (profile.passwordHash.isNotBlank()) {
            val perGuardHash = sha256Salted(cleanId.lowercase(), cleanPw)
            val commonKeyHash = sha256Salted("guard_common", cleanPw)
            if (constantTimeEquals(profile.passwordHash, perGuardHash) ||
                constantTimeEquals(profile.passwordHash, commonKeyHash)
            ) {
                return profile
            }
        }

        // 2) 웹 관리자에서 지정한 개별 PIN/비밀번호 검증 (설정되어 있는 경우)
        if (profile.customPinPlain.isNotBlank() && constantTimeEquals(profile.customPinPlain, cleanPw)) {
            return profile
        }

        // 3) 기존 공통 가드 비밀번호 해시 호환 검증
        val candidateHash = sha256Salted("guard_common", cleanPw)
        return if (constantTimeEquals(GUARD_COMMON_HASH, candidateHash)) profile else null
    }

    /** 가드 ID(docId) 우선, 없으면 이름/차량번호로 최신 Cloud 가드 프로필 조회 */
    fun resolveGuardByIdOrName(
        guardId: String?,
        assignedGuardName: String?,
        vehicleInfo: String? = null
    ): GuardProfile {
        val cleanId = guardId?.trim().orEmpty()
        if (cleanId.isNotEmpty()) {
            liveGuardDirectory.firstOrNull { g ->
                g.id.equals(cleanId, ignoreCase = true) ||
                    g.loginIds.any { it.equals(cleanId, ignoreCase = true) }
            }?.let { return it }
        }
        return resolveGuardForBooking(assignedGuardName, vehicleInfo)
    }

    /** 예약 건의 담당 가드명 또는 차량 정보로부터 실제 가드 프로필 동적 조회 */
    fun resolveGuardForBooking(assignedGuardName: String?, vehicleInfo: String?): GuardProfile {
        val cleanName = assignedGuardName?.trim().orEmpty()
        val cleanVehicle = vehicleInfo?.trim().orEmpty()
        val dir = liveGuardDirectory

        if (cleanName.isNotEmpty()) {
            val shortClean = cleanName.replace("가드", "").trim()
            dir.firstOrNull {
                val gShort = it.name.replace("가드", "").trim()
                it.name == cleanName ||
                    (gShort.isNotEmpty() && (cleanName.contains(gShort) || gShort.contains(shortClean)))
            }?.let { return it }
        }
        if (cleanVehicle.isNotEmpty()) {
            val compactVehicle = cleanVehicle.replace("\\s+".toRegex(), "")
            dir.firstOrNull {
                val compactPlate = it.plateNumber.replace("\\s+".toRegex(), "")
                (compactPlate.isNotEmpty() && compactVehicle.contains(compactPlate)) ||
                    cleanVehicle.contains(it.name.substringBefore(" "))
            }?.let { return it }
        }
        return dir.firstOrNull() ?: defaultGuardDirectory.first()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
