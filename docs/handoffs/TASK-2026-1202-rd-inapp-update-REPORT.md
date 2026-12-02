# TASK-2026-1202 문장서랍 앱 안 «새 버전» 알림 — REPORT

> LC 발주(12-02) · 가지 `feature/inapp-update` · draft PR #128 · base main `9a19a65`

## 완료 조건 체크리스트

- [x] 1. 공식 문서 확인(아래 §1)
- [x] 2. 구현(열 때 확인 → 알림 → 진행 → 다시 시작 · 실패는 조용히)
- [x] 3. 단위 시험 네 길 + 게이트 보정(§3)
- [x] 4. 에뮬레이터 낮 · 밤 캡처(§4) → `D:\사진\reading-diary\inapp-update-20261202\`
- [x] 5. releaseR8Check 통과 · AAB 6,093,884바이트(상한 10,400,000 이하) · main 대비 증가분은 미측정(메모리 부족으로 종료 1회 · 재실행 생략, LC 결정)
- [x] 6. draft PR #128 · 이 REPORT
- [x] 게이트 보정: 생성자 배선(B1) · 배선 시험 · 받는 중 띠 정리 · 화면 밀림 답(§2) · 다른 앱 발주 ID 제거

## 1. 공식 문서 근거

근거 주소(12-02 읽음, 셋 다 200):
- https://developer.android.com/guide/playcore/in-app-updates
- https://developer.android.com/guide/playcore/in-app-updates/kotlin-java
- https://developer.android.com/guide/playcore/in-app-updates/test

| 질문 | 답 |
|---|---|
| 비공개 테스트 트랙 설치본에서 동작하나 | 세 쪽 어디에도 «테스트 트랙에서는 안 된다»는 문장이 없다(되는지 안 되는지 직접 말하지도 않는다 — 트랙 언급은 우선순위 예시 «internal test track with priority 5» 하나). 조건은 test 쪽 문제 해결 절: 앱을 Play에서 한 번 이상 받은 계정 · 같은 applicationId와 서명 키 · 더 높은 versionCode. Android 5.0(API 21) 이상 · .obb 쓰는 앱 제외(이 앱 해당 없음) |
| 라이브러리와 버전 | `com.google.android.play:app-update:2.1.0`(kotlin-java 쪽). ktx(`app-update-ktx`)는 넣지 않았다 — Task 콜백만 쓴다 |
| 시험 방법 | 가짜 관리자 `FakeAppUpdateManager`(라이브러리에 들어 있음 — 단위 시험 · 디버그 화면 점검에 씀) · 실제 흐름은 내부 앱 공유: 공유 URL로 설치 → versionCode를 올린 판 올림 → 새 공유 링크를 열되 Play에서 설치하지 않고 → 런처로 앱을 열면 업데이트가 보인다 |
| 데이터 보안 양식 · 처리방침 | main 쪽 «Data safety» 절: 수집 = 기기 메타데이터 · 앱 버전 · 설치된 모듈 · 애셋 팩 목록, 목적 = 업데이트 유무와 크기 판단, 전송 중 암호화됨(«Data is encrypted») · 제3자 전달 없음 · 정해진 기간 뒤 삭제. 처리방침 본문을 바꾸라는 요구는 없다. 데이터 보안 양식 응답은 «개발자가 정한다»고만 적혀 있다 — 사용자가 양식을 볼 때 이 줄을 참고한다 |

## 2. 설계 판단

- 띠는 맨 위에 붙어 화면을 아래로 민다(겹쳐 그리지 않음). 상태 표시줄 인셋은 띠가 먹고 아래 화면에서 소비한다.
- «나중에» · 동의 거절 = `UpdatePromptMemory.process`(프로세스 단위). 회전 · 다크 전환 · API 30 이하 뒤로 닫기 뒤 다시 열기에도 남는다.
- 받는 중 띠가 남는 길: Play 동의(RESULT_OK) 직후 30초(`ACCEPT_GRACE_MS`)는 Play가 PENDING을 보내기 전이어도 «받는 중» 띠를 남긴다(동의 창이 닫히며 오는 onResume이 띠를 내렸다 다시 붙이는 깜빡임 · 진행 안 보임 방지). Play 소식이 끝내 없으면 유예가 지난 뒤 컨트롤러가 스스로 한 번 더 확인해 내린다(앱을 떠나지 않아도). 유예 밖 onResume 확인에서 Play가 «받는 중 · 다 받음이 아님»이라고 하면 진행 · 다시 시작 띠를 내린다. 시험: 동의 뒤 첫 확인에서 유지 → 유예 뒤 Hidden · 동의 뒤 Play 소식이 오면 진행을 따름 · 유예 안에 ViewModel이 지워지면(dispose) 예약된 확인을 지우고 그 뒤 `check()`는 아무 일도 하지 않음(지워진 컨트롤러가 리스너를 다시 붙이지 않게). 리스너 해제는 onCleared뿐이라 «소식을 놓친 채 실패»는 지금 배선에서 생기지 않아 그 시험은 뺐다.
- 받기 실패 · 취소 뒤 같은 실행에서는 다시 받을 길이 없다(띠가 내려가고 다음 실행에서 다시 묻는다) — 의도: 실패한 판을 같은 실행에서 거듭 권하지 않는다.
- 화면 밀림에 따로 미루는 장치를 넣지 않는다. 화면이 위아래로 움직이는 실제 경우: ① 앱을 열 때 확인이 끝나 «새 버전» 띠가 붙음(띠를 무시하고 뒤로 닫았다 프로세스가 산 채 다시 열면 또 붙음 — «나중에»를 누르지 않았으므로) ② «나중에» → 띠가 떨어지며 위로 ③ «받기» → 띠가 떨어졌다가 Play 동의 뒤 «받는 중»으로 다시 붙음 ④ 받기 실패 · 취소 · 유예 뒤 정리 · 설치 끝 → 떨어지며 위로 ⑤ 다 받은 판이 있으면 onResume에서 «준비 끝»이 붙음. 이 가운데 사용자가 누르지 않았는데 움직이는 것은 ① · ④ · ⑤이고, ①은 앱을 연 직후(첫 화면이 막 그려질 때)라 손이 닿기 전이 대부분이다. 띠는 애니메이션 없이 한 번에 붙어 중간 위치가 없다. 미룸 장치(터치 감지 · 첫 프레임 뒤 지연)는 상태와 시험이 늘어 이번 범위에 비해 크다 — 실기기에서 잘못 누름이 보이면 후속으로.

## 3. 검증 기록

마지막 head `892f573`의 CI(`testDebugUnitTest --rerun`, 전체)가 정본이다 — 결과는 PR 검증 절에 적는다.

| 실행 | head | 결과 |
|---|---|---|
| 전체 `verifyRoborazziDebug`(로컬) | aaaef9d 직전(문구 2줄 · 유예 · dispose 보정 전) | 663개 · 실패 0 · 건너뜀 1 · 기준 이미지 비교 통과 · 11m25s |
| PR CI | aaaef9d | 초록(run 46815741074) |
| 대상 시험(로컬) | c0b872f | `InAppUpdateControllerTest` 12/0 · `AppUpdateWiringTest` 2/0 · `UpdateBandTest` 10/0 · 띠 기준 이미지 6장 재기록 |
| PR CI | c0b872f | 664개 중 1 실패 — `OcrDiaryPhotoScreenTest.newRecord_keepsPickedPhoto_withoutCheckbox`(이 PR 코드를 타지 않는 시험 · 로컬 전체와 aaaef9d CI에서 통과 → 불안정으로 봄, 다음 CI로 확인) |
| PR CI | 50e730f(dispose 보정 + 문서) | 1회차: Robolectric이 Maven에서 android-all을 받지 못해(`MavenArtifactFetcher` IOException) 323개 중 60개가 클래스 시작부터 실패 — CI 기반 문제 → 실패 잡만 재실행 → **초록**(run 46821023012, 전체 `testDebugUnitTest --rerun` · `OcrDiaryPhotoScreenTest` 포함). 컨트롤러 시험은 12개(«소식 놓친 채 실패» 1개 빼고 «유예 안 dispose» 1개 더함) |

시험이 고정하는 것: 새 판 있음 → 받기 → 진행(42%) → 끝 → 다시 시작(설치 화면) → 설치 끝 Hidden · «나중에»(같은 ViewModel · 새 ViewModel 같은 프로세스 = 안 물음 / 새 프로세스 = 물음) · Play 동의 거절 · 새 판 없음 · 확인 실패 · 관리자 생성 실패 · 다운로드 실패 · 다 받아 둔 판 재진입 · 동의 뒤 유예(첫 확인 유지 → 유예 뒤 Hidden · Play 소식이 오면 진행을 따름) · 유예 안 dispose · 진행률 계산 · MainActivity 배선(forApp) · 띠 문구 · 단추 · 낭독은 제목만(liveRegion 1개).

gradle 실행 이력: 1차 시험 컴파일 실패(import) · 2차 메모리 부족 강제 종료 · 3차 B1 컴파일 실패 · 4차 대상 31/0 · 5차 전체 663/0 · 6~7차 띠 재기록 + assembleDebug · 8~9차 대상 + assembleDebug · releaseR8Check 브랜치 성공 · main 기준선 메모리 부족 강제 종료.

critic 1차 6/10 NEEDS_REVISION(심각 0) → 지적 2 · 3 · 5 · 6 · 7 고침, 4(촬영 화면 사진 높이)는 캡처 17로 확인 — Pixel 8(411×914dp)에서 띠가 떠 있어도 «자르기 확정»이 첫 화면 안(1614~1667px). LC 게이트 FAIL(B1) → 조건부 PASS → 보정(유예 · 문구 · dispose).

## 4. 화면 확인(에뮬레이터 Pixel 8 · API 36 · 디버그 + 가짜 관리자)

`D:\사진\reading-diary\inapp-update-20261202\` — 견본 기록(«sample» · 저작권 끝난 예시 2권)만 찍힘, 책 본문 · 사용자 사진 0.

- 10 책 목록 · 11 빈 목록(«읽은 책») · 12 / 13 / 14 기록 7개 끝까지 내림 × 새 버전 / 받는 중 30% / 준비 끝 · 15 입력(촬영) 화면 · 16 키보드 올린 입력 화면 — 각각 `_day` · `_night`.
- 17 띠가 떠 있는 촬영(자르기) 화면 · 밤.
- 01~08: 앞 head의 낮 캡처(빈 서재 세 상태 · 다시 시작 뒤 띠 내려감 · 기록 1개 · 입력 화면 · 키보드). 03은 옛 문구.
- 본 것: 띠가 위 막대 · 목록 맨 아래 카드 · «기록하기» · 입력 칸 · «자르기 확정»을 가리지 않음 · 상태 표시줄을 두 번 비우지 않음 · 받는 중 · 준비 끝 띠 높이 같음 · 본문 한 줄.

## 5. 릴리스 빌드(R8)

- `scripts/measure-r8.sh`(releaseR8Check · 서명 0) 브랜치 c0b872f 소스: BUILD 성공 · `missing_rules.txt` 없음 · AAB 6,093,884바이트(상한 10,400,000 이하).
- main 대비 증가분은 미측정(메모리 부족으로 종료 1회 · 재실행 생략, LC 결정). 판정에 쓰는 «R8 통과 · 상한 이하»는 둘 다 실측. 필요하면 `bash scripts/measure-r8.sh`를 main 체크아웃에서 1회.
- #127(release-keeps 검사)은 main에 없어 이 판에서 돌지 않았다. 이 PR은 이름으로 만드는 클래스를 더하지 않는다(ViewModel은 initializer 팩토리 · 라이브러리 자체 consumer 규칙).

## 6. 이 PR 밖 · 다음 몫

- 기록 목록을 끝까지 내려도 마지막 카드 글 일부가 «기록하기» FAB에 가린다(캡처 14) — BookDetailScreen 배치, main에서도 같음(이 PR은 그 화면을 건드리지 않음).
- 실제 Play 설치본에서 띠가 뜨는지: 미확인 — 이 판이 트랙에 올라간 **다음** 판부터 볼 수 있다. ① 이 판을 비공개 트랙으로 내보내 테스터 기기에서 Play로 설치 ② versionCode를 올린 판을 같은 트랙에 올려 검토가 끝난 뒤 그 기기에서 앱을 열면 «새 버전» 띠가 떠야 한다.
- 어절 줄바꿈(WordBreak.Phrase)은 API 33 이상에서만 — 본문을 393dp 한 줄에 들게 줄여 아래 API에서도 끊김이 없게 했다(큰 글꼴 설정에서는 줄이 바뀔 수 있음).
