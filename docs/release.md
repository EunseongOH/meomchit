# Play 내부 테스트 배포

멈칫은 접근성 권한을 써서, 브라우저나 파일 관리자로 받은 APK는 Play 프로텍트가 설치를 막아요.
테스트도 Play 내부 테스트 트랙으로 설치해요.

## 한 번만 하는 설정

1. **Play Console 계정 확인이 끝나면** "앱 만들기"로 멈칫을 등록해요. 패키지 이름은 `app.mumchit`이에요.
2. **업로드 키 만들기.** Play 앱 서명을 쓰고, 우리는 업로드 키만 가져요. 업로드 키를 잃어버려도 Play Console에서 재설정할 수 있어요.
   ```
   keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
3. **GitHub Secrets에 넣기** (저장소 Settings > Secrets and variables > Actions > New repository secret)

   | 이름 | 값 |
   |---|---|
   | `UPLOAD_KEYSTORE_BASE64` | `base64 -w0 upload.jks`의 결과 |
   | `UPLOAD_KEYSTORE_PASSWORD` | 키스토어 비밀번호 |
   | `UPLOAD_KEY_ALIAS` | `upload` |
   | `UPLOAD_KEY_PASSWORD` | 키 비밀번호 |

4. **첫 AAB는 직접 올려요.** Actions의 `release` 실행 결과에서 `mumchit-release-aab`를 받아 Play Console > 테스트 > 내부 테스트 > 새 버전 만들기에 올려요. Play 업로드 API는 처음 올리는 앱에는 쓸 수 없어요.
5. **자동 업로드 켜기.** Google Cloud에서 서비스 계정을 만들고 JSON 키를 받아요. Play Console > 사용자 및 권한에서 그 서비스 계정 이메일을 초대하고 이 앱의 "테스트 트랙에 출시" 권한을 줘요. JSON 파일 내용을 `PLAY_SERVICE_ACCOUNT_JSON` 비밀 값으로 넣어요.
6. **테스터 넣기.** 내부 테스트 > 테스터에서 이메일 목록을 만들고, 참여 링크를 테스터에게 보내요.

## 그다음부터

`main`에 합쳐질 때마다 `release` 워크플로가 서명된 AAB를 만들어 내부 테스트 트랙에 올려요.
테스터 휴대폰에는 Play 스토어 업데이트로 들어가요.

## 스토어 소개글

언어별 앱 이름, 짧은 설명, 자세한 설명은 `store/listings/<언어>/`의 `title.txt`, `short.txt`, `full.txt`에 있어요.
언어마다 다르게 쓰는 것과 다른 회사 앱 이름을 쓰는 규칙은 `store/README.md`를 봐요.

1. 고친 뒤 `python3 scripts/store_listing.py check`로 글자 수를 확인해요(30자, 80자, 4000자).
2. PR을 올리면 Play에서 검사만 해요. `main`에 합친 다음 Actions의 `store-listing`을 실행해요. 그냥 실행하면 Play에서 검사만 하고, `apply`를 켜면 저장해요.

서비스 계정에는 Play Console > 사용자 및 권한에서 이 앱의 "앱 정보 관리"와 "프로덕션으로 출시, 기기 제외, Play 앱 서명 사용" 권한이 둘 다 있어야 해요. 앞의 것만 있으면 문구는 써지지만 검사와 저장이 403으로 거절돼요.
이미 공개된 앱이면 저장한 내용이 심사로 넘어가요. 덮어쓰기 전 내용은 실행 로그에 남아요.

기본 언어는 영어(`en-US`)로 바꿀 거예요. Play Console의 스토어 설정에 연락처 이메일이 있고 영어 아이콘, 그래픽 이미지, 휴대전화 스크린샷이 모두 올라가 있으면 소개글을 저장할 때 같이 바뀌어요. 한국어와 일본어를 쓰는 사람에게는 계속 각자의 소개글이 보여요.
