#!/usr/bin/env python3
"""앱 화면으로 언어별 스토어 이미지를 만들어요.

  python3 store/shots/compose.py <store-shots 결과의 shots 폴더> <Pretendard JP otf 폴더>

phone-3부터는 배경색, 제목, 앱 화면으로 처음부터 그려요.
feature, phone-1, phone-2는 앱 화면 카드와 제목만 바꾸고, 배경과 쉼이는 한국어 이미지(store/images/ko-KR)를 그대로 써요.
Pretendard JP는 npm의 pretendard-jp 꾸러미 안 dist/public/static에 있어요. Pillow가 필요해요.
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

IMAGES = Path(__file__).resolve().parent.parent / "images"
INK, SUB, WHITE, SUB_DARK = "#17191d", "#3b4654", "#ffffff", "#aeb6c2"

# 이미지마다 (제목, 설명)
TEXT = {
    "ko-KR": {
        "feature": ("무심코 여는 앱,\n열기 전에 멈칫", "자주 여는 앱을 골라 두면\n열 때마다 정말 열지 한 번 더 물어요"),
        "phone-1": ("무심코 여는 앱,\n열기 전에 멈칫", "골라 둔 앱을 열 때마다 한 번 더 물어요"),
        "phone-2": ("문장 한 줄 쓰고\n정말 열지 정해요", "자주 열수록 따라 써야 하는 문장이 길어져요"),
    },
    "en-US": {
        "feature": ("Pause before\nyou scroll", "A gentle check each time you\nopen an app you picked"),
        "phone-1": ("Pause before\nyou scroll", "A gentle check each time you open an app you picked"),
        "phone-2": ("Type a line,\nthen decide", "The more you open it, the more you type"),
    },
    "ja-JP": {
        "feature": ("つい開くアプリの\n前に、ひと呼吸", "選んだアプリを開くたびに、\n本当に開くか問いかけます"),
        "phone-1": ("つい開くアプリの\n前に、ひと呼吸", "選んだアプリを開くたびに、本当に開くか問いかけます"),
        "phone-2": ("一文書いてから\n開くか決める", "何度も開くほど、書き写す文が長くなります"),
    },
}
FOLDER = {"ko-KR": "ko", "en-US": "en", "ja-JP": "ja"}

# 처음부터 그리는 이미지: 이름, 앱 화면, 배경색, 그림자색, 언어별 (제목, 설명)
PLAIN = (
    ("phone-3", "challenge", "#ffeec2", "#5a4a2a", {
        "ko-KR": ("누가 덜 여나,\n같이 줄여요", "친구, 가족, 연인과 내기도 걸 수 있어요"),
        "en-US": ("Cut back\ntogether", "See who opens it less, and add a friendly bet"),
        "ja-JP": ("だれかといっしょに\n減らそう", "友だちや家族、恋人と競えます"),
    }),
    ("phone-4", "result_group", "#e4deff", "#3a3270", {
        "ko-KR": ("덜 연 사람이\n1등이에요", "여럿이 함께 도전할 수도 있어요"),
        "en-US": ("Fewest opens\ntakes the crown", "Challenge the whole group"),
        "ja-JP": ("開いた回数が\n少ない人が1位", "みんなでいっしょに挑戦できます"),
    }),
    ("phone-5", "meditation", "#cfe6ff", "#2a4a6a", {
        "ko-KR": ("문장 적기 대신\n1분 명상도 좋아요", "쉼이와 함께 천천히 숨을 골라요"),
        "en-US": ("Or breathe a minute\ninstead of typing", "Slow down before you decide"),
        "ja-JP": ("書き写すかわりに\n1分間の呼吸でも", "ゆっくり息をして、気持ちを落ち着けます"),
    }),
    ("phone-6", "rule", "#d3f2dc", "#2a5a3a", {
        "ko-KR": ("앱마다 규칙을\n다르게 정할 수 있어요", "열 때마다 멈출지, 몇 번 연 뒤에 멈출지 골라요"),
        "en-US": ("Give each app\nits own rules", "Pause every time, or after a few free opens"),
        "ja-JP": ("アプリごとに\nルールを決められる", "開くたびでも、決めた回数を超えてからでも"),
    }),
    ("phone-8", "records", "#ffdce6", "#6a2a42", {
        "ko-KR": ("얼마나 참았는지\n한눈에 보여요", "최근 7일의 변화와 앱별 기록을 볼 수 있어요"),
        "en-US": ("See how often\nyou held back", "Your last 7 days, app by app"),
        "ja-JP": ("やめられた回数が\nひと目でわかる", "直近7日間の変化も、アプリごとの記録も"),
    }),
)


# 위아래로 나눠 두 기능을 보여주는 이미지: 앱 화면, 자르기 시작하는 곳, 카드가 끝나는 곳, 배경색, 그림자색, 언어별 (제목, 설명)
PAIR = "phone-7"
HALVES = (
    ("classic", 866, 890, "#cdeeea", "#1f4f4a", {
        "ko-KR": ("좋아하는 문장을 쓰고", "책 속 문장을 고르거나 내 문장을 더해요"),
        "en-US": ("Type lines you love", "Pick from classic books or add your own"),
        "ja-JP": ("好きなことばを書いて", "名作の一文を選んだり、自分で書き足したり"),
    }),
    ("time", 790, 872, "#ffe0d3", "#6a3a2a", {
        "ko-KR": ("앱을 쓸 시간은 먼저 정해요", "시간이 끝나면 더 쓸지 다시 물어봐요"),
        "en-US": ("Set your app time first", "When it’s up, we’ll check in again"),
        "ja-JP": ("アプリの時間は先に決める", "時間になったら、続けるかもう一度確認します"),
    }),
)

# 앱 화면의 위에서 이만큼 잘라요(px). 기본은 상태 표시줄만 빼요. 가운데에 글이 모인 화면은 빈 곳을 더 줄여요.
TOP = {"meditation": 400}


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


def shadow_card(image, shot, top, box, shade):
    shadow = Image.new("L", image.size)
    ImageDraw.Draw(shadow).rounded_rectangle((box[0], box[1] + 24, box[2], box[3]), 60, fill=70)
    image.paste(Image.new("RGB", image.size, shade), mask=shadow.filter(ImageFilter.GaussianBlur(36)))
    paste_card(image, shot, top, box, 60)


def plain(shots, fonts):
    for name, screen, background, shade, texts in PLAIN:
        for language, (title, sub) in texts.items():
            image = Image.new("RGB", (1080, 1920), background)
            shot = Image.open(shots / FOLDER[language] / f"{screen}.png").convert("RGB")
            shadow_card(image, shot, TOP.get(screen, 128), (100, 440, 980, 2040), shade)
            write(image, (540, 157), title, font(fonts, "Bold", 88), INK, 106, 1000, "mm")
            write(image, (540, 362), sub, font(fonts, "Medium", 37), SUB, 0, 1000, "mm")
            image.save(IMAGES / language / f"{name}.png")


def pair(shots, fonts):
    for language in FOLDER:
        image = Image.new("RGB", (1080, 1920))
        for i, (screen, top, end, background, shade, texts) in enumerate(HALVES):
            half = Image.new("RGB", (1080, 960), background)
            shot = Image.open(shots / FOLDER[language] / f"{screen}.png").convert("RGB")
            shadow_card(half, shot, top, (100, 290, 980, end), shade)
            title, sub = texts[language]
            write(half, (540, 122), title, font(fonts, "Bold", 80), INK, 0, 1000, "mm")
            write(half, (540, 212), sub, font(fonts, "Medium", 37), SUB, 0, 1000, "mm")
            image.paste(half, (0, 960 * i))
        image.save(IMAGES / language / f"{PAIR}.png")


def main(shots, fonts):
    plain(shots, fonts)
    pair(shots, fonts)
    for language, texts in TEXT.items():
        out = IMAGES / language
        out.mkdir(parents=True, exist_ok=True)
        load = lambda name: Image.open(shots / FOLDER[language] / f"{name}.png").convert("RGB")
        base = lambda name: Image.open(IMAGES / "ko-KR" / f"{name}.png").convert("RGB")
        entry, typing = load("entry"), load("typing_half")

        image = base("feature")
        clear(image, (60, 120, 450, 400))
        paste_card(image, entry, 502, (606, 36, 946, 560), 34)
        title, sub = texts["feature"]
        write(image, (77, 172), title, font(fonts, "Bold", 62), INK, 76, 500, "lm")
        write(image, (78, 332), sub, font(fonts, "Medium", 26), SUB, 39, 500, "lm")
        image.save(out / "feature.png")

        for name, shot, top, box, radius, colors, limit in (
            ("phone-1", entry, 441, (140, 450, 940, 2000), 60, (INK, SUB), 1000),
            ("phone-2", typing, 890, (90, 450, 990, 1042), 60, (WHITE, SUB_DARK), 1000),
        ):
            image = base(name)
            clear(image, (210, 90, 870, 400))
            paste_card(image, shot, top, box, radius)
            title, sub = texts[name]
            write(image, (540, 157), title, font(fonts, "Bold", 88), colors[0], 106, limit, "mm")
            write(image, (540, 362), sub, font(fonts, "Medium", 37), colors[1], 0, limit, "mm")
            image.save(out / f"{name}.png")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(Path(sys.argv[1]), Path(sys.argv[2]))
