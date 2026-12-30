#!/usr/bin/env python3
"""store/listings의 앱 이름과 소개글, store/images의 영어와 일본어 이미지를 확인하고 Play Console에 올려요.

  python3 scripts/store_listing.py check           글자 수만 확인
  python3 scripts/store_listing.py push            Play에서 검사만 하고 저장하지 않아요
  python3 scripts/store_listing.py push --apply    실제로 저장해요

push는 PLAY_SERVICE_ACCOUNT_JSON 환경 변수와 google-auth, requests가 필요해요.
"""
import hashlib
import json
import os
import sys
import time
from pathlib import Path

PACKAGE = "app.mumchit"
# 소개글이 없는 언어를 쓰는 사람에게 보이는 언어예요. 한국어와 일본어는 각자 글이 있어서 그대로 보여요.
DEFAULT_LANGUAGE = "en-US"
IMAGE_TYPES = ("icon", "featureGraphic", "phoneScreenshots")
IMAGE_LANGUAGES = ("en-US", "ja-JP", "ko-KR")
REPO = Path(__file__).resolve().parent.parent
ROOT = REPO / "store" / "listings"
# 파일 이름: (Play API 필드, 최대 글자 수)
FIELDS = {
    "title": ("title", 30),
    "short": ("shortDescription", 80),
    "full": ("fullDescription", 4000),
}


def load():
    listings, errors = {}, []
    for folder in sorted(p for p in ROOT.iterdir() if p.is_dir()):
        listing = {"language": folder.name}
        for name, (field, limit) in FIELDS.items():
            path = folder / f"{name}.txt"
            text = path.read_text(encoding="utf-8").strip() if path.exists() else ""
            print(f"{folder.name} {name}: {len(text)}/{limit}")
            if not text:
                errors.append(f"{folder.name}/{name}.txt가 비어 있어요")
            elif len(text) > limit:
                errors.append(f"{folder.name}/{name}.txt가 {len(text) - limit}자 넘어요")
            listing[field] = text
        listings[folder.name] = listing
    if not listings:
        errors.append("store/listings에 언어 폴더가 없어요")
    if errors:
        sys.exit("\n".join(errors))
    return listings


def image_files(language):
    folder = REPO / "store" / "images" / language
    return {
        "icon": [REPO / "docs" / "brand" / "icon-play-512.png"],
        "featureGraphic": [folder / "feature.png"],
        "phoneScreenshots": sorted(folder.glob("phone-*.png")),
    }


def push(listings, apply):
    from google.auth.transport.requests import AuthorizedSession
    from google.oauth2 import service_account

    credentials = service_account.Credentials.from_service_account_info(
        json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"]),
        scopes=["https://www.googleapis.com/auth/androidpublisher"],
    )
    session = AuthorizedSession(credentials)
    # 권한 문제를 찾을 때 Play Console의 어느 계정인지 알 수 있게 @ 앞부분만 남겨요.
    print("서비스 계정:", credentials.service_account_email.split("@")[0])
    base = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PACKAGE}/edits"

    def call(method, url, **kwargs):
        # Play가 가끔 503을 돌려줘요. 두 번 보내도 결과가 같은 요청만 다시 보내요.
        for wait in (2, 8, None):
            response = session.request(method, url, timeout=60, **kwargs)
            if response.status_code < 500 or method == "POST" or wait is None:
                break
            time.sleep(wait)
        if not response.ok:
            sys.exit(f"Play가 거절했어요 ({response.status_code}, {method} {url.split('/edits')[-1]}): {response.text}")
        return response.json() if response.content else {}

    edit = f"{base}/{call('POST', base, json={})['id']}"
    details = call("GET", f"{edit}/details")
    current_default = details.get("defaultLanguage")
    print("기본 언어:", current_default)
    # 로그가 공개라서 연락처 값은 남기지 않고 채워졌는지만 보여 줘요.
    print("연락처 이메일:", "있음" if details.get("contactEmail") else "없음")
    # 덮어쓰기 전에 지금 내용을 로그에 남겨요. 되돌릴 때 써요.
    print("지금 Play에 있는 내용:")
    print(json.dumps(call("GET", f"{edit}/listings").get("listings", []), ensure_ascii=False, indent=2))

    for language, listing in listings.items():
        # PATCH는 보내지 않은 항목(홍보 동영상)을 그대로 둬요. 아직 없는 언어는 PUT으로 만들어요.
        url = f"{edit}/listings/{language}"
        exists = session.get(url, timeout=60)
        if exists.status_code not in (200, 404):
            sys.exit(f"Play가 거절했어요 ({exists.status_code}): {exists.text}")
        call("PATCH" if exists.ok else "PUT", url, json=listing)

    upload = edit.replace("googleapis.com/", "googleapis.com/upload/", 1)
    for language in IMAGE_LANGUAGES:
        for kind, files in image_files(language).items():
            url = f"{edit}/listings/{language}/{kind}"
            data = [path.read_bytes() for path in files]
            current = [image.get("sha256") for image in call("GET", url).get("images", [])]
            if current == [hashlib.sha256(content).hexdigest() for content in data]:
                continue
            if current:
                call("DELETE", url)
            for content in data:
                call("POST", f"{upload}/listings/{language}/{kind}", params={"uploadType": "media"},
                     data=content, headers={"Content-Type": "image/png"})
            # 덮어쓴 이미지가 저장소의 어느 파일이었는지 찾을 때 써요.
            print(f"{language} {kind}: {len(data)}장 바꿔요. 전에 있던 이미지:", ", ".join((sha or "")[:12] for sha in current) or "없음")

    images = {}
    for language in listings:
        counts = [len(call("GET", f"{edit}/listings/{language}/{kind}").get("images", [])) for kind in IMAGE_TYPES]
        images[language] = all(counts)
        print(f"{language} 이미지:", ", ".join(f"{kind} {count}" for kind, count in zip(IMAGE_TYPES, counts)))

    # 글을 먼저 쓴 뒤에 바꿔요. 이미지가 없는 언어에는 기본 언어의 이미지가 보여서, 이미지까지 있어야 바꿔요.
    # 연락처 이메일이 없으면 Play가 이 변경을 거절해요. 준비가 덜 됐으면 소개글만 올려요.
    if current_default == DEFAULT_LANGUAGE:
        pass
    elif not details.get("contactEmail") or not images.get(DEFAULT_LANGUAGE):
        print("기본 언어는 그대로 뒀어요. 연락처 이메일과", DEFAULT_LANGUAGE, "이미지가 모두 있어야 바꿔요.")
    else:
        call("PUT", f"{edit}/details", json={**details, "defaultLanguage": DEFAULT_LANGUAGE})
        print("바꿀 기본 언어:", DEFAULT_LANGUAGE)

    call("POST", f"{edit}:validate")
    if not apply:
        session.delete(edit, timeout=60)
        print("검사를 통과했어요. 저장하지는 않았어요.")
        return
    # 심사 중인 변경이 있으면 취소하지 않고 멈춰요.
    call("POST", f"{edit}:commit", params={"changesInReviewBehavior": "ERROR_IF_IN_REVIEW"})
    print("올렸어요:", ", ".join(listings))


if __name__ == "__main__":
    command = sys.argv[1:]
    if command == ["check"]:
        load()
    elif command in (["push"], ["push", "--apply"]):
        push(load(), "--apply" in command)
    else:
        sys.exit(__doc__)
