import java.security.MessageDigest
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.woodpeckerai.readingdiary"
    minSdk = 24
    targetSdk = 36
    versionCode = 4
    versionName = "1.3"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    val kakaoRestApiKeyEnv = System.getenv("KAKAO_REST_API_KEY") ?: ""
    buildConfigField("String", "ENV_KAKAO_REST_API_KEY", "\"$kakaoRestApiKeyEnv\"")
    // 손글씨 글꼴 범위(비교판용 · HandwritingFont.Scope). 기본 = 고른 판.
    val kyoboScope = (project.findProperty("kyobo.scope") as String?) ?: "quote_note"
    buildConfigField("String", "KYOBO_SCOPE", "\"$kyoboScope\"")
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      // R8 축소 · 난독화(2번째 빌드부터). mapping.txt는 번들에 자동 포함된다(콘솔에 안 보일 때만 app/build/outputs/mapping/release/에서 올린다).
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    // 측정 전용: release와 같은 R8 구성으로 **서명하지 않은** 번들을 만든다(키 · 비밀번호 없이 번들 크기와 R8 통과를 잰다).
    // 서명이 없어 Play에 올릴 수 없다. 올릴 번들은 사용자가 scripts/sign-release.sh로 만든다.
    create("releaseR8Check") {
      initWith(getByName("release"))
      signingConfig = null
      matchingFallbacks += listOf("release")
    }
    // 실행 점검 전용(추기 2 B-c): release와 같은 R8 구성(initWith release · 같은 proguardFiles)을 디버그 키로 서명해 에뮬레이터에 깐다.
    // R8 결과에 닿는 차이는 서명 키뿐이다(패키지 접미사 · 앱 이름은 설치 구분용 · BuildConfig.BUILD_TYPE · 출력 폴더 이름만 다르고 읽는 코드 0 · debuggable = false 그대로 — R8을 디버그 모드로 돌리지 않는다). Play에 올리지 않는다.
    // 3번째 빌드(2026-11-29): 사용자 폰의 Play 설치본(비공개 테스트 기록 · 데이터)을 지우지 않고 옆에 깔리게 패키지 이름에 접미사를 붙인다.
    // FileProvider authority는 ${applicationId} · context.packageName을 따라가므로 함께 바뀐다. 이름은 src/r8Debug/res의 «문장서랍 점검».
    create("r8Debug") {
      initWith(getByName("release"))
      signingConfig = signingConfigs.getByName("debugConfig")
      matchingFallbacks += listOf("release")
      applicationIdSuffix = ".r8check"
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
    }
    // 4번째 빌드 ② 측정 전용(2026-11-29): 디버그와 같은 코드(src/debug 개발 도구 포함)를 Play 설치본 옆에 깔리게 패키지 접미사를 붙인다.
    // 이름은 src/scanMeasure/res의 «문장서랍 스캔». Play에 올리지 않는다.
    create("scanMeasure") {
      initWith(getByName("debug"))
      applicationIdSuffix = ".scan"
      matchingFallbacks += listOf("debug")
    }
  }
  // 측정 빌드는 release와 같은 코드여야 한다(상자 덤프 빈 껍데기 = src/release).
  sourceSets {
    // AGP 9 내장 Kotlin은 java.srcDir로 더한 폴더를 Kotlin 컴파일에 넣지 않는다(11-27 사용자 측정: compileReleaseR8CheckKotlin이
    // debugtools를 못 찾음) — kotlin 소스 폴더로도 잇는다. release 변형은 기본 소스 세트 src/release를 그대로 쓰므로 이 줄과 무관하다.
    getByName("releaseR8Check").java.srcDir("src/release/java")
    getByName("releaseR8Check").kotlin.srcDir("src/release/java")
    getByName("r8Debug").java.srcDir("src/release/java")
    getByName("r8Debug").kotlin.srcDir("src/release/java")
    getByName("scanMeasure").java.srcDir("src/debug/java")
    getByName("scanMeasure").kotlin.srcDir("src/debug/java")
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
}

// Room 스키마 JSON 출력 위치(ADR-004 1단계 ③). 커밋해 두어야 훗날 Migration 작성·검증의 정본이 된다.
// 이 방식은 KSP 태스크의 '선언된 출력'이 아니라, 엔티티가 바뀌었는데 태스크가 UP-TO-DATE 로 스킵되면 정본이 낡을 수 있다.
// RoomSchemaExportTest.schemaDoesNotDriftWithinTheSameVersion 이 그 경우를 잡는다.
// 배선을 Gradle 에 맡기려면 Room Gradle 플러그인(androidx.room + room { schemaDirectory(...) })으로 바꾼다 — 플러그인 1개 추가 비용.
ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

