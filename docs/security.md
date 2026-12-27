# 보안

## 지키는 규칙

- **앱은 읽기만 해요.** `anon`, `authenticated`에는 표에 쓰는 권한이 없어요. 쓰기는 Edge Function이 `service_role`로 해요.
- **새 표와 함수는 닫힌 채로 만들어져요.** 앱이 읽어야 하면 마이그레이션에 `grant select`와 RLS 정책을 같이 적고, `supabase/tests/security_test.sql`의 목록에 더해요.
- **RLS에서 쓰는 확인 함수는 `private`에 둬요.** `public`에 두면 누구나 API로 부를 수 있어요. 사용자 id를 받지 말고 `auth.uid()`만 써요.
- **Edge Function은 `handler()`가 요청 횟수를 세요.** 기본은 한 사람이 함수마다 1분에 120번이에요. 메일이나 결제처럼 비싼 함수는 `limit`을 더 낮게 정해요. 서명 URL을 돌려주는 함수는 `store: false`예요.
- **비밀 값**은 GitHub Secrets, Supabase Secrets, Vault에만 둬요. 비교할 때는 `sameSecret()`을 써요.
- **로그인 정보**는 휴대폰에서 Android Keystore로 암호화해요(`EncryptedSessionManager`).
- **워크플로의 액션**은 커밋 번호로 고정해요. Dependabot이 한 달에 한 번 새 버전을 풀 리퀘스트로 올려요.

## 콘솔에서 사람이 해야 하는 것

1. **2단계 인증**: GitHub, Supabase, Google(Play Console, Cloud, Firebase), Vercel, 카카오, 네이버, Resend, 도메인을 산 곳. 이 중 하나만 뚫려도 앱이나 서버를 바꿀 수 있어요.
2. **GitHub**
   - Settings > Rules에서 `main`은 풀 리퀘스트와 자동 검사를 거쳐야 합쳐지게 해요. `main`에 들어간 코드는 바로 서버와 테스터에게 가요. 비공개 저장소에서는 유료 요금제가 필요할 수 있어요.
   - Settings > Advanced Security에서 Dependabot alerts와 security updates를 켜요.
3. **Play Console**: 자동 보호 켜기(docs/release.md).
4. **Supabase**: 이메일로 가입하는 길을 쓰지 않으면 Authentication > Sign In / Providers에서 막아요. 네이버 로그인이 서버에서 이메일 방식을 쓰기 때문에, 끈 뒤 네이버 로그인을 꼭 시험해요.

## 사고가 났을 때

1. 새어 나간 키를 바로 새로 만들고 예전 키를 지워요(Supabase Settings > API Keys, Google Cloud 서비스 계정 키, Resend, GitHub Secrets).
2. Supabase Logs에서 언제부터 무엇이 불렸는지 확인하고 기록을 내려받아 둬요.
3. 개인정보가 새어 나갔으면 72시간 안에 이용자에게 알리고, 신고 대상이면 개인정보보호위원회나 KISA(118)에 신고해요(개인정보 보호법 제34조).

## 누가 앱을 베꼈을 때

1. 상대 앱의 화면, 스토어 페이지, 받은 앱 파일을 날짜가 보이게 저장해요.
2. 우리 쪽 증거를 모아요: 이 저장소의 커밋 기록, 테스터 명단, `consents`의 베타 약관 동의 기록.
3. Google Play의 저작권 침해 신고로 게시 중단을 요청하고, 변호사나 한국저작권위원회와 상의해요.
