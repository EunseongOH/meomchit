# web

초대 링크 페이지(`/i/{code}`)와 App Links 확인 파일이에요. 개발 스펙 8.5.

- `index.html`: 첫 화면(서비스 소개와 약관 링크). 구글 동의 화면과 Play의 홈페이지 주소예요.
- `api/invite.js`: 초대 링크 페이지(`/i/{code}`). 서버에서 `invite-preview`를 읽어 도전장 화면과 링크 미리보기 태그(og:*)를 같이 그려요. 카드 이미지는 앱이 올린 `invite-cards/{code}.jpg`(없으면 `og.png`). "참여하기"는 안드로이드에서 앱이 있으면 앱, 없으면 Play 스토어(초대 코드 포함)를 열어요. 모양은 `invite.css`. 미리보기 태그는 보낸 사람의 언어(`?l=en`, `?l=ja`, 없으면 한국어), 페이지는 받은 사람의 브라우저 언어로 나와요.
- `api/guardian.js`: 보호자 동의 페이지. `/g/{code}`는 자녀가 보낸 링크(소개, 이메일, 메일 확인 기다리기, 완료), `/g/m/{token}`은 동의 메일의 버튼(동의하기, 동의 내용 보기, 취소)예요. 누르는 동작도 이 함수가 받아 서버에 전해요. 자녀가 부탁한 언어(한국어, 일본어)로 보여줘요. 미리보기 이미지는 `og-guardian.png`(일본어는 `og-guardian-ja.png`), 모양은 `guardian.css`.
- `404.html`: 예전 초대 링크 페이지(지금은 일반 404로만 쓰여요). Vercel에서는 `vercel.json`이 `/i/{code}`를 이 파일로 보여줘요. 주소에서 코드를 읽어 `invite-preview`로 닉네임, 앱 이름, 기간, 내기만 가져와요.
- `beta/`: 베타 테스트 참여 약관. 앱에도 언어별로 들어가요. 바꾸면 세 언어를 같이 고치고 앱의 `BETA_TERMS_VERSION`을 올려요(다시 동의를 받아요).
- `config.js`: Supabase 주소와 publishable 키(공개 값).
- `ja/commerce/`: 일본 특정상거래법에 따른 판매자 표시. 일본어 앱의 구독 화면과 설정에서도 열려요.
- `privacy/`, `terms/`: 개인정보처리방침과 이용약관. 문서 원본은 Claude 문서이고, 바꾸면 이 페이지도 같이 고쳐요.
- `en/`, `ja/`: 영어와 일본어 첫 화면, 약관, 개인정보처리방침, 계정 삭제 안내. 한국어 문서를 고치면 같이 고쳐요. 앱에도 언어별로 들어가요.
- `delete-account/`: 계정 삭제 안내(Play 데이터 보안 양식에 넣는 주소).
- `.well-known/assetlinks.json`: Play 앱 서명 키 SHA-256(Play에서 받은 앱)과 업로드 키 SHA-256(직접 설치한 시험판)이 들어 있어요.
- 설치 버튼은 Play 스토어 주소에 `referrer=invite%3D{code}`를 붙여요. 앱은 첫 실행 때 설치 리퍼러에서 코드를 읽어요.

도메인이 정해지면 앱의 `MUMCHIT_INVITE_HOST`와 서버의 `INVITE_BASE_URL`을 같은 값으로 맞춰요.

## 배포

Vercel 프로젝트 `meomchit-web`(루트 디렉터리 `web`)에 연결돼 있어서 main에 합치면 자동으로 올라가요. 주소는 `https://meomchit.sortify.kr`이에요.
