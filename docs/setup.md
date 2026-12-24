# 외부 서비스 연결과 출시 전 확인

코드는 1~7단계까지 들어가 있어요. 실제로 돌리려면 아래 계정과 값이 필요해요.
값은 저장소에 넣지 않고 **GitHub Secrets**(앱 빌드용)와 **Supabase 비밀 값**(서버용)에만 넣어요.
앱에 들어가는 값은 공개돼도 되는 값(anon 키, 클라이언트 id)뿐이에요.

## 1. Supabase 프로젝트

1. 기존 계정에 **무료 조직(Free plan organization)**을 새로 만들고, 그 안에 프로젝트를 만들어요(지역: Seoul).
2. 저장소의 마이그레이션 올리기: 컴퓨터에서 `supabase link --project-ref <ref>` 후 `supabase db push`.
3. Database > Extensions에서 **pg_cron**, **pg_net**을 켜요. 켠 뒤 `supabase db push`를 한 번 더 하면 예약 작업이 등록돼요.
4. Edge Function 올리기: `supabase functions deploy` (모든 함수).
   - 로그인 없이 부르는 함수는 JWT 확인을 꺼요: `auth-naver`, `invite-preview`, `push-dispatch`, `storage-jobs`, `billing-rtdn`, `guardian-request`, `guardian-answer`, `guardian-manage`, `guardian-inbound`
     (`supabase functions deploy <이름> --no-verify-jwt`).
5. Authentication > Sign In / Providers
   - **Kakao**: 켜고 REST API 키와 Client Secret을 넣어요. "Allow users without an email"을 켜요.
   - **Google**: 켜고 웹 클라이언트 id와 secret을 넣어요.
6. 푸시 보내기(1분마다), 내 정보 파일 만들기, 탈퇴 계정 정리(매일 새벽 3시): 마이그레이션이 예약 작업과 비밀 값(Vault의 `cron_secret`)을 만들어요.
   원격 프로젝트에만 SQL 편집기에서 한 번 주소를 넣어요:
   `select vault.create_secret('https://<ref>.supabase.co', 'project_url');`

**Supabase 비밀 값** (Project Settings > Edge Functions > Secrets)

| 이름 | 값 |
|---|---|
| `FCM_SERVICE_ACCOUNT` | Firebase 서비스 계정 JSON 전체 |
| `PLAY_SERVICE_ACCOUNT` | Play Developer API 권한이 있는 서비스 계정 JSON 전체 |
| `RTDN_SECRET` | 아무 긴 임의 문자열 |
| `INVITE_BASE_URL` | `https://meomchit.sortify.kr/i/` |
| `RESEND_API_KEY` | Resend에서 만든 API 키(권한은 Full access. 답장 본문도 읽어야 해요) |
| `RESEND_WEBHOOK_SECRET` | Resend 웹훅의 Signing Secret(`whsec_`로 시작) |
| `GUARDIAN_MAIL_DOMAIN` | 메일을 주고받는 도메인. 예: `mail.meomchit.sortify.kr` |

### 보호자 동의 메일 (Resend)

만 14세 미만이 가입할 때 보호자에게 동의 내용을 메일로 보내고, "동의해요"라는 답장을 받아요. 위의 세 값 중 하나라도 없으면 보호자 동의를 받지 않고, 앱은 아직 준비 중이라고 알려요.
무료 요금제는 보내고 받는 메일을 합쳐 하루 100통, 한 달 3,000통이에요. 동의 한 번에 보통 3통(동의 메일, 답장, 완료 메일)을 써요.

1. resend.com에서 무료로 가입하고, Domains에서 `mail.meomchit.sortify.kr`을 추가해요. 지금 쓰는 메일에 영향이 없게 꼭 따로 쓰는 하위 도메인으로 해요.
2. 화면에 나온 DNS 레코드를 `sortify.kr`을 관리하는 곳에 그대로 넣어요.
3. 같은 도메인 화면에서 받기(Receiving)를 켜고, 나온 MX 레코드도 넣어요. 보내기와 받기가 모두 Verified가 되면 돼요.
4. Webhooks에서 `https://<ref>.supabase.co/functions/v1/guardian-inbound` 주소로 `email.received` 이벤트만 골라 추가해요.
5. API 키와 웹훅의 Signing Secret, 도메인을 Supabase 비밀 값에 넣어요.
6. 부탁 링크를 내 메일로 시험해요. 네이버와 Gmail에서 한 번씩 답장해서 "동의가 끝났어요"가 나오는지 확인해요.

## 2. 로그인 키