// 릴리스 유지 검사(2026-12-01): 이름으로 만들어지는 클래스 · 생성자를 R8이 지우면 디버그 · 단위 시험은 모두 통과하고 출시 빌드에서만 깨진다
// (11-27 ML Kit 등록기 #92 · 같은 계정 다른 앱의 12-01 위젯 사고). 축소 태스크(release · r8Debug · releaseR8Check 모두)가 끝날 때
// release-keeps.txt의 줄마다 R8이 실제로 낸 결과를 본다: ① mapping.txt에서 클래스가 원래 이름 그대로인가(이름 문자열로 찾으므로 —
// 줄 끝 «| rename-ok»는 클래스 참조로 만드는 것이라 이름이 바뀌어도 된다) ② 그 dex(dexdump)에 그 생성자가 있는가. 빠지면 빌드를 멈춘다.
// seeds.txt는 근거로 쓰지 않는다 — 유지 규칙이 붙잡았다고 적힌 생성자가 dex에 없는 경우를 실측했다(2026-12-01 coroutines AndroidDispatcherFactory).
val releaseKeepsFile = file("release-keeps.txt")
val dexdumpPath = "build-tools/${android.buildToolsVersion}/dexdump" + if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""
val dexdumpExe = androidComponents.sdkComponents.sdkDirectory.map { it.file(dexdumpPath).asFile }
tasks.matching { it.name.startsWith("minify") && it.name.endsWith("WithR8") }.configureEach {
  val variant = name.removePrefix("minify").removeSuffix("WithR8").replaceFirstChar { it.lowercase() }
  val mappingFile = layout.buildDirectory.file("outputs/mapping/$variant/mapping.txt").map { it.asFile }
  val dexDir = layout.buildDirectory.dir("intermediates/dex/$variant/$name").map { it.asFile }
  val keepsFile = releaseKeepsFile
  val dexdumpProvider = dexdumpExe
  inputs.file(keepsFile).withPropertyName("releaseKeeps")
  doLast {
    fun fail(why: String): Nothing = throw GradleException("릴리스 유지 검사 실패($variant): $why")
    val dexdump = dexdumpProvider.get()
    val mapping = mappingFile.get()
    val dexes = dexDir.get().listFiles { f -> f.name.endsWith(".dex") }.orEmpty().sortedBy { it.name }
    if (!mapping.exists()) fail("${mapping.path}가 없다 — R8 mapping 출력 위치가 바뀌었는지 확인")
    if (dexes.isEmpty()) fail("${dexDir.get().path}에 dex가 없다 — 축소 dex 출력 위치가 바뀌었는지 확인")
    if (!dexdump.exists()) fail("${dexdump.path}가 없다 — SDK build-tools를 설치한다")

    // mapping.txt 클래스 줄 «원래 -> 축소:» (R8은 결과물의 모든 클래스를 싣는다)
    val renamed = HashMap<String, String>()
    mapping.forEachLine { line ->
      if (!line.startsWith("#") && !line.startsWith(" ") && line.endsWith(":")) {
        val parts = line.removeSuffix(":").split(" -> ")
        if (parts.size == 2) renamed[parts[0]] = parts[1]
      }
    }
    // dexdump: 클래스 서술자마다 <init> 시그니처
    val inits = HashMap<String, MutableSet<String>>()
    dexes.forEach { dex ->
      val proc = ProcessBuilder(dexdump.path, dex.path).redirectErrorStream(true).start()
      var cls: String? = null
      var method: String? = null
      proc.inputStream.bufferedReader().forEachLine { raw ->
        val line = raw.trim()
        when {
          line.startsWith("Class descriptor") -> {
            cls = line.substringAfter("'L").substringBefore(";'").replace('/', '.')
            inits.getOrPut(cls!!) { HashSet() }
          }
          line.startsWith("name") && line.contains(": '") -> method = line.substringAfter(": '").removeSuffix("'")
          line.startsWith("type") && line.contains(": '(") && method == "<init>" ->
            cls?.let { inits.getValue(it).add(line.substringAfter(": '").removeSuffix("'")) }
        }
      }
      if (proc.waitFor() != 0) fail("dexdump가 ${dex.name}에서 실패했다")
    }
    fun descriptor(type: String): String = when (type) {
      "int" -> "I"; "long" -> "J"; "boolean" -> "Z"; "float" -> "F"; "double" -> "D"; "byte" -> "B"; "char" -> "C"; "short" -> "S"
      else -> "L" + type.replace('.', '/') + ";"
    }

    val required = keepsFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    if (required.isEmpty()) fail("${keepsFile.name}에 줄이 없다 — 빈 목록으로는 아무것도 지키지 못한다")
    val problems = required.mapNotNull { entry ->
      val renameOk = entry.endsWith("| rename-ok")
      val spec = entry.substringBefore("|").trim()
      val cls = spec.substringBefore(":")
      val args = spec.substringAfter("(").substringBefore(")").split(",").map { it.trim() }.filter { it.isNotEmpty() }
      val sig = args.joinToString("", "(", ")V") { descriptor(it) }
      val out = renamed[cls] ?: cls
      when {
        !renameOk && out != cls -> "$spec — 이름이 $out(으)로 바뀌었다(이름 문자열로 찾으면 ClassNotFound)"
        out !in inits -> "$spec — 결과물(dex)에 클래스가 없다"
        sig !in inits.getValue(out) -> "$spec — 결과물(dex)에 생성자 $sig 이(가) 없다(있는 것: ${inits.getValue(out).sorted()})"
        else -> null
      }
    }
    if (problems.isNotEmpty()) {
      fail(
        "R8 결과에서 아래가 깨졌다 — 출시 빌드에서만 깨진다.\n" + problems.joinToString("\n") { "  $it" } +
          "\nproguard-rules.pro에 그 클래스 · 생성자만 좁게 유지 규칙을 더한다(패키지 통째 유지 금지)."
      )
    }
    logger.lifecycle("릴리스 유지 검사($variant): ${required.size}줄 모두 이름 · 생성자가 dex에 있음(dex ${dexes.size}개)")
  }
}

