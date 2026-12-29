# 이용 기록(이벤트)

이용자가 멈칫을 어떻게 쓰고, 어떤 상황에서 떠나고, 얼마나 계속 쓰는지 보려고 남기는 기록이에요. 외부 분석 도구 없이 우리 Supabase에만 모아요.

## 무엇을 언제 남기나요

| 구분 | 내용 | 받는 방법 |
|---|---|---|
| 앱 이용 기록 | 앱 안에서 본 화면, 누른 기능, 온보딩, 권한, 설정, 초대와 도전, 구매 | 따로 묻지 않고 남겨요. 개인정보처리방침에 알리고, 설정에서 끌 수 있어요 |
| 멈칫 화면 기록 | 접근성 서비스가 제한한 앱을 알아챈 뒤의 일(`intervention_*`, `time_up_result`, `limited_open`) | 접근성 권한 안내에서 함께 동의받아요. 동의하지 않아도 접근성을 켤 수 있어요 |

멈칫 화면 기록을 나눈 까닭은 [Google Play 접근성 정책](https://support.google.com/googleplay/android-developer/answer/10964491)이 접근성으로 얻은 데이터를 모을 때 앱 안 안내와 이용자가 직접 누른 동의를 요구하기 때문이에요.

- **넣지 않는 것**: 앱 이름과 패키지, 앱 종류, 이용자가 쓴 문장, 닉네임, 응원과 내기 문구, 계정 id, 기기 식별값, 광고 id, IP. 앱과 서버가 모두 목록에 있는 속성만, 숫자와 참거짓과 짧은 영문 값만 받아요. 점이 들어간 값은 버려서 패키지 이름이 실수로 들어와도 저장되지 않아요.
- **구분하는 값**: `install_id`는 휴대폰에서 만든 임의의 값이고 계정과 잇지 않아요. 같은 휴대폰이 계속 쓰는지는 알 수 있지만 누구인지는 알 수 없어요. 완전한 익명이 아니라 가명에 가까우니, 다른 표와 이으려고 하지 않아요. 앱을 지웠다 다시 깔면 새 휴대폰으로 세요.
- **끄면**: 휴대폰에 모아 둔 것을 지우고, 다음에 연결될 때 서버의 기록도 지워요. 만 14세(일본판 16세) 미만이라고 알려 준 휴대폰도 똑같이 지우고 더 남기지 않아요.
- **보관**: 1년이 지나면 지워요.

## 이벤트 목록

앱의 `Event.kt`, 서버의 `_shared/events.ts`와 같아야 해요. 고치면 `python3 scripts/check_events.py`로 확인해요.

| 이벤트 | 언제 | 속성 |
|---|---|---|
| `app_open` | 30분 넘게 쉬었다가 앱을 열 때. 알림이나 초대로 열면 늘 남겨요 | `from`(icon, push, invite) |
| `screen_view` | 화면이 바뀔 때 | `screen`(docs/screens.md 이름) |
| `usage_share` | 멈칫 화면 기록에 동의하거나 거둘 때 | `what`(pause), `on`, `from`(disclosure, settings) |
| `onboarding_preview` | 미리 해보기에서 고를 때 | `tried`(건너뛰면 false) |
| `onboarding_done` | 온보딩을 마칠 때 | `goals`(쉼표로 이음), `apps`(개수), `rule`, `free_n`, `typing`, `meditation`, `escalate`, `invited` |
| `permission_change` | 권한이 지난번과 달라졌을 때 | `kind`(accessibility, usage, notifications, battery), `on` |
| `intervention_shown` | 멈칫 화면이 뜰 때 | `attempt`(한 시도를 잇는 값), `method`, `nth`(오늘 몇 번째. 고르지 않고 나간 것도 세서 화면에 보이는 숫자보다 클 수 있어요), `challenge`(도전 중인 앱인지) |
| `intervention_step` | 멈칫 화면에서 다음 단계로 갈 때 | `attempt`, `step`(emergency, reason, task, time), `sentences`(문장 수), `cheer`(친구 응원이 나왔는지) |
| `intervention_result` | 멈칫 화면이 끝날 때 | `attempt`, `method`, `outcome`(GAVE_UP, PASSED, EMERGENCY, LEFT. LEFT는 고르지 않고 나간 것이고, 1분 동안 다시 열지 않아 앱에서 참음으로 세도 여기에는 LEFT로 남아요), `seconds`, `minutes`(고른 시간), `reason`(급한 일로 열 때 고른 것. 직접 쓴 글은 넣지 않아요), `challenge` |
| `time_up_result` | 고른 시간이나 하루에 정한 시간이 끝나 뜬 화면이 끝날 때 | `method`, `outcome`, `seconds`, `minutes` |
| `limited_open` | 제한한 앱이 멈칫 화면 없이 열릴 때 | `how`(FREE_OPEN, PAUSED_OPEN, OUTSIDE_WINDOW, UNLOCKED_OPEN), `nth`, `challenge` |
| `app_add` | 제한 앱을 더할 때 | `count`(더한 뒤 개수) |
| `app_remove` | 제한 앱을 뺄 때 | `count`(뺀 개수) |
| `rule_change` | 앱 상세를 저장할 때 | `rule`, `free_n`, `method`, `meditation_sec`, `pass_min`, `reentry_sec`, `escalate`, `notify`, `packs_off`, `looser`(느슨해졌는지) |
| `window_change` | 적용 시간대를 바꿀 때 | `what`(windows, always, add, edit, remove), `count`(바꾸기 전 개수) |
| `snooze` | 잠시 쉬기를 켤 때 | `option`(15m, 1h, today), `strict` |
| `snooze_end` | 쉬는 중에 다시 시작할 때 | 없음 |
| `sentence_change` | 내 문장을 바꿀 때 | `what`(add, edit, delete, on, off), `count` |
| `pack_toggle` | 문장 모음을 켜고 끌 때 | `pack`, `on` |
| `cheer_action` | 멈칫 화면의 응원을 숨기거나 신고할 때 | `what`(hide, report) |
| `setting_change` | 설정을 바꿀 때 | `key`(strict, day_start, emergency, language, marketing), `value` |
| `records_reset` | 기록을 지울 때 | 없음 |
| `login` | 로그인을 끝낼 때 | `provider`, `result`(ok, canceled, failed) |
| `server_action` | 초대, 도전, 응원, 허락, 백업, 탈퇴 요청이 끝날 때 | `action`(Edge Function 이름), `result`(ok, 오류 코드, NETWORK), `accept`, `days`, `criterion` |
| `share` | 초대를 보낼 때 | `what`(friend, challenge), `how`(kakao, copy, other), `result` |
| `invite_open` | 초대를 받아 앱이 열릴 때 | `from`(link, store) |
| `push_shown` | 알림이 뜰 때 | `type` |
| `push_open` | 알림을 눌러 열 때 | `type` |
| `purchase` | 멈칫 플러스 시작하기를 누를 때와 그 결과 | `step`(start, open, done, canceled, failed. open은 무료 공개로 결제 없이 열린 것), `product`(고른 상품. plus_yearly는 1년, plus_monthly는 1개월) |
| `daily_state` | 하루에 한 번. 앱을 열지 않아도 남겨요 | `apps`, `rule_every`, `typing`, `meditation`, `windows`, `sentences`, `challenges`, `strict`, `accessibility`, `usage`, `notifications`, `battery` |

이벤트마다 시각, 앱 버전, 안드로이드 버전, 언어, 로그인했는지, 구독이나 무료 공개로 플러스를 쓰는 중인지, 앱을 한 번 쓰는 동안을 묶는 `session_id`가 함께 남아요.

## 어떻게 보나요

Supabase의 SQL 편집기에서 `analytics`의 뷰를 봐요. 앱과 이용자는 읽을 수 없어요. 날짜는 한국 시각이고, 개발용 빌드는 빠져요.

| 뷰 | 볼 수 있는 것 |
|---|---|
| `analytics.stats_cohort` | **코호트.** 처음 온 주별로 0주, 1주, 2주 뒤에도 쓰는 비율 |
| `analytics.stats_retention` | 1일, 7일, 30일째 쓰는 비율. 목표, 규칙, 초대받았는지, 언어, 버전별로 나눠요 |
| `analytics.stats_left` | **이탈.** 7일 넘게 조용한 휴대폰이 떠나기 직전 어떤 상황이었는지, 주별 개수 |
| `analytics.stats_left_installs` | 위의 내용을 휴대폰마다 한 줄로(마지막 화면, 직전 7일의 멈칫 결과와 오류) |
| `analytics.stats_exit` | 화면마다 거기서 앱을 닫은 비율 |
| `analytics.stats_onboarding` | 온보딩에서 어디까지 갔는지 |
| `analytics.stats_daily` | 날마다 쓴 휴대폰 수 |
| `analytics.stats_pause` | 멈칫 화면에서 그만둔 비율과 걸린 시간 |
| `analytics.stats_actions` | 초대, 도전, 응원 요청 수와 실패 |
| `analytics.stats_plus` | 멈칫 플러스 안내부터 시작까지. 1년과 1개월 중 무엇을 골랐는지 |
| `analytics.stats_plus_installs` | 멈칫 플러스 안내를 본 휴대폰마다 한 줄로. 언제 누르고 무엇을 골랐는지, 언어와 처음 고른 목표, 그 뒤로 며칠을 더 썼는지 |

코호트를 한 줄에 한 주씩 펼쳐 보려면:

```sql
select cohort, installs,
  max(kept_pct) filter (where week_n = 0) as w0,
  max(kept_pct) filter (where week_n = 1) as w1,
  max(kept_pct) filter (where week_n = 2) as w2,
  max(kept_pct) filter (where week_n = 4) as w4,
  max(kept_pct) filter (where week_n = 8) as w8
from analytics.stats_cohort group by cohort, installs order by cohort desc;
```

### 떠난 상황(situation) 읽기

앱을 지운 순간은 알 수 없어요. 대신 `daily_state`가 날마다 오다가 7일 넘게 끊기면 떠난 것으로 봐요. 이유는 직접 물어본 답이 아니라 직전 행동으로 한 짐작이에요.

| 값 | 상황 |
|---|---|
| `onboarding` | 온보딩을 마치지 못했어요. `last_screen`에서 멈췄어요 |
| `never_on` | 접근성을 한 번도 켜지 않았어요 |
| `turned_off` | 접근성이 꺼진 채였어요. 이용자가 껐거나 휴대폰이 껐어요 |
| `errors` | 서버 요청이나 로그인이 여러 번 실패했어요 |
| `paywall` | 마지막에 본 화면이 멈칫 플러스 안내예요 |
| `emergency` | 급한 일로 열기를 자주 썼어요. 너무 막았을 수 있어요 |
| `loosened` | 잠시 쉬거나 제한 앱을 뺐어요 |
| `no_effect` | 멈칫 화면을 봐도 거의 다 열었어요 |
| `quiet` | 눈에 띄는 일이 없었어요 |

`emergency`와 `no_effect`는 멈칫 화면 기록에 동의한 휴대폰에서만 알 수 있어요.

## Play Console 데이터 보안 양식

앱 전체에 대한 답이에요. 모두 수집함, 공유 안 함, 임시 처리 아님, 선택 사항(로그인하지 않거나 설정에서 끌 수 있음)이에요.

| 항목 | 무엇 | 목적 |
|---|---|---|
| 개인 정보 > 이름 | 닉네임 | 앱 기능, 계정 관리 |
| 개인 정보 > 이메일 주소 | 보호자 이메일 | 규정 준수, 계정 관리 |
| 개인 정보 > 사용자 ID | 로그인 회원 식별값 | 앱 기능, 계정 관리 |
| 개인 정보 > 기타 정보 | 보호자 동의가 필요한 나이인지 | 규정 준수, 계정 관리 |
| 금융 정보 > 구매 내역 | 구독 상품과 상태 | 앱 기능 |
| 메시지 > 기타 인앱 메시지 | 응원, 허락 요청 사유 | 앱 기능 |
| 앱 활동 > 앱 상호작용 | 앱 이용 기록, 도전 기록 | 앱 기능, 분석 |
| 앱 활동 > 설치된 앱 | 백업과 도전에 넣은 앱 | 앱 기능 |
| 앱 활동 > 기타 사용자 제작 콘텐츠 | 문장, 내기 문구 | 앱 기능 |
| 앱 활동 > 기타 작업 | 멈칫 화면 결과 | 앱 기능, 분석 |
| 기기 또는 기타 ID | `install_id`, 기기 식별값, 알림 수신용 ID | 앱 기능, 분석 |

- 전송 중 암호화: 예
- 계정 만드는 방법: OAuth
- 계정 삭제 주소: https://meomchit.sortify.kr/delete-account/

## 새 기능을 만들 때

1. `Event.kt`, `_shared/events.ts`, 이 문서에 이벤트나 속성을 더하고 `python3 scripts/check_events.py`를 돌려요.
2. 새 화면은 라우트 이름이 그대로 남아요. 같이 탭 안의 화면은 `TrackScreen("이름")`을 넣어요.
3. 접근성 서비스가 알려 준 일이면 `Event.kt`의 `PAUSE`에 넣고 `events_forget`도 고쳐요.
4. 모으는 내용이 달라지면 개인정보처리방침 세 언어와 위의 양식도 고쳐요.
