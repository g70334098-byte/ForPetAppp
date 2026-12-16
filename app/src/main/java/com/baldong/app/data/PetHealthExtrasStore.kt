package com.baldong.app.data

import android.content.Context
import com.baldong.app.PersistentStorageManager
import com.baldong.app.data.firebase.AdminOpsSyncManager
import com.baldong.app.data.model.WeightRecord
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ⚖️ 반려동물 체중 이력 저장소 & 💬 1:1 안심톡 안읽은 메시지 카운트 영구 저장 헬퍼
 */
object PetHealthExtrasStore {

    private const val PREF_NAME = "BaljagukAppDiskPrefs"
    private const val KEY_WEIGHT_RECORDS = "pet_weight_records_json"
    private const val KEY_WEIGHT_RECORDS_TS = "pet_weight_records_json_ts"
    private const val KEY_CHAT_READ_PREFIX = "chat_last_read_driver_count_"

    fun loadWeightRecords(context: Context, petNameFilter: String? = null): List<WeightRecord> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_WEIGHT_RECORDS, null)
        val parsed = parseWeightRecordsJson(raw)
        val normalizedFilter = petNameFilter?.trim().orEmpty()
        val list = if (parsed.isEmpty()) {
            // 실제 등록된 반려동물과 체중이 있는 경우에만 기준 기록 표시 (미등록 가상 펫 자동 생성 금지)
            val savedPet = normalizedFilter.ifBlank { PersistentStorageManager.loadPetName(context, "").trim() }
            val currentWeight = PersistentStorageManager.loadPetWeight(context, "").toDoubleOrNull()
            if (savedPet.isNotBlank() && currentWeight != null && currentWeight > 0.0) {
                val todayStr = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date())
                listOf(
                    WeightRecord(
                        id = "init_$savedPet",
                        petName = savedPet,
                        weightKg = currentWeight,
                        dateText = todayStr,
                        note = "프로필 기준 체중",
                        recordedAt = System.currentTimeMillis() - 1000L
                    )
                )
            } else {
                emptyList()
            }
        } else {
            parsed
        }
        return if (normalizedFilter.isEmpty()) {
            list.sortedBy { it.recordedAt }
        } else {
            list.filter { it.petName == normalizedFilter }.sortedBy { it.recordedAt }
        }
    }

    fun clearWeightRecords(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_WEIGHT_RECORDS)
            .remove(KEY_WEIGHT_RECORDS_TS)
            .apply()
    }

    fun parseWeightRecordsJson(raw: String?): List<WeightRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = mutableListOf<WeightRecord>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val w = obj.optDouble("weightKg", -1.0)
                if (w > 0.0) {
                    result.add(
                        WeightRecord(
                            id = obj.optString("id").ifBlank { "w_$i" },
                            petName = obj.optString("petName", "우리 아이").ifBlank { "우리 아이" },
                            weightKg = w,
                            dateText = obj.optString("dateText", ""),
                            note = obj.optString("note", ""),
                            recordedAt = obj.optLong("recordedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return result.sortedBy { it.recordedAt }
    }

    fun serializeWeightRecords(records: List<WeightRecord>): String {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("petName", r.petName)
                    put("weightKg", r.weightKg)
                    put("dateText", r.dateText)
                    put("note", r.note)
                    put("recordedAt", r.recordedAt)
                }
            )
        }
        return arr.toString()
    }

    fun saveWeightRecords(context: Context, records: List<WeightRecord>) {
        val json = serializeWeightRecords(records)
        val now = System.currentTimeMillis()
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_WEIGHT_RECORDS, json)
            .putLong(KEY_WEIGHT_RECORDS_TS, now)
            .apply()
        val uid = PersistentStorageManager.loadUserId(context)
        if (uid.isNotBlank()) {
            AdminOpsSyncManager.syncWeightRecordsToCloud(uid, json)
        }
    }

    fun addWeightRecord(context: Context, petName: String, weightKg: Double, note: String = ""): List<WeightRecord> {
        val cleanPetName = petName.trim().ifBlank { "우리 아이" }
        val existing = parseWeightRecordsJson(
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_WEIGHT_RECORDS, null)
        ).toMutableList()
        val now = System.currentTimeMillis()
        val dateStr = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date(now))

        // 최초 기록 추가 시 기존 프로필 체중이 다르면 기준점으로 자동 보존하여 바로 2점 추이 그래프 형성
        if (existing.none { it.petName == cleanPetName }) {
            val baselineWeight = PersistentStorageManager.loadPetWeight(context, "").toDoubleOrNull()
            if (baselineWeight != null && baselineWeight > 0.0 && kotlin.math.abs(baselineWeight - weightKg) >= 0.01) {
                existing.add(
                    WeightRecord(
                        id = "init_${cleanPetName}_${now - 1000L}",
                        petName = cleanPetName,
                        weightKg = baselineWeight,
                        dateText = dateStr,
                        note = "프로필 기준 체중",
                        recordedAt = now - 1000L
                    )
                )
            }
        }

        existing.add(
            WeightRecord(
                id = "w_$now",
                petName = cleanPetName,
                weightKg = weightKg,
                dateText = dateStr,
                note = note.trim(),
                recordedAt = now
            )
        )
        saveWeightRecords(context, existing)
        return existing.filter { it.petName == cleanPetName }.sortedBy { it.recordedAt }
    }

    fun deleteWeightRecord(context: Context, recordId: String, petName: String): List<WeightRecord> {
        val cleanPetName = petName.trim().ifBlank { "우리 아이" }
        val existing = parseWeightRecordsJson(
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_WEIGHT_RECORDS, null)
        ).filterNot { it.id == recordId }
        saveWeightRecords(context, existing)
        val filtered = existing.filter { it.petName == cleanPetName }
        return filtered.ifEmpty { loadWeightRecords(context, cleanPetName) }.sortedBy { it.recordedAt }
    }

    /**
     * 💬 안 읽은 1:1 안심톡 카운트 관리 (주문별 읽은 상대방 메시지 개수 기록)
     */
    fun getLastReadDriverMsgCount(context: Context, orderId: String): Int {
        if (orderId.isBlank()) return 0
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt("$KEY_CHAT_READ_PREFIX$orderId", 0)
    }

    fun markOrderChatRead(context: Context, orderId: String, driverMsgCount: Int) {
        if (orderId.isBlank()) return
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putInt("$KEY_CHAT_READ_PREFIX$orderId", driverMsgCount.coerceAtLeast(0))
            .apply()
    }

    fun computeUnreadCount(lastReadCount: Int, currentDriverMsgCount: Int): Int {
        return (currentDriverMsgCount - lastReadCount).coerceAtLeast(0)
    }
}
