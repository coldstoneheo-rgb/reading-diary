package com.example.data.api

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.SecureKeyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * 책 페이지 이미지에서 밑줄/형광펜 구절을 추출하는 Gemini(vision) 클라이언트.
 *
 * 키 정책(docs/adr/ADR-001): Gemini 키는 앱 바이너리에 포함하지 않는다. 유일한 출처는
 * 사용자가 직접 등록해 기기 암호화 저장소에 보관한 [SecureKeyManager.getGeminiApiKey]다.
 * 키가 없으면 네트워크 호출 없이 [IllegalStateException]을 던진다(가짜 문장 폴백 없음, ADR-002).
 *
 * 이 클래스는 [com.example.data.ocr.GeminiTextExtractor] 어댑터를 통해서만 호출되며, 그 어댑터는 키 등록 + 사진 전송 동의 +
 * 사진마다 확인을 거친 "정밀 분석" 경로에서만 쓰인다(ADR-002 Q3). 기본 추출 경로는 온디바이스 [com.example.data.ocr.MlKitTextExtractor]다.
 */
object GeminiApiClient {
    private const val TAG = "LocalOcrAnalyzer"
    // 모델 이름은 이 한 곳뿐이다. Google 목록의 Stable 모델을 직접 적는다(2026-12-04 확인 · docs/adr/ADR-001 «모델 고르기 2026-12-04»).
    // 옛 이름은 Google AI Studio 목록에서 빠졌고(내린 날은 문서에 없음) Google이 요청을 다른 모델로 자동으로 넘기고 있었다 — 그 연결에 기대지 않는다.
    internal const val MODEL = "gemini-3.6-flash"
    // 답하기 전에 따져 보는 양(생각 토큰은 출력 값으로 청구). generateContent의 generationConfig.thinkingConfig.thinkingLevel
    // MEDIUM = 이 모델의 기본값(«On (medium)»)을 글자로 못박음 — 오늘 사용자 폰에서 도는 동작 그대로, 모델 기본값이 바뀌어도 따라가지 않는다.
    // 값을 줄이려면 이 한 줄을 "MINIMAL"(가장 적은 값 «Little to no thinking.» · 끄는 값은 문서에 없음)로 — 품질 측정 뒤에만(REPORT §4).
    internal const val THINKING_LEVEL = "MEDIUM"
    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    /** 요청 본문. 순수 함수 — 모델 · 생각 설정이 실리는지 JVM 시험으로 고정(GeminiRequestTest). */
    internal fun requestJson(prompt: String, base64Image: String): JSONObject {
        val content = JSONObject().apply {
            put("parts", JSONArray().apply {
                put(JSONObject().put("text", prompt))
                put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", base64Image)))
            })
        }
        return JSONObject().apply {
            put("contents", JSONArray().put(content))
            put("generationConfig", JSONObject().put("thinkingConfig", JSONObject().put("thinkingLevel", THINKING_LEVEL)))
        }
    }

