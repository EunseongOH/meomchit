# web

초대 링크 페이지(`/i/{code}`)와 App Links 확인 파일이에요. 개발 스펙 8.5.

- `404.html`: 정적 호스팅(GitHub Pages 등)에서 `/i/{code}` 같은 없는 주소를 열면 이 파일이 보여요. 주소에서 코드를 읽어 `invite-preview`로 닉네임, 앱 이름, 기간, 내기만 가져와요.
- `config.js`: Supabase 주소와 anon 키(공개 값). 프로젝트를 만들면 채워요.
- `.well-known/assetlinks.json`: Play Console의 앱 서명 키 SHA-256 지문을 넣어야 링크가 앱으로 바로 열려요.
- 설치 버튼은 Play 스토어 주소에 `referrer=invite%3D{code}`를 붙여요. 앱은 첫 실행 때 설치 리퍼러에서 코드를 읽어요.

도메인이 정해지면 앱의 `MUMCHIT_INVITE_HOST`와 서버의 `INVITE_BASE_URL`을 같은 값으로 맞춰요.
