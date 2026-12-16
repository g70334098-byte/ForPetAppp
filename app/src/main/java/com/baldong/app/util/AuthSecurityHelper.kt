package com.baldong.app.util

import java.security.MessageDigest

/**
 * 🔐 관리자/가드 인증 보안 헬퍼 & 동적 가드/고객센터 프로필 디렉토리
 * - APK 소스 코드 내 평문 비밀번호를 일체 제거하고 Salted SHA-256 해시로만 검증합니다.
 * - 하드코딩된 가드명/차량번호/고객센터 번호를 중앙에서 동적으로 조회합니다.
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
        val vehicleLabel: String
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

    val guardDirectory: List<GuardProfile> = listOf(
        GuardProfile(
            loginIds = listOf("driver", "guard1"),
            name = "박찬헌 가드",
            title = "발자국동행 전담 케어 가드 1호",
            phone = OFFICIAL_SUPPORT_PHONE,
            plateNumber = "부산 38가 5394",
            vehicleLabel = "발동 케어카 1호 (부산 38가 5394)"
        ),
        GuardProfile(
            loginIds = listOf("guard2"),
            name = "김민수 가드",
            title = "발자국동행 전담 케어 가드 2호",
            phone = OFFICIAL_SUPPORT_PHONE,
            plateNumber = "부산 42나 7721",
            vehicleLabel = "발동 케어카 2호 (부산 42나 7721)"
        ),
        GuardProfile(
            loginIds = listOf("guard3"),
            name = "이지은 가드",
            title = "발자국동행 전담 케어 가드 3호",
            phone = OFFICIAL_SUPPORT_PHONE,
            plateNumber = "부산 60수 8888",
            vehicleLabel = "발동 케어카 3호 (부산 60수 8888)"
        )
    )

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

    /** 가드 인증: 아이디 + 비밀번호 해시 일치 시 GuardProfile 반환 */
    fun verifyGuard(id: String, password: String): GuardProfile? {
        val cleanId = id.trim()
        val profile = guardDirectory.firstOrNull { cleanId in it.loginIds } ?: return null
        val candidateHash = sha256Salted("guard_common", password.trim())
        return if (constantTimeEquals(GUARD_COMMON_HASH, candidateHash)) profile else null
    }

    /** 예약 건의 담당 가드명 또는 차량 정보로부터 실제 가드 프로필 동적 조회 */
    fun resolveGuardForBooking(assignedGuardName: String?, vehicleInfo: String?): GuardProfile {
        val cleanName = assignedGuardName?.trim().orEmpty()
        val cleanVehicle = vehicleInfo?.trim().orEmpty()

        if (cleanName.isNotEmpty()) {
            guardDirectory.firstOrNull { it.name == cleanName || cleanName.contains(it.name.substringBefore(" ")) }
                ?.let { return it }
        }
        if (cleanVehicle.isNotEmpty()) {
            guardDirectory.firstOrNull {
                cleanVehicle.contains(it.plateNumber) || cleanVehicle.contains(it.name.substringBefore(" "))
            }?.let { return it }
        }
        return guardDirectory.first()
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
