# 4번째 빌드 첫 조각 · 시험 바탕 REPORT

> 창: reading-diary-3a · 보고처 LC `life-coordinator-c6` · 발주 TASK-2026-1129-rd-fourth-build-first-piece-test-base(origin:lc) · 시작 main `52c7e8a`
> PUBLIC 레포 — 책 이름 · 쪽 · 본문 · 사진 · 원본 파일 이름 0.

## 사용자 확인(쉬운 말)

1. **3번째 빌드 올리기 전에 폰으로 점검하기** — Drive apk 폴더의 `reading-diary-r8check-vc3-496dda3.apk`를 폰에 깔면 «문장서랍 점검» 아이콘이 하나 더 생겨요. Play에서 받은 «문장서랍»은 그대로 두세요(데이터가 섞이지 않아요). 점검 앱에서 10가지(앞 창 REPORT «아침 확인» 1번 목록)를 본 뒤 `! bash scripts/sign-release.sh` → LC에 «올려». 점검 앱에서만 책 검색이 안 되면 키 설정 탓이라 그 항목은 Play 앱으로 보면 돼요.
2. **4번째 빌드 스캔 실측 1장(아직 준비 중)** — 측정용 앱 «문장서랍 스캔»이 준비되면 LC가 알려요. 설정 맨 아래 «개발용 · 스캔 측정» → «지우기 없음»으로 11-28과 같은 쪽을 한 장 찍고, 폰 다운로드/문장서랍-스캔의 파일을 PC 기준 자료 폴더로 옮겨 주세요.
3. 고를 것 없음 — 이번 창의 결정은 모두 LC 게이트를 거쳤어요.

## 다음 창 인계(reading-diary-3a → 다음 · 2026-11-29 12:3x · 이 절이 정본)

