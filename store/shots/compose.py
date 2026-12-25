#!/usr/bin/env python3
"""한국어 스토어 이미지를 바탕으로 영어와 일본어 이미지를 만들어요.

  python3 store/shots/compose.py <store-shots 결과의 shots 폴더> <Pretendard JP otf 폴더>

앱 화면 카드와 제목만 그 언어로 바꾸고, 배경과 쉼이는 한국어 이미지(store/images/ko-KR)를 그대로 써요.
Pretendard JP는 npm의 pretendard-jp 꾸러미 안 dist/public/static에 있어요. Pillow가 필요해요.
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

IMAGES = Path(__file__).resolve().parent.parent / "images"
INK, SUB, WHITE, SUB_DARK = "#17191d", "#3b4654", "#ffffff", "#aeb6c2"

# 이미지마다 (제목, 설명). 두 번째 이미지는 양쪽에 쉼이가 있어서 설명이 짧아야 해요.
TEXT = {
    "en-US": {
        "feature": ("Pause before\nyou scroll", "A gentle check each time you\nopen an app you picked"),
        "phone-1": ("Pause before\nyou scroll", "A gentle check each time you open an app you picked"),
        "phone-2": ("Cut back\ntogether", "See who opens it less"),
        "phone-3": ("Type a line,\nthen decide", "A few seconds to think it over"),
    },
    "ja-JP": {
        "feature": ("つい開くアプリの\n前に、ひと呼吸", "選んだアプリを開くたびに、\n本当に開くか問いかけます"),
        "phone-1": ("つい開くアプリの\n前に、ひと呼吸", "選んだアプリを開くたびに、本当に開くか問いかけます"),
        "phone-2": ("だれかといっしょに\n減らそう", "友だちや家族、恋人と競えます"),
        "phone-3": ("一文書いてから\n開くか決める", "書き写すあいだに、ひと息つけます"),
    },
}
FOLDER = {"en-US": "en", "ja-JP": "ja"}


def font(folder, weight, size):
    return ImageFont.truetype(str(folder / f"PretendardJP-{weight}.otf"), size)


def paste_card(image, shot, top, box, radius):
    """[shot]의 [top]부터를 [box] 너비에 맞춰 둥근 카드로 얹어요. box의 아래가 이미지 밖이면 거기서 잘려요."""
    left, y, right, bottom = box
    scale = (right - left) / shot.width
    # 화면 맨 아래의 내비게이션 막대는 빼고, 모자란 만큼은 화면 배경색으로 이어요.
    end = shot.height - 60
    height = round((bottom - y) / scale)
    crop = Image.new("RGB", (shot.width, height), shot.getpixel((4, end - 1)))
    crop.paste(shot.crop((0, top, shot.width, min(top + height, end))))
    card = crop.resize((right - left, bottom - y), Image.LANCZOS)
    mask = Image.new("L", (card.width * 4, card.height * 4))
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), radius * 4, fill=255)
    image.paste(card, (left, y), mask.resize(card.size, Image.LANCZOS))


def write(image, xy, text, face, fill, line, limit, anchor):
    draw = ImageDraw.Draw(image)
    for i, row in enumerate(text.split("\n")):
        width = draw.textlength(row, font=face)
        if width > limit:
            sys.exit(f"'{row}'가 {width - limit:.0f}px 넘어요")
        draw.text((xy[0], xy[1] + i * line), row, font=face, fill=fill, anchor=anchor)


def clear(image, box):
    ImageDraw.Draw(image).rectangle(box, fill=image.getpixel((box[0], box[1])))


def main(shots, fonts):
    for language, texts in TEXT.items():
        out = IMAGES / language
        out.mkdir(parents=True, exist_ok=True)
        load = lambda name: Image.open(shots / FOLDER[language] / f"{name}.png").convert("RGB")
        base = lambda name: Image.open(IMAGES / "ko-KR" / f"{name}.png").convert("RGB")
        entry, typing, challenge = load("entry"), load("typing_half"), load("challenge")

        image = base("feature")
        clear(image, (60, 120, 450, 400))
        paste_card(image, entry, 502, (606, 36, 946, 560), 34)
        title, sub = texts["feature"]
        write(image, (77, 172), title, font(fonts, "Bold", 62), INK, 76, 500, "lm")
        write(image, (78, 332), sub, font(fonts, "Medium", 26), SUB, 39, 500, "lm")
        image.save(out / "feature.png")

        for name, shot, top, box, radius, colors, limit in (
            ("phone-1", entry, 441, (140, 450, 940, 2000), 60, (INK, SUB), 1000),
            ("phone-2", challenge, 107, (140, 450, 940, 2000), 60, (INK, SUB), 660),
            ("phone-3", typing, 890, (90, 450, 990, 1042), 60, (WHITE, SUB_DARK), 1000),
        ):
            image = base(name)
            clear(image, (210, 90, 870, 400))
            paste_card(image, shot, top, box, radius)
            title, sub = texts[name]
            write(image, (540, 157), title, font(fonts, "Bold", 88), colors[0], 106, limit if name != "phone-2" else 1000, "mm")
            write(image, (540, 362), sub, font(fonts, "Medium", 37), colors[1], 0, limit, "mm")
            image.save(out / f"{name}.png")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(Path(sys.argv[1]), Path(sys.argv[2]))
