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

도전 화면의 왕관, 구름, 시상대, 선물 상자(`core/design`의 `drawable-nodpi/scene_*.webp`)는 쉼이와 같은 질감으로 직접 그린 그림이에요.
그리는 프로그램은 `scene/props.c`예요. 고칠 때는 `gcc -O3 -ffast-math -fopenmp props.c -o props -lm`으로 만들고 아래처럼 돌려요. 결과는 투명 바탕의 RGBA 원본이에요.

| 그림 | 명령 |
|---|---|
| 왕관 | `./props crown.raw 0 0 1.3 5.6 0.02 480` |
| 구름 | `./props cloud.raw 1 0 0.7 4.2 -0.02 560` |
| 시상대 | `./props podium.raw 2 0 3.5 6.6 -1.05 900` |
| 선물 상자 | `./props gift.raw 3 28 1.7 5.2 0.02 400` |

시상대와 쉼이는 흰색 그림 하나에 앱이 색을 입혀요(`PodiumBlock`, `PlayerShimi`).