// 교보 손글씨 2020 박도연(TASK-2026-1204): 사용 조건이 «수정 및 변경(디지털 포맷 변경), 개작, 개명, 재배포»를 금한다.
// 공개 레포에 파일을 올리면 재배포이므로 파일은 레포 밖에 두고(.gitignore *.otf), 빌드 때 생성 assets로 바이트 · 이름 그대로 복사한다.
// res/font는 소문자 파일명을 강요해 «개명»이 되므로 쓰지 않는다 → 앱은 assets/fonts/의 파일을 Font(path, assetManager)로 읽는다.
// 파일 자리: local.properties «kyobo.font.path» → 환경변수 KYOBO_FONT_PATH → ~/.reading-diary-fonts/KyoboHandwriting2020pdy.otf
// 파일이 없으면 debug · 단위 시험 · CI는 기기 글꼴로 간다(경고 1줄). release는 까닭을 적은 오류로 멈춘다.
val kyoboFontName = "KyoboHandwriting2020pdy.otf"
val kyoboFontSha256 = "d15c23b18c2c7daf9d7c52f30eec7e6042389e15116a2db6cc3ae183794dd5d0" // 2026-12-04 공식 배포 파일(4,917,112 B)
val kyoboFontFile: File = run {
  val local = rootProject.file("local.properties").takeIf { it.exists() }?.let { f ->
    Properties().apply { f.inputStream().use { load(it) } }.getProperty("kyobo.font.path")
  }
  val path = local ?: System.getenv("KYOBO_FONT_PATH")
    ?: File(System.getProperty("user.home"), ".reading-diary-fonts/$kyoboFontName").path
  File(path)
}

abstract class CopyKyoboFont : DefaultTask() {
  @get:Internal abstract val fontPath: Property<String>
  @get:Input abstract val expectedSha256: Property<String>
  @get:Input abstract val expectedName: Property<String>
  @get:Input abstract val required: Property<Boolean>
  @get:OutputDirectory abstract val outputDir: DirectoryProperty

  @get:Input
  val fontState: String
    get() = File(fontPath.get()).let { if (it.isFile) "${it.length()}:${it.lastModified()}" else "absent" }

