# REPORT — 정밀 분석(Gemini) 모델 이름 직접 적기 + 생각 수준을 오늘 동작으로 못박기 (유료 정책 문항 8)

**최종 동작(LC 판정 고침 12-04 20:5x):** 모델 `gemini-3.6-flash` 직접 · `thinkingLevel = "MEDIUM"` 명시 = 오늘 사용자 폰에서 도는 동작(모델 기본 medium) 그대로. 까닭(워커 선택): 안 보내기보다 글자로 적으면 Google이 모델 기본값을 바꿔도 따라가지 않고, MINIMAL로 가는 길이 상수 한 줄 + 시험 단언 한 줄로 보인다. MINIMAL은 출시 뒤 개선 후보(§4). 서명 전 막는 항목은 실제 호출 1회 하나뿐(§4 끝).

발주: LC 발주(레포 밖) 12-04 20:3x · 유료 정책 문항 8 · 사용자 답(12-03 22:57) «(가) 공개 전 작은 수정으로 처리».
가지: `fix/gemini-model-name`(origin/main e0f2220에서 땀).

**지금(바꾸기 전) 코드는 생각 수준을 보내지 않는다:** `GeminiApiClient.kt`(origin/main) 97줄 `put("contents", …)` 하나만 요청 본문에 싣고 `generationConfig`가 없다 → 실제 동작 = 모델 기본값. 지금 요청을 받는 `gemini-3.6-flash`의 기본값은 문서상 «On (medium)» → **지금 = 기본 medium.**

## 체크리스트 (LC 완료 조건)

- [x] 1. 근거 — 공식 문서 글자 그대로(§1)
- [x] 2. 고를 이름 표 + 권고 → LC [INFO](20:4x) → LC 판정: 3.6-flash 수용 · 20:5x 고침: 12-10 서명 빌드는 오늘 생각 수준(MEDIUM) · MINIMAL은 측정 뒤
- [x] 3. 바꾸는 곳 — `git grep` 수 · 한 상수(§2)
- [x] 4. 시험 — `GeminiRequestTest` 4건 · MEDIUM 기준 · 변이 빨강 2회(MINIMAL 판 run 47326623663 · MEDIUM 판 run 47329398899) · 최종 head 초록(§6)
- [x] 5. 실제 호출 0 · 출시 뒤 개선 후보 MINIMAL 측정 계획(§4, 실행 0) · 서명 전 막는 항목 = 실제 호출 1회(§4 끝)
- [x] 6. draft PR #133 · 최종 head checks 초록(§6) · critic 8/10 PASS · WORKLOG · AGENT_STATUS → [GATE?]

## 1. 근거 (2026-12-04 읽음 · `ai.google.dev/...`는 `aistudio.google.com/...`로 301)

| 무엇 | 주소 | 글자 그대로 |
|---|---|---|
| ① 옛 이름 상태 | https://aistudio.google.com/docs/deprecations | 표(열 = Model · Release date · Shutdown date · Recommended replacement): `gemini-3.5-flash` 출시일 «May 19, 2026» · 종료 «N/A» · 대체 `gemini-3.6-flash` — **내린 날은 표에 없다** / «is no longer available in Google AI Studio» · «the endpoint is not shutting down and automatically routes API requests to `gemini-3.6-flash`» |
| ② 넘겨받는 모델 | 같은 곳 | `gemini-3.6-flash` |
| 청구 단가(넘겨질 때) | 같은 곳 | 3.5-flash에 대해서는 **적혀 있지 않음**. 다른 모델 줄에는 «…at [Gemini 3.5 Flash-Lite rates]» 꼴로 대상 모델 값이 적혀 있다(선례일 뿐) |
| ③ 고를 이름 · 상태 | https://aistudio.google.com/docs/models · /docs/deprecations | `gemini-3.6-flash` Stable · «No shutdown date announced» |
| ③ 값(유료 · 1M 토큰) | https://aistudio.google.com/docs/pricing | `gemini-3.6-flash` 입력 «$0.75 through December 31, 2026. $1.50 starting January 1, 2027.» 출력 «(including thinking tokens)» «$3.75 through December 31, 2026. $7.50 starting January 1, 2027.» |
| ④ 설정 이름(generateContent) | https://aistudio.google.com/api-reference/generate-content/generate-content | `generationConfig` → `thinkingConfig` → «**thinkingLevel**: `string enum` Optional. Controls the maximum depth of the model's internal reasoning process before it produces a response. The default value is model-dependent.» 값: `MINIMAL` («Little to no thinking.») · `LOW` · `MEDIUM` · `HIGH` · `XHIGH` |
| ④ 가장 적은 값 · 끌 수 있나 | https://aistudio.google.com/docs/thinking | `gemini-3.6-flash`: 기본 «On (medium)» · 수준 minimal / low / medium / high. minimal = «Near-off thinking, lowest latency». **끄는 값은 문서에 없음** → 가장 적은 값 = `MINIMAL` |
| 생각 토큰 값 | 같은 곳 | «When thinking is turned on, response pricing is the sum of output tokens and thinking tokens.» |

