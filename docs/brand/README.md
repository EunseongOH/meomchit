# 멈칫 아이콘

하늘색 원형 그라데이션 위에 웃는 쉼이. 앱, 스토어, 로그인 화면에 같은 아이콘을 써요.

| 파일 | 쓰는 곳 |
|---|---|
| `icon-1024.png` | 원본 |
| `icon-play-512.png` | Play Console 앱 아이콘(512x512) |
| `icon-kakao-128.png` | 카카오 디벨로퍼스 앱 아이콘(128x128 이하, 250KB 미만). 로그인 동의 화면과 카카오톡 공유 메시지 아래 출처에 보여요 |
| `logo-ko.svg` | 한국어 이름 로고. 멈의 받침이 웃는 쉼이예요 |
| `logo-en.svg` | 영어와 일본어 이름 로고. 이름표의 꼬리가 쉼이 꼬리예요 |

앱에서는 `BrandLogo()`로 홈 상단과 온보딩 첫 화면에 써요. 그림은 `core/design`의 `drawable-ko/logo.xml`과 `drawable/logo.xml`이에요.
로고 색은 `#007AA3`(SkyText)이에요. 문장 속 이름은 지금처럼 "멈칫"과 "Restnote"로 써요.

앱 아이콘은 `android/app/src/main/res/mipmap-*`의 적응형 아이콘(배경, 쉼이, 테마 아이콘용 단색)이에요.
웹은 `web/favicon.png`, `web/apple-touch-icon.png`.

## 하늘 장면 그림

도전 화면의 쉼이, 구름, 시상대, 왕관(`core/design`의 `drawable-nodpi/scene_*.webp`)은 `scene/podium.webp`와 `scene/duel.webp`에서 오려 낸 그림이에요.
표정은 같은 그림의 눈과 볼을 옮겨서 만들었어요. 쉼이에는 색을 입히지 않아요. 앱에서는 `CloudShimi`, `PodiumBlock`, `CrownIcon`, `Cloud`로 써요.