  @TaskAction
  fun copy() {
    val out = outputDir.get().asFile.resolve("fonts")
    out.deleteRecursively()
    out.mkdirs()
    val src = File(fontPath.get())
    val how = "교보문고 store.kyobobook.co.kr/handwriting/font → «2020 박도연» 탭 → «OTF 맥용»으로 받은 파일을 " +
      "이름 · 바이트 그대로 ${src.path}에 둔다(다른 자리면 local.properties에 kyobo.font.path=<경로>). 레포에는 넣지 않는다(재배포 금지)."
    if (src.isFile && src.name != expectedName.get()) {
      val msg = "교보 글꼴 파일 이름이 공식 배포 이름(${expectedName.get()})과 다르다(${src.name}) — 개명한 사본은 쓰지 않는다.\n$how"
      if (required.get()) throw GradleException(msg)
      logger.warn(msg)
      return
    }
    if (!src.isFile) {
      if (required.get()) throw GradleException("교보 글꼴 파일이 없다: ${src.path}\n$how")
      logger.warn("교보 글꼴 파일 없음(${src.path}) — 이 빌드는 기기 글꼴로 간다. $how")
      return
    }
    val sha = MessageDigest.getInstance("SHA-256").digest(src.readBytes()).joinToString("") { "%02x".format(it) }
    if (sha != expectedSha256.get()) {
      val msg = "교보 글꼴 파일의 sha256이 공식 배포본과 다르다($sha) — 변환 · 추림 · 다른 판이면 쓰지 않는다.\n$how"
      if (required.get()) throw GradleException(msg)
      logger.warn(msg)
      return
    }
    src.copyTo(out.resolve(src.name))
  }
}

androidComponents {
  onVariants { variant ->
    val cap = variant.name.replaceFirstChar { it.uppercase() }
    val copy = tasks.register<CopyKyoboFont>("copy${cap}KyoboFont") {
      fontPath.set(kyoboFontFile.path)
      expectedSha256.set(kyoboFontSha256)
      expectedName.set(kyoboFontName)
      required.set(variant.buildType == "release")
      outputDir.set(layout.buildDirectory.dir("generated/kyoboFont/${variant.name}"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(copy, CopyKyoboFont::outputDir)
  }
}

// 검사 붙을 태스크가 없으면 실패(2026-12-04 인계 3): 위 검사는 태스크 이름(minify…WithR8)으로 붙는다. AGP가 이름을 바꾸면
// tasks.matching이 아무것도 고르지 않아 검사가 조용히 빠지고 빌드는 초록이다. 축소하는 빌드 타입 셋의 태스크가 그 이름으로 있는지
// 설정 단계에서 확인한다(AGP는 자기 afterEvaluate에서 변형 태스크를 등록하고, 이 블록은 그 뒤에 돈다).
afterEvaluate {
  val missing = listOf("minifyReleaseWithR8", "minifyReleaseR8CheckWithR8", "minifyR8DebugWithR8").filter { it !in tasks.names }
  if (missing.isNotEmpty()) {
    throw GradleException("릴리스 유지 검사가 붙을 태스크가 없다: $missing — AGP 태스크 이름이 바뀌었는지(또는 buildTypes에서 그 빌드 타입이 빠졌는지) 보고 위 tasks.matching 조건 · 이 목록을 고친다")
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  // 유료 API 키는 앱 바이너리에 굽지 않는다(docs/adr/ADR-001). .env에 있어도 BuildConfig에 들어가지 않는다.
  ignoreList.add("GEMINI_API_KEY")
  // 네이버 책 검색 API는 종료됐다. .env에 옛 값이 남아 있어도 쓰지 않는 키를 APK에 굽지 않는다.
  ignoreList.add("NAVER_CLIENT_ID")
  ignoreList.add("NAVER_CLIENT_SECRET")
}

// 재도입 가능성이 있는 미사용 의존성만 주석으로 남기고, 그 외(특히 키 유출 위험이 있는 것)는 카탈로그까지 제거한다.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.security.crypto)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.firebase.ai)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.okhttp)
  implementation(libs.play.services.mlkit.text.recognition.korean)
  implementation(libs.play.services.code.scanner)
  // 앱 안 새 버전 알림(Play 인앱 업데이트 «유연한» 흐름). ktx는 쓰지 않는다 — Task 콜백만 쓴다.
  implementation(libs.play.app.update)
  // implementation(libs.play.services.location)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  // 순수 JVM 단위 테스트에서 org.json을 쓰기 위해(android.jar 스텁은 "not mocked"로 throw)
  testImplementation(libs.json)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // 4번째 빌드 ② 측정 전용(디버그 빌드에만): Play 서비스 문서 스캐너로 같은 쪽 1장을 찍어 다운로드 폴더에 둔다. 릴리스 · r8Debug에는 없다.
  debugImplementation(libs.play.services.mlkit.document.scanner)
  "scanMeasureImplementation"(libs.play.services.mlkit.document.scanner)
  "ksp"(libs.androidx.room.compiler)
}
