# web

초대 링크 페이지(`/i/{code}`)와 App Links 확인 파일이에요. 개발 스펙 8.5.

- `404.html`: 정적 호스팅(GitHub Pages 등)에서 `/i/{code}` 같은 없는 주소를 열면 이 파일이 보여요. 주소에서 코드를 읽어 `invite-preview`로 닉네임, 앱 이름, 기간, 내기만 가져와요.
- `config.js`: Supabase 주소와 publishable 키(공개 값).
- `privacy/`, `terms/`: 개인정보처리방침과 이용약관. 문서 원본은 Claude 문서이고, 바꾸면 이 페이지도 같이 고쳐요.
- `delete-account/`: 계정 삭제 안내(Play 데이터 보안 양식에 넣는 주소).
- `.well-known/assetlinks.json`: Play Console의 앱 서명 키 SHA-256 지문을 넣어야 링크가 앱으로 바로 열려요.
- 설치 버튼은 Play 스토어 주소에 `referrer=invite%3D{code}`를 붙여요. 앱은 첫 실행 때 설치 리퍼러에서 코드를 읽어요.

도메인이 정해지면 앱의 `MUMCHIT_INVITE_HOST`와 서버의 `INVITE_BASE_URL`을 같은 값으로 맞춰요.
