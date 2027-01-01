package com.baldong.app.data.firebase

import android.content.Context
import android.util.Log
import com.baldong.app.PersistentStorageManager
import com.baldong.app.data.model.HospitalInfo
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap

data class RemoteHospitalRecord(
    val id: String,
    val name: String,
    val region: String = "부산광역시",
    val type: String = "주간 진료",
    val address: String = "",
    val phone: String = "",
    val targetSpecies: List<String> = listOf("개", "고양이"),
    val departments: List<String> = emptyList(),
    val additionalServices: List<String> = emptyList(),
    val businessHours: String = "",
    val parkingInfo: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val isDeleted: Boolean = false
)

/**
 * 🏥 Firestore `hospitals` 원격 제휴 병원 실시간 동기화 매니저
 * - 앱 스토어 업데이트 없이 관리자 포털(gate96)에서 추가/수정/숨김 처리한 병원을 186개 기본 목록에 자동 병합
 * - 오프라인 실행 시에도 SharedPreferences에 병합된 최신 목록 유지
 */
object RemoteHospitalSyncManager {
    private const val TAG = "RemoteHospitalSync"
    private const val PREF_NAME = "baldong_remote_hospitals_cache"
    private const val KEY_DELETED_NAMES = "deleted_normalized_names"
    private const val KEY_REMOTE_COORDS = "remote_coords_by_name_json"

    private var listenerRegistration: ListenerRegistration? = null
    private val _hospitalsVersion = MutableStateFlow(0)
    val hospitalsVersion: StateFlow<Int> = _hospitalsVersion.asStateFlow()

    val remoteCoordsByName: ConcurrentHashMap<String, Pair<Double, Double>> = ConcurrentHashMap()

    fun normalizeHospitalKey(name: String): String =
        name.trim().lowercase().replace(Regex("\\s+"), "")

    fun findRemoteLatLng(name: String): Pair<Double, Double>? {
        val key = normalizeHospitalKey(name)
        if (key.isEmpty()) return null
        remoteCoordsByName[key]?.let { return it }
        return remoteCoordsByName.entries.firstOrNull { (k, _) ->
            k.length >= 3 && (key.contains(k) || k.contains(key))
        }?.value
    }

