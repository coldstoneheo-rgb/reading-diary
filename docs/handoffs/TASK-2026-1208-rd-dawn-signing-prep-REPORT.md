# REPORT — 12-08 새벽 2라운드: 12-10 서명 날 준비 점검 (초안 · 작업 중 갱신)

발주: LC `TASK-2026-1208-rd-dawn-signing-prep-extract-quality` · 순서 2 → 1 → 6 (LC 안 수용) · 3 · 4 · 5는 다음 창.

## 체크리스트 (발주서 완료 조건 번호)

- [ ] 1. 측정 로그 줄 빼기 PR — 코드 · 시험 커밋 끝(가지 `chore/drop-font-timing-log`), gradle은 LC «가» 대기
- [x] 2. 서명 날 문서 대조(아래 표) + 문서 고침 — 이 PR
- [ ] 3. 품질 ㉠ ㉡ 원인 표 — 다음 창
- [ ] 4. ㉡ 가르는 시험(저장 응답 · 모의) — 다음 창
- [ ] 5. draft PR 또는 실측 1쪽 — 다음 창
- [ ] 6. 묵은 작업 폴더 5개 쓰임 표

## 2. `docs/SIGNING-DAY-2026-1210.md` 사용자 줄 대조 (main `eda7df0` 기준)

| 줄 | 판정 | 근거 |
|---|---|---|
| U0 | 고쳐야 함 → 닫음 | 비교판은 12-06에 찍힘(`docs/handoffs/TASK-2026-1204-rd-kyobo-handwriting-font-REPORT.md` 12 · 21줄) · #140 머지 |
| U1 | 고쳐야 함 → 끝 | 12-07 사용자 폰 점검에서 «정밀 분석» 결과가 나옴(LC 발주서 «사용자 점검 결과») |
| U2 | 고쳐야 함 → 닫음 | `git log 4c2a2fe..origin/main` = #139 · #138 · #141 · #140(`eda7df0` 교보 손글씨) — 글꼴은 실림 |
| U3 | 그대로 됨 | 12-05 닫힘(변화 없음) |
| U4 | 고쳐야 함(앞 조건) | «W1(· 글꼴 PR)» → «측정 로그 PR · W1» · 글꼴 판이 확정이라 W5가 조건 없이 앞 조건. `--check`는 글꼴을 보지 않음(`scripts/sign-release.sh` 47 ~ 53줄 · `--check` 갈래) — release 빌드가 파일 없음 · sha256 다름이면 멈춤(`app/build.gradle.kts` 237 · 243 · 259줄). 스크립트에 `--expect`는 없고 `EXPECT_HEAD`(15 · 24줄) — 기본은 HEAD = origin/main |
| U5 | 그대로 됨(앞 조건 W1 미완) | 지금 versionCode 4 · versionName "1.3"(`app/build.gradle.kts` 20 · 21줄) → W1이 5로 올려야 U5 |
| U6 | 그대로 됨(콘솔 기록은 이 창에서 못 봄) | 콘솔 읽기는 W7(12-10 아침) 몫 |
| U7 | 그대로 됨 | 14일 · 12명 조건은 W7에서 확인 |

어긋난 곳: 사용자 줄 4곳(U0 · U1 · U2 · U4) + 머리 5 · 6줄(서명 대상 `4c2a2fe` → `eda7df0`) + W0 · W1 · W3 · W4 · W5 · W6 · §5 끝 줄.

W5 실측(12-08 새벽): 기본 자리 글꼴 파일 sha256 = 빌드 상수(`app/build.gradle.kts` 201줄) · 4,917,112 B. 메인 체크아웃 `local.properties`에 `kyobo.font.path` 없음.

## 한 일 / 발견 / LC · 사용자에게 필요한 것

- 한 일: 위 대조 · 문서 고침 · 1번 코드(로그 1줄 · 측정 시계 · import 삭제 + `KyoboFontPolicyTest.fontLoadTimingLogIsGone`).
- 발견: 발주서의 «`--expect` 값»은 스크립트에 없는 인자 — 문서는 원래부터 «빌드 커밋» 줄 대조 방식이라 문제 없음. 서명 SHA는 문서에 적지 않는 규칙 그대로(W4가 LC 창에 알림).
- 필요한 것: 1번 gradle «가»(LC) · W1 버전 올리기 PR 차례(12-09까지).
