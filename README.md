# 멈칫 (Restnote)

제한한 앱을 열기 직전에 문장 따라 쓰기나 명상을 끼워 넣어 습관적인 실행을 줄이는 Android 앱이에요.
한국 서비스명은 멈칫, 해외 서비스명은 Restnote, 캐릭터는 쉼이예요. 한국어, 영어, 일본어로 쓸 수 있어요.

## 문서

| 문서 | 내용 |
|---|---|
| [개발 스펙](https://claude.ai/artifact/9xkKi7sK3Y7HdeCkPJBWz9) | 앱 구조, 개입 엔진, DB, 서버 함수, 시퀀스, 개발 순서 |
| [기능 명세](https://claude.ai/artifact/7Vw6TvoVefQxLpbXphf9dR) | 화면과 기능별 규칙, 예외, 문구 규칙. 두 문서가 다르면 이쪽이 기준 |
| [화면 디자인](https://claude.ai/artifact/QrWzGdwfiUMmW2QUFvvCST) | 전체 화면과 컴포넌트 |
| [docs/words.md](docs/words.md) | 한국어, 영어, 일본어에서 부르는 이름 |
| [docs/events.md](docs/events.md) | 이용 기록(이벤트) 목록과 이탈, 코호트 보는 법 |
| [docs/screens.md](docs/screens.md) | 화면 이름 목록. 라우트와 Compose 화면 이름으로 그대로 써요 |

## 권리

이 저장소의 코드, 글, 그림, 디자인은 [LICENSE](LICENSE)에 적은 대로 모든 권리를 가지고 있어요. 볼 수 있다고 해서 써도 되는 것은 아니에요.

## 구조

```
android/     Kotlin, Jetpack Compose 앱
supabase/    migrations(테이블, RLS, 요금제 설정), functions(Edge Functions), tests
web/         초대 링크 페이지, assetlinks.json (3단계 이후)
docs/        화면 목록 등
```

## 시작하기

### Android

1. Android Studio(최신 안정판)로 `android/`를 열어요.
2. `./gradlew test`로 단위 테스트(날짜 키, 판정, 기능 권한)를 돌려요.
3. `./gradlew :app:installDebug`로 기기에 설치해요.

### Supabase

1. [Supabase CLI](https://supabase.com/docs/guides/cli)를 설치하고 저장소 루트에서 `supabase init`을 한 번 실행해요(`supabase/config.toml`이 생겨요).
2. `supabase start`로 로컬 DB를 띄우면 `supabase/migrations`가 적용돼요.
3. `supabase functions serve`로 함수를 로컬에서 돌려요.

비밀 값(service role 키, 카카오, 네이버, 구글, FCM, Play 서비스 계정)은 저장소에 넣지 않아요.
GitHub Secrets와 Supabase 비밀 값에만 둬요.

## 요금제와 유료 기능

요금제 이름과 유료 기능은 코드에 넣지 않고 `features`, `plans`, `plan_features`, `products` 테이블로 정해요.
앱은 `Gate.check(Feature.X)`, 서버는 `requireFeature()`로 기능 키만 물어봐요.
무료 한도를 바꾸거나 기능을 유료로 옮길 때는 DB 값만 바꾸면 돼요. 자세한 건 개발 스펙 8.7을 봐요.

지금은 출시 기념으로 멈칫 플러스를 결제 없이 열어 줘요(`plans.open_free`). 화면에 보여 주는 가격은 `product_prices` 표에 있어요.
유료로 바꿀 때는 이용자에게 먼저 알리고, Play 구독 상품을 연결한 뒤 `open_free`를 `false`로 바꿔요.

외부 서비스 연결과 출시 전 확인은 [docs/setup.md](docs/setup.md)에 모아 뒀어요.