    private fun loadCachedCoords(context: Context) {
        try {
            val raw = context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_REMOTE_COORDS, null) ?: return
            val obj = org.json.JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = obj.optJSONArray(k) ?: continue
                if (arr.length() >= 2) {
                    val lat = arr.optDouble(0, 0.0)
                    val lng = arr.optDouble(1, 0.0)
                    if (lat in 33.0..39.0 && lng in 124.0..132.0) {
                        remoteCoordsByName[k] = Pair(lat, lng)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun saveCachedCoords(context: Context) {
        try {
            val obj = org.json.JSONObject()
            remoteCoordsByName.forEach { (k, pair) ->
                obj.put(k, JSONArray().put(pair.first).put(pair.second))
            }
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_REMOTE_COORDS, obj.toString())
                .apply()
        } catch (_: Exception) {}
    }

    /**
     * 순수 병합 로직 (단위 테스트 가능)
     * - 동일 병원명(공백 무시)은 원격 정보로 덮어쓰기
     * - isDeleted == true 인 병원은 목록에서 숨김 제거
     * - 신규 원격 병원은 목록 상단에 추가
     */
    fun mergeRemoteHospitals(
        baseList: List<HospitalInfo>,
        remoteRecords: List<RemoteHospitalRecord>
    ): List<HospitalInfo> {
        if (remoteRecords.isEmpty()) return baseList

        val deletedKeys = remoteRecords
            .filter { it.isDeleted && it.name.isNotBlank() }
            .map { normalizeHospitalKey(it.name) }
            .toSet()

        val activeRemoteByKey = linkedMapOf<String, RemoteHospitalRecord>()
        remoteRecords
            .filter { !it.isDeleted && it.name.isNotBlank() }
            .forEach { rec ->
                activeRemoteByKey[normalizeHospitalKey(rec.name)] = rec
            }

        val merged = mutableListOf<HospitalInfo>()
        val seenKeys = hashSetOf<String>()

        baseList.forEach { base ->
            val key = normalizeHospitalKey(base.name)
            if (key in deletedKeys) return@forEach
            seenKeys.add(key)
            val override = activeRemoteByKey[key]
            if (override != null) {
                merged.add(
                    HospitalInfo(
                        name = override.name.ifBlank { base.name },
                        region = override.region.ifBlank { base.region },
                        type = override.type.ifBlank { base.type },
                        address = override.address.ifBlank { base.address },
                        phone = override.phone.ifBlank { base.phone },
                        targetSpecies = override.targetSpecies.ifEmpty { base.targetSpecies },
                        departments = override.departments.ifEmpty { base.departments },
                        additionalServices = override.additionalServices.ifEmpty { base.additionalServices },
                        businessHours = override.businessHours.ifBlank { base.businessHours },
                        parkingInfo = override.parkingInfo.ifBlank { base.parkingInfo }
                    )
                )
            } else {
                merged.add(base)
            }
        }

        // 신규 원격 병원 (기본 186개에 없던 병원)을 상단에 추가
        val newRemotes = activeRemoteByKey
            .filterKeys { it !in seenKeys }
            .values
            .map { rec ->
                HospitalInfo(
                    name = rec.name,
                    region = rec.region.ifBlank { "부산광역시" },
                    type = rec.type.ifBlank { "주간 진료" },
                    address = rec.address,
                    phone = rec.phone,
                    targetSpecies = rec.targetSpecies.ifEmpty { listOf("개", "고양이") },
                    departments = rec.departments,
                    additionalServices = rec.additionalServices,
                    businessHours = rec.businessHours,
                    parkingInfo = rec.parkingInfo
                )
            }

        return newRemotes + merged
    }

    private fun parseStringList(raw: Any?): List<String> = when (raw) {
        is List<*> -> raw.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
        is String -> raw.split(",", "·", "/").map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }

    fun startListening(context: Context) {
        if (listenerRegistration != null) return
        val appCtx = context.applicationContext
        loadCachedCoords(appCtx)
        try {
            listenerRegistration = FirebaseFirestore.getInstance()
                .collection("hospitals")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        if (error != null) {
                            Log.w(TAG, "Remote hospitals sync error: ${error.message}")
                        }
                        return@addSnapshotListener
                    }

                    val nextCoords = HashMap<String, Pair<Double, Double>>()
                    val records = snapshot.documents.mapNotNull { doc ->
                        val name = (doc.getString("name") ?: "").trim()
                        if (name.isBlank()) return@mapNotNull null
                        val isDeleted = doc.getBoolean("isDeleted") == true
                        val lat = (doc.get("lat") as? Number)?.toDouble() ?: 0.0
                        val lng = (doc.get("lng") as? Number)?.toDouble() ?: 0.0
                        if (!isDeleted && lat in 33.0..39.0 && lng in 124.0..132.0) {
                            nextCoords[normalizeHospitalKey(name)] = Pair(lat, lng)
                        }
                        RemoteHospitalRecord(
                            id = doc.id,
                            name = name,
                            region = (doc.getString("region") ?: "부산광역시").trim(),
                            type = (doc.getString("type") ?: "주간 진료").trim(),
                            address = (doc.getString("address") ?: "").trim(),
                            phone = (doc.getString("phone") ?: "").trim(),
                            targetSpecies = parseStringList(doc.get("targetSpecies")).ifEmpty { listOf("개", "고양이") },
                            departments = parseStringList(doc.get("departments")),
                            additionalServices = parseStringList(doc.get("additionalServices")),
                            businessHours = (doc.getString("businessHours") ?: "").trim(),
                            parkingInfo = (doc.getString("parkingInfo") ?: "").trim(),
                            lat = lat,
                            lng = lng,
                            isDeleted = isDeleted
                        )
                    }

                    try {
                        remoteCoordsByName.clear()
                        remoteCoordsByName.putAll(nextCoords)
                        saveCachedCoords(appCtx)

                        val deletedArr = JSONArray()
                        records.filter { it.isDeleted }.forEach { deletedArr.put(normalizeHospitalKey(it.name)) }
                        appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putString(KEY_DELETED_NAMES, deletedArr.toString())
                            .apply()

                        // 항상 순수 186개 번들 원본을 기준으로 병합 (숨김→복구 시 원본 메타데이터 100% 보존)
                        val bundledBase = PersistentStorageManager.loadHospitalList(appCtx, ignoreSavedCache = true)
                        val merged = mergeRemoteHospitals(bundledBase, records)
                        PersistentStorageManager.saveHospitalList(appCtx, merged)
                        _hospitalsVersion.value = _hospitalsVersion.value + 1
                        Log.d(TAG, "Synced ${records.size} remote hospital overrides (total=${merged.size})")
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed merging remote hospitals: ${e.message}")
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "Failed attaching remote hospitals listener: ${e.message}")
        }
    }

    fun getCachedDeletedKeys(context: Context): Set<String> {
        return try {
            val raw = context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_DELETED_NAMES, null) ?: return emptySet()
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun stopListening() {
        listenerRegistration?.remove()
        listenerRegistration = null
    }
}