1. main = **16a18c9**(#117 점검 앱 접미사 · #118 공용 TestRule). 3번째 빌드 «올릴 커밋»은 main head 어디서 서명해도 release 산출물이 52c7e8a와 같다(#117 · #118은 r8Debug 블록 · 시험만).
2. **#119**(#114 후속 · head eec1352 · ready): ㉠ ㉢ ㉣(위 끝 0.8H · 측정 표는 PR 본문) · critic 8/10 PASS 반영 · CI pass · LC 게이트 요청함 → «머지 가»를 받으면 `--match-head-commit eec13523478c56b4c9e2cc1c15a518e69da1e381`로 머지 위임. ㉡은 합성 견본만(LC 수용).
3. **#116**(네모 · 동그라미 · draft · 워크트리 `enclose4` head e7fb43e · CI pass): 변형 8행(윗줄 · 아랫줄 지우기 0.45H / 안 지움 · 위아래 띠 80% · 어두움 0.25 · 조합) + 놓친 어절 잉크 창 PNG(`RD_SPIKE_OUT/enclosure/` · 레포 밖)를 넣었다. **측정은 아직** — `RD_SPIKE_OUT='<기준 자료 부모 폴더>/golden-user-20261128/_overlay' bash scripts/measure-golden.sh '<기준 자료 부모 폴더>'`(경로는 **Windows 꼴(드라이브 문자:/…)** — git bash 꼴(/드라이브/…)로 넘기면 Java가 폴더를 못 찾고 측정 없이 통과한다). 각 묶음 `_results/measure.md`의 «둘레 다듬기 변형» 표 → u02 6 중 4 이상 + 기준 11장 · u01 · 테스터 오검출 0인 행이 있으면 기본값으로 · 게이트 요청 / 없으면 잉크 창 PNG를 보고 까닭 표로 draft 유지.
4. **#120**(스캔 측정 · draft · 워크트리 `scan-measure` · CI pass): 빌드 타입 `scanMeasure`(debug 코드 · 접미사 `.scan` · «문장서랍 스캔»). 남음: 메인 체크아웃이 아니어도 된다(디버그 키는 `debugConfig` → 루트 `debug.keystore` 필요 — 워크트리 복사는 이 창 권한에서 거부됐다 → **#120 머지 뒤 메인 체크아웃**에서 `gradle :app:assembleScanMeasure` → badging(`…readingdiary.scan` · «문장서랍 스캔») → Drive apk 폴더 `reading-diary-scan-<SHA>.apk` → 위 «사용자 확인» 2번을 LC로.
5. 운영: gradle은 시작 직전 여유 4GB 이상 · 시작/끝 LC 1줄 · 묶음 끝마다 자기 GradleDaemon만 PID로 내린다(`gradlew --stop` 금지 · 워커 0 확인). 팩폭관상 창의 K-FACE 계산 중에는 LC «잠깐». 워크트리 잔여(작업 중): `bend-params` · `enclose4` · `scan-measure` · `report-4`.

## 체크리스트(발주 완료 조건 번호)

- [x] 1. 계획 REPLY — 수용 · 순서 ① TestRule ② #114 관찰 ③ #116 ④ 측정용 빌드 ⑤ REPORT
- [x] 2. 서명 뒤 길 — 트랙으로는 없음(내부 테스트 옵트인 = 비공개 테스트 못 받음) → 대안: 점검 앱을 Play 설치본 옆에 깔기. **#117 머지 496dda3**(r8Debug 패키지 접미사 `.r8check` · 이름 «문장서랍 점검») → 점검 APK Drive 복사 · 사용자 손 3줄 LC 전달
- [x] 3. 공용 TestRule — **#118 머지 16a18c9** · 전체 3회 600개 실패 0(run1 · run2 d5e2d67 · run3 60b90f4 · 연속 아님 = 11:48 메모리 강제 종료) · critic 7/10 PASS 반영 · LC PASS · CI pass
- [~] 4. #114 관찰 — **PR #119** head 8c9a163 · ㉠ Params · ㉢ select 수준 합성 휜 줄 · ㉡ 합성 견본만(LC 수용) · ㉣ 위 끝 0.8H(8묶음 비악화 · 0.6H는 u02 틀 오검출 +1이라 버림) → critic · CI · 게이트
- [~] 5. #116 다듬기 — 검출기에서 잉크 창 떼기(`inkWindow`) · 변형 8행 · 놓친 어절 잉크 지도(레포 밖) → 측정 대기
- [~] 6. 측정용 빌드 — 가지 `feat/scan-measure-debug-build`: 디버그 빌드에만 문서 스캐너(16.0.0) · 설정 맨 아래 «개발용 · 스캔 측정» 카드(기본 지우기 없음 BASE · 필터 · 전체) → 다운로드/문장서랍-스캔/scan-<모드>-<시각>.jpg → 빌드 대기
- [x] 7. REPORT · WORKLOG · AGENT_STATUS + 인계(컨텍스트 약 50% · 다음 창 인계 절)

## 2. 서명 뒤 길(#117)

- 까닭: 내부 테스트에 옵트인한 사람은 비공개 테스트를 받지 못한다(Play 도움말 9845334 · `docs/store-listing/CLOSED-TEST-2026-11.md:18`). 사용자 폰은 비공개 14일 사용 기록 몫이라 내부 트랙을 먼저 쓸 수 없다.
- 점검 APK: main 496dda3 · `assembleR8Debug` EXIT 0 · badging `package …r8check` · versionCode 3 · 1.2 · label «문장서랍 점검».
- release 산출물: #117은 r8Debug 블록 · r8Debug 전용 리소스 · 시험만 바꿨다 → 496dda3에서 서명해도 52c7e8a와 같은 내용.
- 한계: 점검 앱은 빈 데이터로 시작한다. 네이버 키에 안드로이드 패키지 제한이 있으면 점검 앱에서만 책 검색이 안 될 수 있다(그때 ④는 Play 설치본으로).

## 6. 스캔 측정 빌드(draft PR #120)

사용자 손 순서(3줄 · 빌드 뒤 APK 이름을 채운다):
1. 폰 Drive apk 폴더에서 측정용 APK(`scanMeasure` 빌드)를 받아 설치한다 — 새 아이콘 «문장서랍 스캔»이 생긴다(Play 설치본 · «문장서랍 점검»과 따로 · 그 데이터 영향 0).
2. 설정 맨 아래 «개발용 · 스캔 측정» → «지우기 없음»으로 11-28과 같은 쪽을 1장(가능하면 «필터» · «전체»로 한 장씩 더). 폰 다운로드/문장서랍-스캔에 `scan-<모드>-<시각>.jpg`로 남는다.
3. 그 파일을 PC 기준 자료 폴더로 옮기고 LC에 «찍음» — 워커가 정답 파일을 붙여 일반 사진 · 갤럭시 스캔과 같은 표로 잰다.

## 3. 공용 TestRule

- 뿌리: 시험 안에서 직접 만든 `ReadingViewModel`이 ViewModelStore에 들지 않아 `onCleared`가 불리지 않는다 → viewModelScope의 Room Flow 수집이 다음 시험까지 살아 있다가 DB 닫기 · 표 이름 바꾸기에서 터지고, 그 예외가 뒤 시험의 `UncaughtExceptionsBeforeTest`로 보고됐다(2번째 빌드 FirstRunSafetyTest 진단과 같은 계열).
- 수리: `ViewModelCleanupRule`(order −10 = compose 규칙 바깥) · VM을 만드는 시험 26파일 전부가 `viewModels.keep(…)`을 거침 · `ViewModelCleanupPolicyTest`가 빠진 곳 0을 고정.
- `AddBookPageCountScreenTest`의 Choreographer 실패는 CI 로그에 스택이 없어(`Choreographer.java:119`만) 뿌리를 따로 확인하지 못했다 — 같은 수리 범위(남은 VM)로 닫히는지는 3연속 + CI로만 본다.
