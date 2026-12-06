# REPORT — 문장서랍에 «교보 손글씨 2020 박도연» 글꼴 넣기 (초안 · 진행 중)

발주: `life-coordinator/handoffs/TASK-2026-1204-rd-kyobo-handwriting-font.md` (LC `life-coordinator-d2`, 2026-12-04)
가지: `feat/kyobo-handwriting-font` (origin/main a14e88b에서 땀)

## 0-A. 12-06 19:3x 창(LC `life-coordinator-27` · 외출 무인 55분) 체크리스트

- [x] «수신» 1줄 (19:3x)
- [x] 범위 스위치 `-Pkyobo.scope=quote|quote_note|all`(BuildConfig.KYOBO_SCOPE · 기본 quote_note) + 넣는 자리 배선 · 커밋 07f06e8
- [x] APK 4벌(기준 = 글꼴 파일 없이 · ㉠ · ㉡ · ㉢) · APK 안 글꼴 sha256 = 원본 `d15c23b1…d5d0`
- [x] 첫 캡처 보고 (20:0x)
- [x] 1) 비교판 ㉠㉡㉢ × 1.0/1.5 + 기준 → 사진 폴더(레포 밖) `kyobo-font-20261205/`(board-fs1.0.png · board-fs1.5.png · shots/ 24장 · 레포 밖)
- [x] 2) 고른 판 = ㉡(§4)
- [x] 3) 없는 글자 빈 네모 0(§4 · missing-glyphs-b-fs1.0.png)
- [x] 4) 360dp · 1.5배 잘림 · 겹침 0 · 카드 수 전/후 같음(§4)
- [ ] 5) 켠 직후 글꼴 바뀜 — **에뮬레이터에서 보임(실패)**(§4) · 열림
- [~] 6) 설치 크기: APK 안 압축 합 +1,319,435 B(§4) · AAB 못 잼(열림)
- [x] 7) draft PR · *.otf/*.ttf 0 명령(§4)
- [x] 8) [GATE?] PR #140 head 08c2430 (20:5x)

## 4. 비교판 결과 (12-06 20:xx · 에뮬레이터 Pixel 8 API 36 · 창 없는 모드 · 소프트웨어 GPU)

조건: `wm density 480`(1080px → 폭 360dp) · 글자 크기 `font_scale` 1.0 / 1.5 · 판 4벌 = 기준(글꼴 파일 없이 빌드 = 지금 main과 같은 화면) · ㉠ `-Pkyobo.scope=quote` · ㉡ `quote_note` · ㉢ `all`. 시험 데이터는 지어낸 책 2권(«시험용 책 가/나») · 문장 9개. 에뮬레이터의 원래 앱 데이터는 백업 → 캡처 뒤 복원(cmp 같음).

**고른 판 = ㉡ 문장 + 내 메모 + 앱 이름.**
- ㉢은 날짜 · 쪽 · 탭 · 숫자 · 빈 화면 안내까지 손글씨라 작은 글자(9 ~ 12sp)가 가늘고 흐려 조작 글자를 읽기 어렵다(board-fs1.0 ㉢ 줄).
- ㉠은 밑줄 문장만 손글씨라 바로 아래 «내 메모»가 기기 글꼴로 남아, 서랍의 은유(남의 문장을 내 손으로 옮겨 적고 내 생각을 덧붙임)가 반쪽이 된다. ㉡은 첫 화면 앱 이름에서 손글씨 인상을 주고 조작 글자는 기기 글꼴로 남긴다.
- 문장 자리에서는 기울임 · 중간 굵기를 끄고 손글씨 한 굵기 그대로 쓴다(`inHandwriting` — 합성 기울임 · 굵기로 손글씨가 뭉개지는 것을 막음).

**넣은 자리(파일:줄은 PR diff)**: 책 상세 문장 카드 문장 · 메모(`BookDetailScreen`) · 기억 서랍 문장 · «나의 생각» · «그때 내 생각»(`KnowledgeDrawerScreen`) · 문장 찾기 문장 · 메모(`PhraseRecallScreen`) · 첫 화면 앱 이름(`DashboardScreen`). 나머지(단추 · 탭 · 날짜 · 쪽 · 설정 · 입력 칸 · 안내)는 기기 글꼴.

**없는 글자(조건 7)**: 지어낸 문장 `☕📚 書齋 «Hi!» 1·2·3 ― 끝…?`과 `1984년 봄, 書齋 … «Hello, world!» … ― … 3·4·5쪽 …` — ㉡ 1.0배에서 빈 네모 0(한자 · 그림 문자는 기기 글꼴로 대체, 숫자 · 영문 · « » ― … · 는 손글씨 글꼴 안에 있음). 캡처 `missing-glyphs-b-fs1.0.png`.

**배치(조건 8)**: 360dp · 1.5배 책 상세 첫 화면 — 기준 = 카드 2장 + 3번째 일부(3번째 위쪽 1944px) · ㉡ = 2장 + 3번째 일부(1932px). 1.0배 — 기준 · ㉡ 모두 3장 + 4번째 일부, 카드 위치 같음. 잘림 · 겹침 0. 1.5배의 «날짜 · / p.119» 두 줄 갈림은 기준에도 있는 기존 모습(이 PR과 무관). 1.5배 기준에서 말줄임(«모양으…»)이던 문장이 ㉡에서는 두 줄에 다 들어간다(손글씨 글자 폭이 좁음).

**첫 화면(조건 9) — 실패 · 열림.** 60초 화면 기록(10fps 프레임 · 제목 자리 픽셀 차이): 스플래시가 끝난 프레임 264에서 제목이 **기기 굵은 글꼴**로 먼저 그려지고, 프레임 291(약 2.7초 뒤)에 손글씨로 바뀐다(`launch/f_264.png` → `f_291.png`). 이 에뮬레이터는 콜드 스타트 자체가 27초(am start -W WaitTime 27156)라 400ms 상한을 넘긴 것으로 보이며, 실기기 값은 모른다. 실기기 확인 방법: 실기기에서 `adb shell screenrecord`로 콜드 스타트를 찍어 같은 프레임 비교를 하거나, 글꼴 준비에 걸린 ms를 로그로 남겨 상한과 견준다. 실기기에서도 보이면 대안: 상한을 늘림 / 준비 전에는 손글씨 자리를 그리지 않음(빈칸 → 나타남) / 첫 화면 앱 이름은 이미지로.

**설치 크기(조건 10)**: APK 안 글꼴 항목 = 4,917,112 B → 압축 1,319,435 B. 디버그 universal APK 항목 압축 합: 기준 21,336,833 B → ㉡ 22,656,268 B = **+1,319,435 B**(1.26 MiB · 상한 1.5MB 안). 디버그 APK 파일 크기 자체는 증분 패키징 때문에 거의 같게 나와(22,785,818 vs 22,785,904) 크기 비교에 쓰지 않음. AAB(`bundleDebug`)는 메모리 여유(4GB 기준선 근처)로 이번 창에서 못 잼 — 열림.
APK 안 글꼴 sha256 = `d15c23b18c2c7daf9d7c52f30eec7e6042389e15116a2db6cc3ae183794dd5d0` = 공식 배포 파일(조건 4).

**레포에 글꼴 파일 0(조건 2)**: `git log --stat --format=%h origin/main..HEAD | grep -ciE '\.(otf|ttf)\b'` → `0` · `git log --name-only --format= origin/main..HEAD | sort -u` → 글꼴 파일 0(바뀐 파일 10개 전부 .kt · .kts · .md · .gitignore).

**시험**: `gradle :app:testDebugUnitTest --tests com.example.KyoboFontPolicyTest` exit 0 · TEST xml tests="7" failures="0"(새 시험 3: 범위 이름 · 넣는 자리 배선 · `inHandwriting`). 전체 스위트 · 변이는 이번 창에서 못 돌림(메모리) — 열림.

## 0-0. 12-05 낮 (LC `life-coordinator-e9` 발주 · 무거운 실행 0 구간)

- [x] origin/main b3898e0(#133) 합침 — 충돌 0.
- [x] 섞여 있던 «검사 붙을 태스크 없으면 실패» 줄(`build.gradle.kts` afterEvaluate · `KyoboFontPolicyTest.releaseKeepCheckFailsWhenItsTaskIsMissing`)을 이 가지에서 뺌 → 따로 PR #134(1 PR = 1 의도).
- [ ] K-FACE 뒤: 컴파일 · 단위 시험 · 변이 · 비교판 · APK 안 sha256 · 크기(순서표 = `docs/SIGNING-DAY-2026-1210.md` §4).

## 0. 이 창 체크리스트 (LC 12-04 19:3x 메시지 몫 — 오늘 밤)

- [x] 1. 첫 [INFO] (19:31 보냄)
- [x] 2. #127 23줄 검사 실측 → [GATE?] → LC PASS → 문서 2곳 정정 → [MERGED] 2a157d3
- [x] 3. #132 detach 빌드 exit 0 · main 복귀 · 캡처 4장 → [GATE?] head 2e4a33d (20:0x)
- [x] 4. 콘솔 읽기 2건 (8일 · 12명 / 12-02 게시) 보냄
- [x] 5. 21:45 프로세스 0 확인 → «밤 준비 끝» — K-FACE가 21:02에 먼저 시작해 21:04에 실측 · 보냄(java · gradle · emulator · qemu · adb 0 · node 1과 chrome은 다른 창 · 사용자 것)
- [x] 글꼴 설계 요지 [INFO] (20:0x) · [ASK] 파일 받기 사용자 확인

## 0-1. 설계 요지 (12-04 19:5x · 쓰기만 · 구현 전)

**사용 조건(완료 조건 1 · 진행 중).** 2차 출처 산돌구름 `https://www.sandollcloud.com/free-font/17590/Kyobo-Handwriting-2020`(12-04 읽음, «라이선스 원문»):
- «교보 손글씨 2020 박도연 서체는 개인 및 기업 사용자를 포함한 모든 사용자에게 무료로 제공되며,» «인쇄물, 웹, 모바일, 광고물, 영상자료 등 다양한 영역에서 사용 가능합니다.»
- «교보 손글씨 2020 박도연 서체는 수정 및 변경(디지털 포맷 변경), 개작, 개명, 재배포, 유료양도, 재판매를 금지합니다.»
- 요약표 «임베딩 | 웹사이트 및 프로그램 서버 내 폰트 탑재, E-book 제작 | 사용 가능» · 표기 의무 조항 없음.
- 공식 교보 페이지 `https://store.kyobobook.co.kr/handwriting/font/`는 연도 탭(2020 박도연 포함)이 있으나 글자로 읽힌 것은 2025 탭뿐 — 2020 탭 원문은 브라우저로 다시 읽는다.
- **공식 원문(정본)** `https://store.kyobobook.co.kr/handwriting/font` → «2020 박도연» 탭 → «라이선스 보기» 창(2026-12-04 19:4x 브라우저로 읽음):
  - 탭 본문: «개인 및 기업 사용자를 포함한 모든 사용자에게 무료로 제공되며, 인쇄물, 웹, 모바일, 광고물, 영상자료 등 다양한 영역에서 사용 가능합니다. 자세한 내용은 라이선스에서 확인하시기 바랍니다.» · 단추 «TTF 윈도우용» «OTF 맥용» «라이선스 보기».
  - 유의사항: «교보 손글씨 2020 박도연 서체는 수정 및 변경(디지털 포맷 변경), 개작, 개명, 재배포, 유료양도, 재판매를 금지합니다. 또한 당사의 이미지를 훼손할 수 있는 불법 사이트나 허위과장광고, 기타 공서양속에 반하는 인쇄/광고물에 사용을 금지합니다.» · «교보 손글씨 2020 박도연 서체를 사용한 인쇄물, 광고물(온라인 포함)의 이미지는 캠페인 홍보를 위해 활용될 수 있습니다.»
  - 서체 사용 범위(카테고리 | 사용범위 | 사용가능 여부): 인쇄 O · CI/BI O(«단, 서체는 임의로 수정할 수 없으며, 배포한 형태 그대로 사용») · 웹사이트(«웹페이지, 광고배너, 메일, 웹툰, E-카탈로그» «웹서버용 폰트») O · 영상 O · **디바이스(«모바일, MP3, PMP, 내비게이션, 셋탑박스, 게임기 등 디바이스 내 탑재» «어플리케이션 GUI디자인 등» «점검판 및 안내시스템, ATM기기 등») O** · 서버 O · eBook O · **임베딩(«폰트파일 임베딩 서비스») O** · 기타(«직접 판매 목적의 이미지 제작(2차 제작결과물 포함)» «스탬프, T셔츠 등 서체 디자인이 직접 활용된 상품 제작») O.
  - 출처 · 저작권 표기 의무 조항: 없음.
- **LC 보강과 대조: 다른 점 0** — 상업 무료 · 디바이스 내 탑재 · 어플리케이션 GUI · 임베딩 O / 수정 · 디지털 포맷 변경 · 개명 · 재배포 금지 · 표기 의무 없음이 모두 같다. 2차 출처(산돌) 표의 «임베딩 = 서버 내 탑재» 문구는 공식 표와 달라 정본은 공식 표로 본다. 구현 제약: 파일 바이트 · 파일명 그대로(TTF↔OTF 변환 · 서브셋 · 개명 0) · 공개 레포 커밋 0(= 재배포).

**글꼴 파일을 레포 밖에 두는 방법.**
- 자리: 레포 밖 로컬 폴더(기본 `~/.reading-diary-fonts/`, `local.properties`의 `kyobo.font.path` 또는 환경변수로 바꿀 수 있음). 파일 이름 · 바이트는 받은 그대로(개명 · 변환 · 추림 0).
- 빌드: Gradle이 그 파일을 `build/generated/kyoboFont/assets/fonts/<원래 파일명>`으로 복사하고 `androidComponents.onVariants`로 변형의 assets 소스에 붙인다. `res/font`는 소문자 파일명을 강요해 «개명»이 되므로 쓰지 않는다 → Compose `Font(path, assetManager)`.
- 레포 안 흔적 0: `.gitignore`에 `*.otf` `*.ttf` · PR 커밋 전부 `git log --stat`로 확인.
- 파일이 없을 때: debug · 단위 시험 · CI(`unit-test.yml`)는 기기 글꼴로 진행(경고 1줄) · `release`/`bundleRelease`는 «교보 글꼴 파일 없음: <자리> — 레포에 넣지 않는 파일이라 로컬에 두어야 함» `GradleException`으로 멈춤 · 빌드 때 sha256을 기대값과 대조(다르면 release 멈춤).
- R8: assets는 R8 대상이 아니다(리소스 축소도 assets는 건드리지 않음) — #127 검사 목록과 무관, release 결과물에서 assets 존재를 실측.

**넣는 자리 · 깜빡임.**
- LC 가정(문장을 읽는 자리 · 비교판 ㉠㉡㉢) 수용. 조작 글자는 기기 글꼴. `Type.kt` 전역 교체(㉢)는 비교판용으로만 그림.
- 첫이름 결함 ① 대응: `Typeface`로 묶지 않고 `FontFamily(Font(path, assets, FontWeight.Normal))` 한 굵기 — 굵게 요청은 합성 굵기임을 시험으로 고정.
- ②③ 대응: 앱 시작 때 `Dispatchers.IO`에서 `FontFamilyResolver.preload`를 끝낸 뒤 첫 프레임(이미 쓰는 스플래시가 있으면 그 유지 조건에, 없으면 `setContent` 전 짧은 대기 상한) — 에뮬레이터 화면 기록으로 확인.

## 1. 글꼴 발주 완료 조건 (12)

- [x] 1. 사용 조건 원문 대조 (공식 원문 · LC 보강과 다른 점 0)
- [~] 2. 글꼴 파일 레포 0 · .gitignore (gitignore · 시험 씀 · `git log --stat` 확인은 PR 때)
- [ ] 3. 파일 없는 환경: CI 초록 · release는 까닭 적힌 오류
- [~] 4. sha256 원본 = 앱 안 (원본 d15c23b1… 기록 · APK 안 대조는 빌드 뒤)
- [ ] 5. 비교판 ㉠㉡㉢ × 1.0/1.5
- [ ] 6. 고른 판 구현 · 자리 목록
- [ ] 7. 없는 글자 대체 캡처
- [ ] 8. 360dp · 1.5배 잘림 0 · 카드 수 전/후
- [~] 9. 첫 화면 글꼴 메인 스레드 밖 · 깜빡임 0 (코드 cae3806 · MainActivity holdFirstFrameForHandwritingFont · 컴파일 · 에뮬레이터 기록은 내일)
- [ ] 10. 설치 크기
- [ ] 11. 시험 · 변이 · R8
- [ ] 12. critic → checks → REPORT/WORKLOG/AGENT_STATUS → [GATE?]

## 2. 글꼴 파일 (12-04 20:18)

- 받기: 사용자가 rd 창에 직접 «교보 글꼴 받아도 됨»(20:1x) → 공식 페이지 «2020 박도연» 탭 «OTF 맥용» · 로그인 · 결제 · 약관 0.
- 파일: `KyoboHandwriting2020pdy.otf` · 4,917,112 B(LC 낮 기록과 같음) · sha256 `d15c23b18c2c7daf9d7c52f30eec7e6042389e15116a2db6cc3ae183794dd5d0` · 자리 `~/.reading-diary-fonts/`(이름 · 바이트 그대로).
- 실수 1(기록): 첫 클릭 때 탭이 2025로 남아 «2025 이유빈» OTF가 함께 받아졌다 → 쓰지 않고 바로 지움. 중복 2020 사본도 지움.

## 3. 코드 (20:2x · 쓰기만, 컴파일 · 시험은 내일 [HEAVY?] 뒤)

- `.gitignore`: `*.otf` `*.ttf`(대문자 포함).
- `app/build.gradle.kts`: `CopyKyoboFont` 태스크(변형마다) → `build/generated/kyoboFont/<variant>/fonts/<원래 이름>` · `variant.sources.assets.addGeneratedSourceDirectory` · release만 파일 필수(없거나 sha256 다르면 «어디서 받아 어디에 두는가»를 적은 GradleException) · 그 밖은 경고 1줄 뒤 기기 글꼴 · `minifyReleaseWithR8` 태스크가 없으면 설정 단계에서 실패(LC 관찰 ㉠).
- `ui/theme/HandwritingFont.kt`: `pickAsset`(순수) · `family(assets)` = `FontFamily(Font(path, assets, Normal))` 또는 null.
- `KyoboFontPolicyTest`: 레포 안 글꼴 파일 0 · .gitignore · 배선 4줄 · pickAsset.
- 남은 것: 넣는 자리(비교판 뒤) · 메인 스레드 밖 preload · 변이(배선 되돌리면 빨강) · APK 안 파일 sha256 대조 · 설치 크기 · R8 release assets 확인.
- 첫 화면 설계(내일 구현): 앱에 스플래시 라이브러리가 없다(`MainActivity.kt:64` onCreate → `:74` setContent). 의존성을 더하지 않고 onCreate에서 `Dispatchers.IO`로 `HandwritingFont.family(assets)` + `createFontFamilyResolver(this).preload(…)` → 끝날 때까지 `decorView`의 `OnPreDrawListener`가 false(상한 400ms, 넘으면 기기 글꼴로 그리고 글꼴은 다음 화면부터) — 첫 프레임 전에 글꼴이 정해져 바뀜이 보이지 않게. 에뮬레이터 화면 기록으로 확인.

## 5. LC 1차 게이트(조건부) 뒤 — A ~ F (12-06 21:xx)

- **A 닫음** — REPORT의 글꼴 자리 줄(계정 이름이 든 경로)을 `~/.reading-diary-fonts/`로, 사진 폴더 경로를 «사진 폴더(레포 밖)»로 바꿈(6480e14) · PR 본문도. 계정 경로는 399a1da(12-04)부터 이 가지 원격 이력에 있다 — 이력은 고치지 않음(강제 푸시 0). main의 같은 꼴 2파일은 따로 #141.
- **B 닫음** — 빠진 자리 2곳을 넣음(722953d): 문장 찾기의 접힌 발췌(`PhraseRecallScreen` «…» 3줄 · 찾은 말 강조 굵게 + 배경은 표시용으로 유지) · 기억 서랍 찾기 결과의 발췌(`KnowledgeDrawerScreen` `record.excerpt`). 시험 개수 고정(문장 찾기 문장 2 · 기억 서랍 문장 2).
  - 남긴 자리(기기 글꼴): 기록 고치기 화면의 입력 칸 · 밑줄 고르기 미리보기(`UnderlinePreselectPanel`) — 입력 · 조작 글자. «글로 공유하기»(`OcrDiaryScreen` ACTION_SEND)는 일반 글만 나가 글꼴이 실리지 않는다 · 마크다운 내보내기(`MarkdownExport`)도 글자 파일이라 글꼴 없음.
- **C 닫음** — 범위 스위치 권고: LC 안에 동의 — 12-08 사용자 결정 뒤 고른 범위만 남기고 `KYOBO_SCOPE` · `Scope` · `Typography.inHandwriting`(ALL 길)을 걷는 커밋을 머지 전에 넣는다. `HandwritingFont.kt` 머리 주석을 «손글씨 자리는 굵기 · 기울임 Normal 고정(예외: 찾은 말 강조)»으로 맞춤.
- **D**
  - 전체 단위 시험: `gradle :app:testDebugUnitTest` → tests 681 · failures 0 · errors 0 · skipped 1(앞 678 + 새 3 · 지운 시험 0) — B 고친 뒤 다시 돌려 같은 값.
  - 변이 2건 빨강: ① `BookDetailScreen` 문장 배선 `.inHandwriting(quoteFont())` 뺌 → «상세 문장 카드: 문장 · 메모 expected:<1> but was:<0>» ② `LocalHandwritingFont provides null` → «글꼴을 화면 트리에 내려 주지 않는다». 되돌린 뒤 `git status` 깨끗 · 정책 시험 7 · 실패 0.
  - R8 release assets · AAB 크기: **못 함** — `bash scripts/measure-r8.sh`(서명 없는 `bundleReleaseR8Check`) 실행 줄이 자동 권한 분류기에 거부됨. 멈출 곳 (b)대로 다른 길로 돌아가지 않음. 사용자 손: `! bash scripts/measure-r8.sh` 뒤 `unzip -l app/build/outputs/bundle/releaseR8Check/app-releaseR8Check.aab | grep fonts/`.
  - critic · `gh pr checks`: 아래.
  - critic 1회(12-06): 6/10 NEEDS_REVISION · 심각 0. 반영 → ① 기억 서랍 «책 사이의 연결» 원문 · 메모에 손글씨(빠진 자리) ② 시험이 `loadHandwritingFont()` 호출 · 비움 배선 고정 ③ 파일 없는 release 실패 · Roborazzi 실행 기록(아래) ④ 교보 파일은 이름이 정확히 같을 때만 고름 · 빌드도 개명 사본 거부 ⑤ 안 쓰는 import. 남김(경미): «나의 생각: » · «메모: » 접두어도 손글씨 · 서랍 머리의 앱 이름은 기기 글꼴 · 회전 때 다시 읽음(비움 상한 안).
  - 파일 없는 release: `KYOBO_FONT_PATH=<없는 곳> gradle :app:copyReleaseKyoboFont` → «교보 글꼴 파일이 없다: …» · EXIT=1.
  - 41fb74f 뒤: `gradle :app:testDebugUnitTest :app:verifyRoborazziDebug` → EXIT=0 · tests 682 · failures 0 · errors 0 · skipped 1(새 시험 1). 변이(앱 이름 비움 배선 뺌) → `titleIsNotDrawnInTheDeviceFontWhileTheFontLoads` 빨강 → 되돌림.
- **E 닫음(설계 바꿈)** — 글꼴 읽기 + preload 콜드 3회(같은 에뮬레이터) = 1,485 / 1,260 / 2,946 ms → 400ms 상한 밖. LC 안 수용: 첫 프레임 잡기를 걷고, 읽는 동안(상한 `PENDING_CAP_MS` 3초) 앱 이름 자리를 투명하게 비워 두었다가 준비되면 손글씨로 나타낸다. 다시 잰 콜드 스타트 기록(10fps): 첫 앱 프레임 f_327부터 f_343까지 제목 자리 빈칸(부제 «전체 내역»은 보임) → f_344에 손글씨로 나타남 · **기기 글꼴 제목 프레임 0**. 깊은 화면의 문장 · 메모는 비우지 않음(첫 화면에서 눌러 들어가야 열리고, 읽기 상한 안에 들어갈 일이 드묾 — 상한 밖이면 기기 글꼴 → 손글씨로 바뀜).
  - 초 단위의 까닭(새 측정 없이 아는 범위): 4.9MB CFF(.otf) 한글 글꼴을 Typeface로 만들 때 파일 전체를 읽고 해석하는 값이 대부분으로 본다. 글꼴 항목은 APK 안에서 Deflate 압축(4,917,112 → 1,319,435 B · `unzip -v`로 확인)이라 AssetManager가 읽을 때 4.9MB를 푸는 값도 들어 있다(둘의 몫은 안 나눠 잼).
- **F 닫음** — ㉠ 1.0배 첫 화면 다시 찍음(책 2권) · 판 머리 3줄 · 줄 이름 넓힘. LC 직독 확인.
- **G 닫음** — 손글씨 자리 크기 1.15배(줄 높이 같이, `HandwritingFont.SIZE_BOOST`). 판 두 장 맨 아래 줄 «㉡ + 손글씨 자리 1.15배». 책 상세 첫 화면 카드 수 전/후: 1.0배 3장 + 넷째 일부 → 같음 · 1.5배 2장 + 셋째 일부 → 같음. 360dp 잘림 · 겹침 0(눈으로 확인). 1.5배의 날짜 · 쪽 줄바꿈은 원래 있던 것.

## 6. PASS-관찰 뒤 마무리 3건 (12-06 22:xx)

- **1 깊은 화면** — 문장 · 메모 자리는 비우지 않는다. 까닭: 책 상세는 읽으러 들어간 화면이라 최대 3초 빈 카드가 글꼴 바뀜보다 나쁘고, 첫 앱 프레임에서 글꼴 준비까지 에뮬레이터 1.7초 안에 책을 눌러 들어가는 경우만 해당한다. **앱 이름이 나타날 때 «전체 내역» 밀림**: 기록 f_343 → f_344에서 2px(360px 폭 · 약 2dp) 밀림 확인 → 비운 동안에도 손글씨 크기 · 줄 높이(`reserveNoteSlot`)로 자리를 잡게 고침 · 시험 고정(줄 높이 같음 + 배선 1곳). 다시 기록은 에뮬레이터를 띄우지 않아 안 함(M3 titleMedium 줄 높이 24sp가 지정돼 있어 줄 상자 높이 = 줄 높이 × 1.15로 같아짐).
- **2 크기 서술** — 지금 있는 APK `unzip -v`: `assets/fonts/KyoboHandwriting2020pdy.otf` Length 4,917,112 · **Defl:N** · Size 1,319,435(73%). §4(압축 +1,319,435 B)가 사실, E 절 «무압축» 서술이 틀려 고침. 워커 안: 상한 1.5MB는 **내려받기 크기**(Play가 AAB에서 만든 APK · 압축된 크기)로 본다 — 사용자가 체감하는 것이 그것. 확정 수는 `measure-r8` 뒤 AAB 안 항목 압축 크기로.
- **3 `Log.i`** — 수용: 사용자 폰 측정(머지 날 조건 ④)까지 두고, 범위 스위치 걷는 커밋에서 같이 뺀다. 로그는 `ready` · `ms`만이라 기기 밖으로 나가는 것 0.

## 7. 사용자 결정 뒤 (12-06 22:xx)

- 사용자 «넣는다 ㉡»(LC 경유 · 크기 보정 1.15배 포함 가정). 범위 스위치를 걷음: `-Pkyobo.scope` · `BuildConfig.KYOBO_SCOPE` · `HandwritingFont.Scope` · `Typography.inHandwriting`(ALL 길) · MainActivity의 테마 겹 · 범위 판단(`hideWhilePending`) 삭제 → 메모 · 앱 이름 자리는 늘 손글씨. 시험 `scopeSwitchIsGone`가 다시 들어오지 않게 고정. 측정 로그 `Log.i("HandwritingFont", …)`는 사용자 폰 확인(머지 날 조건 ④)까지 둔다.
- **measure-r8(사용자 직접 지시 · 가지 00393d3)**: BUILD 성공 · missing_rules 없음 · AAB 7,387,830 B(상한 10,400,000 아래) · R8 release에 `base/assets/fonts/KyoboHandwriting2020pdy.otf` 남음(4,917,112 B · CRC a6c4d737 = APK 안과 같음 → 바이트 그대로) · AAB 안 압축 1,190,701 B = 글꼴로 늘어난 내려받기 크기 어림 **+1.19MB**(상한 1.5MB 안). main 기준 AAB 값은 안 잼 — 글꼴 항목 크기로 갈음.
- #141 머지 05302a2(LC [GO] · 사용자 «141 머지»).
- **조건 ④ 사용자 폰(무선 디버깅 · 갤럭시 S24 · 12-06 23:3x)**: Play 설치본(`com.woodpeckerai.readingdiary` vc4)은 Play 서명이라 건드리지 않고, 옆에 깔린 시험용 `…readingdiary.r8check`(vc3 · 디버그 서명 c5791e8d)에 24730dc의 `r8Debug` 판(vc4 · 글꼴 든 APK)을 `install -r`로 덮어 설치 → Success · 서명 같음 · firstInstallTime 그대로(11-29) = 데이터 유지 · 앱 데이터 크기 1,134,592 B 전후 같음 · Play 설치본 lastUpdateTime 12-03 그대로. 12-09 점검 APK(vc4 · 같은 디버그 서명)는 그대로 덮어 깔 수 있음.
  - 콜드 3회 `HandwritingFont ready=true ms=` **26 / 18 / 21** (TotalTime 198 / 190 / 171 ms) — 에뮬레이터(1.3 ~ 2.9초)와 달리 빈 자리가 사실상 보이지 않음.
  - 3회째 화면 기록(10fps): 앱이 열리는 첫 프레임(f_019, 열림 애니메이션 중)부터 제목이 손글씨 · **기기 글꼴 제목 프레임 0**. 사진 폴더(레포 밖) `kyobo-font-20261205/phone/`.
