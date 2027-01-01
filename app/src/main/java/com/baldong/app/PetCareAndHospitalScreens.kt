@file:Suppress(
    "UNUSED_PARAMETER",
    "UNUSED_VARIABLE",
    "DEPRECATION",
    "SetJavaScriptEnabled",
    "SimpleDateFormat",
    "UsePropertyAccessSyntax",
    "OPT_IN_IS_NOT_SPECIFIED",
    "UNUSED_ANONYMOUS_PARAMETER",
    "LocalVariableName",
    "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE",
    "MemberVisibilityCanBePrivate",
    "CanBeVal",
    "ConstantConditionIf",
    "KotlinConstantConditions",
    "SpellCheckingInspection",
    "RemoveRedundantQualifierName",
    "LiftReturnOrAssignment",
    "ReplacePutWithAssignment",
    "ConvertToStringTemplate",
    "UnnecessaryOptInAnnotation",
    "CascadeIf",
    "UseSharedPreferencesEdit",
    "CommitPrefEdits",
    "ApplySharedPref",
    "RedundantExplicitType",
    "RemoveExplicitTypeArguments",
    "KDocMissingDocumentation",
    "UseUriToUri"
)

package com.baldong.app

import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.*
import com.baldong.app.service.BaldongFirebaseMessagingService
import com.baldong.app.util.ReportShareHelper
import kotlinx.coroutines.launch
import com.baldong.app.security.AppSecurityManager
import com.baldong.app.security.SecurityScanResult
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.kakao.sdk.common.KakaoSdk
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.sp
import com.baldong.app.ui.auth.OnboardingScreen
import com.baldong.app.ui.auth.TermsAgreementScreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// 💊 복약 알리미 & 백신 캘린더 컴포저블
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationVaccineCalendarDialog(
    onDismiss: () -> Unit,
    onNavigateToBooking: () -> Unit = {},
    onQuickBookSchedule: (hospitalName: String, scheduleNote: String) -> Unit = { _, _ -> onNavigateToBooking() }
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val defaultPetHospital = remember {
        val petHospital = PersistentStorageManager.loadPetHospital(context, "")
        val favHospitals = PersistentStorageManager.loadFavoriteHospitals(context)
        petHospital.takeIf { it.isNotBlank() } ?: favHospitals.firstOrNull().orEmpty()
    }

    val medications = remember {
        mutableStateListOf<MedicationItem>().apply {
            addAll(PersistentStorageManager.loadMedicationList(context))
        }
    }

    val vaccines = remember {
        mutableStateListOf<VaccineScheduleItem>().apply {
            addAll(PersistentStorageManager.loadVaccineList(context))
        }
    }

    var showAddMedDialog by remember { mutableStateOf(false) }
    var showAddVacDialog by remember { mutableStateOf(false) }

    val completedMedCount = medications.count { it.isTaken }
    val totalMedCount = medications.size

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFE0F2FE),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(if (selectedTab == 0) "💊" else "💉", fontSize = 20.sp)
                        }
                    }
                    Column {
                        Text("복약 알리미 & 백신 캘린더", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("정시 휴대폰 알림 자동 예약 ON 🔔", fontSize = 10.5.sp, color = Color(0xFF0284C7))
                    }
                }
                Surface(
                    modifier = Modifier.clickable {
                        com.baldong.app.service.CareReminderScheduler.scheduleMedicationReminders(context, medications)
                        com.baldong.app.service.CareReminderScheduler.scheduleVaccineReminders(context, vaccines)
                        com.baldong.app.service.CareReminderReceiver.showCareNotification(
                            context = context,
                            notificationId = 4999,
                            title = "🔔 투약·예방접종 알림 예약 완료!",
                            body = "복약 ${medications.size}건 · 예방접종 ${vaccines.size}건이 정시 휴대폰 알림으로 자동 예약되었습니다."
                        )
                        Toast.makeText(context, "🔔 정시 폰 알림이 예약되었으며, 미리보기 알림이 발송되었습니다!", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                ) {
                    Text(
                        "🔔 알림 미리보기",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(580.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(10.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = 0 },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedTab == 0) Color.White else Color.Transparent,
                        shadowElevation = if (selectedTab == 0) 2.dp else 0.dp
                    ) {
                        Text(
                            "💊 일일 복약 (${completedMedCount}/${totalMedCount})",
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 0) Color(0xFF0284C7) else Color.Gray,
                            modifier = Modifier.padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = 1 },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedTab == 1) Color.White else Color.Transparent,
                        shadowElevation = if (selectedTab == 1) 2.dp else 0.dp
                    ) {
                        Text(
                            "💉 예방접종 (${vaccines.size})",
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 1) Color(0xFF0284C7) else Color.Gray,
                            modifier = Modifier.padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                if (selectedTab == 0) {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("오늘의 복약 달성률", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E40AF))
                                Text(
                                    "${if (totalMedCount > 0) (completedMedCount * 100 / totalMedCount) else 0}% 완료",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF2563EB)
                                )
                            }
                            LinearProgressIndicator(
                                progress = { if (totalMedCount > 0) completedMedCount.toFloat() / totalMedCount else 0f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF2563EB),
                                trackColor = Color(0xFFDBEAFE)
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (medications.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("등록된 복약 일정이 없습니다.", color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                        } else {
                            items(medications.size, key = { idx -> "${medications[idx].id}_$idx" }) { idx ->
                                val med = medications[idx]
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (med.isTaken) Color(0xFFF8FAFC) else Color.White
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (med.isTaken) Color(0xFFE2E8F0) else Color(0xFFBFDBFE)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Checkbox(
                                            checked = med.isTaken,
                                            onCheckedChange = { checked ->
                                                val targetIdx = medications.indexOfFirst { it.id == med.id }
                                                if (targetIdx >= 0) {
                                                    medications[targetIdx] = med.copy(isTaken = checked)
                                                    PersistentStorageManager.saveMedicationList(context, medications)
                                                    com.baldong.app.service.CareReminderScheduler.scheduleMedicationReminders(context, medications)
                                                    Toast.makeText(
                                                        context,
                                                        if (checked) "✅ [${med.name}] 투약 완료 체크되었습니다!" else "투약 상태가 미완료로 변경되었습니다.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    med.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (med.isTaken) Color.Gray else Color(0xFF0F172A),
                                                    style = if (med.isTaken) androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough) else androidx.compose.ui.text.TextStyle()
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = if (med.isTaken) Color(0xFFE2E8F0) else Color(0xFFDBEAFE)
                                                ) {
                                                    Text(
                                                        med.time,
                                                        fontSize = 10.sp,
                                                        color = if (med.isTaken) Color.Gray else Color(0xFF1D4ED8),
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text("${med.dosage} • ${med.note}", fontSize = 11.sp, color = Color.Gray)
                                        }
                                        IconButton(
                                            onClick = {
                                                medications.remove(med)
                                                PersistentStorageManager.saveMedicationList(context, medications)
                                                com.baldong.app.service.CareReminderScheduler.cancelMedicationReminder(context, med.id)
                                                Toast.makeText(context, "🗑️ 복약 항목과 알림이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Text("✕", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAddMedDialog = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("➕ 복약 추가", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                val pendingMeds = medications.filter { !it.isTaken }.joinToString(", ") { it.name }
                                val note = if (pendingMeds.isNotBlank()) {
                                    "💊 [투약 캘린더 연동] 처방약 수령 및 진료 동행 ($pendingMeds)"
                                } else {
                                    "💊 [투약 캘린더 연동] 정기 처방약 리필 및 병원 진료 동행"
                                }
                                onDismiss()
                                onQuickBookSchedule(defaultPetHospital, note)
                            },
                            modifier = Modifier.weight(1.25f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("⚡ 처방·약 동행 예약", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (vaccines.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("등록된 예방접종 및 D-Day 일정이 없습니다.", color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                        } else {
                            items(vaccines.size, key = { idx -> "${vaccines[idx].id}_$idx" }) { idx ->
                                val vac = vaccines[idx]
                                val isUrgent = vac.dDay <= 7
                                val isSoon = vac.dDay <= 45

                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isUrgent) Color(0xFFFECDD3) else if (isSoon) Color(0xFFFDE68A) else Color(0xFFE2E8F0)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(vac.vaccineName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A), maxLines = 1)
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = Color(0xFFF1F5F9)
                                                ) {
                                                    Text(vac.cycle, fontSize = 10.sp, color = Color(0xFF475569), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                                }
                                            }

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (isUrgent) Color(0xFFEF4444) else if (isSoon) Color(0xFFF59E0B) else Color(0xFF0284C7)
                                                ) {
                                                    Text(
                                                        if (vac.dDay == 0) "D-Day 오늘!" else if (vac.dDay < 0) "D+${-vac.dDay}일 경과" else "D-${vac.dDay}일",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        vaccines.remove(vac)
                                                        PersistentStorageManager.saveVaccineList(context, vaccines)
                                                        com.baldong.app.service.CareReminderScheduler.cancelVaccineReminder(context, vac.id)
                                                        Toast.makeText(context, "🗑️ 예방접종/D-Day 일정과 알림이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                                    },
                                                    modifier = Modifier.size(22.dp)
                                                ) {
                                                    Text("✕", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }

                                        Text("예정일: ${vac.targetDate}", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.SemiBold)
                                        if (vac.description.isNotBlank()) {
                                            Text(vac.description, fontSize = 11.sp, color = Color.Gray)
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            Button(
                                                onClick = {
                                                    val note = buildString {
                                                        append("💉 [예방접종 캘린더 원터치 연동] ${vac.vaccineName}")
                                                        if (vac.targetDate.isNotBlank()) append(" (예정일: ${vac.targetDate})")
                                                        if (vac.description.isNotBlank()) append(" - ${vac.description}")
                                                    }
                                                    onDismiss()
                                                    onQuickBookSchedule(defaultPetHospital, note)
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isUrgent) Color(0xFFDC2626) else Color(0xFF0284C7)
                                                ),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text(
                                                    if (isUrgent) "🚨 원터치 접종 동행 예약 ➔" else "⚡ 이 일정으로 1초 동행 예약 ➔",
                                                    fontSize = 10.5.sp,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { showAddVacDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("➕ 예방접종 & D-Day 일정 등록하기", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", fontWeight = FontWeight.Bold)
            }
        }
    )

    if (showAddMedDialog) {
        var newMedName by remember { mutableStateOf("") }
        var newMedTime by remember { mutableStateOf("오전 09:00") }
        var newMedDosage by remember { mutableStateOf("1알 식후") }
        var newMedNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddMedDialog = false },
            title = { Text("💊 새 복약 알림 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newMedName,
                        onValueChange = { newMedName = it },
                        label = { Text("약/영양제 이름") },
                        placeholder = { Text("예: 관절 영양제, 심장약") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newMedTime,
                        onValueChange = { newMedTime = it },
                        label = { Text("복약 시간") },
                        placeholder = { Text("예: 오전 08:30, 저녁 20:00") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newMedDosage,
                        onValueChange = { newMedDosage = it },
                        label = { Text("복용 용량/방법") },
                        placeholder = { Text("예: 1알 식후 급여, 반 알 경구 투여") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newMedNote,
                        onValueChange = { newMedNote = it },
                        label = { Text("주의사항 / 메모") },
                        placeholder = { Text("예: 사료와 혼합 금지, 공복 급여") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newMedName.isNotBlank()) {
                            val item = MedicationItem(
                                id = System.currentTimeMillis().toString(),
                                name = newMedName.trim(),
                                time = newMedTime.trim(),
                                dosage = newMedDosage.trim(),
                                note = newMedNote.trim(),
                                isTaken = false
                            )
                            medications.add(item)
                            PersistentStorageManager.saveMedicationList(context, medications)
                            com.baldong.app.service.CareReminderScheduler.scheduleMedicationReminders(context, medications)
                            showAddMedDialog = false
                            Toast.makeText(context, "💊 새 복약 일정 및 정시 폰 알림이 자동 예약되었습니다!", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("등록")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMedDialog = false }) {
                    Text("취소")
                }
            }
        )
    }

    if (showAddVacDialog) {
        var newVacName by remember { mutableStateOf("") }
        var newVacDate by remember {
            val sdf = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
            mutableStateOf(sdf.format(Date(System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000)))
        }
        var newVacCycle by remember { mutableStateOf("매년 1회") }
        var newVacDDay by remember { mutableStateOf("30") }
        var newVacDesc by remember { mutableStateOf("") }
        var showVacCalendarPicker by remember { mutableStateOf(false) }

        val presetTitles = listOf("💉 광견병 백신", "💊 심장사상충", "🩺 종합 건강검진", "💉 종합백신(DHPPi)", "✂️ 미용/위생", "💊 구충제")

        AlertDialog(
            onDismissRequest = { showAddVacDialog = false },
            title = { Text("💉 새 예방접종 & D-Day 일정 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("빠른 항목 선택", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presetTitles.forEach { preset ->
                            FilterChip(
                                selected = (newVacName == preset),
                                onClick = { newVacName = preset },
                                label = { Text(preset, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newVacName,
                        onValueChange = { newVacName = it },
                        label = { Text("일정 / 백신 이름") },
                        placeholder = { Text("예: 인플루엔자, 심장사상충, 건강검진") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newVacDate,
                            onValueChange = { newVacDate = it },
                            label = { Text("예정일 (YYYY.MM.DD)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedButton(
                            onClick = { showVacCalendarPicker = true },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("📅 달력", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                        }
                    }

                    if (showVacCalendarPicker) {
                        val pickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
                        DatePickerDialog(
                            onDismissRequest = { showVacCalendarPicker = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        pickerState.selectedDateMillis?.let { millis ->
                                            newVacDate = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date(millis))
                                            val todayCal = Calendar.getInstance().apply {
                                                set(Calendar.HOUR_OF_DAY, 0)
                                                set(Calendar.MINUTE, 0)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }
                                            val targetCal = Calendar.getInstance().apply {
                                                timeInMillis = millis
                                                set(Calendar.HOUR_OF_DAY, 0)
                                                set(Calendar.MINUTE, 0)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }
                                            val diff = ((targetCal.timeInMillis - todayCal.timeInMillis) / (1000L * 60 * 60 * 24)).toInt()
                                            newVacDDay = diff.toString()
                                        }
                                        showVacCalendarPicker = false
                                    }
                                ) { Text("선택") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showVacCalendarPicker = false }) { Text("취소") }
                            }
                        ) {
                            DatePicker(state = pickerState)
                        }
                    }

                    OutlinedTextField(
                        value = newVacCycle,
                        onValueChange = { newVacCycle = it },
                        label = { Text("반복 주기") },
                        placeholder = { Text("예: 매년 1회, 매월 1회, 1회성") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newVacDDay,
                        onValueChange = { newVacDDay = it },
                        label = { Text("남은 일수 (D-Day 숫자)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newVacDesc,
                        onValueChange = { newVacDesc = it },
                        label = { Text("설명 및 참고사항") },
                        placeholder = { Text("예: 기초 접종 완료 후 추가 접종") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newVacName.isNotBlank()) {
                            val dDayInt = newVacDDay.toIntOrNull() ?: 30
                            val item = VaccineScheduleItem(
                                id = System.currentTimeMillis().toString(),
                                vaccineName = newVacName.trim(),
                                targetDate = newVacDate.trim(),
                                cycle = newVacCycle.trim(),
                                dDay = dDayInt,
                                description = newVacDesc.trim(),
                                isCompleted = false
                            )
                            vaccines.add(item)
                            PersistentStorageManager.saveVaccineList(context, vaccines)
                            com.baldong.app.service.CareReminderScheduler.scheduleVaccineReminders(context, vaccines)
                            showAddVacDialog = false
                            Toast.makeText(context, "💉 새 예방접종 일정 및 D-Day 폰 알림이 자동 예약되었습니다!", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("등록")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddVacDialog = false }) {
                    Text("취소")
                }
            }
        )
    }
}

// 🚨 24시 응급 직통 & 골든타임 가이드 다이얼로그
@Composable
fun EmergencyHotlineGuideDialog(
    onDismiss: () -> Unit,
    onNavigateToEmergencyBooking: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedGuideTab by remember { mutableIntStateOf(0) }

    val guideTitles = listOf("💓 심폐소생술", "🦴 기도 폐쇄", "⚡ 경련/발작", "🩹 외상/출혈")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = CircleShape, color = Color(0xFFFFE4E6), modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.Center) { Text("🚨", fontSize = 18.sp) }
                    }
                    Text("긴급출동 & 골든타임 가이드", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF991B1B))
                }
                Text("위급 상황 시 즉시 다이얼(운영 09:00~19:00) 또는 응급처치를 확인하세요.", fontSize = 11.sp, color = Color.Gray)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(490.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    border = BorderStroke(1.dp, Color(0xFFFECDD3))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("📞 긴급 직통 다이얼 (터치 시 즉시 통화)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    try {
                                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:01037865394"))
                                        context.startActivity(dialIntent)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "전화 앱을 열 수 없습니다. (관제센터: 010-3786-5394)", Toast.LENGTH_LONG).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("🚨 관제센터 (09~19시)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("010-3786-5394", fontSize = 10.sp)
                                }
                            }
                            Button(
                                onClick = {
                                    try {
                                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:0518087582"))
                                        context.startActivity(dialIntent)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "전화 앱을 열 수 없습니다. (응급병원: 051-808-7582)", Toast.LENGTH_LONG).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("🏥 24시 연계 응급병원", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("051-808-7582", fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                androidx.compose.foundation.lazy.LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(guideTitles.size) { idx ->
                        FilterChip(
                            selected = (selectedGuideTab == idx),
                            onClick = { selectedGuideTab = idx },
                            label = { Text(guideTitles[idx], fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (selectedGuideTab) {
                            0 -> {
                                item {
                                    Text("💓 반려동물 심폐소생술 (CPR)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFDC2626))
                                    Text("호흡과 심장이 멈춘 지 4분 이내 골든타임 확보가 필수적입니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "의식 및 맥박 확인 (10초 이내)",
                                        desc = "뒷다리 안쪽 허벅지(대퇴동맥) 맥박과 가슴 호흡을 확인합니다. 반응이 없으면 즉시 CPR을 시작합니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "기도 확보 (Airway)",
                                        desc = "아이를 오른쪽으로 눕히고 목과 척추를 일직선으로 편 후, 입을 벌려 혀를 앞으로 살짝 당겨 기도를 엽니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "흉부 압박 (30회 압박 : 2회 호흡)",
                                        desc = "• 소형견(고양이): 흉골 부위를 한 손 엄지와 검지로 감싸 쥐듯 압박\n• 중·대형견: 옆으로 눕힌 채 가장 높은 가슴 부위에 양손 깍지를 끼고 압박\n• 박자: 분당 100~120회 속도로 가슴 두께의 1/3~1/2 깊이로 강하게 압박합니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "4",
                                        title = "인공호흡 요령 (Breathing)",
                                        desc = "아이의 입을 손으로 완전히 쥐어 막고, 코에 입을 대고 가슴이 부풀어 오를 정도로 1초간 호흡을 2회 불어넣습니다."
                                    )
                                }
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF2F2),
                                        border = BorderStroke(1.dp, Color(0xFFFECDD3)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "⚠️ 주의: 호흡이나 맥박이 있는 아이에게는 절대 흉부 압박을 시행하지 마세요.",
                                            fontSize = 11.sp,
                                            color = Color(0xFF991B1B),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                            }
                            1 -> {
                                item {
                                    Text("🦴 기도 폐쇄 & 하임리히법 (Heimlich)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFD97706))
                                    Text("이물질(간식, 뼈, 장난감)로 인해 청색증이나 호흡곤란이 온 경우 즉시 대처합니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "구강 내 이물질 육안 확인",
                                        desc = "입을 조심스럽게 벌려 눈에 보이는 이물질만 손가락으로 가볍게 훑어 꺼냅니다. 보이지 않는 이물질을 억지로 쑤시면 더 깊이 들어갑니다!"
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "소형견/고양이 하임리히법",
                                        desc = "아이의 뒷다리를 잡고 머리를 아래로 향하게 든 상태에서, 양 견갑골(날개뼈) 사이 등을 손바닥 밑둥으로 4~5회 톡톡 쳐냅니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "중·대형견 하임리히법",
                                        desc = "아이를 뒤에서 감싸 안고, 명치와 갈비뼈 끝 바로 아래 복부에 주먹을 대고 위쪽(머리 방향)으로 4~5회 강하게 밀어 올립니다."
                                    )
                                }
                            }
                            2 -> {
                                item {
                                    Text("⚡ 급성 경련 & 발작 대처법 (Seizures)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF7C3AED))
                                    Text("당황하지 않고 침착하게 아이의 2차 부상을 막는 것이 가장 중요합니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "주변 충돌 위험물 즉시 제거",
                                        desc = "아이가 부딪힐 수 있는 날카로운 가구 모서리, 물건을 치우고 바닥에 푹신한 담요나 방석을 깔아줍니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "절대 입안에 손 넣지 않기 (필독)",
                                        desc = "혀를 물까 봐 입에 손이나 막대를 넣으면 기도 질식과 심각한 턱 골절을 유발합니다. 입안에는 어떤 것도 넣지 마세요."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "조명 끄고 소음 차단",
                                        desc = "시각·청각 자극이 경련을 악화시키므로 형광등을 끄고 커튼을 쳐 어둡고 조용한 환경을 만들어줍니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "4",
                                        title = "스마트폰 동영상 촬영 & 시간 측정",
                                        desc = "발작 지속 시간을 재고 형태(다리 떨림, 눈 풀림, 침 흘림 등)를 영상으로 남기면 동물병원 수의사 진단에 결정적 도움이 됩니다."
                                    )
                                }
                            }
                            3 -> {
                                item {
                                    Text("🩹 외상 / 출혈 & 골절 응급 지혈", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0D9488))
                                    Text("과다 출혈 방지와 척추·신경 보호가 최우선입니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "직접 압박 지혈법 (Direct Pressure)",
                                        desc = "깨끗한 멸균 거즈나 수건으로 상처 출혈 부위를 손바닥으로 5분 이상 떼지 않고 꾸욱 누릅니다. 피가 배어나와도 거즈를 떼지 말고 덧댑니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "지혈대 사용 주의",
                                        desc = "고무줄이나 끈으로 사지를 너무 꽉 묶으면 혈류 차단으로 괴사가 일어날 수 있으므로 가급적 직접 압박 붕대를 권장합니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "골절 부목 및 수평 이송",
                                        desc = "비정상적으로 꺾인 뼈를 억지로 맞추려 하지 말고, 판자나 신문지를 덧대 수건으로 감싼 뒤 평평한 이동장에 수평으로 눕혀 이동합니다."
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onDismiss()
                        onNavigateToEmergencyBooking()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("🚨 긴급출동 예약하기 (59,000원 | 09:00~19:00)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun GuideStepItem(stepNum: String, title: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFF0F172A),
            modifier = Modifier.size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(stepNum, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
            Text(desc, fontSize = 11.sp, color = Color(0xFF475569), lineHeight = 16.sp)
        }
    }
}

@Composable
fun FaqItem(question: String, answer: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = question, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
            Text(text = answer, fontSize = 12.sp, color = Color(0xFF475569), lineHeight = 16.sp)
        }
    }
}

// 📊 반려동물 의료 가계부 & 영수증 아카이브 다이얼로그
@Composable
fun PetMedicalExpenseDialog(
    onDismiss: () -> Unit,
    onNavigateToBooking: () -> Unit = {}
) {
    val context = LocalContext.current
    val expenses = remember {
        mutableStateListOf<PetExpenseItem>().apply {
            addAll(PersistentStorageManager.loadExpenseList(context))
        }
    }
    var selectedCategoryFilter by remember { mutableStateOf("전체") }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var viewingReceiptUri by remember { mutableStateOf<String?>(null) }

    val categoryFilters = listOf("전체", "🏥 병원 진료비", "💊 약제/처방전", "🚙 동행 케어비", "🥩 영양/기타")

    val filteredExpenses = if (selectedCategoryFilter == "전체") expenses.toList()
    else expenses.filter { it.category == selectedCategoryFilter }

    val totalExpense = expenses.sumOf { it.amount }
    val hospitalTotal = expenses.filter { it.category == "🏥 병원 진료비" }.sumOf { it.amount }
    val medicineTotal = expenses.filter { it.category == "💊 약제/처방전" }.sumOf { it.amount }
    val careCarTotal = expenses.filter { it.category == "🚙 동행 케어비" }.sumOf { it.amount }

    val decFormat = java.text.DecimalFormat("#,###")

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("📊", fontSize = 18.sp)
                        }
                    }
                    Column {
                        Text("반려동물 의료 가계부", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("병원비 • 처방약 • 케어카 영수증 관리", fontSize = 11.sp, color = Color.Gray)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Text("✕", fontSize = 14.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 상단 총 지출 요약 카드
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("총 누적 의료 지출", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF1E293B)
                            ) {
                                Text("실시간 집계", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        Text(
                            text = "${decFormat.format(totalExpense)}원",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFF8FAFC)
                        )
                        HorizontalDivider(color = Color(0xFF334155))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("🏥 병원 진료비", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                Text("${decFormat.format(hospitalTotal)}원", color = Color(0xFFF1F5F9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Column {
                                Text("💊 약제/처방전", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                Text("${decFormat.format(medicineTotal)}원", color = Color(0xFFF1F5F9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Column {
                                Text("🚙 동행 케어비", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                Text("${decFormat.format(careCarTotal)}원", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 카테고리 필터 칩 & 지출 등록 버튼
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("내역 (${filteredExpenses.size}건)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                    Button(
                        onClick = { showAddExpenseDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("➕ 지출 등록", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                // 가로 스크롤 필터 칩
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categoryFilters.forEach { cat ->
                        val isSelected = selectedCategoryFilter == cat
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) Color(0xFF16A34A) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isSelected) Color(0xFF15803D) else Color(0xFFE2E8F0)),
                            modifier = Modifier.clickable { selectedCategoryFilter = cat }
                        ) {
                            Text(
                                text = cat,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color.White else Color(0xFF475569),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 지출 리스트
                if (filteredExpenses.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("등록된 지출 내역이 없습니다.", color = Color.Gray, fontSize = 12.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredExpenses.forEach { item ->
                            val badgeColor = when {
                                item.category.contains("병원") -> Color(0xFFEFF6FF) to Color(0xFF2563EB)
                                item.category.contains("약제") -> Color(0xFFFEF3C7) to Color(0xFFD97706)
                                item.category.contains("동행") -> Color(0xFFECFDF5) to Color(0xFF059669)
                                else -> Color(0xFFF3F4F6) to Color(0xFF4B5563)
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFAFA)),
                                border = BorderStroke(1.dp, Color(0xFFE5E7EB))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = badgeColor.first
                                            ) {
                                                Text(
                                                    text = item.category,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor.second,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(item.dateText, fontSize = 11.sp, color = Color.Gray)
                                        }
                                        Text(item.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                                        if (item.hospitalOrStore.isNotBlank()) {
                                            Text("🏥 ${item.hospitalOrStore}", fontSize = 11.sp, color = Color(0xFF475569))
                                        }
                                        if (item.receiptUriStr?.isNotBlank() == true) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = Color(0xFFEFF6FF),
                                                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                                modifier = Modifier.clickable { viewingReceiptUri = item.receiptUriStr }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text("🧾", fontSize = 10.sp)
                                                    Text("영수증 원본 보기 🔍", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                                }
                                            }
                                        }
                                        if (item.note.isNotBlank()) {
                                            Text("📝 ${item.note}", fontSize = 10.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "-${decFormat.format(item.amount)}원",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            color = Color(0xFFDC2626)
                                        )
                                        IconButton(
                                            onClick = {
                                                expenses.remove(item)
                                                PersistentStorageManager.saveExpenseList(context, expenses)
                                                Toast.makeText(context, "항목이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Text("✕", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 케어카 연계 바로가기 배너
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToBooking() },
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("🚙 병원 진료 동행이 필요하신가요?", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF1D4ED8))
                            Text("발동 케어카 + 실시간 수의사 리포트 신청 ➔", fontSize = 10.sp, color = Color(0xFF3B82F6))
                        }
                        Text("➔", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", fontWeight = FontWeight.Bold)
            }
        }
    )

    // 직접 등록 다이얼로그
    if (showAddExpenseDialog) {
        var inputTitle by remember { mutableStateOf("") }
        var inputAmount by remember { mutableStateOf("") }
        var inputCategory by remember { mutableStateOf("🏥 병원 진료비") }
        var inputPlace by remember { mutableStateOf("") }
        var inputDate by remember {
            val sdf = java.text.SimpleDateFormat("yyyy.MM.dd", java.util.Locale.KOREAN)
            mutableStateOf(sdf.format(java.util.Date()))
        }
        var inputNote by remember { mutableStateOf("") }
        var receiptUriStr by remember { mutableStateOf<String?>(null) }
        val receiptPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            receiptUriStr = uri?.let {
                com.baldong.app.util.saveImageToInternalStorage(context, it, "receipt") ?: it.toString()
            }
        }

        AlertDialog(
            onDismissRequest = { showAddExpenseDialog = false },
            title = { Text("➕ 의료 지출 내역 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = inputTitle,
                        onValueChange = { inputTitle = it },
                        label = { Text("항목명 (예: 혈액검사 / 백신접종)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = inputAmount,
                        onValueChange = { inputAmount = it.filter { char -> char.isDigit() } },
                        label = { Text("금액 (원 단위)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Text("카테고리 선택", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("🏥 병원 진료비", "💊 약제/처방전", "🚙 동행 케어비", "🥩 영양/기타").forEach { cat ->
                            val isSel = inputCategory == cat
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) Color(0xFF16A34A) else Color(0xFFF1F5F9),
                                border = BorderStroke(1.dp, if (isSel) Color(0xFF15803D) else Color(0xFFE2E8F0)),
                                modifier = Modifier.clickable { inputCategory = cat }
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color.White else Color(0xFF475569),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = inputPlace,
                        onValueChange = { inputPlace = it },
                        label = { Text("병원명 / 약국명") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = inputDate,
                        onValueChange = { inputDate = it },
                        label = { Text("날짜 (YYYY.MM.DD)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    // 📷 영수증 사진 첨부 버튼 및 상태
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("영수증 사진 첨부 (선택)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                        OutlinedButton(
                            onClick = { receiptPickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(if (receiptUriStr == null) "📷 갤러리 선택" else "✅ 사진 변경", fontSize = 11.sp)
                        }
                    }
                    if (receiptUriStr != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFDCFCE7), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🧾 영수증 이미지 첨부됨", fontSize = 11.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                            TextButton(onClick = { receiptUriStr = null }) {
                                Text("삭제", fontSize = 10.sp, color = Color.Red)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = inputNote,
                        onValueChange = { inputNote = it },
                        label = { Text("메모 (선택)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsedAmount = inputAmount.toIntOrNull() ?: 0
                        if (inputTitle.isBlank() || parsedAmount <= 0) {
                            Toast.makeText(context, "항목명과 올바른 금액을 입력해주세요.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val newItem = PetExpenseItem(
                            title = inputTitle.trim(),
                            category = inputCategory,
                            amount = parsedAmount,
                            dateText = inputDate.trim(),
                            hospitalOrStore = inputPlace.trim(),
                            receiptUriStr = receiptUriStr,
                            note = inputNote.trim()
                        )
                        expenses.add(0, newItem)
                        PersistentStorageManager.saveExpenseList(context, expenses)
                        Toast.makeText(context, "지출 내역이 등록되었습니다!", Toast.LENGTH_SHORT).show()
                        showAddExpenseDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("등록 완료", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddExpenseDialog = false }) {
                    Text("취소")
                }
            }
        )
    }

    // 🧾 영수증 원본 확대 뷰어 다이얼로그
    viewingReceiptUri?.let { uriStr ->
        AlertDialog(
            onDismissRequest = { viewingReceiptUri = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🧾 병원/약국 영수증 원본", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    IconButton(onClick = { viewingReceiptUri = null }, modifier = Modifier.size(24.dp)) {
                        Text("✕", fontSize = 13.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val receiptBitmap = com.baldong.app.util.rememberCloudImageBitmap(uriStr)
                    if (receiptBitmap != null) {
                        Image(
                            bitmap = receiptBitmap.asImageBitmap(),
                            contentDescription = "영수증 원본",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🧾 영수증 이미지 미리보기\n(공식 제휴병원 진료비 영수증)", color = Color.Gray, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    Text("💡 실시간 보관된 영수증입니다. 펫보험 청구 시 증빙자료로 사용할 수 있습니다.", fontSize = 10.sp, color = Color.Gray)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingReceiptUri = null }) {
                    Text("닫기", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

// 🐶 반려동물 프로필 화면
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPetDetailScreen(
    savedImageUri: Uri? = null,
    savedPetSpecies: String = "강아지",
    savedPetName: String = "",
    savedOwnerRealName: String = "",
    savedPetType: String = "",
    savedGender: String = "남아",
    savedIsNeutered: Boolean = true,
    savedIsRegistered: Boolean = false,
    savedPetWeight: String = "",
    savedPetHospital: String = "",
    savedPetSymptoms: String = "",
    savedBirthMillis: Long? = null,
    cloudSyncRevision: Int = 0,
    isGuestMode: Boolean = false,
    onSavePetProfile: (Uri?, String, String, String, String, String, Boolean, Boolean, String, String, String, Long?) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val petProfileList = remember {
        mutableStateListOf<PetProfile>().apply {
            addAll(PersistentStorageManager.loadMultiPetList(context, includeDemoFallback = isGuestMode))
        }
    }
    val initialActiveId = remember { PersistentStorageManager.loadActivePetId(context) }
    val initialIdx = remember(initialActiveId) {
        val found = petProfileList.indexOfFirst { it.id == initialActiveId }
        if (found >= 0) found else 0
    }
    var selectedPetIndex by remember { mutableIntStateOf(initialIdx) }
    val currentActivePet = petProfileList.getOrNull(selectedPetIndex)
    val activePetKey = currentActivePet?.id ?: "empty"

    var petImageUriStr by remember(activePetKey) {
        mutableStateOf(
            currentActivePet?.imageUriStr?.takeIf { it.isNotBlank() }
                ?: if (selectedPetIndex == 0 && petProfileList.isNotEmpty()) savedImageUri?.toString()?.takeIf { it.isNotBlank() } else null
        )
    }
    var isSavingPetPhoto by remember { mutableStateOf(false) }
    var petSpecies by remember(activePetKey) { mutableStateOf(currentActivePet?.species ?: savedPetSpecies) }
    var petName by remember(activePetKey) { mutableStateOf(currentActivePet?.name ?: savedPetName) }
    val canonicalOwnerRealName = savedOwnerRealName.trim().takeUnless { it.isBlank() || it == "홍길동" }
        ?: PersistentStorageManager.loadOwnerRealName(context, "").trim().takeUnless { it.isBlank() || it == "홍길동" }
        ?: ""
    var ownerRealName by remember(activePetKey, canonicalOwnerRealName) {
        mutableStateOf(
            canonicalOwnerRealName.ifBlank {
                currentActivePet?.ownerRealName?.trim()?.takeUnless { it.isBlank() || it == "홍길동" } ?: ""
            }
        )
    }
    var petType by remember(activePetKey) { mutableStateOf(currentActivePet?.type ?: savedPetType) }
    var selectedGender by remember(activePetKey) { mutableStateOf(currentActivePet?.gender ?: savedGender) }
    var isNeutered by remember(activePetKey) { mutableStateOf(currentActivePet?.neutered ?: savedIsNeutered) }
    var isRegistered by remember(activePetKey) { mutableStateOf(currentActivePet?.isRegistered ?: savedIsRegistered) }
    var petWeight by remember(activePetKey) { mutableStateOf(currentActivePet?.weight ?: savedPetWeight) }
    var petHospital by remember(activePetKey) { mutableStateOf(currentActivePet?.hospital ?: savedPetHospital) }
    var petSymptoms by remember(activePetKey) { mutableStateOf(currentActivePet?.symptoms ?: savedPetSymptoms) }
    var selectedBirthMillis by remember(activePetKey) { mutableStateOf(currentActivePet?.birthMillis ?: savedBirthMillis) }
    var genderDropdownExpanded by remember { mutableStateOf(false) }

    fun autoSaveCurrentPetIfChanged() {
        val trimmedName = petName.trim()
        if (trimmedName.isEmpty() || selectedPetIndex !in petProfileList.indices) return
        val currentPet = petProfileList[selectedPetIndex]
        val updatedPet = currentPet.copy(
            name = trimmedName,
            species = petSpecies,
            ownerRealName = ownerRealName,
            type = petType.trim(),
            gender = selectedGender,
            neutered = isNeutered,
            isRegistered = isRegistered,
            weight = petWeight.trim(),
            hospital = petHospital.trim(),
            symptoms = petSymptoms.trim(),
            birthMillis = selectedBirthMillis,
            imageUriStr = petImageUriStr
        )
        if (updatedPet == currentPet) return
        petProfileList[selectedPetIndex] = updatedPet
        PersistentStorageManager.saveMultiPetList(context, petProfileList)
        PersistentStorageManager.saveActivePetId(context, updatedPet.id)
        val savedUriObj = petImageUriStr?.let { try { it.toUri() } catch (_: Exception) { null } }
        onSavePetProfile(
            savedUriObj,
            updatedPet.species,
            updatedPet.name,
            updatedPet.ownerRealName,
            updatedPet.type,
            updatedPet.gender,
            updatedPet.neutered,
            updatedPet.isRegistered,
            updatedPet.weight,
            updatedPet.hospital,
            updatedPet.symptoms,
            updatedPet.birthMillis
        )
    }

    val latestAutoSavePet = rememberUpdatedState(::autoSaveCurrentPetIfChanged)
    DisposableEffect(Unit) {
        onDispose {
            latestAutoSavePet.value.invoke()
        }
    }

    // 클라우드 복원 또는 게스트 전환 시 반려동물 목록 및 전체 상세(중성화·동물등록 여부 포함) 자동 반영
    LaunchedEffect(cloudSyncRevision, isGuestMode) {
        val reloaded = PersistentStorageManager.loadMultiPetList(context, includeDemoFallback = isGuestMode)
        val curId = petProfileList.getOrNull(selectedPetIndex)?.id ?: PersistentStorageManager.loadActivePetId(context)
        petProfileList.clear()
        petProfileList.addAll(reloaded)
        if (petProfileList.isNotEmpty()) {
            val newIdx = petProfileList.indexOfFirst { it.id == curId }.takeIf { it >= 0 } ?: 0
            selectedPetIndex = newIdx
            val refreshed = petProfileList.getOrNull(newIdx)
            if (refreshed != null) {
                if (cloudSyncRevision > 0 || petName.isBlank()) {
                    petSpecies = refreshed.species
                    petName = refreshed.name
                    petType = refreshed.type
                    selectedGender = refreshed.gender
                    isNeutered = refreshed.neutered
                    isRegistered = refreshed.isRegistered
                    petWeight = refreshed.weight
                    petHospital = refreshed.hospital
                    petSymptoms = refreshed.symptoms
                    selectedBirthMillis = refreshed.birthMillis
                }
                if (petImageUriStr.isNullOrBlank() && !refreshed.imageUriStr.isNullOrBlank()) {
                    petImageUriStr = refreshed.imageUriStr
                }
            }
        } else {
            selectedPetIndex = 0
        }
    }

    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showHospitalPickerDialog by remember { mutableStateOf(false) }
    val remoteHospitalsVersion by com.baldong.app.data.firebase.RemoteHospitalSyncManager.hospitalsVersion.collectAsState()
    val hospitalList = remember(remoteHospitalsVersion) { PersistentStorageManager.loadHospitalList(context) }

    var showAddPetModal by remember { mutableStateOf(false) }
    var showDeletePetConfirmDialog by remember { mutableStateOf(false) }
    var newPetNameInput by remember { mutableStateOf("") }
    var newPetSpeciesInput by remember { mutableStateOf("강아지") }

    var isSaved by remember { mutableStateOf(false) }

    val petPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            isSavingPetPhoto = true
            val targetIndex = selectedPetIndex
            coroutineScope.launch {
                val persistedUriStr = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val encoded = FirebaseSyncManager.encodeImageUriToDataUrl(context, uri.toString())
                    if (!encoded.isNullOrBlank() && encoded.startsWith("data:image")) {
                        encoded
                    } else {
                        com.baldong.app.util.savePetImageToInternalStorage(context, uri)
                    }
                }
                isSavingPetPhoto = false
                if (persistedUriStr.isNullOrBlank()) {
                    Toast.makeText(context, "⚠️ 사진을 불러오지 못했습니다. 다른 사진을 선택해 주세요.", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                com.baldong.app.util.CloudBitmapCache.remove(persistedUriStr)
                petImageUriStr = persistedUriStr
                val finalUri = try { persistedUriStr.toUri() } catch (_: Exception) { null }
                val trimmedName = petName.trim().ifBlank { "우리 아이" }
                if (targetIndex in petProfileList.indices) {
                    val updated = petProfileList[targetIndex].copy(
                        imageUriStr = persistedUriStr,
                        species = petSpecies,
                        name = trimmedName,
                        ownerRealName = ownerRealName,
                        type = petType.trim(),
                        gender = selectedGender,
                        neutered = isNeutered,
                        isRegistered = isRegistered,
                        weight = petWeight.trim(),
                        hospital = petHospital.trim(),
                        symptoms = petSymptoms.trim(),
                        birthMillis = selectedBirthMillis
                    )
                    petProfileList[targetIndex] = updated
                    PersistentStorageManager.saveMultiPetList(context, petProfileList)
                    PersistentStorageManager.saveActivePetId(context, updated.id)
                } else {
                    val created = PetProfile(
                        imageUriStr = persistedUriStr,
                        species = petSpecies,
                        name = trimmedName,
                        ownerRealName = ownerRealName,
                        type = petType.trim(),
                        gender = selectedGender,
                        neutered = isNeutered,
                        isRegistered = isRegistered,
                        weight = petWeight.trim(),
                        hospital = petHospital.trim(),
                        symptoms = petSymptoms.trim(),
                        birthMillis = selectedBirthMillis
                    )
                    petProfileList.add(created)
                    selectedPetIndex = petProfileList.lastIndex
                    PersistentStorageManager.saveMultiPetList(context, petProfileList)
                    PersistentStorageManager.saveActivePetId(context, created.id)
                }
                onSavePetProfile(
                    finalUri,
                    petSpecies,
                    trimmedName,
                    ownerRealName,
                    petType.trim(),
                    selectedGender,
                    isNeutered,
                    isRegistered,
                    petWeight.trim(),
                    petHospital.trim(),
                    petSymptoms.trim(),
                    selectedBirthMillis
                )
                isSaved = true
                Toast.makeText(context, "📸 반려동물 프로필 사진이 정방향으로 저장되었습니다.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val bMillis = selectedBirthMillis
    val (birthDateText, ageText) = if (bMillis != null) {
        val dateFormat = remember { SimpleDateFormat("yyyy년 MM월 dd일", Locale.KOREA) }
        val bText = dateFormat.format(Date(bMillis))

        val birthCal = Calendar.getInstance().apply { timeInMillis = bMillis }
        val todayCal = Calendar.getInstance()
        var age = todayCal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR)
        if (todayCal.get(Calendar.DAY_OF_YEAR) < birthCal.get(Calendar.DAY_OF_YEAR)) {
            age--
        }
        val aText = if (age < 0) "0살" else "${age}살"
        Pair(bText, aText)
    } else {
        Pair("생년월일 미등록", "나이 미등록")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 0. 다중 반려동물 프로필 스위처 (다견/다묘 가정 100% 지원)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("내 반려동물 프로필 (${petProfileList.size}마리)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                            if (isGuestMode && petProfileList.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFFFEF3C7)
                                ) {
                                    Text(
                                        "체험 예시",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (petProfileList.size > 1) {
                                TextButton(
                                    onClick = { showDeletePetConfirmDialog = true },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("삭제", fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                }
                            }

                            Button(
                                onClick = { showAddPetModal = true },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D6748)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("+ 아이 추가", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (petProfileList.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFAF6F0),
                            border = BorderStroke(1.dp, Color(0xFFE5D8C5))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "우리 아이를 등록해 주세요",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    "이름·품종·체중을 한 번만 등록해 두면 병원 동행 예약과 건강 수첩에 자동으로 연동됩니다.",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF475569),
                                    lineHeight = 16.sp
                                )
                                Button(
                                    onClick = { showAddPetModal = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D6748))
                                ) {
                                    Text("+ 우리 아이 등록하기", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White)
                                }
                            }
                        }
                    } else {
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(petProfileList.size, key = { idx -> "${petProfileList[idx].id}_$idx" }) { idx ->
                            val pet = petProfileList[idx]
                            val isSelected = (selectedPetIndex == idx)
                            val chipPhotoUri = if (isSelected) petImageUriStr else pet.imageUriStr
                            val chipThumbBitmap = com.baldong.app.util.rememberCloudImageBitmap(chipPhotoUri)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (selectedPetIndex != idx) {
                                        autoSaveCurrentPetIfChanged()
                                    }
                                    selectedPetIndex = idx
                                    val targetPet = petProfileList[idx]
                                    val targetUriStr = targetPet.imageUriStr?.takeIf { it.isNotBlank() }
                                    val targetUri = targetUriStr?.let { try { it.toUri() } catch(_: Exception) { null } }
                                    petName = targetPet.name
                                    petSpecies = targetPet.species
                                    petType = targetPet.type
                                    petWeight = targetPet.weight
                                    selectedGender = targetPet.gender
                                    isNeutered = targetPet.neutered
                                    isRegistered = targetPet.isRegistered
                                    petHospital = targetPet.hospital
                                    petSymptoms = targetPet.symptoms
                                    selectedBirthMillis = targetPet.birthMillis
                                    ownerRealName = canonicalOwnerRealName.ifBlank {
                                        targetPet.ownerRealName.trim().takeUnless { it.isBlank() || it == "홍길동" } ?: ""
                                    }
                                    petImageUriStr = targetUriStr
                                    isSaved = false
                                    PersistentStorageManager.saveActivePetId(context, targetPet.id)
                                    onSavePetProfile(
                                        targetUri,
                                        targetPet.species,
                                        targetPet.name,
                                        ownerRealName,
                                        targetPet.type,
                                        targetPet.gender,
                                        targetPet.neutered,
                                        targetPet.isRegistered,
                                        targetPet.weight,
                                        targetPet.hospital,
                                        targetPet.symptoms,
                                        targetPet.birthMillis
                                    )
                                },
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (chipThumbBitmap != null) {
                                            Surface(
                                                shape = CircleShape,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isSelected) Color.White.copy(alpha = 0.9f) else Color(0xFFB08968).copy(alpha = 0.6f)
                                                ),
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Image(
                                                    bitmap = chipThumbBitmap.asImageBitmap(),
                                                    contentDescription = "${pet.name} 프로필 사진",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape)
                                                )
                                            }
                                        } else {
                                            Text(if (pet.species == "강아지") "🐶" else "🐱", fontSize = 13.sp)
                                        }
                                        Text(pet.name, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF8D6748),
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = Color(0xFFD6C7B2),
                                    selectedBorderColor = Color(0xFF8D6748)
                                )
                            )
                        }
                    }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val petPhotoBitmap = com.baldong.app.util.rememberCloudImageBitmap(petImageUriStr)
                        Surface(
                            modifier = Modifier
                                .size(64.dp)
                                .clickable(enabled = !isSavingPetPhoto) { petPhotoPickerLauncher.launch("image/*") },
                            shape = CircleShape,
                            color = Color(0xFFFEF3C7),
                            border = BorderStroke(
                                width = if (petPhotoBitmap != null) 2.dp else 1.5.dp,
                                color = if (petPhotoBitmap != null) Color(0xFF8D6748) else Color(0xFFB08968)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSavingPetPhoto) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.5.dp,
                                        color = Color(0xFF8D6748)
                                    )
                                } else if (petPhotoBitmap != null) {
                                    Image(
                                        bitmap = petPhotoBitmap.asImageBitmap(),
                                        contentDescription = "반려동물 프로필 사진",
                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Text(if (petSpecies == "고양이") "🐱" else "🐶", fontSize = 28.sp)
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("🐾 내 반려동물 상세 프로필", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            Text("진료 동행 시 의료진에게 전달되는 정보입니다.", fontSize = 11.sp, color = Color.Gray)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { petPhotoPickerLauncher.launch("image/*") },
                                    enabled = !isSavingPetPhoto,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF8D6748)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text(
                                        if (isSavingPetPhoto) "저장 중..." else if (petImageUriStr.isNullOrBlank()) "📷 프로필 사진 등록" else "📷 사진 변경",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF7C5836)
                                    )
                                }
                                if (!petImageUriStr.isNullOrBlank()) {
                                    TextButton(
                                        onClick = {
                                            petImageUriStr = null
                                            if (selectedPetIndex in petProfileList.indices) {
                                                petProfileList[selectedPetIndex] = petProfileList[selectedPetIndex].copy(imageUriStr = null)
                                                PersistentStorageManager.saveMultiPetList(context, petProfileList)
                                            }
                                            onSavePetProfile(
                                                null, petSpecies, petName.trim(), ownerRealName, petType.trim(),
                                                selectedGender, isNeutered, isRegistered, petWeight.trim(), petHospital.trim(), petSymptoms.trim(), selectedBirthMillis
                                            )
                                            Toast.makeText(context, "🗑️ 프로필 사진이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("삭제", fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    Column {
                        Text("반려동물 구분", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = (petSpecies == "강아지"),
                                onClick = {
                                    petSpecies = "강아지"
                                    if (petType == "코리안 숏헤어") petType = "말티즈"
                                },
                                label = { Text("🐶 강아지", fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF8D6748),
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = (petSpecies == "강아지"),
                                    borderColor = Color(0xFFD6C7B2),
                                    selectedBorderColor = Color(0xFF8D6748)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = (petSpecies == "고양이"),
                                onClick = {
                                    petSpecies = "고양이"
                                    if (petType == "말티즈") petType = "코리안 숏헤어"
                                },
                                label = { Text("🐱 고양이", fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF8D6748),
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = (petSpecies == "고양이"),
                                    borderColor = Color(0xFFD6C7B2),
                                    selectedBorderColor = Color(0xFF8D6748)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = petName,
                        onValueChange = { petName = it },
                        label = { Text("반려동물 이름") },
                        placeholder = { Text("예: 초코") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = petType,
                        onValueChange = { petType = it },
                        label = { Text("품종 (${petSpecies} 세부 종류)") },
                        placeholder = { Text(if (petSpecies == "강아지") "예: 말티즈, 포메라니안" else "예: 코리안 숏헤어, 페르시안") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Column {
                        Text(
                            if (petSpecies == "강아지") "성별 · 중성화 · 동물등록 여부" else "성별 및 중성화 여부",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { genderDropdownExpanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        "$selectedGender ▼",
                                        color = Color(0xFF0F172A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                }
                                DropdownMenu(
                                    expanded = genderDropdownExpanded,
                                    onDismissRequest = { genderDropdownExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("남아") },
                                        onClick = {
                                            selectedGender = "남아"
                                            genderDropdownExpanded = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("여아") },
                                        onClick = {
                                            selectedGender = "여아"
                                            genderDropdownExpanded = false
                                        }
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { isNeutered = !isNeutered }
                                    .padding(end = 4.dp)
                            ) {
                                Checkbox(
                                    checked = isNeutered,
                                    onCheckedChange = { isNeutered = it },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = Color(0xFF8D6748),
                                        checkmarkColor = Color.White
                                    )
                                )
                                Text("중성화", fontSize = 12.5.sp, maxLines = 1)
                            }

                            if (petSpecies == "강아지") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { isRegistered = !isRegistered }
                                        .padding(end = 4.dp)
                                ) {
                                    Checkbox(
                                        checked = isRegistered,
                                        onCheckedChange = { isRegistered = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = Color(0xFF8D6748),
                                            checkmarkColor = Color.White
                                        )
                                    )
                                    Text("등록여부", fontSize = 12.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("생년월일 및 나이", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("$birthDateText ($ageText)", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        OutlinedButton(
                            onClick = { showDatePickerDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFFD6C7B2))
                        ) {
                            Text("날짜 선택", fontSize = 12.sp, color = Color(0xFF7C5836), fontWeight = FontWeight.Bold)
                        }
                    }

                    if (showDatePickerDialog) {
                        val datePickerState = rememberDatePickerState(
                            initialSelectedDateMillis = selectedBirthMillis ?: System.currentTimeMillis()
                        )
                        DatePickerDialog(
                            onDismissRequest = { showDatePickerDialog = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        selectedBirthMillis = datePickerState.selectedDateMillis
                                        showDatePickerDialog = false
                                    }
                                ) {
                                    Text("확인")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDatePickerDialog = false }) {
                                    Text("취소")
                                }
                            }
                        ) {
                            DatePicker(state = datePickerState)
                        }
                    }

                    OutlinedTextField(
                        value = petWeight,
                        onValueChange = { petWeight = it },
                        label = { Text("몸무게 (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("주 이용 병원", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showHospitalPickerDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFAF6F0),
                            border = BorderStroke(
                                1.dp,
                                if (petHospital.isNotBlank()) Color(0xFF8D6748) else Color(0xFFD6C7B2)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🏥", fontSize = 16.sp)
                                    Text(
                                        text = petHospital.ifBlank { "눌러서 동물병원을 선택해 주세요" },
                                        fontSize = 14.5.sp,
                                        fontWeight = if (petHospital.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (petHospital.isNotBlank()) Color(0xFF0F172A) else Color(0xFF94A3B8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF5EFE6)
                                ) {
                                    Text(
                                        text = "병원 선택 ▾",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF7C5836),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = petSymptoms,
                        onValueChange = { petSymptoms = it },
                        label = { Text("특이사항 및 기저질환") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )

                    Button(
                        onClick = {
                            if (petName.trim().isEmpty()) {
                                Toast.makeText(context, "반려동물 이름을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isSaved = true
                            val trimmedName = petName.trim()
                            val trimmedType = petType.trim()
                            val trimmedWeight = petWeight.trim()
                            val trimmedHospital = petHospital.trim()
                            val trimmedSymptoms = petSymptoms.trim()
                            if (selectedPetIndex in petProfileList.indices) {
                                val currentPet = petProfileList[selectedPetIndex]
                                val updatedPet = currentPet.copy(
                                    name = trimmedName,
                                    species = petSpecies,
                                    ownerRealName = ownerRealName,
                                    type = trimmedType,
                                    gender = selectedGender,
                                    neutered = isNeutered,
                                    isRegistered = isRegistered,
                                    weight = trimmedWeight,
                                    hospital = trimmedHospital,
                                    symptoms = trimmedSymptoms,
                                    birthMillis = selectedBirthMillis,
                                    imageUriStr = petImageUriStr
                                )
                                petProfileList[selectedPetIndex] = updatedPet
                                PersistentStorageManager.saveMultiPetList(context, petProfileList)
                                PersistentStorageManager.saveActivePetId(context, updatedPet.id)
                            } else {
                                val createdPet = PetProfile(
                                    name = trimmedName,
                                    species = petSpecies,
                                    ownerRealName = ownerRealName,
                                    type = trimmedType,
                                    gender = selectedGender,
                                    neutered = isNeutered,
                                    isRegistered = isRegistered,
                                    weight = trimmedWeight,
                                    hospital = trimmedHospital,
                                    symptoms = trimmedSymptoms,
                                    birthMillis = selectedBirthMillis,
                                    imageUriStr = petImageUriStr
                                )
                                petProfileList.add(createdPet)
                                selectedPetIndex = petProfileList.lastIndex
                                PersistentStorageManager.saveMultiPetList(context, petProfileList)
                                PersistentStorageManager.saveActivePetId(context, createdPet.id)
                            }
                            val savedUriObj = petImageUriStr?.let { try { it.toUri() } catch (_: Exception) { null } }
                            onSavePetProfile(savedUriObj, petSpecies, trimmedName, ownerRealName, trimmedType, selectedGender, isNeutered, isRegistered, trimmedWeight, trimmedHospital, trimmedSymptoms, selectedBirthMillis)
                            Toast.makeText(context, "🐾 [$trimmedName] 프로필이 저장되었습니다.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D6748))
                    ) {
                        Text(if (isSaved) "프로필 저장 완료 ✓" else "프로필 저장하기", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showDeletePetConfirmDialog) {
        val targetName = petProfileList.getOrNull(selectedPetIndex)?.name?.ifBlank { "반려동물" } ?: "반려동물"
        AlertDialog(
            onDismissRequest = { showDeletePetConfirmDialog = false },
            title = { Text("반려동물 프로필 삭제", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Text("[$targetName] 프로필을 삭제하시겠습니까?", fontSize = 13.5.sp, color = Color(0xFF334155))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeletePetConfirmDialog = false
                        if (selectedPetIndex < petProfileList.size) {
                            val removedName = petProfileList[selectedPetIndex].name
                            petProfileList.removeAt(selectedPetIndex)
                            if (selectedPetIndex >= petProfileList.size) {
                                selectedPetIndex = (petProfileList.size - 1).coerceAtLeast(0)
                            }
                            if (petProfileList.isNotEmpty()) {
                                val nextPet = petProfileList[selectedPetIndex]
                                val nextUriStr = nextPet.imageUriStr?.takeIf { it.isNotBlank() }
                                val nextUri = nextUriStr?.let { try { it.toUri() } catch (_: Exception) { null } }
                                petName = nextPet.name
                                petSpecies = nextPet.species
                                petType = nextPet.type
                                petWeight = nextPet.weight
                                selectedGender = nextPet.gender
                                isNeutered = nextPet.neutered
                                isRegistered = nextPet.isRegistered
                                petHospital = nextPet.hospital
                                petSymptoms = nextPet.symptoms
                                selectedBirthMillis = nextPet.birthMillis
                                ownerRealName = canonicalOwnerRealName.ifBlank {
                                    nextPet.ownerRealName.trim().takeUnless { it.isBlank() || it == "홍길동" } ?: ""
                                }
                                petImageUriStr = nextUriStr
                                PersistentStorageManager.saveActivePetId(context, nextPet.id)
                                onSavePetProfile(
                                    nextUri,
                                    nextPet.species,
                                    nextPet.name,
                                    ownerRealName,
                                    nextPet.type,
                                    nextPet.gender,
                                    nextPet.neutered,
                                    nextPet.isRegistered,
                                    nextPet.weight,
                                    nextPet.hospital,
                                    nextPet.symptoms,
                                    nextPet.birthMillis
                                )
                            }
                            PersistentStorageManager.saveMultiPetList(context, petProfileList)
                            Toast.makeText(context, "🗑️ [$removedName] 프로필이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("삭제", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePetConfirmDialog = false }) {
                    Text("취소")
                }
            }
        )
    }



    if (showAddPetModal) {
        AlertDialog(
            onDismissRequest = { showAddPetModal = false },
            title = { Text("➕ 새 반려동물 프로필 추가", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = (newPetSpeciesInput == "강아지"),
                            onClick = { newPetSpeciesInput = "강아지" },
                            label = { Text("🐶 강아지", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF8D6748),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = (newPetSpeciesInput == "고양이"),
                            onClick = { newPetSpeciesInput = "고양이" },
                            label = { Text("🐱 고양이", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF8D6748),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = newPetNameInput,
                        onValueChange = { newPetNameInput = it },
                        label = { Text("반려동물 이름") },
                        placeholder = { Text("예: 해피") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPetNameInput.trim().isNotEmpty()) {
                            val newPet = PetProfile(
                                name = newPetNameInput.trim(),
                                species = newPetSpeciesInput,
                                ownerRealName = canonicalOwnerRealName.ifBlank { ownerRealName.trim().takeUnless { it == "홍길동" } ?: "" },
                                type = if (newPetSpeciesInput == "강아지") "푸들" else "코리안숏헤어",
                                gender = "남아",
                                neutered = true,
                                isRegistered = false,
                                weight = "",
                                hospital = "",
                                symptoms = "",
                                birthMillis = null,
                                imageUriStr = null
                            )
                            petProfileList.add(newPet)
                            PersistentStorageManager.saveMultiPetList(context, petProfileList)
                            PersistentStorageManager.saveActivePetId(context, newPet.id)
                            selectedPetIndex = petProfileList.size - 1
                            petName = newPet.name
                            petSpecies = newPet.species
                            petType = newPet.type
                            selectedGender = newPet.gender
                            isNeutered = newPet.neutered
                            isRegistered = newPet.isRegistered
                            petWeight = ""
                            petHospital = ""
                            petSymptoms = ""
                            selectedBirthMillis = null
                            petImageUriStr = null
                            isSaved = false
                            onSavePetProfile(
                                null,
                                newPet.species,
                                newPet.name,
                                newPet.ownerRealName,
                                newPet.type,
                                newPet.gender,
                                newPet.neutered,
                                newPet.isRegistered,
                                "",
                                "",
                                "",
                                null
                            )
                            Toast.makeText(context, "🎉 [${newPet.name}] 아이 프로필이 추가되었습니다!", Toast.LENGTH_SHORT).show()
                            newPetNameInput = ""
                            showAddPetModal = false
                        } else {
                            Toast.makeText(context, "아이 이름을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D6748))
                ) {
                    Text("추가 저장", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPetModal = false }) { Text("취소") }
            }
        )
    }

    if (showHospitalPickerDialog) {
        BusanHospitalPickerDialog(
            hospitals = hospitalList,
            selectedHospitalName = petHospital,
            initialTypeFilter = "전체",
            accentColor = Color(0xFF0284C7),
            onSelect = { picked ->
                petHospital = picked.name
                isSaved = false
                showHospitalPickerDialog = false
            },
            onDismiss = { showHospitalPickerDialog = false }
        )
    }
}

@Composable
fun BusanHospitalPickerDialog(
    hospitals: List<HospitalInfo>,
    selectedHospitalName: String,
    initialTypeFilter: String = "전체",
    accentColor: Color = Color(0xFF0284C7),
    primaryHospitalName: String = "",
    onSelect: (HospitalInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedMainCity by remember(initialTypeFilter) { mutableStateOf(initialTypeFilter.ifBlank { "전체" }) }
    var selectedSubDistrict by remember { mutableStateOf("전체") }
    var searchQuery by remember { mutableStateOf("") }
    var tempSelectedHospital by remember(selectedHospitalName, hospitals) {
        mutableStateOf(hospitals.firstOrNull { it.name == selectedHospitalName })
    }

    val busanDistricts = listOf("전체", "해운대구", "기장군", "금정구", "동래구", "수영구", "남구", "북구", "부산진구", "사상구", "사하구", "연제구", "강서구", "동구", "서구", "영도구")
    val yangsanDistricts = listOf("전체", "덕계/서창/평산", "물금읍", "증산/범어", "사송/동면", "석계/상북", "중부/남양산")

    val filteredHospitals = hospitals.filter { item ->
        val addr = item.address + " " + item.region
        val is24h = item.type.contains("24시") || item.type.contains("23시") || item.businessHours.contains("24시간")

        val mainMatch = when (selectedMainCity) {
            "부산광역시" -> addr.contains("부산")
            "양산시" -> addr.contains("양산") || addr.contains("경남")
            "24시 응급" -> is24h
            else -> true
        }

        val subMatch = if (selectedMainCity == "부산광역시" && selectedSubDistrict != "전체") {
            when (selectedSubDistrict) {
                "해운대구" -> addr.contains("해운대") || addr.contains("우동") || addr.contains("중동") || addr.contains("좌동") || addr.contains("송정") || addr.contains("재송") || addr.contains("반여") || addr.contains("반송")
                "기장군" -> addr.contains("기장") || addr.contains("정관") || addr.contains("일광") || addr.contains("장안") || addr.contains("좌천") || addr.contains("대라") || addr.contains("동부")
                "금정구" -> addr.contains("금정") || addr.contains("장전") || addr.contains("부곡") || addr.contains("구서") || addr.contains("남산") || addr.contains("서동")
                "동래구" -> addr.contains("동래") || addr.contains("명륜") || addr.contains("온천") || addr.contains("안락") || addr.contains("사직") || addr.contains("수안")
                "수영구" -> addr.contains("수영") || addr.contains("민락") || addr.contains("광안") || addr.contains("남천") || addr.contains("망미")
                "남구" -> addr.contains("남구") || addr.contains("대연") || addr.contains("용호") || addr.contains("문현") || addr.contains("용당")
                "북구" -> addr.contains("북구") || addr.contains("덕천") || addr.contains("화명") || addr.contains("만덕") || addr.contains("구포")
                "부산진구" -> addr.contains("부산진") || addr.contains("서면") || addr.contains("양정") || addr.contains("전포") || addr.contains("가야") || addr.contains("당감") || addr.contains("부전") || addr.contains("연지") || addr.contains("초읍")
                "사상구" -> addr.contains("사상") || addr.contains("괘법") || addr.contains("감전") || addr.contains("엄궁") || addr.contains("주례")
                "사하구" -> addr.contains("사하") || addr.contains("하단") || addr.contains("괴정") || addr.contains("다대") || addr.contains("신평") || addr.contains("장림")
                "연제구" -> addr.contains("연제") || addr.contains("연산") || addr.contains("거제")
                "강서구" -> addr.contains("강서") || addr.contains("명지") || addr.contains("지사") || addr.contains("녹산") || addr.contains("대저")
                "동구" -> addr.contains("부산 동구") || addr.contains("초량") || addr.contains("범일") || addr.contains("수정동")
                "서구" -> addr.contains("부산 서구") || addr.contains("토성동") || addr.contains("암남동") || addr.contains("송도") || addr.contains("대신동")
                "영도구" -> addr.contains("영도") || addr.contains("영선동") || addr.contains("청학동")
                else -> addr.contains(selectedSubDistrict)
            }
        } else if (selectedMainCity == "양산시" && selectedSubDistrict != "전체") {
            when (selectedSubDistrict) {
                "덕계/서창/평산" -> addr.contains("덕계") || addr.contains("서창") || addr.contains("삼호") || addr.contains("평산") || addr.contains("소주") || addr.contains("명동") || addr.contains("주진")
                "물금읍" -> addr.contains("물금") || addr.contains("가촌")
                "증산/범어" -> addr.contains("증산") || addr.contains("범어")
                "사송/동면" -> addr.contains("사송") || addr.contains("동면") || addr.contains("석산") || addr.contains("내송")
                "석계/상북" -> addr.contains("석계") || addr.contains("상북") || addr.contains("하북")
                "중부/남양산" -> addr.contains("중부") || addr.contains("남부") || addr.contains("북부") || addr.contains("남양산") || addr.contains("다방") || addr.contains("신기")
                else -> true
            }
        } else {
            true
        }

        val query = searchQuery.trim()
        val queryMatch = query.isEmpty() ||
            item.name.contains(query, ignoreCase = true) ||
            addr.contains(query, ignoreCase = true) ||
            item.type.contains(query, ignoreCase = true)

        mainMatch && subMatch && queryMatch
    }

    var currentLat by remember { mutableDoubleStateOf(35.0830) }
    var currentLng by remember { mutableDoubleStateOf(128.8950) }

    LaunchedEffect(Unit) {
        try {
            val locationManager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? android.location.LocationManager
            val lastLoc = try {
                locationManager?.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                    ?: locationManager?.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
            } catch (_: SecurityException) { null }
            if (lastLoc != null && lastLoc.latitude > 1.0 && lastLoc.longitude > 1.0) {
                currentLat = lastLoc.latitude
                currentLng = lastLoc.longitude
            }
        } catch (_: Exception) {}
    }

    val cleanPrimaryName = primaryHospitalName.trim()
    val sortedFilteredHospitals = filteredHospitals.sortedWith(
        compareBy<HospitalInfo> { item ->
            val isPrimary = cleanPrimaryName.isNotEmpty() &&
                (item.name.equals(cleanPrimaryName, ignoreCase = true) ||
                    item.name.contains(cleanPrimaryName, ignoreCase = true) ||
                    cleanPrimaryName.contains(item.name, ignoreCase = true))
            if (isPrimary) 0 else 1
        }.thenBy { item ->
            val (hLat, hLng) = PersistentStorageManager.getHospitalLatLng(item.name, item.address)
            PersistentStorageManager.calculateDistanceInKm(currentLat, currentLng, hLat, hLng)
        }
    )

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("🏥 동물병원 선택", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                Text(
                    if (selectedMainCity == "전체") "📍 로그인 계정 GPS 기준 가까운 병원 순 정렬 (${sortedFilteredHospitals.size}곳)"
                    else "지역 선택 후 방문하실 병원을 체크해 주세요.", 
                    fontSize = 11.5.sp, color = accentColor, fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(540.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("🔍 병원명·지역 검색 (예: 온누리, 명지, 해운대)", fontSize = 12.5.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            TextButton(onClick = { searchQuery = "" }) {
                                Text("지우기", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                )

                // 1단계: 주요 지역 및 24시 구분 (Main City / 24H)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("📍 지역 선택 (부산 / 양산 / 24시 응급)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = (selectedMainCity == "전체"),
                            onClick = {
                                selectedMainCity = "전체"
                                selectedSubDistrict = "전체"
                            },
                            label = { Text("📍 전체 (가까운순)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1.1f)
                        )
                        FilterChip(
                            selected = (selectedMainCity == "부산광역시"),
                            onClick = {
                                selectedMainCity = "부산광역시"
                                selectedSubDistrict = "전체"
                            },
                            label = { Text("🌊 부산", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(0.9f)
                        )
                        FilterChip(
                            selected = (selectedMainCity == "양산시"),
                            onClick = {
                                selectedMainCity = "양산시"
                                selectedSubDistrict = "전체"
                            },
                            label = { Text("⛰️ 양산", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(0.9f)
                        )
                        FilterChip(
                            selected = (selectedMainCity == "24시 응급"),
                            onClick = {
                                selectedMainCity = "24시 응급"
                                selectedSubDistrict = "전체"
                            },
                            label = { Text("🚨 24시", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFDC2626),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }

                // 2단계: 부산 9개 구 / 양산 읍·동 선택 (Sub-District Filter)
                if (selectedMainCity == "부산광역시") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🏙️ 부산광역시 상세 구 선택", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accentColor)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(busanDistricts.size) { index ->
                                val dist = busanDistricts[index]
                                FilterChip(
                                    selected = (selectedSubDistrict == dist),
                                    onClick = { selectedSubDistrict = dist },
                                    label = { Text(if (dist == "전체") "부산 전체" else dist, fontSize = 11.sp, fontWeight = if (selectedSubDistrict == dist) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                } else if (selectedMainCity == "양산시") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🏡 양산시 세부 읍·동 선택", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accentColor)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(yangsanDistricts.size) { index ->
                                val dist = yangsanDistricts[index]
                                FilterChip(
                                    selected = (selectedSubDistrict == dist),
                                    onClick = { selectedSubDistrict = dist },
                                    label = { Text(if (dist == "전체") "양산 전체" else dist, fontSize = 11.sp, fontWeight = if (selectedSubDistrict == dist) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 3. 체크 선택 가능한 동물병원 리스트 (GPS 거리순 정렬)
                if (sortedFilteredHospitals.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("해당 지역/조건에 등록된 동물병원이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sortedFilteredHospitals.size) { index ->
                            val item = sortedFilteredHospitals[index]
                            val (hLat, hLng) = PersistentStorageManager.getHospitalLatLng(item.name, item.address)
                            val distKm = PersistentStorageManager.calculateDistanceInKm(currentLat, currentLng, hLat, hLng)
                            val distStr = PersistentStorageManager.formatDistanceText(distKm)
                            val isChecked = (tempSelectedHospital?.name == item.name)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .clickable { tempSelectedHospital = item },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isChecked) accentColor.copy(alpha = 0.12f) else Color(0xFFF8FAFC),
                                border = BorderStroke(if (isChecked) 2.dp else 1.dp, if (isChecked) accentColor else Color(0xFFE2E8F0))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RadioButton(
                                            selected = isChecked,
                                            onClick = { tempSelectedHospital = item },
                                            colors = RadioButtonDefaults.colors(selectedColor = accentColor)
                                        )
                                        Column {
                                            val isPrimaryItem = cleanPrimaryName.isNotEmpty() &&
                                                (item.name.equals(cleanPrimaryName, ignoreCase = true) ||
                                                    item.name.contains(cleanPrimaryName, ignoreCase = true) ||
                                                    cleanPrimaryName.contains(item.name, ignoreCase = true))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = Color(0xFF0F172A)
                                                )
                                                if (isPrimaryItem) {
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = Color(0xFFFEF3C7),
                                                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                                                    ) {
                                                        Text(
                                                            text = "⭐ 주 이용 병원",
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = Color(0xFFB45309),
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = when {
                                                        item.type.contains("24시") -> Color(0xFFFFE4E6)
                                                        item.type.contains("메디컬") -> Color(0xFFEDE9FE)
                                                        else -> Color(0xFFDCFCE7)
                                                    }
                                                ) {
                                                    Text(
                                                        text = item.type,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = when {
                                                            item.type.contains("24시") -> Color(0xFFE11D48)
                                                            item.type.contains("메디컬") -> Color(0xFF6D28D9)
                                                            else -> Color(0xFF059669)
                                                        },
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                                if (distStr.isNotEmpty()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = Color(0xFFE0F2FE)
                                                    ) {
                                                        Text(
                                                            text = "📍 $distStr",
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF0284C7),
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "📍 ${item.address} (${item.phone})",
                                                fontSize = 11.sp,
                                                color = Color(0xFF475569),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // 🗺️ 5번 업데이트: 24시 응급 동물병원 네비게이션 지도 길안내 버튼
                                    IconButton(
                                        onClick = {
                                            com.baldong.app.util.ReportShareHelper.launchHospitalNavigation(context, item.name, item.address)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF0284C7).copy(alpha = 0.15f)
                                        ) {
                                            Text("🗺️", fontSize = 16.sp, modifier = Modifier.padding(4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    tempSelectedHospital?.let { onSelect(it) }
                    onDismiss()
                },
                enabled = tempSelectedHospital != null,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text(
                    if (tempSelectedHospital != null) "✅ 선택 완료" else "병원을 체크해 주세요",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}
