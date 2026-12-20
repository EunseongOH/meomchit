# web

초대 링크 페이지(`/i/{code}`)와 App Links 확인 파일이에요. 개발 스펙 8.5.

- `index.html`: 첫 화면(서비스 소개와 약관 링크). 구글 동의 화면과 Play의 홈페이지 주소예요.
- `404.html`: 초대 링크 페이지. Vercel에서는 `vercel.json`이 `/i/{code}`를 이 파일로 보여줘요. 주소에서 코드를 읽어 `invite-preview`로 닉네임, 앱 이름, 기간, 내기만 가져와요.
- `config.js`: Supabase 주소와 publishable 키(공개 값).
- `privacy/`, `terms/`: 개인정보처리방침과 이용약관. 문서 원본은 Claude 문서이고, 바꾸면 이 페이지도 같이 고쳐요.
- `delete-account/`: 계정 삭제 안내(Play 데이터 보안 양식에 넣는 주소).
- `.well-known/assetlinks.json`: 지금은 업로드 키 SHA-256만 들어 있어요. 첫 빌드를 Play에 올린 뒤 Play Console > 앱 무결성의 **앱 서명 키** SHA-256을 목록에 더해야 Play에서 받은 앱에서도 링크가 바로 열려요.
- 설치 버튼은 Play 스토어 주소에 `referrer=invite%3D{code}`를 붙여요. 앱은 첫 실행 때 설치 리퍼러에서 코드를 읽어요.

도메인이 정해지면 앱의 `MUMCHIT_INVITE_HOST`와 서버의 `INVITE_BASE_URL`을 같은 값으로 맞춰요.

## 배포

Vercel 프로젝트 `meomchit-web`(루트 디렉터리 `web`)에 연결돼 있어서 main에 합치면 자동으로 올라가요. 주소는 `https://meomchit.sortify.kr`이에요.
