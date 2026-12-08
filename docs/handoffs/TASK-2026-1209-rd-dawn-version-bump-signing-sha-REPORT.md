# REPORT — 12-09 새벽 2라운드: 12-10 서명 대상 SHA 굳히기

발주: LC `TASK-2026-1209-rd-dawn-version-bump-signing-sha` (LC `life-coordinator-45`). 서명 · 업로드 · 콘솔 쓰기 · 유료 호출 · 에뮬레이터 0.

## 체크리스트 (발주서 완료 조건 번호)

- [x] 1. versionCode 5 · versionName 1.4 + 앱 안 «변경 이력» 1.4 줄 PR #145 → 전체 단위 시험 → `[GATE?]` → 머지 → 서명 대상 SHA 40자(LC에 보냄)
- [x] 2. `docs/SIGNING-DAY-2026-1210.md` U1 ~ U7 대조 · 문서 고침(이 PR)
- [x] 3. 측정 로그 줄 grep — `grep -rn "HandwritingFont ready" app/` → 0건(main `2916c18` · #143에서 빠짐)
- [x] 4. 프로덕션 신청 준비물 표(아래 §4)
- [x] 5. 추출 품질 3 ~ 5번 — 유료 호출 없이 좁힌 것(아래 §5)
- [x] 6. 묵은 작업 폴더 쓰임 표(아래 §6) · 지우기 0
- [x] 7. REPORT(이 파일 · #146) · `[CLOSE]`는 #146 머지 뒤 LC로

## 1. 버전 PR #145

- 가지 `chore/version-code-5-name-1-4` · 기준 main `2916c18`.
- 차이: `app/build.gradle.kts` 두 줄(4 → 5 · "1.3" → "1.4") + `SettingsScreen.kt` 변경 이력 «5번째 빌드(1.4)» 세 줄.
- 이력 줄을 넣은 까닭: 처음에는 발주서 문장대로 버전 두 줄만 넣었다 → 서명 날 문서 W1(«앱 안 변경 이력 줄»)과 어긋나 LC에 [ASK] → LC 답 «같이 넣는다»(따로 PR로 두면 머지하는 순간 서명 SHA가 바뀐다). 줄은 1.3(#129 `35cf413`) 뒤 main에 머지된 것 가운데 화면에 보이는 것만: #140 손글씨 글꼴 · #132 새 아이콘 · #136 인식 중 사진 바꾸기. 뺀 것: #127 · #134(빌드 검사) · #133(모델 이름) · #137(비트맵 회수) · 문서 PR.
- 출시 노트 초안(서명 날 문서 W1 · Play «출시 노트» ko-KR · 변경 이력과 같은 사실):
  ```
  <ko-KR>
  • 옮겨 적은 문장·내 메모·첫 화면의 앱 이름을 손글씨 글꼴로 보여 줍니다.
  • 앱 아이콘을 새 그림으로 바꿨습니다.
  • 글자를 읽는 중에 사진을 바꾸거나 지우면 앞 사진의 글이 편집창에 들어오던 문제를 고쳤습니다.
  </ko-KR>
  ```
- 전체 단위 시험(`gradle :app:testDebugUnitTest --max-workers=1 --no-parallel -Dorg.gradle.jvmargs=-Xmx2g`): 첫 이력 head 683 · 실패 0 · 건너뜀 1 · 8분 16초 → 문구 고친 head `1f148a7` 683 · 0 · 1 · 4분 15초. GitHub `unit-test` pass(3분 13초).
- critic(effort 기본 · 레포 critic 정의): 8/10 PASS · 경미 4건 — 가운뎃점 띄어쓰기 · «앱 이름»이 런처 이름으로 읽힘 · «지우면 … 새 사진에»가 사실과 조금 어긋남 → 3건 고침. 4번째(시험 근거 없음)는 위 수치로 닫음.
- LC 직독(05:0x): 둘째 줄 «(꺾쇠 안 «문장서랍»)» 풀이 빼기 → «• 앱 아이콘을 새 그림으로 바꿈»(앞 줄들은 큰따옴표를 쓰고 «꺾쇠»는 낯선 말) → 고친 head `198482c`에서 다시 시험: 683 · 0 · 1 · 5분 17초 · GitHub `unit-test` pass(4분 9초) · MERGEABLE / CLEAN.
- **머지(레포 위임 · `gh pr merge 145 --squash --match-head-commit 198482c…`)**: main `2ebc4933792c54bb66f373edfe0e041c3dc083c6` = **12-10 서명 대상**. 원격 가지 삭제(`gh api -X DELETE …/refs/heads/chore/version-code-5-name-1-4`) · 로컬 가지 삭제 · 남은 원격 가지 8개(`git ls-remote --heads origin`).
- 작업 폴더 `version-1-4`는 git 등록을 풀었으나 빌드 출력 폴더 일부가 «Filename too long» · 이 세션이 쓰는 중이라 빈 폴더 몇 개가 남음(내용 0 · 다음 창에서 지워도 됨).
- 첫 시험 실행은 41초 만에 «SDK location not found»로 멈췄다 — 새 워크트리에 `local.properties`가 없다. 메인 체크아웃의 파일(키 `sdk.dir` 하나)을 복사해 다시 돌렸다.

## 2. `docs/SIGNING-DAY-2026-1210.md` 사용자 줄 대조 (#145 머지 뒤 main 기준)

| 줄 | 판정 | 근거 |
|---|---|---|
| U1 | 그대로 됨 | 12-07 끝(점검 APK `bb11897`) — 그 뒤 정밀 분석 코드 변경 0(`git log bb11897..origin/main -- app/src/main/java/com/example/data/api/ …/data/ocr/GeminiTextExtractor.kt` → 0줄) |
| U2 · U3 | 그대로 됨 | 닫힘 · 변화 없음 |
| U4 | 고쳐야 함 → 고침 | 앞 조건 «측정 로그 PR · W1 머지 뒤» → «#143 · #145 머지(끝)». 서명 대상 SHA를 #145 머지 직후 알렸으므로 그 뒤 문서 커밋이 붙으면 «HEAD = origin/main»이 깨진다 → `EXPECT_HEAD`(`scripts/sign-release.sh:24`)와 W4 «SHA까지만 당김»으로 맞춤 |
| U5 | 고쳐야 함 → 고침 | 앞 조건 «W1 머지(versionCode 5)» → 끝(#145) |
| U6 · U7 | 그대로 됨 | 콘솔 쪽 · W6 · W7 몫 |

고친 다른 줄: 머리(3 · 5 · 6줄 — 그 위에 온 것 = #143 · #145 · 문서) · W0 · W1(끝) · W4(`git merge --ff-only <SHA>`로 SHA까지만 · reset 0 · 이미 앞서 있으면 코드 차이 0을 보이고 새 SHA를 알림) · W6(AAB 크기는 U5 서명 AAB의 글꼴 항목 압축 크기로) · U4(`git fetch` 선택) · §5 두 줄.

critic(문서 PR): 7/10 PASS · 중요 1(메인 체크아웃이 이미 SHA보다 앞설 때 W4에 길이 없음) · 경미 4(머리 «앱 코드 기준 `eda7df0`» · W6 잣대 없음 · U4 `git fetch` 불필요 · REPORT §3 건너뜀 · «초안» 꼬리) → 5건 모두 고침.

## 3. 측정 로그 줄

`grep -rn "HandwritingFont ready" app/` → 0건(main `2916c18` · #143에서 빠짐) → #145에 더할 것 없음.

## 4. 프로덕션 신청 준비물 (콘솔 쓰기 0)

| 묻는 것 | 답 초안이 있는 곳 | 1.4 판 뒤 고칠 것 |
|---|---|---|
| ① 테스터 모으기 쉬웠나 · ② 기능을 모두 써 보았나 · ③ 실제 사용자와의 차이 · ④ 받은 의견과 받은 길 | LC 답안지 `DRAFT-2026-1204-rd-production-application-answers.md` 1단계(사용자 답 12-05 반영 · 레포 밖) | 없음 |
| ⑤ 타겟층 · ⑥ 가치 제안 · ⑦ 첫해 설치 수 | 같은 답안지 2단계 · 문항 글자는 `docs/handoffs/TASK-2026-1203-rd-icon-apply-production-prep-REPORT.md` §7 ㉡ | ⑦ 범위 선택지 글자는 신청 화면이 열리는 날 콘솔에서 읽는다 |
| ⑧ 테스트에서 알게 된 것으로 바꾼 것 | 같은 답안지 3단계(1.1 ~ 1.3까지) | **1.4 한 문장 더**: 손글씨 글꼴(문장 · 내 메모 · 앱 이름) · 새 아이콘 · 인식 중 사진을 바꾸면 앞 사진 글이 들어오던 문제 수정(#145 변경 이력 줄과 같은 사실) |
| ⑨ 준비됐다고 보는 근거 | 같은 답안지 3단계 | **덧붙일 사실**: 12-07 사용자 폰 · 출시와 같은 R8 설정 빌드에서 정밀 분석 결과가 나옴(U1) · 전체 단위 시험 수치는 #145 head 값으로. Android vitals는 신청 날 콘솔에서 |

- **«14일 · 12명»을 읽는 곳**: Play Console › 대시보드 › «프로덕션 액세스 신청» 카드의 세 줄 — ✔ «비공개 테스트 버전 게시» · ✔ «12명 이상의 테스터가 비공개 테스트 참여를 선택» · «12명 이상의 테스터를 대상으로 14일 이상 비공개 테스트 실행» 줄의 «현재 N일 동안 참여를 선택한 테스터 N명»(12-03 7일 · 12-04 8일 → 12-10 14일 어림). 단추 «프로덕션 신청»이 켜지면 충족. 셈은 테스터 한 명씩 연속 14일(도움말 14151465) · 새 빌드를 올려도 다시 센다는 말은 도움말에 없다(`docs/store-listing/CLOSED-TEST-2026-11.md:25`).
- **신청 뒤 내보낼 판**: 12-10에 서명해 비공개 테스트에 올리는 versionCode 5(1.4) AAB를 그대로 쓴다. 승인 뒤 프로덕션 트랙에 같은 버전을 올리면 다시 서명하지 않는다 — 그 사이 main에 코드가 더 머지돼도 프로덕션 판은 1.4로 두고, 바꿀 것이 생기면 versionCode 6으로 새로 서명한다(서명 날 문서 U6 «고친 판은 versionCode 6으로»).
- 날짜 줄: 신청 검토 «일반적으로 7일 이내»(도움말) → 어림 12-17 · 그 뒤 프로덕션 출시 검토 기간 «모름»(`TASK-2026-1203-…-REPORT.md` §7 ㉣).

## 5. 추출 품질 ㉡ — 유료 호출 없이 좁힌 것

앞 창(12-08) 발주 3 ~ 5번은 REPORT에 결과가 없다(체크리스트 «다음 창»). 남은 실마리는 앞 창 인계 «㉡ 1순위 후보 = 지시문의 «보정 복원하여»». 코드만 읽어 더 좁힌 것:

| 후보 | 근거(main `2916c18`) | 낱말이 빠지는 꼴 | 가르는 법 | 고침 크기 |
|---|---|---|---|---|
| A 지시문이 고쳐 쓰기를 허락 | `GeminiApiClient.kt:92` «한글 텍스트로 보정 복원하여 정확히 추출» | 모델이 문장을 매끄럽게 다듬으며 낱말을 바꾸거나 뺀다 | 같은 사진 1장을 지시문 두 벌(지금 · «보정 복원» 뺀 판)로 비교 — **유료 호출 2회 필요**(어림 회당 약 14원 · #133 REPORT 셈) | 지시문 한 줄 |
| B 응답 조각 가운데 첫 조각만 씀 | `GeminiApiClient.kt:129-131` `parts.getJSONObject(0).getString("text")` — 나머지 `parts`는 버린다 | 답 글이 여러 text 조각으로 오면 뒤 조각의 글이 통째로 빠진다(서명 날 문서 U1이 «여러 조각이면 조각 수를 적는다»고 이미 의심) | **유료 호출 없이 반쯤 가를 수 있다**: 응답 파싱을 순수 함수로 빼고 조각 2개짜리 지어낸 응답으로 시험하면 «두 번째 조각이 버려짐»은 확정. 실제 응답이 여러 조각으로 오는지는 사용자 폰의 응답 조각 수 1회 실측이 있어야 가른다 | 파싱 함수 + 모든 text 조각 잇기(생각 조각 제외) |
| C 따옴표 · 백틱 벗기기 | `GeminiApiClient.kt:133-137` 앞뒤 한 글자씩만 | 낱말이 빠지지는 않는다(앞뒤 기호만) — 후보에서 뺀다 | — | — |

- 요청에 `includeThoughts`가 없다(`GeminiApiClient.kt:58` 은 `thinkingLevel`만) → 생각 조각은 응답에 오지 않는 것이 문서상 기본. B는 «답 글이 여러 조각으로 오는가»만 남는다.
- 결론: 유료 호출 없이 더 좁힐 수 있는 것은 B의 «버려짐» 확정 시험 하나다. 새 기능이 아니라 고침이지만 서명 대상 SHA를 굳히는 밤이라 **이번 판에는 넣지 않는다** — 1.4 뒤 draft 후보로 남긴다. A와 B의 실제 비중은 사용자 폰 실측(유료 · 사용자 손)이 있어야 가른다.

## 6. 묵은 작업 폴더 쓰임 (12-09 새벽 · 지우기 0)

git에 등록된 작업 폴더(이번 창이 만든 둘 제외 4개):

| 폴더 | 가지 | PR | main에 없는 커밋 | 원격에 안 올린 커밋 | 고친 파일 | 정션 |
|---|---|---|---|---|---|---|
| enclose4 | feat/enclosed-word-detector | #116 닫힘 | 8 | 0 | 0 | 0 |
| new-photo-cancel | fix/cancel-ocr-on-new-photo | #78 닫힘(#136이 대신함) | 3 | 0 | 0 | 0 |
| report-3 | docs/third-build-report | 없음 | 9 | 0 | 0 | 0 |
| report-4 | docs/fourth-build-first-piece-report | #121 닫힘 | 3 | 0 | 0 | 0 |

git에 등록되지 않은 폴더 18개(`git worktree list`에 없음 · `.git` 없음 · 정션 0):

| 꼴 | 폴더 | 크기 |
|---|---|---|
| 빈 폴더 | chip-balance · crop-fit · crop-fix · gemini-model · min-ci · report-5 · report-final | 0 |
| 빌드 찌꺼기만(`.gradle` 또는 `app/` 하나) | changelog · system-bars | 0MB 안팎 |
| 옛 작업 폴더가 지워진 뒤 남은 빌드 출력(`app` · `build` · `docs` 등 11 ~ 13항목) | agent-a9fc… · enclosure · r2-crop · r8-debug · r8-release · redesign-plan · second-build · shelf-start · tilted-lines | 35 ~ 108MB · 합 약 0.4GB |

- 등록 안 된 18개는 git이 모르는 폴더라 지워도 커밋을 잃지 않는다. 다만 발주서가 «지우기 0»이라 남긴다 — 지울지는 LC · 사용자 판단.
- 셈 명령: `git worktree list` · 폴더마다 `git rev-list --count origin/main..HEAD` · `@{u}..HEAD` · `git status --porcelain` · `gh pr list --head` · 정션은 PowerShell `Get-ChildItem -Recurse -Depth 3 -Attributes ReparsePoint`.

## 한 일 / 발견 / LC · 사용자에게 필요한 것

- **한 일**: #145 머지 → 서명 대상 main `2ebc4933792c54bb66f373edfe0e041c3dc083c6`(versionCode 5 · 1.4 · 변경 이력 3줄) · 서명 날 문서 W0 · W1 닫음 · W4 «SHA까지만 당김» · U 줄 대조 · 출시 노트 초안 · 신청 준비물 표 · ㉡ 후보 표 · 작업 폴더 표.
- **발견**: ① 발주서 «버전만»과 서명 날 문서 W1(«변경 이력 줄»)이 어긋남 → LC가 W1 쪽으로 정함. ② 서명 SHA를 알린 뒤 문서 커밋이 붙으면 «HEAD = origin/main»이 깨짐 → `EXPECT_HEAD` + `git merge --ff-only <SHA>`로 해결(reset 0). ③ 정밀 분석이 응답 첫 조각만 씀(`GeminiApiClient.kt:129-131`) — ㉡ 후보 B. ④ git이 모르는 묵은 폴더 18개 · 약 0.4GB. ⑤ 새 워크트리는 `local.properties`가 없어 gradle이 41초 만에 멈춘다.
- **필요한 것**: 사용자 — 12-10 직접 연 Git Bash 창에서 U4 · U5(`EXPECT_HEAD=2ebc4933792c54bb66f373edfe0e041c3dc083c6`). 워커 — 서명 직전 W4 · W5. LC · 사용자 판단 — 묵은 폴더 지우기 · ㉡ 후보 B draft를 1.4 뒤에 할지.