참고(이 PR에서 안 씀): `thinkingBudget`(integer)도 같은 객체에 있으나 범위 · 0의 뜻이 문서에 없다. `temperature` · `topP` · `topK`는 «silently ignored on Gemini 3.6 Flash and newer models» — 이 앱은 보내지 않는다.

### 후보 표 (유료 정책 문항 1 ~ 3 값 계산에 닿는다 — 이 PR에서 그 문항은 손대지 않음)

| 이름 | 상태 · 종료 | 입력 / 출력(1M · USD) | 생각 기본 · 최저 | 한국어 손글씨 · 밑줄 추출 | 판정 |
|---|---|---|---|---|---|
| `gemini-3.6-flash` | Stable · 종료 예정 없음 | 0.75 / 3.75 → **2027-01-01부터 1.50 / 7.50** | medium · minimal | 지금 실제로 답하는 모델(이름 고침으로 품질 변화 0) | **고름** |
| `gemini-3.5-flash-lite` | Stable · 종료 예정 없음 | 0.30 / 2.50 | minimal · minimal | 실측 0 | 측정 뒤 후보(유료 정책 §8 «3.5-flash-lite vs 3.8-flash») |
| `gemini-3.8-flash` | Stable · 종료 예정 없음 | 3.6-flash와 같음 | medium · low(minimal «Not supported») | 실측 0 | 값 같고 최저 생각이 더 높음 — 안 고름 |

## 2. 바꾼 곳

- `git grep -nE "gemini-[0-9]"`(바꾸기 전, origin/main): 앱 코드 **1곳**(`GeminiApiClient.kt:40`) · 문서 4줄(ADR-001:82-83 · ADR-005:80,82). 화면 문구 · 설정 화면 · 리소스 0.
- `GeminiApiClient.kt`: `MODEL = "gemini-3.6-flash"` · `THINKING_LEVEL = "MEDIUM"` 두 상수 · 요청 본문을 `requestJson(prompt, base64Image)` 한 함수로(뜻 같음, 생각 설정 1줄 더함). **측정에서 MINIMAL이 합격하면 `THINKING_LEVEL`만 `"MINIMAL"`로 한 줄 바꾼다**(시험 단언 1줄도 같이).
- ADR-001: «모델 고르기 2026-12-04» 줄을 더하고 옛 줄은 «(지난 기록)»으로 표시 · ADR-005 §5에 덧붙임 1줄. 옛 이름은 이 두 지난 기록에만 남는다.

## 3. 시험

- `GeminiRequestTest`(JVM · 호출 0): 모델 = `gemini-3.6-flash` · 본문 `generationConfig.thinkingConfig.thinkingLevel = "MEDIUM"` · 지시 · 사진이 그대로 실림 · 앱 코드(`src/main` .kt/.xml)에 `gemini-숫자` 이름이 상수 1줄뿐.
- 변이(되돌리면 빨강): 오늘 밤은 로컬 gradle 0이라 GitHub 검사로만 — 생각 줄을 뺀 커밋을 따로 올려 빨강을 보고 되돌린다(§3 결과 칸).
- **변이 결과:** 커밋 2fef331(생각 줄 1줄 뺌) → GitHub unit-test **fail** · «GeminiRequestTest > requestCarriesMinimalThinking FAILED · org.json.JSONException at GeminiRequestTest.kt:24» · «671 tests completed, 1 failed, 1 skipped» — 다른 시험은 그대로. 802fb8e에서 되돌림.
- 지운 시험 0 · `GeminiKeyPolicyTest`(키 없으면 호출 0) 그대로.

## 4. 출시 뒤 개선 후보 — MINIMAL 측정 계획 (실행 0 · LC가 비용을 사용자에게 올린 뒤에만)

