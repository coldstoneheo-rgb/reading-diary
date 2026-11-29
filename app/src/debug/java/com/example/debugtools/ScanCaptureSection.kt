package com.example.debugtools

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 4번째 빌드 ② 측정 전용(디버그 빌드에만 · 설계 docs/design/FOURTH-BUILD-2026-11.md): Play 서비스 문서 스캐너로 책 한 쪽을 찍어
 * 기기 «다운로드/문장서랍-스캔» 폴더에 JPEG로 둔다. 앱 기록 · 글자 인식에는 넣지 않는다(재는 것은 레포 밖에서).
 * 기본 = 지우기 없는 BASE(테두리 · 원근만). 견주려고 BASE_WITH_FILTER · FULL(얼룩 · 손가락 지우기)도 고를 수 있다.
 * 스캐너는 기기 안에서 돈다(공식 문서 «operates on-device»). 파일 이름 = 모드 + 찍은 시각(글 0).
 */
@Composable
fun ScanCaptureSection() {
    val context = LocalContext.current
    var saved by remember { mutableIntStateOf(0) }
    // 스캐너 화면이 떠 있는 동안 앱 프로세스가 정리돼도 고른 모드가 파일 이름에 맞게 남도록 rememberSaveable
    var mode by rememberSaveable { mutableIntStateOf(GmsDocumentScannerOptions.SCANNER_MODE_BASE) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pages?.firstOrNull()?.imageUri
        if (uri == null) {
            Toast.makeText(context, "스캔 결과가 없어요", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(context, "Android 10 이상에서만 다운로드 폴더에 둡니다", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val name = runCatching { ScanCapture.saveToDownloads(context, uri, modeName(mode)) }.getOrNull()
        if (name == null) Toast.makeText(context, "저장 실패", Toast.LENGTH_SHORT).show()
        else { saved++; Toast.makeText(context, "다운로드/${ScanCapture.FOLDER}/$name", Toast.LENGTH_LONG).show() }
    }
    fun start(m: Int) {
        val activity = context.findActivity() ?: return
        mode = m
        val options = GmsDocumentScannerOptions.Builder()
            .setScannerMode(m)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setPageLimit(1)
            .setGalleryImportAllowed(false)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener { launcher.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { e -> Toast.makeText(context, "스캐너를 열지 못했어요: ${e.javaClass.simpleName}", Toast.LENGTH_SHORT).show() }
    }
    Card(
        modifier = Modifier.fillMaxWidth().testTag("debug_scan_capture_card"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("개발용 · 스캔 측정 (디버그 빌드에만 있음)", style = MaterialTheme.typography.titleSmall)
            Text(
                "같은 쪽을 문서 스캐너로 찍어 다운로드/${ScanCapture.FOLDER} 폴더에 JPEG로 둡니다(기록 · 글자 인식에는 안 들어감 · 기기 안 처리). " +
                    "먼저 «지우기 없음»으로 한 장. 이번에 ${saved}장.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { start(GmsDocumentScannerOptions.SCANNER_MODE_BASE) }, modifier = Modifier.testTag("debug_scan_base")) { Text("지우기 없음") }
                OutlinedButton(onClick = { start(GmsDocumentScannerOptions.SCANNER_MODE_BASE_WITH_FILTER) }) { Text("필터") }
                OutlinedButton(onClick = { start(GmsDocumentScannerOptions.SCANNER_MODE_FULL) }) { Text("전체") }
            }
        }
    }
}

internal fun modeName(mode: Int) = when (mode) {
    GmsDocumentScannerOptions.SCANNER_MODE_BASE -> "BASE"
    GmsDocumentScannerOptions.SCANNER_MODE_BASE_WITH_FILTER -> "FILTER"
    else -> "FULL"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object ScanCapture {
    const val FOLDER = "문장서랍-스캔"

    /** 파일 이름 = `scan-<모드>-<yyyyMMdd-HHmmss>.jpg`. */
    fun fileName(mode: String, at: Date = Date()): String =
        "scan-$mode-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(at)}.jpg"

    /** 스캐너 결과 [src]를 MediaStore 다운로드/[FOLDER]에 복사하고 파일 이름을 돌려준다(API 29+ · 저장 권한 불필요). */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun saveToDownloads(context: Context, src: Uri, mode: String): String {
        val name = fileName(mode)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
        }
        val resolver = context.contentResolver
        val dst = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("insert")
        try {
            resolver.openInputStream(src).use { input ->
                resolver.openOutputStream(dst).use { out -> input!!.copyTo(out!!) }
            }
        } catch (e: Exception) {
            resolver.delete(dst, null, null) // 복사 실패 때 다운로드 폴더에 빈 파일을 남기지 않는다
            throw e
        }
        return name
    }
}