    /**
     * Extracts text from a captured/selected page image with the user's registered Gemini key.
     * @throws IllegalStateException 키가 없거나 요청이 실패한 경우
     */
    suspend fun extractUnderlinedText(context: Context, bitmap: Bitmap, bookTitle: String = ""): String = withContext(Dispatchers.IO) {

        // 1. Resolve Gemini API key from the user's encrypted on-device store (never from BuildConfig)
        val apiKey = try {
            SecureKeyManager.getGeminiApiKey(context)
        } catch (e: Exception) {
            ""
        }.trim()

        // 헤더에 실을 수 없는 문자가 섞인 키는 OkHttp가 예외 메시지에 값을 통째로 넣으므로 아예 시도하지 않는다
        val isKeyValid = apiKey.isNotEmpty() && SecureKeyManager.isHeaderSafe(apiKey)

        if (isKeyValid) {
            try {
                val okHttpClient = OkHttpClient.Builder()
                    .connectTimeout(45, TimeUnit.SECONDS)
                    .readTimeout(45, TimeUnit.SECONDS)
                    .writeTimeout(45, TimeUnit.SECONDS)
                    .build()

                // Compress bitmap to JPEG byte array and encode to Base64
                val outputStream = java.io.ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream)
                val base64Image = Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)

                // Highly precise system prompt optimized for book page fragment extracts
                val prompt = "이 이미지에서 형광펜으로 칠해져 있거나 연필/볼펜/색연필 등으로 밑줄이 그어져 조각으로 자른 한국어 도서 본문 구절(문장)을 찾아 한글 텍스트로 보정 복원하여 정확히 추출해 주세요. 다른 분석 설명, 추상적인 뜻풀이, 제목, 작가 등 사족은 일절 없이, 오직 이미지에서 직접 형광펜/필기구 밑줄 표시가 장식된 책 본문 글씨(문장)만 그대로 완벽하게 텍스트로 똑같이 출력하여 응답하십시오."

                val requestBodyJson = requestJson(prompt, base64Image)

                val mediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
                val body = requestBodyJson.toString().toRequestBody(mediaType)

                // 키는 URL 쿼리가 아니라 헤더로 보낸다(로그·프록시에 URL이 남아도 키가 새지 않도록)
                val request = Request.Builder()
                    .url(ENDPOINT)
                    .addHeader("x-goog-api-key", apiKey)
                    .post(body)
                    .build()

                Log.d(TAG, "Requesting Gemini API ($MODEL) with real-time OCR...")
                
                // 코루틴 취소 시 업로드도 끊는다(취소된 뒤 사진이 끝까지 전송·과금되지 않게)
                val call = okHttpClient.newCall(request)
                val executed = suspendCancellableCoroutine<Response> { cont ->
                    cont.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (cont.isActive) cont.resumeWith(Result.failure(e))
                        }
                        override fun onResponse(call: Call, response: Response) {
                            if (cont.isActive) cont.resume(response) else response.close()
                        }
                    })
                }
                executed.use { response ->
                    if (response.isSuccessful) {
                        val responseBody = response.body?.string() ?: ""
                        Log.d(TAG, "Gemini API response received.")
                        val jsonResponse = JSONObject(responseBody)
                        val candidates = jsonResponse.getJSONArray("candidates")
                        if (candidates.length() > 0) {
                            val responseContent = candidates.getJSONObject(0).getJSONObject("content")
                            val parts = responseContent.getJSONArray("parts")
                            if (parts.length() > 0) {
                                val textResult = parts.getJSONObject(0).getString("text").trim()
                                // Strip any unwanted markdown or quotation marks
                                val cleanText = textResult
                                    .removePrefix("\"")
                                    .removeSuffix("\"")
                                    .removePrefix("`")
                                    .removeSuffix("`")
                                    .trim()
                                
                                if (cleanText.isNotEmpty()) {
                                    return@withContext cleanText
                                }
                            }
                        }
                    } else {
                        // 응답 본문은 신뢰할 수 없는 외부 입력이라 코드와 앞부분만 남긴다
                        val errPreview = (response.body?.string() ?: "").take(200)
                        Log.e(TAG, "Gemini API rejected request: Code ${response.code} Body(200): $errPreview")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 예외 메시지에 헤더 값(키)이 실릴 수 있으므로 종류만 기록한다
                Log.e(TAG, "Exception during real Gemini API execution: ${e::class.java.simpleName}")
            }
        }

        // 2. 가짜 문장으로 채우지 않는다(ADR-002 Q2). 실패는 예외로 알린다.
        if (!isKeyValid) {
            throw IllegalStateException("Gemini API 키가 등록되지 않았습니다.")
        }
        throw IllegalStateException("Gemini 분석 요청이 실패했습니다. 등록한 키, 네트워크, 모델 설정을 확인해 주세요.")
    }
}