- 무엇: 같은 사진 × `MEDIUM`(지금 동작 · 이 PR) / `MINIMAL`(후보) 두 판.
- 사용자 손 줄이기 안: 장수를 10 → 5로(40회 → 20회 · 약 165원), 정답 문장은 워커가 MEDIUM 결과에서 초안을 만들고 사용자는 사진을 보며 고치기만(초안 · 책 본문은 레포 밖 폴더에만).
- 자료: 사용자가 밑줄 · 자필 메모를 해 둔 실제 책 페이지 **10장**(사용자 폰 · 레포 밖에만 둠 — 책 이름 · 본문은 커밋 · PR · 캡처 0). 정답은 사용자가 표시한 밑줄 문장(사진마다 1회 손으로 적음).
- 횟수: 10장 × 2판 × 2회(흔들림 확인) = **40회**.
- 누구 키: 사용자 본인 Gemini 키(앱 설정에 등록된 것). 워커는 키를 보지 않는다 — r8check · debug 빌드에서 사용자가 버튼을 누르거나, 워커가 에뮬레이터에서 누를 때도 키 값은 앱 안에만.
- 값 어림(가정 표시): 1회 = 입력 약 1,500 토큰(사진 + 지시 · **가정**) + 출력 약 200 토큰 + 생각(medium 약 2,000 · minimal 약 0 · **가정**). 3.6-flash 12-31까지 값으로 medium 약 $0.009 · minimal 약 $0.002 → 40회 약 $0.22 ≈ **약 330원**(1 USD = 1,450원 가정). 1-1 뒤면 두 배.
- 볼 수치: ① 밑줄 문장 일치(정답 문장 중 그대로 나온 수) ② 놓침 ③ 잘못 넣음(밑줄 아닌 문장) ④ 자필 메모가 본문에 섞인 수 ⑤ 응답 시간.
- 합격선(안): MINIMAL이 MEDIUM 대비 ①이 10장 합계에서 1문장 넘게 줄지 않고 ③ · ④가 늘지 않으면 MINIMAL 유지. 합격하면 `THINKING_LEVEL = "MINIMAL"` 한 줄(이름 고침은 그대로).
- **서명 전 막는 항목(이것 하나):** 실제 호출 1회 — 사용자 폰 · 출시와 같은 설정의 빌드 · 정밀 분석 1장 → 결과가 나오는지(`gemini-3.6-flash` + `MEDIUM` 수락 확인). 값 어림 1회 = 입력 약 1,500 × $0.75/1M + 출력 · 생각 약 2,200 × $3.75/1M ≈ $0.0094 ≈ **약 14원**(가정 표시 · 1 USD = 1,450원).

## 5. critic (head 54fc607)

8/10 PASS — 조건: head에서 GitHub `unit-test` 초록. 확인: 요청 본문이 `generationConfig` 말고는 옛 코드와 같음 · 이름 · 생각 줄을 되돌리면 시험이 실패 · `File("src/main")`은 모듈 기준 · 키 규칙 위반 0 · 컴파일 위험 0.
- 중요 1(반영): MINIMAL은 측정 전이고, 실제 호출로 `gemini-3.6-flash` + `MINIMAL` 수락을 본 적이 없다 → `AGENT_STATUS.json` waiting_on에 **출시 전 막는 항목**(측정 + 실제 호출 1회 · 본인 키 · 사용자 손)으로 적음.
- 중요 2: 로컬 시험 0 → CI · 변이 결과를 §3에 적는다.
- 경미 반영: ADR-005 덧붙임 «아래 표» → «위 표 · 아래 정정». 그대로 둔 것: 다른 문서의 ADR-001 줄 번호 참조(지난 기록 표시로 갈음) · 한 곳 시험의 대소문자 · 파일 종류 한계 · 원래 있던 안 쓰는 import(수술적 변경).

## 6. LC 판정 고침 반영 (20:5x)

- MINIMAL → MEDIUM 명시(상수 1줄 · 시험 이름 · 단언 1줄 · ADR-001 1줄 · AGENT_STATUS 막는 항목 = 실제 호출 1회 · WORKLOG 2줄). 변이 다시: d86d2c7(생각 줄 뺌) → run 47329398899 **failure** «GeminiRequestTest > requestPinsTodaysThinkingLevel FAILED · 671 tests completed, 1 failed, 1 skipped» → 8dc58c2 되돌림.
- LC 게이트(e8e0c59) 고침 3: ① 날짜 읽기 오류 — «May 19, 2026»은 출시일 칸, 내린 날 아님 → 코드 주석 · ADR-001 · 이 REPORT 고침 ② PR 제목 MEDIUM 기준 ③ 레포 밖 문서 경로 지움.
- 관찰(서명 전 실제 호출 1회 때 같이 볼 것): 응답 파싱 `parts.getJSONObject(0).getString("text")`는 parts[0]에 text가 없거나 여러 parts로 나뉘는 꼴의 대비가 없다.
