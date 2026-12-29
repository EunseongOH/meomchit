# 화면 목록

디자인 캔버스(https://claude.ai/artifact/QrWzGdwfiUMmW2QUFvvCST)의 대지 이름이에요. 앱의 라우트 이름과 Compose 화면 이름은 왼쪽 이름을 그대로 써요.


## 0. 캐릭터 · 톤

| 이름 | 화면 |
|---|---|
| `Character` | 캐릭터 · 컬러 가이드 |

## 1. 온보딩

| 이름 | 화면 |
|---|---|
| `Splash` | 스플래시 (오른쪽 위에서 언어 바꾸기) |
| `Intro` | 소개 1 |
| `Intro2` | 소개 2 |
| `Intro3` | 소개 3 |
| `Goal` | 목표 1/5 |
| `Permission` | 권한 2/5: 필수 권한(접근성) 공개 안내와 동의, 멈칫 화면 기록 동의. 계속하면 설정에서 켜는 방법이 아래 시트로 나와요 |
| `PermissionMore` | 권장 권한 한 번에 켜기(알림, 사용 기록, 배터리). 홈 "준비 마저 하기"에서도 열어요 |
| `AccessDisclosure` | 접근성 권한 안내. 홈과 설정에서 열어요. `Permission`과 같은 화면이에요 |
| `PermissionSheet` | 권한 안내 시트 |
| `AppSelect` | 앱 선택 3/5 |
| `RuleFirst` | 첫 규칙 4/5 |
| `MethodPick` | 멈칫 방식 5/5 |
| `Preview` | 미리 해보기 |
| `Done` | 설정 완료 |

## 2. 메인 (하단 탭과 상태별 홈)

| 이름 | 화면 |
|---|---|
| `Main` | 홈 |
| `MainFirstDay` | 홈 · 설치 첫날 |
| `MainPermOff` | 홈 · 권한 꺼짐 |
| `Records` | 기록 |
| `AppRule` | 앱 상세 · 규칙 |
| `LoosenConfirm` | 제한 끄기 전 확인 |
| `Sentences` | 문장 (미리보기, 내 문장과 문장 모음 켜고 끄기) |
| `Settings` | 설정 (언어 바꾸기 창 포함) |

## 3. 개입 (다른 앱 위 오버레이)

| 이름 | 화면 |
|---|---|
| `Entry` | 개입 진입 |
| `EntryChallenge` | 개입 · 도전 중 |
| `Typing` | 문장 따라 쓰기 |
| `Wait` | 1분 명상 |
| `OpenReason` | 그래도 열기를 누른 뒤 이유 고르기 (선택, 기타는 직접 쓰기) |
| `TimeSelect` | 사용 시간 |
| `Success` | 그만두기 성공 |
| `PassToast` | 그냥 열림 알림 (남은 횟수, 남은 시간, 5분 남음) |
| `TimeUp` | 시간 끝 (통과하고 고른 시간, 하루에 그냥 쓸 시간) |
| `MethodFlow` | 멈칫 방식 순환 규칙 |

## 4. 시트, 상세 화면, 알림

| 이름 | 화면 |
|---|---|
| `PauseSheet` | 잠시 쉬기 시트 (시간과 이유) |
| `AppHistory` | 앱별 기록 (쓰기로 한 시간과 이유 포함) |
| `SentenceWrite` | 내 문장 쓰기 |
| `PackDetail` | 문장 모음 상세 |
| `ResetDialog` | 기록 초기화. 닉네임(없으면 확인 문구)을 똑같이 써야 지워져요 |
| `NotifSet` | 알림 문구 |

## 5. 같이 줄이기 (친구 도전과 내기)

| 이름 | 화면 |
|---|---|
| `MainSolo` | 홈 · 도전 없을 때 |
| `RecordsTogetherEmpty` | 기록 · 같이 (처음) |
| `FriendStart` | 같이 줄이기 시작 · Android |
| `FriendStartIOS` | 같이 줄이기 시작 · iOS |
| `FriendInvite` | 같이 탭. 아무도 없으면 초대만 보여요. 여기서 한 단계 들어간 화면에는 하단 탭이 없어요 |
| `FriendManage` | 친구 관리 |
| `ReportSheet` | 신고하기 |
| `ChallengeCreate` | 같이 줄이기 (앱, 기간, 이기는 기준 정하기) |
| `ChallengeCounter` | 다르게 제안받음 |
| `ChallengeRoom` | 누구와 같이 줄일까요 (링크와 목록으로 초대) |
| `ChallengeRoomLimit` | 여럿이 도전 안내 (두 번째 사람을 부를 때) |
| `ChallengeGather` | 모으는 중인 도전 (더 초대하기, 시작하기, 없애기) |
| `ChallengeMemberSheet` | 모으는 중인 사람 더보기 (빼기, 초대 거두기, 차단, 신고) |
| `ChallengeInvite` | 받은 도전 (알림과 링크가 같은 화면) |
| `ChallengeJoined` | 참여한 뒤 시작 기다리기 |
| `ChallengeLate` | 이미 시작했거나 자리가 찬 도전 |
| `ChallengeLive` | 도전 진행 중 |
| `ChallengeLiveGoal` | 진행 중 · 목표 지킨 날 |
| `CheerSheet` | 응원 보내기 |
| `UnlockRequest` | 제한 해제 요청 |
| `UnlockApprove` | 해제 요청 받음 |
| `ChallengeForfeit` | 도전 그만두기 |
| `ChallengeResult` | 도전 결과 |
| `ChallengeResultLose` | 결과 · 짐 |
| `ChallengeResultTie` | 결과 · 비김 |
| `RecordsTogether` | 기록 · 같이 |
| `IntroInvited` | 초대받고 처음 열기 |

## 6. 계정과 탈퇴

| 이름 | 화면 |
|---|---|
| `AccountInfo` | 계정 |
| `DeleteAccount` | 계정 탈퇴 |
| `DeleteConfirm` | 탈퇴 최종 확인 |
| `DeleteDone` | 탈퇴 완료 |

## 7. 여럿이 같이 줄이기 (3~6명)

| 이름 | 화면 |
|---|---|
| `MainGroup` | 홈 · 여럿이 도전 중 |
| `GroupCreate` | 여럿이 도전 만들기 |
| `GroupWaiting` | 수락 기다리는 중 |
| `GroupLive` | 진행 중 · 6명 순위 |
| `GroupCheer` | 여럿에게 응원 |
| `GroupResult` | 결과 · 4명 |
| `GroupRules` | 여럿이 도전 규칙 |

## 8. 플랫폼 설정 (Android 배터리, iOS 단축어)

| 이름 | 화면 |
|---|---|
| `BatteryGuide` | Android 배터리 설정 안내 |
| `BatteryBrand` | Android 제조사 고르기 |
| `AccessFallback` | Android 접근성 없이 쓰기 |
| `IOSHowItWorks` | iOS 권한 2/5 (단축어 방식) |
| `IOSAppPick` | iOS 앱 고르기 3/5 |
| `IOSAppSetup` | iOS 단축어 연결 |
| `IOSImportSheet` | iOS 단축어 가져오기 (시스템 화면 예시) |
| `IOSManualGuide` | iOS 26 이하 직접 추가 |
| `IOSTestOpen` | iOS 연결 확인 |
| `IOSNotifGuide` | iOS 알림 설정 안내 |
| `IOSShield` | iOS 잠긴 앱 화면 (시스템 화면 예시) |

## 9. 흐름 보완

| 이름 | 화면 |
|---|---|
| `AppAdd` | 제한할 앱 편집 (홈에서) |
| `Paywall` | 멈칫 플러스 |
| `DoneInvited` | 준비 끝 (초대받은 사람) |
| `SettingsGuest` | 설정 (로그인 전) |
| `GroupUnlockApprove` | 여럿이 해제 요청 받음 (과반 허락) |

## 10. 상태와 예외

| 이름 | 화면 |
|---|---|
| `NicknameSetup` | 닉네임 정하기 (첫 로그인, 서버가 정한 닉네임을 미리 채움) |
| `NicknameError` | 닉네임 오류 |
| `NicknameEdit` | 닉네임 바꾸기 (계정 화면에서, 디자인 캔버스에는 아직 없음) |
| `UnlockWaiting` | 해제 요청 대기 중 |
| `UnlockApproved` | 해제 요청 허락됨 |
| `UnlockDenied` | 해제 요청 거절, 자동 취소 |
| `ChallengeOpponentOff` | 상대 기록이 멈췄을 때 |
| `EmergencySheet` | 급한 일 바로 열기 |
| `EmergencyUsedUp` | 급한 일 횟수 다 씀 |
| `StrictPause` | 엄격 모드 쉬기 전 문장 |
| `PermissionPartial` | 권한 일부 허용, 돌아왔는데 꺼짐 |

## 11. 지우기와 취소

| 이름 | 화면 |
|---|---|
| `MySentences` | 내 문장 전체 (더보기, 편집) |
| `SentenceMenuSheet` | 내 문장 더보기 시트 |
| `MySentencesUndo` | 지운 뒤 되돌리기 |
| `MySentencesEdit` | 여러 개 지우기 |
| `SentenceEdit` | 문장 고치기 |
| `ChallengeSentSheet` | 보낸 도전 더보기 |
| `ChallengeCancelConfirm` | 보낸 도전 취소 확인 |
| `GroupManageSheet` | 여럿이 도전 관리 (시작 전) |
| `GroupCancelConfirm` | 여럿이 도전 없애기 확인 |
| `LogoutConfirm` | 로그아웃 확인 |

## 12. 설정 상세와 남은 화면

| 이름 | 화면 |
|---|---|
| `OptSentences` | 앱 상세: 이 앱에서 뺄 문장 모음 |
| `OptMeditation` | 앱 상세: 명상 길이 |
| `OptPassTime` | 앱 상세: 통과하면 쓸 시간 |
| `OptReentry` | 앱 상세: 다시 들어올 때 봐주기 |
| `TimeWindows` | 앱 상세: 적용 시간대 |
| `TimeWindowAdd` | 시간대 추가 |
| `TimeWindowMenu` | 시간대 더보기 |
| `OptEmergency` | 설정: 급한 일 바로 열기 |
| `OptDayStart` | 설정: 하루 시작 시간 |
| `Visibility` | 친구에게 보여줄 기록 |
| `FriendUnfriendConfirm` | 친구 끊기 확인 |
| `FriendBlockConfirm` | 차단 확인 |
| `DataExport` | 내 정보 내려받기 |
| `Backup` | 기록 백업 |
| `SubscriptionManage` | 멈칫 플러스 관리 |
| `PlusWelcome` | 플러스 시작 |
| `PlusExpired` | 플러스 끝, 남길 앱 고르기 |

## 13. 초대 링크

| 이름 | 화면 |
|---|---|
| `InviteWebLanding` | 초대 링크 웹 페이지 (앱 없을 때) |
| `InviteUnavailable` | 열 수 없는 초대 |

## 14. 빠진 화면 채우기 (약관, 쉬는 중, 도전 앱, 백업, 예외)

| 이름 | 화면 |
|---|---|
| `TermsAgree` | 약관 동의 (첫 로그인) |
| `TermsList` | 약관과 정책 |
| `TermsDoc` | 약관 본문 보기 |
| `Support` | 문의하기 (자주 묻는 질문, 항목을 골라 메일 쓰기. 기능 건의도 항목 중 하나) |
| `VersionInfo` | 버전 정보 |
| `MainPaused` | 홈 · 잠시 쉬는 중 |
| `AppRuleChallenge` | 앱 상세 · 도전 중인 앱 |
| `ChallengeWaitStart` | 1:1 도전 시작 대기 (수락 후) |
| `ChallengeInviteAppPick` | 받은 도전 · 내 앱 고르기 |
| `ChallengeVoid` | 도전이 결과 없이 끝남 |
| `CheerMenuSheet` | 멈칫 화면 응원 더보기 (숨기기, 신고) |
| `OtherDeviceLogin` | 다른 휴대폰에서 로그인함 (이전 기기) |
| `OfflineSnack` | 오프라인일 때 (요청 보내기 실패) |
| `BackupRestoreConfirm` | 백업 불러오기 확인 |
| `BackupOffer` | 다시 설치 후 로그인: 백업 제안 |

## 15. 만 14세 미만 보호자 동의

| 이름 | 화면 |
|---|---|
| `Under14` | 영어 화면에서 혼자 쓰는 기능 안내 |
| `GuardianAsk` | 보호자에게 부탁하기 |
| `GuardianAskInviter` | 초대한 사람에게 부탁하기 |
| `GuardianWait` | 보호자의 답 기다리기 |
| `GuardianReady` | 동의받은 뒤 가입하기 |
| `GuardianNo` | 동의받지 못했거나 기간이 지남 |
| `GuardianConsent` | 앱에서 보호자로 동의하기 (이메일) |
| `GuardianMail` | 메일에서 동의하기를 기다리기 |
| `GuardianDone` | 동의 완료 |
| `GuardianWeb` | 보호자 동의 웹 페이지 (`/g/{code}`) |
| `GuardianManageWeb` | 동의 내용 보기와 취소 웹 페이지 (`/g/m/{token}`) |
