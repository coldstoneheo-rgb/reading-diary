# REPORT — 릴리스(R8) 빌드에서만 깨지는 곳 점검 (2026-12-01)

발주: LC `life-coordinator-29` · `life-coordinator/handoffs/TASK-2026-1201-rd-release-build-check.md` · 워커 창 `reading-diary-5a`

## 체크리스트(발주서 §2 완료 조건)

- [x] 1. 정적 점검표 — 첫 줄 보고 15:1x
- [x] 2. 실행 점검표(r8Debug · 디버그 견줌) — 18줄 · 깨짐 0
- [x] 3. 깨진 곳 수정 — 해당 없음(깨진 곳 0)
- [x] 4. 재발 방지 검사 — 양성 exit 0 · 음성 대조 exit 1(3/3 잡음)
- [x] 5. 깨진 곳 0 근거 · 확인하지 못한 것(§5)
- [x] 6. 단위 시험 전체 642/0/1(12-01) · main 합친 뒤 667/0/1(12-03 · §8) · draft PR #127 · critic 8/10 PASS(§6) → 12-03 재채점 6/10 NEEDS_REVISION → 3차 7/10 PASS(4ab954d · §8)
- [x] 7. 새 빌드 의견(§7)

## 1. 정적 점검표

**첫 줄: 같은 계정의 다른 앱(습관 기록 앱)에서 지워졌던 두 종류(WorkManager `OverwritingInputMerger` · Glance `ActionCallback`)는 이 앱에 해당 없다.**
`gradle :app:dependencies --configuration releaseRuntimeClasspath` exit 0 → `androidx.work` · `androidx.glance` 0줄(직접 · 전이 모두).

대상 빌드: 본 폴더 main 9a19a65 → `gradle :app:assembleR8Debug` exit 0(8분 11초) · APK 2,588,099바이트. r8Debug = release와 같은 R8 구성 + 디버그 키(`R8RulesPolicyTest.r8DebugIsReleaseWithTheDebugKey`가 고정).
(`assembleReleaseR8Check`는 태스크 이름이 deny 규칙 `*gradle*assembleRelease*`에 걸려 실행하지 않았다.)

확인 방법 두 가지를 견줬다:
- dex: `dexdump`(build-tools 36.0.0)로 APK `classes.dex`를 덤프 → 클래스 서술자와 `<init>` 시그니처 대조.
- seeds: `app/build/outputs/mapping/r8Debug/seeds.txt`(유지 규칙이 붙잡은 것)에 `클래스: 단순이름(인자)` 줄이 있는가.
- **seeds는 «살아 있음»의 근거가 못 된다(critic 지적 · 실측):** seeds에 `kotlinx.coroutines.android.AndroidDispatcherFactory: AndroidDispatcherFactory()`가 있는데 dex의 그 클래스(`mb`)에는 `<init>`이 없다. 또 seeds는 이름이 바뀐(allowobfuscation) 클래스도 싣는다. mapping.txt는 이름이 안 바뀐 라이브러리 생성자를 싣지 않는다.
  → 재발 방지 검사는 **mapping.txt(클래스 이름 유지) + 결과 dex(dexdump · 생성자 존재)** 로 판정한다(§4).

