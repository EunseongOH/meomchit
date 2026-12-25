# 멈칫 iOS

아이패드와 아이폰에서 쓰는 멈칫이에요. SwiftUI로 만들었고 iOS 26 이상에서 돌아가요.

## 어떻게 멈칫하나요

iOS는 다른 앱이 열린 것을 알 수 없고 그 위에 화면을 띄울 수도 없어요. 그래서 단축어 앱의 자동화를 써요.

1. 이용자가 단축어 앱에서 "인스타그램이 열릴 때 → 멈칫 열기(앱: 인스타그램)" 자동화를 앱마다 한 번 만들어요.
2. 앱을 열면 `OpenMeomchitIntent`가 뒤에서 `Engine.opened()`로 판정해요.
3. 그냥 열어도 되면 아무 일도 일어나지 않아요. 멈칫 화면이 필요할 때만 `continueInForeground`로 앱을 앞으로 꺼내요.
4. 통과하면 앱 주소(`instagram://` 등)로 다시 열어 줘요. 이때 자동화가 한 번 더 부르는데, 통과 시간과 `handoff`로 알아보고 지나가요.

스크린 타임(Family Controls)은 유료 개발자 계정이 있어야 시험할 수 있어서 아직 쓰지 않아요. 도전 중에 앱을 잠그는 기능을 넣을 때 필요해요.

## 폴더

| 폴더 | 내용 |
|---|---|
| `Meomchit/Core` | 판정, 문장, 기록 저장, 기능 권한. 네트워크를 부르지 않아요 |
| `Meomchit/App` | 앱 시작, 단축어 동작 |
| `Meomchit/Intervention` | 멈칫 화면 |
| 나머지 | 화면별 코드. 이름은 [docs/screens.md](../docs/screens.md)와 같아요 |

글꼴, 쉼이 그림, `classics.txt`, `entitlements_default.json`은 `android/`의 파일을 그대로 함께 써요.

## 화면 크기

기기 종류가 아니라 **창 너비**로 배치를 정해요([ScreenLayout.swift](Meomchit/Design/ScreenLayout.swift)). 아이패드에서 창을 좁히면 아이폰 배치가 나와요.

| 창 너비 | 예 | 배치 |
|---|---|---|
| 600 미만 | 아이폰, 좁은 창 | 기본. 글자 크기는 캔버스 그대로 |
| 600 이상 840 미만 | 아이패드 세로 | 한 줄, 글자와 버튼을 한 단계 크게, 내용 너비 최대 720 |
| 840 이상 | 아이패드 가로 | 두 묶음을 나란히, 내용 너비 최대 1040 |

화면을 만들 때는 아이폰 기준 크기를 `.typo(16, .bold)`처럼 적고, 너비는 `.pageMargin().readable()`로 묶어요. 두 묶음으로 나눌 화면은 `TwoPane`을 써요.

너비 기준은 [머티리얼의 창 크기](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes), 최대 너비와 글자 단계는 [SEED](https://seed-design.io/foundations/layout), 기기가 아니라 공간으로 정하는 원칙은 [애플 가이드](https://developer.apple.com/design/human-interface-guidelines/layout)를 따랐어요.

## 빌드

맥에서:

```
brew install xcodegen
cd ios && xcodegen && open Meomchit.xcodeproj
```

맥이 없으면 GitHub Actions의 `ios` 워크플로가 대신 빌드해요. 실행 결과의 Artifacts에서 받을 수 있어요.

- `screens-ipad`, `screens-iphone`: 시뮬레이터에서 찍은 화면
- `meomchit-unsigned-ipa`: 서명하지 않은 앱 파일. 기기에 넣으려면 Apple 계정으로 서명해야 해요. 무료 계정으로 서명하면 7일 뒤에 다시 넣어야 해요.
