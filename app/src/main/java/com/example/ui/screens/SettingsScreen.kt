package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.debugtools.OcrBoxDumpSection
import com.example.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.viewmodel.ReadingViewModel

/**
 * 처리방침 공개 URL(INTERNAL-TEST-2026-11 U4). `gh-pages` 가지의 docs/privacy/privacy-policy.html 사본이다(게시 2026-11-25).
 * 비어 있으면 화면에 URL 줄을 띄우지 않는다(가짜 주소를 보여 주지 않는다).
 */
internal const val PRIVACY_POLICY_URL = "https://coldstoneheo-rgb.github.io/reading-diary/privacy-policy.html"

/** 앱 안 이용약관 요약. 사실 서술만 둔다(발견 D8). */
internal const val TERMS_SUMMARY =
    "제1조 [목적]\n이 약관은 '문장서랍' 앱의 이용 조건을 정합니다. 앱은 계정과 서버 없이 이 기기 안에 독서 기록을 저장합니다.\n\n" +
        "제2조 [기록의 관리]\n기록은 이 기기에 저장되며, 앱을 삭제하거나 앱 데이터를 지우면 함께 삭제됩니다(안드로이드 자동 백업이 켜져 있으면 본인 Google 계정 백업에 사본이 남을 수 있습니다). 앱은 광고·분석·추적 SDK를 쓰지 않으며 기록을 판매하지 않습니다. 다만 앱이 쓰는 Google 구성요소(ML Kit, Play 서비스 코드 스캐너)는 Google 정책에 따라 진단·사용 통계를 처리할 수 있습니다.\n\n" +
        "제3조 [외부 전송]\n책을 검색하면 검색어가 도서 검색 서비스로 전송되고, 쪽수 정보가 없는 책을 고르면 그 책의 ISBN이 Google Books로 전송됩니다. 사용자가 설정에서 본인의 Google Gemini API 키를 등록하고 사진 전송에 명시적으로 동의한 경우에 한해, '정밀 분석'을 실행할 때마다 사용자가 선택한 페이지 사진이 Google Gemini로 전송됩니다. 설정의 '백업 파일 만들기'를 직접 실행하면 기록과 사진이 zip 파일 하나로 사용자가 고른 저장 위치에 저장됩니다. 그 외의 경우 사진은 기기 밖으로 나가지 않습니다."

/** 개인정보처리방침 요약 5줄(docs/privacy/privacy-policy.html 1~5항 기준). */
internal val PRIVACY_SUMMARY_LINES = listOf(
    "1. 책·책장·독서 일기·기록에 남긴 사진·설정은 이 기기에 저장됩니다. 개발자는 기록을 받아 보관하는 서버를 운영하지 않습니다.",
    "2. 책 페이지 글자 인식은 기기 안에서 실행되며, 사진은 기기 밖으로 전송되지 않습니다(4·5번 예외).",
    "3. 책을 검색하면 입력한 검색어가 카카오 책 검색으로 전송됩니다(키가 없거나, 카카오에서 찾지 못하거나 오류가 나면 Google Books로 전송). 쪽수 정보가 없는 책을 고르면 그 책의 ISBN이 Google Books로 전송됩니다. 책 표지를 화면에 표시할 때는 표지 이미지 서버에 요청이 갑니다.",
    "4. 안드로이드 자동 백업이 켜져 있으면 책·일기·일반 설정이 본인 Google 계정 백업에 포함될 수 있습니다(API 키와 기록에 남긴 사진은 제외). 설정의 «백업 파일 만들기»를 직접 실행하면 기록과 사진이 zip 파일 하나로 내가 고른 위치에 저장됩니다(API 키·설정 제외). «글로 공유하기»를 누르면 문장과 책 정보가 내가 고른 앱으로 갑니다.",
    "5. 정밀 분석은 본인 Gemini 키 등록, 사진 전송 동의, 사진마다 확인을 모두 거친 경우에만 선택한 페이지 사진을 Google Gemini로 전송합니다."
)