| 종류 | 클래스 · 생성자 | 만드는 곳 | dex | seeds |
|---|---|---|---|---|
| 매니페스트 | `androidx.core.app.CoreComponentFactory()`(appComponentFactory · API 28+ 모든 컴포넌트 생성) | 시스템 | ✔ | ✔ |
| 매니페스트 | `com.example.MainActivity()` | 런처 | ✔ | ✔ |
| 매니페스트 | `androidx.core.content.FileProvider()` | 사진 촬영 · 공유 | ✔ | ✔ |
| 매니페스트 | `androidx.room.MultiInstanceInvalidationService()` | Room | ✔ | ✔ |
| 매니페스트 | `androidx.profileinstaller.ProfileInstallReceiver()` | profileinstaller | ✔ | ✔ |
| 매니페스트 | `com.google.android.gms.common.api.GoogleApiActivity()` | Play 서비스 | ✔ | ✔ |
| 매니페스트 | `com.google.mlkit.common.internal.MlKitInitProvider()` | ML Kit 시작 | ✔ | ✔ |
| 매니페스트 | `com.google.mlkit.common.internal.MlKitComponentDiscoveryService()` | ML Kit 등록기 찾기 | ✔ | ✔ |
| 매니페스트 | `com.google.mlkit.vision.codescanner.internal.GmsBarcodeScanningDelegateActivity()` | 바코드 스캐너 | ✔ | ✔ |
| 매니페스트 | datatransport `TransportBackendDiscovery()` · `AlarmManagerSchedulerBroadcastReceiver()` · `JobInfoSchedulerService()` | ML Kit 로깅 | ✔ ✔ ✔ | ✔ ✔ ✔ |
| startup | `androidx.startup.InitializationProvider()` | 시작 | ✔ | ✔ |
| startup | `EmojiCompatInitializer()` · `ProcessLifecycleInitializer()` · `ProfileInstallerInitializer()` | meta-data 이름 | ✔ ✔ ✔ | ✔ ✔ ✔ |
| ML Kit 등록기 | `CommonComponentRegistrar()` · `VisionCommonRegistrar()` · `TextRegistrar()` | firebase-components meta-data | ✔ ✔ ✔ | ✔ ✔ ✔ |
| datatransport | `com.google.android.datatransport.cct.CctBackendFactory()` | meta-data `backend:` | ✔ | ✔ |
| Room | `com.example.data.AppDatabase_Impl()` | `Room.databaseBuilder`(AppDatabase.kt:43 · BackupRestore.kt:172) | ✔ | ✔ |
| ViewModel | `ReadingViewModel(Application)` → 축소 이름 `o12` | `ViewModelProvider(this)` 기본 팩토리(MainActivity.kt:49) | ✔ | ✔ |
| 서비스 로더 | coroutines `META-INF/services`(MainDispatcherFactory · CoroutineExceptionHandler) | R8이 서비스 파일을 축소 이름으로 다시 씀 · `AndroidDispatcherFactory`(mb)는 dex에 멤버 0(생성자도 없음) — coroutines 동봉 규칙(`-assumenosideeffects MainDispatcherLoader` 등)으로 R8이 서비스 로더를 직접 생성으로 바꾼 결과로 본다 | 표 아래 | — |

해당 없음: WorkManager · Glance/위젯 · 알림 · kotlinx.serialization/Gson/Moshi(JSON은 org.json 손 파싱) · 의존성 주입 프레임워크 · `Class.forName`(앱 코드 0).
서비스 로더 줄은 dex 정적 판정이 애매해서 실행 점검(앱이 열리고 코루틴 Main으로 화면이 그려짐)으로 닫는다.
EncryptedSharedPreferences(Tink 프로토버퍼 리플렉션)는 라이브러리 동봉 규칙 몫 → 실행 점검의 «키 저장 → 다시 켜기»로 본다.

## 2. 실행 점검표(에뮬레이터)