| 공급자 | 어디서 | 앱용 GitHub Secret |
|---|---|---|
| 카카오 | Kakao Developers > 앱 > 플랫폼 키 > 네이티브 앱 키(Android 패키지 `app.mumchit`, 키 해시), 카카오 로그인 > 일반에서 사용 설정과 **OpenID Connect 켜기**, 동의항목은 모두 끔(닉네임은 서버가 정해요) | `MUMCHIT_KAKAO_APP_KEY` (네이티브 앱 키) |
| 네이버 | NAVER Developers > 애플리케이션 등록 > 네이버 로그인(제공 정보는 별명 하나만 선택, SDK v6.0.0 미만), Android 패키지 `app.mumchit` | `MUMCHIT_NAVER_CLIENT_ID`, `MUMCHIT_NAVER_CLIENT_SECRET` |
| 구글 | Google Cloud Console > 사용자 인증 정보 > OAuth 클라이언트(웹 1개, Android 1개: 패키지와 SHA-1) | `MUMCHIT_GOOGLE_WEB_CLIENT_ID` (웹 클라이언트 id) |

Supabase 연결값: `MUMCHIT_SUPABASE_URL`, `MUMCHIT_SUPABASE_ANON_KEY`.

## 3. Firebase(푸시)

1. Firebase 콘솔에서 프로젝트를 만들고 Android 앱(`app.mumchit`)을 추가해요. google-services.json은 저장소에 넣지 않아요.
2. 그 파일 안의 값을 GitHub Secrets에 넣어요: `MUMCHIT_FIREBASE_PROJECT_ID`, `MUMCHIT_FIREBASE_APP_ID`(mobilesdk_app_id), `MUMCHIT_FIREBASE_API_KEY`(current_key), `MUMCHIT_FIREBASE_SENDER_ID`(project_number).
3. 프로젝트 설정 > 서비스 계정 > 새 비공개 키 → Supabase 비밀 값 `FCM_SERVICE_ACCOUNT`.

## 4. Play Console

1. 계정 확인이 끝나면 앱 만들기, [release.md](release.md)대로 업로드 키와 첫 AAB.
2. **구독 상품**: 수익 창출 > 구독에서 `plus_monthly`, `plus_yearly`를 만들어요(서버 `products` 표와 같은 id).
   `plus_yearly`에는 7일 무료 체험 혜택을 만들고 **혜택 id에 `trial`을 넣어요**(예: `yearly-trial`).
3. **서비스 계정**: Play Console > 사용자 및 권한에서 서비스 계정을 초대하고 "재무 데이터 보기, 주문 및 구독 관리" 권한을 줘요 → `PLAY_SERVICE_ACCOUNT`.
4. **실시간 알림(RTDN)**: Google Cloud Pub/Sub 주제를 만들고, 수익 창출 설정에서 연결해요. 푸시 구독 주소는
   `https://<ref>.supabase.co/functions/v1/billing-rtdn?secret=<RTDN_SECRET>`.
5. **앱 서명 키 지문**: 설정 > 앱 무결성 > 앱 서명 키의 SHA-256을 `web/.well-known/assetlinks.json`에 넣어요.
6. 개인 계정은 프로덕션 전에 **테스터 12명 이상, 14일 비공개 테스트**가 필요해요.

## 5. 도메인과 초대 페이지

1. 웹은 Vercel 프로젝트 `meomchit-web`(루트 `web/`)이 main에서 자동으로 올려요. 주소는 `meomchit.sortify.kr`이고, 호스팅케이알 DNS에 CNAME `meomchit` → `cname.vercel-dns.com`을 넣었어요.
2. `web/config.js`에 Supabase 주소와 anon 키를 넣어요.
3. GitHub Secret `MUMCHIT_INVITE_HOST`는 `meomchit.sortify.kr`, Supabase 비밀 값 `INVITE_BASE_URL`은 `https://meomchit.sortify.kr/i/`로 맞춰요.

## 6. 출시 전 확인(개발 스펙 11장)

- [ ] 접근성 사전 안내 화면에서 동의 → 설정 → 켜기까지 찍은 영상(Play 접근성 신고서용)
- [ ] 데이터 보안 양식과 개인정보 처리방침이 실제 수집 항목과 같은지
- [ ] 멈칫 화면이 뜨기까지 시간: 앱 감지 후 300ms 안
- [ ] 하루 배터리 사용량 1% 이하(배터리 최적화 켠 채 하루)
- [ ] RLS 테스트 통과, service role 키가 앱에 없는지(`unzip -p app.aab | strings | grep service_role` 결과 없음)
- [ ] 출시 빌드(난독화 켬)로 로그인, 백업, 도전, 결제가 모두 되는지
- [ ] 기기: 삼성, 픽셀, 샤오미 / Android 8, 12, 14, 최신 / 키보드 삼성, Gboard, 천지인
- [ ] 두 기기로 3일 도전을 끝까지(시작, 하루 횟수, 허락 요청, 결과 푸시)