internal fun privacySummaryText(url: String = PRIVACY_POLICY_URL): String {
    val body = PRIVACY_SUMMARY_LINES.joinToString("\n")
    return if (url.isBlank()) body else "$body\n\n전문: $url"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: ReadingViewModel) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Observe persistent general configurations
    val diarySortNewestFirst by viewModel.diarySortNewestFirst.collectAsState()
    val diaryFontSize by viewModel.diaryFontSize.collectAsState()
    val geminiKeyRegistered by viewModel.geminiKeyRegistered.collectAsState()
    val geminiPhotoConsent by viewModel.geminiPhotoConsent.collectAsState()
    var geminiKeyInput by remember { mutableStateOf("") }

    // Dynamic state for general toggle choices
    var showChangelog by remember { mutableStateOf(false) }
    var showTerms by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var confirmDeleteSamples by remember { mutableStateOf(false) }

    val backupState by viewModel.backupState.collectAsState()
    /** 고른 백업 파일. 확인 다이얼로그에서 «복원하기»를 누르기 전에는 아무것도 바꾸지 않는다. */
    var pendingRestoreUri by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
    val backupFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) viewModel.createBackup(
            // "wt"를 모르는 프로바이더가 있다 → 막 만든 빈 문서이므로 "w"로 다시 연다.
            openOutput = {
                runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                    ?: context.contentResolver.openOutputStream(uri, "w")
            },
            discard = { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
        )
    }
    val restoreFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestoreUri = uri
    }
    pendingRestoreUri?.let { uri ->
        RestoreConfirmDialog(
            onConfirm = {
                pendingRestoreUri = null
                viewModel.restoreBackup { context.contentResolver.openInputStream(uri) }
            },
            onDismiss = { pendingRestoreUri = null }
        )
    }
    BackupProgressDialog(state = backupState)
    BackupResultDialog(state = backupState, onDismiss = { viewModel.dismissBackupResult() })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("설정 및 서비스 정보", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.navigateBack() },
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "뒤로 가기")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            
            // SECTION 1: GENERAL SYSTEM SETTINGS (일반 설정)
            Text(
                "🎨 일반 설정",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Item 1: Diaries sorting preferences order toggles
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "다이어리 글 정렬 순서",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "책 상세보기에서 작성된 다이어리의 타임라인 정렬 방향을 선택합니다.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    lineHeight = 14.sp
                                )
                            }
                        }

                        // Custom selector buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.setDiarySortNewestFirst(false) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sort_asc_button"),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (!diarySortNewestFirst) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                    contentColor = if (!diarySortNewestFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                ),
                                border = BorderStroke(
                                    width = if (!diarySortNewestFirst) 1.5.dp else 1.dp,
                                    color = if (!diarySortNewestFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                )
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("오름차순 (먼저 쓴 글 우선)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }

                            OutlinedButton(
                                onClick = { viewModel.setDiarySortNewestFirst(true) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sort_desc_button"),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (diarySortNewestFirst) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                    contentColor = if (diarySortNewestFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                ),
                                border = BorderStroke(
                                    width = if (diarySortNewestFirst) 1.5.dp else 1.dp,
                                    color = if (diarySortNewestFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                )
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("내림차순 (최근 쓴 글 우선)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }

                    Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                    // Item 2: Records font size slider with preview box
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column {
                            Text(
                                text = "기록 텍스트 폰트 크기 변경",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "다이어리 발췌 원본 및 개인 성찰 기록 텍스트의 가시성 폰트 크기를 조절합니다.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text("A-", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                            Slider(
                                value = diaryFontSize,
                                onValueChange = { viewModel.setDiaryFontSize(it) },
                                valueRange = 12f..24f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("font_size_slider")
                            )
                            Text("A+", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        }

                        // Realtime interactive typography preview block
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "실시간 글자 크기 미리보기",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "책 속에서 발견한 좋은 문장은 나를 일깨운다.",
                                    fontSize = diaryFontSize.sp,
                                    lineHeight = (diaryFontSize * 1.4f).sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // SECTION 1.5: STUDY THEME SELECTION (서재 테마 인테리어)
            Text(
                "🎨 서재 테마 인테리어",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )

            val currentThemeId by viewModel.currentThemeId.collectAsState()

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "서재의 전반적인 감성을 대변할 스타일 테마 세트를 지정할 수 있습니다. 선택한 테마셋에 따라 강조색, 카드 배경, 서체 하이라이트 인상이 조화롭게 구성됩니다. 향후 다양한 추가 인테리어 테마 시리즈가 확장 탑재될 예정입니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 15.sp
                    )

                    val themeList = listOf(
                        Triple(1, "올리브그린", Color(0xFF3E5C4E)),
                        Triple(2, "미드나잇블루", Color(0xFF5AB9FF)),
                        Triple(3, "스위스레드", Color(0xFFE53935)),
                        Triple(4, "라벤더퍼플", Color(0xFF8E24AA)),
                        Triple(5, "샴페인골드", Color(0xFFE5C158)),
                        Triple(6, "사쿠라핑크", Color(0xFFD81B60)),
                        Triple(7, "모던그레이", Color(0xFF455A64)),
                        Triple(8, "포레스트그린", Color(0xFF2E7D32)),
                        Triple(9, "심플블랙", Color(0xFF121212))
                    )

                    val chunks = remember { themeList.chunked(3) }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        chunks.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { (id, name, color) ->
                                    val isSelected = currentThemeId == id
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                        ),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                viewModel.selectTheme(id)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .background(color, androidx.compose.foundation.shape.CircleShape)
                                                    .border(
                                                        width = 1.dp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
                                                        shape = androidx.compose.foundation.shape.CircleShape
                                                    )
                                            )
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                ),
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (rowItems.size < 3) {
                                    repeat(3 - rowItems.size) {
                                        Box(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // SECTION 1.5: AI 정밀 분석 (선택) — 사용자 본인 Gemini 키 + 사진 전송 동의 (ADR-001 D, ADR-002 Q3)
            Text(
                "🔍 AI 정밀 분석 (선택)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "기본 글자 인식은 기기 안에서만 처리되고 사진은 밖으로 나가지 않습니다. 본인의 Google Gemini API 키를 등록하면 " +
                            "선택한 페이지 사진을 Google Gemini로 보내 더 정밀하게 분석하는 '정밀 분석' 버튼이 생깁니다. 요금은 키 소유자에게 청구됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 15.sp
                    )

                    if (geminiKeyRegistered) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "키 등록됨 (기기 암호화 저장소)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            TextButton(
                                onClick = {
                                    viewModel.clearGeminiApiKey { cleared ->
                                        Toast.makeText(
                                            context,
                                            if (cleared) "Gemini 키를 삭제했습니다." else "삭제하지 못했습니다. 잠시 후 다시 시도해 주세요.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.testTag("gemini_key_clear_button")
                            ) { Text("삭제") }
                        }
                    } else {
                        OutlinedTextField(
                            value = geminiKeyInput,
                            onValueChange = { geminiKeyInput = it },
                            label = { Text("Gemini API 키") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_key_input")
                        )
                        Button(
                            onClick = {
                                viewModel.saveGeminiApiKey(geminiKeyInput) { saved ->
                                    if (saved) {
                                        geminiKeyInput = ""
                                        Toast.makeText(context, "키를 기기 암호화 저장소에 저장했습니다.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "저장하지 못했습니다. 키에 허용되지 않는 문자가 있거나 이 기기의 암호화 저장소를 열 수 없습니다.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            enabled = geminiKeyInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_key_save_button"),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("키 저장", fontWeight = FontWeight.Bold) }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = geminiPhotoConsent,
                            onCheckedChange = { viewModel.setGeminiPhotoConsent(it) },
                            enabled = geminiKeyRegistered,
                            // 옆 글은 따로 있는 Text라 체크박스 자체엔 이름이 없었다 — 낭독 이름을 붙인다.
                            modifier = Modifier.testTag("gemini_consent_checkbox")
                                .semantics { contentDescription = "정밀 분석 사진 전송 동의" }
                        )
                        Text(
                            text = "정밀 분석을 실행할 때마다 선택한 페이지 사진이 Google Gemini로 전송되는 것에 동의합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "이 키는 백업·기기 이전에 포함되지 않습니다. 새 기기에서는 다시 입력해 주세요.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }

            // SECTION 2: DATA STORAGE — 사실 그대로. 가짜 "클라우드 백업·복원" 버튼은 ADR-003 Q7로 제거됐다.
            Text(
                "💾 데이터 저장 위치",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("data_storage_card"),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "기록은 이 기기에 저장됩니다. 안드로이드 자동 백업이 켜져 있으면 책·일기·일반 설정은 구글 계정 백업에 포함되고, Gemini 키는 포함되지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        lineHeight = 16.sp
                    )
                    Text(
                        text = "기록에 남긴 사진은 앱 내부 저장소에 보관되고 자동 백업에서 제외되며, 기록·책을 지우면 함께 지워집니다. 자동으로는 기기 밖으로 나가지 않습니다(직접 실행한 정밀 분석·백업 파일 만들기 제외).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        lineHeight = 16.sp
                    )

                    // 백업 파일(명세 §3.6): 사용자가 고른 위치에 zip 1개 · 복원은 교체. 자동 실행 0.
                    BackupSection(
                        state = backupState,
                        onCreate = { backupFileLauncher.launch(BackupFileNames.suggested(System.currentTimeMillis())) },
                        onRestore = { restoreFileLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
                    )

                    // 예시 2권(ADR-003-1): 신규 설치는 빈 서재. 원할 때만 넣고, «예시» 배지가 붙으며 통계에서 빠진다.
                    Text(
                        text = "처음이라면 예시 책 2권(김소월·윤동주, 저작권이 끝난 작품)으로 기억 서랍의 연결을 미리 볼 수 있어요. 예시는 통계 화면 집계에 넣지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        lineHeight = 16.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.insertSampleBooks { added ->
                                    Toast.makeText(
                                        context,
                                        if (added > 0) "예시 책 ${added}권을 넣었어요." else "예시 책이 이미 있어요.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("settings_insert_samples")
                        ) { Text("예시 2권 넣기") }
                        OutlinedButton(
                            onClick = { confirmDeleteSamples = true },
                            modifier = Modifier.weight(1f).testTag("settings_delete_samples")
                        ) { Text("예시 지우기") }
                    }
                    if (confirmDeleteSamples) {
                        AlertDialog(
                            onDismissRequest = { confirmDeleteSamples = false },
                            title = { Text("예시 책을 지울까요?") },
                            text = { Text("예시 책과 함께 넣은 기록이 지워집니다. 예시 책에 직접 쓴 기록이 있으면 그 책은 지우지 않고 내 책으로 남깁니다.") },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        confirmDeleteSamples = false
                                        viewModel.deleteSampleBooks { removed, kept ->
                                            val msg = when {
                                                removed == 0 && kept == 0 -> "지울 예시 책이 없어요."
                                                kept == 0 -> "예시 책 ${removed}권을 지웠어요."
                                                else -> "예시 책 ${removed}권을 지우고, 기록을 쓴 ${kept}권은 내 책으로 남겼어요."
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("settings_delete_samples_confirm")
                                ) { Text("지우기") }
                            },
                            dismissButton = { TextButton(onClick = { confirmDeleteSamples = false }) { Text("취소") } }
                        )
                    }
                }
            }

            // SECTION 3: APP SERVICE INFO (서비스 정보)
            Text(
                "ℹ️ 서비스 정보 관리",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    
                    // App Version Identification
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                            Text("앱 버전", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                    // Expandable item 1: Update logs
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showChangelog = !showChangelog }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(imageVector = Icons.Default.HistoryToggleOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("변경 이력", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Icon(
                                imageVector = if (showChangelog) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null
                            )
                        }

                        AnimatedVisibility(visible = showChangelog) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    // 실제 머지 이력만 적는다(ADR-003 Q8). 버전 번호는 릴리스 때 오너가 정한 값(app/build.gradle.kts)을 따른다.
                                    // 5번째 빌드(1.4)
                                    Text("• 옮겨 적은 문장·내 메모·첫 화면 위 앱 이름을 손글씨 글꼴(교보 손글씨 2020 박도연)로 보여 줌", style = MaterialTheme.typography.bodySmall)
                                    Text("• 앱 아이콘을 새 그림(꺾쇠 안 «문장서랍»)으로 바꿈", style = MaterialTheme.typography.bodySmall)
                                    Text("• 글자를 읽는 중에 사진을 바꾸거나 지우면 앞 사진의 글이 편집창에 들어오던 문제 수정", style = MaterialTheme.typography.bodySmall)
                                    // 4번째 빌드(1.3)
                                    Text("• 새 버전이 나오면 앱 위쪽 띠로 알리고, 받는 동안 진행률을, 다 받으면 \"다시 시작\"을 보여 줌", style = MaterialTheme.typography.bodySmall)
                                    Text("• 정밀 분석 결과를 기록 화면의 카드에 남겨 둠(창을 닫아도 사라지지 않음)", style = MaterialTheme.typography.bodySmall)
                                    // 3번째 빌드(1.2)
                                    Text("• 줄 끝에서 둘로 갈라지던 밑줄 낱말을 붙여서 담음(그 자리를 누르면 띄움)", style = MaterialTheme.typography.bodySmall)
                                    Text("• 휜 쪽을 찍을 때 밑줄 없는 낱말이 함께 골라지던 일을 줄임", style = MaterialTheme.typography.bodySmall)
                                    Text("• 서재 위 필터 버튼 줄의 양옆 여백을 똑같이 맞춤", style = MaterialTheme.typography.bodySmall)
                                    // 2번째 빌드(1.1)
                                    Text("• 사진에서 글자를 읽으면 밑줄 친 어절만 먼저 담김(전체 글은 «원문 전체»)", style = MaterialTheme.typography.bodySmall)
                                    Text("• 새 책은 «읽기 시작»을 누른 날짜·시각부터 진척도와 기록이 열림", style = MaterialTheme.typography.bodySmall)
                                    Text("• «읽기 시작» 전인 책은 서재에서 «읽을 책»으로 표시", style = MaterialTheme.typography.bodySmall)
                                    Text("• 기록하기·자르기·책 상세 화면을 더 촘촘하게 정리", style = MaterialTheme.typography.bodySmall)
                                    Text("• 휜 쪽에서 밑줄 친 줄을 놓치는 일을 줄임", style = MaterialTheme.typography.bodySmall)
                                    Text("• 화면 낭독기가 «기록하기»·사진 전송 동의·독서 잔디를 읽음", style = MaterialTheme.typography.bodySmall)
                                    Text("• 독서 잔디에서 오늘 칸이 빠지던 문제 수정", style = MaterialTheme.typography.bodySmall)
                                    Text("• 상태 표시줄·내비게이션 바 아이콘이 시스템 모드가 아니라 앱 테마를 따름", style = MaterialTheme.typography.bodySmall)
                                    Text("• 고른 테마가 앱을 완전히 껐다 켜도 남음", style = MaterialTheme.typography.bodySmall)
                                    // 첫 빌드
                                    Text("• 기억 서랍을 정직한 이름과 동작으로 정리 — 검색 결과에 일치 근거 표시", style = MaterialTheme.typography.bodySmall)
                                    Text("• 실제 동작이 없던 클라우드 백업·복원 버튼 제거, 데이터 저장 위치를 사실대로 안내", style = MaterialTheme.typography.bodySmall)
                                    Text("• 본인 Gemini 키로 쓰는 선택형 '정밀 분석' 추가(사진 전송 동의 필요)", style = MaterialTheme.typography.bodySmall)
                                    Text("• API 키를 클라우드 백업·기기 이전에서 제외", style = MaterialTheme.typography.bodySmall)
                                    Text("• 책 페이지 사진에서 자른 영역의 글자를 기기 안에서 인식(한국어)", style = MaterialTheme.typography.bodySmall)
                                    Text("• 도서 검색을 카카오·Google로 교체(네이버 책 검색 API 종료)", style = MaterialTheme.typography.bodySmall)
                                    Text("• 책장 만들기와 도서 검색", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    // Expandable item 2: Terms of service
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTerms = !showTerms }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(imageVector = Icons.Default.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                Text("서비스 이용약관", style = MaterialTheme.typography.bodyMedium)
                            }
                            Icon(
                                imageVector = if (showTerms) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null
                            )
                        }

                        AnimatedVisibility(visible = showTerms) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = TERMS_SUMMARY,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    // Expandable item 3: Privacy policy
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPrivacyPolicy = !showPrivacyPolicy }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(imageVector = Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                Text("개인정보 처리 및 정책 방침", style = MaterialTheme.typography.bodyMedium)
                            }
                            Icon(
                                imageVector = if (showPrivacyPolicy) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null
                            )
                        }

                        AnimatedVisibility(visible = showPrivacyPolicy) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                PrivacyPolicyBody()
                            }
                        }
                    }
                }
            }

            // 디버그 빌드만: ML Kit 상자 덤프 공유 카드(릴리스 = 빈 스텁)
            OcrBoxDumpSection()
        }
    }
}

/** 처리방침 요약 + 전문 링크(Play: 앱 안에서도 처리방침으로 «링크»되어야 한다). 주소가 비면 링크를 그리지 않는다. */
@Composable
internal fun PrivacyPolicyBody(url: String = PRIVACY_POLICY_URL) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Column(modifier = Modifier.padding(10.dp)) {
        Text(
            text = privacySummaryText(url),
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 16.sp
        )
        if (url.isNotBlank()) {
            TextButton(
                // 브라우저가 없는 기기에서 죽지 않게 한다. 주소는 위 글에 보인다.
                onClick = { runCatching { uriHandler.openUri(url) } },
                modifier = Modifier.testTag("privacy_policy_link")
            ) { Text("개인정보처리방침 전문 열기") }
        }
    }
}
