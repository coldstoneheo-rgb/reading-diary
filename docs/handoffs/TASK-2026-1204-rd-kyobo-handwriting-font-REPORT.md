# REPORT — 문장서랍에 «교보 손글씨 2020 박도연» 글꼴 넣기 (초안 · 진행 중)

발주: `life-coordinator/handoffs/TASK-2026-1204-rd-kyobo-handwriting-font.md` (LC `life-coordinator-d2`, 2026-12-04)
가지: `feat/kyobo-handwriting-font` (origin/main a14e88b에서 땀)

## 0-0. 12-05 낮 (LC `life-coordinator-e9` 발주 · 무거운 실행 0 구간)

- [x] origin/main b3898e0(#133) 합침 — 충돌 0.
- [x] 섞여 있던 «검사 붙을 태스크 없으면 실패» 줄(`build.gradle.kts` afterEvaluate · `KyoboFontPolicyTest.releaseKeepCheckFailsWhenItsTaskIsMissing`)을 이 가지에서 뺌 → 따로 PR #134(1 PR = 1 의도).
- [ ] K-FACE 뒤: 컴파일 · 단위 시험 · 변이 · 비교판 · APK 안 sha256 · 크기(순서표 = `docs/SIGNING-DAY-2026-1210.md` §3).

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
- 파일: `KyoboHandwriting2020pdy.otf` · 4,917,112 B(LC 낮 기록과 같음) · sha256 `d15c23b18c2c7daf9d7c52f30eec7e6042389e15116a2db6cc3ae183794dd5d0` · 자리 `C:\Users\colds\.reading-diary-fonts\`(이름 · 바이트 그대로).
- 실수 1(기록): 첫 클릭 때 탭이 2025로 남아 «2025 이유빈» OTF가 함께 받아졌다 → 쓰지 않고 바로 지움. 중복 2020 사본도 지움.

## 3. 코드 (20:2x · 쓰기만, 컴파일 · 시험은 내일 [HEAVY?] 뒤)

- `.gitignore`: `*.otf` `*.ttf`(대문자 포함).
- `app/build.gradle.kts`: `CopyKyoboFont` 태스크(변형마다) → `build/generated/kyoboFont/<variant>/fonts/<원래 이름>` · `variant.sources.assets.addGeneratedSourceDirectory` · release만 파일 필수(없거나 sha256 다르면 «어디서 받아 어디에 두는가»를 적은 GradleException) · 그 밖은 경고 1줄 뒤 기기 글꼴 · `minifyReleaseWithR8` 태스크가 없으면 설정 단계에서 실패(LC 관찰 ㉠).
- `ui/theme/HandwritingFont.kt`: `pickAsset`(순수) · `family(assets)` = `FontFamily(Font(path, assets, Normal))` 또는 null.
- `KyoboFontPolicyTest`: 레포 안 글꼴 파일 0 · .gitignore · 배선 4줄 · pickAsset.
- 남은 것: 넣는 자리(비교판 뒤) · 메인 스레드 밖 preload · 변이(배선 되돌리면 빨강) · APK 안 파일 sha256 대조 · 설치 크기 · R8 release assets 확인.
- 첫 화면 설계(내일 구현): 앱에 스플래시 라이브러리가 없다(`MainActivity.kt:64` onCreate → `:74` setContent). 의존성을 더하지 않고 onCreate에서 `Dispatchers.IO`로 `HandwritingFont.family(assets)` + `createFontFamilyResolver(this).preload(…)` → 끝날 때까지 `decorView`의 `OnPreDrawListener`가 false(상한 400ms, 넘으면 기기 글꼴로 그리고 글꼴은 다음 화면부터) — 첫 프레임 전에 글꼴이 정해져 바뀜이 보이지 않게. 에뮬레이터 화면 기록으로 확인.
