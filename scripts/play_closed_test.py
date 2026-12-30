#!/usr/bin/env python3
"""Play 내부 테스트에 올라간 최신 버전을 비공개 테스트에 똑같이 올려요.

  python3 scripts/play_closed_test.py            Play에서 검사만 하고 저장하지 않아요
  python3 scripts/play_closed_test.py --apply    실제로 올려요(구글 검토를 거쳐 테스터에게 가요)

PLAY_SERVICE_ACCOUNT_JSON 환경 변수와 google-auth, requests가 필요해요.
RELEASE_NOTES 환경 변수에 바뀐 점을 적으면 한국어 출시 노트로 들어가요(500자까지).
비공개 테스트의 첫 버전은 Play Console에서 직접 올려야 해요. 방법은 docs/release.md를 봐요.
"""
import json
import os
import sys

PACKAGE = "app.mumchit"
SOURCE = "internal"
# Play Console의 "비공개 테스트 - Alpha"를 API에서는 alpha라고 불러요.
TARGET = "alpha"
NOTES_LIMIT = 500


def latest(track):
    """테스터에게 나간(completed) 버전 중 번호가 가장 큰 것. 없으면 0이에요."""
    return max((int(code) for release in track.get("releases", []) if release.get("status") == "completed"
                for code in release.get("versionCodes", [])), default=0)


def promote(session, apply, notes=""):
    notes = notes.strip()
    if len(notes) > NOTES_LIMIT:
        sys.exit(f"출시 노트가 {len(notes) - NOTES_LIMIT}자 넘어요")
    base = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PACKAGE}/edits"

    def call(method, url, **kwargs):
        response = session.request(method, url, timeout=60, **kwargs)
        if not response.ok:
            sys.exit(f"Play가 거절했어요 ({response.status_code}, {method} {url.split('/edits')[-1]}): {response.text}")
        return response.json() if response.content else {}

    edit = f"{base}/{call('POST', base, json={})['id']}"
    tracks = {track["track"]: track for track in call("GET", f"{edit}/tracks").get("tracks", [])}
    source, target = latest(tracks.get(SOURCE, {})), latest(tracks.get(TARGET, {}))
    print(f"내부 테스트: {source or '없음'}, 비공개 테스트: {target or '없음'}")
    if not source:
        sys.exit("내부 테스트에 올라간 버전이 없어요")
    if source <= target:
        print("비공개 테스트가 이미 최신이에요. 바꾸지 않았어요.")
        session.request("DELETE", edit, timeout=60)
        return

    release = {"versionCodes": [str(source)], "status": "completed"}
    if notes:
        release["releaseNotes"] = [{"language": "ko-KR", "text": notes}]
    call("PUT", f"{edit}/tracks/{TARGET}", json={"track": TARGET, "releases": [release]})
    call("POST", f"{edit}:validate")
    if not apply:
        session.request("DELETE", edit, timeout=60)
        print("검사를 통과했어요. 올리지는 않았어요.")
        return
    # 심사 중인 변경이 있으면 취소하지 않고 멈춰요.
    call("POST", f"{edit}:commit", params={"changesInReviewBehavior": "ERROR_IF_IN_REVIEW"})
    print(f"비공개 테스트에 {source}을 보냈어요. 구글 검토가 끝나면 테스터에게 가요.")


def main():
    if sys.argv[1:] not in ([], ["--apply"]):
        sys.exit(__doc__)
    from google.auth.transport.requests import AuthorizedSession
    from google.oauth2 import service_account

    credentials = service_account.Credentials.from_service_account_info(
        json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"]),
        scopes=["https://www.googleapis.com/auth/androidpublisher"],
    )
    promote(AuthorizedSession(credentials), "--apply" in sys.argv, os.environ.get("RELEASE_NOTES", ""))


if __name__ == "__main__":
    main()