- 에뮬레이터 `lc_pixel8_api36`(`-gpu swiftshader_indirect` · 1080×2400) · 15:2x ~ 15:5x.
- r8Debug: 위 APK(main 9a19a65)를 **새로 설치**(패키지 `.r8check` · 앞선 데이터 0 → 실제 책 사진 · 기록이 화면에 나올 일 없음). 사본은 레포 밖 캡처 폴더 `release-check-20261201\apk\`.
- 디버그 견줌: `gradle :app:assembleDebug` exit 0 → 기존 디버그 패키지 위에 `install -r`(데이터 유지 · 이 패키지 화면은 캡처하지 않고 UI 덤프 글자로만 판정).
- 견본: 지어낸 4줄 글 그림(`/sdcard/Pictures/zz-sample-*.png` · 2번째 줄 밑줄 · 11-28 창이 만든 것). 책 이름은 지어낸 «R8 Check Book».
- 판정: UI 덤프(uiautomator) 글자 + `logcat -b crash`(앱 항목) + `logcat`의 `FATAL|ClassNotFound|NoSuchMethod|Could not instantiate|InstantiationException` 줄. 캡처는 레포 밖 캡처 폴더 `release-check-20261201\r8debug-9a19a65\`.

| # | 길 | r8Debug | 근거(캡처 · 덤프 글자) | 디버그 견줌 |
|---|---|---|---|---|
| 1 | 앱 열기(첫 실행 · startup Initializer · Room 생성) | ✔ 빈 서재 | `01-first-launch` | ✔ 서재 열림 |
| 2 | 책 검색(네트워크 · org.json) | ✔ 영문 검색어 → 결과 5 | `02-book-search` | ✔ 결과 5 |
| 3 | 직접 입력 등록(Room 쓰기) | ✔ 전체 1 · 읽는 중 1 | `03-book-saved` | (이전 창) |
| 4 | 상세 → 기록하기 → 사진 고르기 → 자르기 확정 | ✔ | `04-detail` · `05-photo-crop` | ✔ |
| 5 | 틀 안 글자 읽기(ML Kit 등록기 · TFLite · datatransport) | ✔ «작은 새 한 마리가 나뭇가지 위에서 노래했다.»만(25자 · 1문장) | `06-ocr-result` · logcat `TFLite-in-PlayServices: Created interpreter` · `TransportRuntime … destination cct` | ✔ 같은 글자 · 같은 수 |
| 6 | 쪽 13 넣고 저장(사진 보관 포함) | ✔ 기록 1 · p.13 · 기록 사진 | `07-saved-detail` | 저장 안 함(나가기 확인창 ✔) |
| 7 | 기록 고치기(메모 더함) | ✔ 메모 «edited memo r8» | `08-edited` | — |
| 8 | 목록 · 검색(문구 회상) | ✔ «memo» → 1개 · «zzz» → 0개 | `09-recall-search` | — |
| 9 | 백업 내보내기(zip · 문서 저장 창) | ✔ «백업 파일을 만들었어요» · 52,281바이트 | `10-backup-made` | ✔ «백업 파일을 만들었어요» |
| 10 | 기록 지우기 | ✔ 기록 0 | `11-record-deleted` | — |
| 11 | 복원 | ✔ «책 1권 · 기록 1개 · 사진 1장으로 바꿨습니다» → 상세에 기록 · 메모 · 사진 돌아옴 | `12-restored` · `13-restored-detail` | — |
| 12 | 바코드 스캐너(Play 코드 스캐너) | ✔ `BarcodeScanningActivityProxy` 앞 | `14-barcode-scanner` | ✔ 같은 액티비티 |
| 13 | 키 저장(EncryptedSharedPreferences · Tink) | ✔ 가짜 값 → «키 등록됨 (기기 암호화 저장소)» | `15-key-saved` | (이전 창) |
| 14 | 통계 · 기억 서랍 | ✔ 둘 다 열림 | `16-statistics` · `17-memory-drawer` | — |
| 15 | 카메라 촬영(FileProvider) | ✔ 권한 → 카메라 앱 → 찍고 Done → 자르기 단계로 돌아옴 | `18-camera` · `19-camera-photo-in` | — |
| 16 | 강제 종료 뒤 다시 켜기 | ✔ (pidof 빈 값 확인) 책 · 기록 · 메모 · 키 · 테마(올리브그린 → 미드나잇블루, 상단 픽셀 (244,239,230) → (22,29,51)) 유지 | `20-after-force-stop` | — |
| 17 | 재부팅 뒤 | ✔ `adb reboot` → 책 · 기록 · 메모 유지 · crash 0 | `21-after-reboot` | — |
| 18 | 알림 | 해당 없음(앱 코드에 `NotificationManager` · `NotificationCompat` · `AlarmManager` 0) | grep | — |

전 구간 `logcat -b crash` 앱 항목 0 · `FATAL` 0 · `Could not instantiate` 0.

**깨진 곳: 0.** (완료 조건 3은 해당 없음.)

## 3. 깨진 곳 수정

해당 없음 — §1 · §2에서 깨진 곳 0. 테스터에게 올릴 «지금 겪는 장면»도 없다.

## 4. 재발 방지 검사(릴리스 유지 검사)

- 목록 `app/release-keeps.txt` 22줄(12-03 main 합친 뒤 23줄 — §8)(§1 표 전부 · `CoreComponentFactory`는 critic 지적으로 더함). 꼴 `클래스: 단순이름(인자)`, 클래스 참조로 만드는 ViewModel 1줄만 `| rename-ok`.
- 배선 `app/build.gradle.kts`: 이름이 `minify…WithR8`인 모든 태스크(release · r8Debug · releaseR8Check)의 doLast에서
  ① `outputs/mapping/<변형>/mapping.txt` 클래스 줄로 이름이 그대로인지(rename-ok 제외) ② `intermediates/dex/<변형>/<태스크>/classes*.dex`를 SDK `dexdump`로 읽어 그 생성자 시그니처가 있는지 본다. 하나라도 어긋나면 `GradleException`으로 빌드가 멈춘다 → 사용자가 돌리는 `bundleRelease`도 같은 태스크를 지나므로 서명 번들 전에 멈춘다.
- 1차안(seeds.txt 기준)은 critic 6/10 NEEDS_REVISION — seeds에 있는데 dex에 생성자가 없는 실측 반례 · 이름 바뀜을 못 잡음 · CoreComponentFactory 빠짐 → 2차안(위)으로 바꿨다. 1차안 양성 실행: `릴리스 유지 검사(r8Debug): 21줄 모두 seeds.txt에 있음`(16:0x).
- 비용: 검사가 축소 태스크 안에 있어 목록 · 빌드 스크립트를 고치면 축소(약 3 ~ 8분)를 다시 돈다. 출력만 읽는 별도 태스크로 빼는 쪽이 캐시에 유리하지만, «assembleRelease/bundleRelease가 반드시 지나는 곳»을 단순하게 지키려고 지금 꼴로 뒀다.
- 실행 근거(모두 worktree `fix/release-keeps-check` · `gradle --no-daemon -Pkotlin.compiler.execution.strategy=in-process`):
  - 양성: `:app:minifyR8DebugWithR8 :app:testDebugUnitTest` exit 0(8분 41초) → 로그 `릴리스 유지 검사(r8Debug): 22줄 모두 이름 · 생성자가 dex에 있음(dex 1개)`.
  - 음성 대조: 목록에 가짜 줄 3개(없는 클래스 · `MainActivity(int)` · rename-ok 없는 `AndroidDispatcherFactory()`)를 더해 `:app:minifyR8DebugWithR8` → **exit 1** · `Execution failed for task ':app:minifyR8DebugWithR8'` · 세 줄이 «dex에 클래스가 없다» / «생성자 (I)V 이(가) 없다(있는 것: [()V])» / «이름이 mb(으)로 바뀌었다»로 표시 → 목록 원복(22줄).
  - 단위 시험 전체: 642 · 실패 0 · 건너뜀 1(첫 실행에서 새 시험 줄이 `ViewModelCleanupPolicyTest`의 «생성 코드» 글자 검사에 걸려 1 실패 → 그 줄을 나눠 단언하도록 고친 뒤 0).
- 단위 시험(`R8RulesPolicyTest`): 목록 꼴 · 핵심 줄 · rename-ok는 ViewModel만 · 배선 문자열(mapping · dexdump · throw)을 고정. 배선이 실제로 멈추는지는 아래 음성 대조로만 보증된다.

## 5. 깨진 곳 0의 근거 · 확인하지 못한 것

근거: §1 표(22개 모두 dex에 클래스 · 생성자 · 이름 유지 — ViewModel만 축소 이름 `o12`, 클래스 참조라 무관) + §2 표(18줄 · crash 0 · 디버그 견줌 같음).
테스터 손의 빌드(3번째 빌드 1.2 · 내용 = 22128eb/7c24d86)와 점검한 head(9a19a65)는 `app/build.gradle.kts` · `proguard-rules.pro` · `gradle/libs.versions.toml` · `AndroidManifest.xml`이 바이트 단위로 같다(`git diff --stat 7c24d86 9a19a65 -- …` 출력 0줄). 다른 곳은 #123 화면 · ViewModel 코드뿐이고 리플렉션 줄을 더하지 않았다 → 이 결론은 테스터 빌드에도 그대로 선다.

확인하지 못한 것:
- **Play가 서명 · 분할한 AAB 설치본** — 점검은 같은 R8 구성의 APK(r8Debug)로 했다. 코드 축소 결과는 같지만, Play 분할 APK · Play 앱 서명은 실기기 설치본에서만 보인다.
- **API 28 미만(minSdk 24 ~ 27)** — 에뮬레이터는 API 36 하나. `CoreComponentFactory`를 안 쓰는 갈래 · 옛 Play 서비스는 못 봤다.
- **ML Kit 한국어 모델을 처음 내려받는 기기** — 에뮬레이터는 이미 받아 둔 상태. Play 설치본은 매니페스트 `DEPENDENCIES`로 미리 받는다.
- **정밀 분석(Gemini 실제 호출)** — 진짜 키가 필요해 하지 않았다(가짜 키 저장 · 다시 켜기 유지까지만).
- 글로 공유 · 변경 이력 · 예시 2권 넣기 · 날짜 · 시각 고치기 · 책장 이동 — 이번에는 안 눌렀다(11-28 r8Debug 점검에서 공유 ✔).
- 콘솔에서 테스터 게시 버전 · Alpha 3 검토 결과는 읽지 않았다(LC 쪽에서 보이는 값 기준).

- 이 검사는 r8Debug 변형에서만 실제로 돌았다. release · releaseR8Check는 같은 코드 경로(경로를 변형 이름으로 계산)지만 실측 0 → **사용자 손:** 다음 서명 번들(`scripts/sign-release.sh`) 로그에 `릴리스 유지 검사(release): 23줄 …` 한 줄이 찍히는지 본다.

## 6. 시험 · 정리 · PR

- 단위 시험 전체 642 · 실패 0 · 건너뜀 1(§4 · 12-01) — main 합친 뒤 정본은 667 · 0 · 1(§8) · draft PR #127(가지 `fix/release-keeps-check`).
- critic: 1차 6/10 NEEDS_REVISION → 2차 **8/10 PASS**(심각 0 · 경미 4 → 경로 · 배열 인자 꼴 · 이 줄 · 절 번호를 고침).
- effort: 역할별 서브에이전트 정의는 `.claude/agents/critic.md` 하나 · `effort: high` = REF §4(critic · 검수 high)와 같다. 이 창 세션은 기본 medium 그대로(올린 곳 0).

## 7. 새 빌드를 테스터에게 올려야 하나(워커 의견)

**R8 때문에 새 빌드를 올릴 필요는 없다** — 테스터 빌드와 같은 R8 구성에서 이름으로 만들어지는 22개 · 실사용 18개 길이 모두 살아 있고 깨진 곳이 0이다. 재발 방지 검사는 다음 빌드(4번째)부터 서명 전에 걸러 주면 충분하다.

## 후속(LC 게이트 PASS-관찰 16:3x · head 1ad30b7)

- 게이트 보정으로 넣음: 빈 목록이면 빌드가 멈춘다(`if (required.isEmpty()) fail(…)` · 시험이 배선 고정) · PR 본문에 release 변형 실측 0과 critic 재채점.
- 판정 로직 단위 시험(정상 · 이름 바뀜 · 생성자 없음 · 클래스 없음을 mapping · dexdump 견본으로 단정)은 **넣지 않음** — 로직이 `app/build.gradle.kts` 안에 있어 시험이 닿으려면 buildSrc(또는 included build) 모듈로 옮겨야 한다. 지금 보증은 음성 대조 3/3뿐. 옮길 때 그 모듈에 견본 시험을 둔다.
- 관찰: 빌드 캐시로 축소 태스크가 FROM-CACHE면 doLast가 돌지 않는다(같은 목록 · 같은 검사 코드 · 같은 R8 입력으로 한 번 통과했다는 뜻이라 해는 없다고 봄).
- 관찰: `buildToolsVersion`을 지정하지 않아 AGP를 올리면 dexdump 경로가 바뀔 수 있다 — 없으면 «dexdump가 없다»로 시끄럽게 실패한다.
- 관찰: 생성자 인자는 기본형 · 클래스만 읽는다(배열 · 제네릭 미지원 · 목록 꼴 시험이 배열을 막음).

## 다음 창 인계(16:5x · 이 절이 정본)

- **#127은 머지 대기(draft).** 사용자 복귀 뒤 LC가 PASS를 다시 전달하면 머지 · 가지 정리(원격은 `gh api -X DELETE …` 단독 한 줄).
- **다음 서명 번들 때 볼 로그 한 줄:** `릴리스 유지 검사(release): 23줄 모두 이름 · 생성자가 dex에 있음(dex N개)`. 없으면 검사가 release에서 안 돈 것 · `릴리스 유지 검사 실패(release)`면 서명 전에 멈춘 것(메시지대로 유지 규칙을 좁게 더한다).
- 의존성(ML Kit · Play 서비스 · androidx)을 올리거나 이름으로 만드는 클래스를 더하면 `app/release-keeps.txt`에 줄을 더한다.
- 확인하지 못한 것: §5(Play 분할 AAB 설치본 · API 28 미만 · Gemini 실제 호출 · 콘솔 게시 버전).
- 에뮬레이터: r8Debug(`.r8check`)에 지어낸 책 1권 · 기록 1건이 남아 있다. Download에 이 창이 만든 백업 zip 2개(12-01 · 지어낸 데이터)가 있다.

## 8. 12-03 추가 발주(LC `[TASK+]` origin:lc · #132 뒤) — 진짜 규칙을 지운 음성 대조

창 `reading-diary` 12-03 저녁 · LC `life-coordinator-78`. main을 이 가지에 합침(17cb9b4 · 충돌 0) 뒤 실행.

- [x] ① 필요한 클래스 하나가 실제로 빠지면 검사가 멈춘다 — §4의 음성 대조는 **목록에 가짜 줄**을 더한 것이고, 이번에는 **진짜 유지 규칙**을 지웠다.
  - 조작: `app/proguard-rules.pro:28` `-keep class com.google.mlkit.**Registrar { <init>(); }`(#92 수정 줄) 한 줄을 지운 채 `gradle :app:minifyR8DebugWithR8 --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2g`(21:18 ~ 21:22).
  - 결과: `> Task :app:minifyR8DebugWithR8 FAILED` · `BUILD FAILED in 4m 39s` · 멈춘 글자:
    ```
    > 릴리스 유지 검사 실패(r8Debug): R8 결과에서 아래가 깨졌다 — 출시 빌드에서만 깨진다.
        com.google.mlkit.common.internal.CommonComponentRegistrar: CommonComponentRegistrar() — 결과물(dex)에 생성자 ()V 이(가) 없다(있는 것: [])
        com.google.mlkit.vision.common.internal.VisionCommonRegistrar: VisionCommonRegistrar() — 결과물(dex)에 생성자 ()V 이(가) 없다(있는 것: [])
        com.google.mlkit.vision.text.internal.TextRegistrar: TextRegistrar() — 결과물(dex)에 생성자 ()V 이(가) 없다(있는 것: [])
      proguard-rules.pro에 그 클래스 · 생성자만 좁게 유지 규칙을 더한다(패키지 통째 유지 금지).
    ```
  - 원복: `git checkout -- app/proguard-rules.pro` → 변경 0 · 커밋 0.
  - (21:07 첫 회차는 같은 조작이었으나 `FAILED` 줄 직후 Claude Code가 «시스템 메모리 부족»으로 명령을 끊어 오류 글자를 못 잡았다 → 증거로 쓰지 않음.)
- [x] ② **#92 종류를 잡는다는 근거 1줄(`release-keeps.txt`에 오른 클래스에 한해):** #92(출시 빌드에서만 글자 인식이 깨짐)는 R8이 ML Kit 등록기 생성자를 지워 생긴 것이고, 그 수정 줄을 지우면 이 검사가 바로 그 세 등록기 이름으로 `minify…WithR8`을 멈춘다 — 사용자의 `bundleRelease`도 같은 태스크를 지나므로 서명 번들 전에 멈춘다.
- [x] ③ 원복 뒤 양성 + 전체 시험: `gradle :app:minifyR8DebugWithR8 :app:testDebugUnitTest --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2g`(head 17cb9b4 · 21:23 ~ 21:34) → `BUILD SUCCESSFUL in 11m 49s` · 단위 시험 667 · 실패 0 · 오류 0 · 건너뜀 1. critic · `[GATE?]`는 아래 줄.
- 한계(critic 재채점 지적): 검사는 목록에 오른 클래스만 본다. 목록 밖에서 새로 이름으로 만들어지는 클래스(의존성을 올려 생긴 등록기 · 매니페스트 컴포넌트)는 사람이 목록에 더해야 잡힌다.
- critic 재채점(a7a7796) 6/10 NEEDS_REVISION — 중요 1: main 합침으로 들어온 #128(Play 앱 내 업데이트)의 매니페스트 액티비티 `com.google.android.play.core.common.PlayCoreDialogWrapperActivity`가 목록에 없었다 → `release-keeps.txt`에 1줄 더함(23줄). 더하기 전 21:23 회차 결과물에서 이미 살아 있음을 확인: 병합 매니페스트(r8Debug) 166줄에 있음 · mapping.txt에 이름 그대로 · dexdump `<init>` `()V`(PUBLIC CONSTRUCTOR). 경미 3건(②의 한정어 · 642/667 정본 표시 · 이 한계 줄)도 반영. **23줄로 검사를 돌린 빌드는 아직 0회** — ③의 양성 실행은 22줄 시점(17cb9b4)이다. 12-04 아침 `:app:minifyR8DebugWithR8 :app:testDebugUnitTest` 예정(결과를 이 줄 아래에 더한다). 실패하면 3차 PASS는 무효로 보고 다시 채점한다.
  - **23줄 실측(12-04 19:31 ~ 19:38 · head da38cae):** `gradle :app:minifyR8DebugWithR8 :app:testDebugUnitTest --console=plain --max-workers=2 "-Dorg.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8"` → exit 0 · `BUILD SUCCESSFUL in 6m 51s` · 로그 75줄 `릴리스 유지 검사(r8Debug): 23줄 모두 이름 · 생성자가 dex에 있음(dex 1개)`. 목록 비주석 줄 23. `testDebugUnitTest`는 UP-TO-DATE로 **다시 돌지 않았다** — `R8RulesPolicyTest.kt:52`가 `File("release-keeps.txt")`를 직접 읽지만 이 파일은 태스크 입력이 아니라서 Gradle이 바뀐 줄을 보지 못한다(`unit-test.yml` 주석의 같은 함정). 로컬 결과 XML 93개 합계 667 · 실패 0 · 오류 0 · 건너뜀 1은 12-03 21:33(22줄 시점)의 결과다. **23줄 시점의 시험 근거는 GitHub 검사**(`unit-test.yml`, `--rerun`) — head 078e63b에서 unit-test 통과(2m25s · LC 19:50 확인). 이 정정은 LC 게이트 지적(12-04 19:50)을 받아 적었다. 3차 PASS 유지 조건 충족(R8 검사 23/23 · 23줄 시점 시험 = CI 통과).
- critic 3차(4ab954d) 7/10 PASS — 병합 매니페스트 전체를 다시 대조해 이름으로 만들어지는 것 중 목록 밖 0. 경미 3건(23줄 실측 0 명시 · AGENT_STATUS 옛 값 · 체크리스트 6 요약)을 이 커밋에서 고침.
- 관찰 1(LC 요청 · 고치지 않음): 21:07 회차는 `gradle.properties` 그대로(-Xmx4g · workers 4) R8 단계에서 «시스템 메모리 부족»으로 끊겼고, 명령 앞에서만 -Xmx2g · workers 2로 낮춘 두 회차는 끝까지 갔다(HO-1129 §7에도 «기본 4g는 강제 종료» 기록). 당시 다른 창 사용량은 재지 않아 4g가 유일한 원인이라고는 못 한다. 워커 의견: 16GB PC에 창이 여럿 뜰 때는 파일을 낮추기보다 명령 앞 `--max-workers=2 -Dorg.gradle.jvmargs=-Xmx2g`가 맞다(혼자 돌 때는 지금 값이 빠르다) — CLAUDE.md «핵심 명령어»에 적을지는 사용자 결정.
- 실행 옵션은 명령 앞에만 줬다(`gradle.properties`의 `-Xmx4g` · workers 4 그대로). 끝난 뒤 이 창의 gradle 데몬을 PID로 내림(java 0).
