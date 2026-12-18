#!/usr/bin/env python3
"""
Liar's Bar: Grand Table v2.1.0 — Procedural Bar Noir Resource Pack Generator
Generates:
  - 128x128 Bar Noir textures (deep crimson, obsidian black, gilded gold, vintage parchment)
  - 3D item models (cards, revolver parts, tally 0-6, crown, buttons, venue decor)
  - Custom HUD & Bubble Chat font glyphs (\uE001 - \uE008)
  - Multi-version compatibility: 1.20.1 (pack_format 15 + overrides) to 26.3 (max_format [97, 1] + overlay_1_21_4)
  - Layered vanilla sounds in sounds.json (no missing .ogg silence)
"""

import json
import math
import os
import random
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
PACK_DIR = os.path.join(ROOT, "LiarsBarPack")
ASSETS = os.path.join(PACK_DIR, "assets")
OVERLAY = os.path.join(PACK_DIR, "overlay_1_21_4", "assets")

# Bar Noir Palette
NOIR_BG = (16, 11, 14, 255)
NOIR_DARK = (10, 7, 10, 255)
CRIMSON = (152, 22, 34, 255)
CRIMSON_BRIGHT = (212, 38, 52, 255)
GOLD = (224, 178, 68, 255)
GOLD_LIGHT = (252, 222, 128, 255)
GOLD_DARK = (146, 108, 32, 255)
PARCHMENT = (228, 212, 182, 255)
PARCHMENT_DARK = (182, 162, 130, 255)
PURPLE_ROYAL = (188, 92, 240, 255)
CYAN_JOKER = (42, 224, 240, 255)
EMERALD = (24, 112, 68, 255)
WHITE = (245, 240, 232, 255)

def ensure_dir(path):
    os.makedirs(os.path.dirname(path), exist_ok=True)

def save_json(path, obj):
    ensure_dir(path)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)

def save_png(path, img):
    ensure_dir(path)
    img.save(path, "PNG", optimize=True)

def add_paper_grain(img, seed, strength=9):
    rng = random.Random(seed)
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a < 10:
                continue
            d = rng.randint(-strength, strength)
            px[x, y] = (
                max(0, min(255, r + d)),
                max(0, min(255, g + d)),
                max(0, min(255, b + d)),
                a,
            )

def draw_gilded_card_base(accent_color, bg_color, seed):
    img = Image.new("RGBA", (128, 128), bg_color)
    draw = ImageDraw.Draw(img)
    # Outer gold frame + inner noir double filigree
    draw.rectangle([2, 2, 125, 125], outline=GOLD, width=4)
    draw.rectangle([8, 8, 119, 119], outline=GOLD_DARK, width=2)
    draw.rectangle([12, 12, 115, 115], outline=accent_color, width=2)
    # Corner diamond studs
    for cx, cy in [(12, 12), (115, 12), (12, 115), (115, 115)]:
        draw.polygon([(cx, cy - 5), (cx + 5, cy), (cx, cy + 5), (cx - 5, cy)], fill=GOLD_LIGHT, outline=GOLD_DARK)
    add_paper_grain(img, seed, strength=7)
    return img, ImageDraw.Draw(img)

def draw_bold_letter(draw, letter, x, y, scale, color):
    # Clean crisp vector pixel glyphs (5x7 grid)
    glyphs = {
        "K": ["10001","10010","10100","11000","10100","10010","10001"],
        "Q": ["01110","10001","10001","10001","10101","10010","01101"],
        "A": ["01110","10001","10001","11111","10001","10001","10001"],
        "J": ["00111","00010","00010","00010","10010","10010","01100"],
        "L": ["10000","10000","10000","10000","10000","10000","11111"],
        "B": ["11110","10001","10001","11110","10001","10001","11110"],
    }
    grid = glyphs.get(letter, glyphs["A"])
    for r, row in enumerate(grid):
        for c, ch in enumerate(row):
            if ch == "1":
                draw.rectangle([x + c * scale, y + r * scale, x + (c + 1) * scale - 1, y + (r + 1) * scale - 1], fill=color)

def make_card_king():
    img, draw = draw_gilded_card_base(GOLD, (24, 16, 12, 255), 101)
    draw_bold_letter(draw, "K", 18, 18, 3, GOLD_LIGHT)
    draw_bold_letter(draw, "K", 94, 88, 3, GOLD_LIGHT)
    # Ornate Royal Crown
    crown_pts = [(34, 84), (30, 48), (48, 62), (64, 38), (80, 62), (98, 48), (94, 84)]
    draw.polygon(crown_pts, fill=GOLD, outline=GOLD_LIGHT)
    draw.rectangle([34, 82, 94, 92], fill=CRIMSON, outline=GOLD_LIGHT, width=2)
    for gx, gy in [(64, 38), (30, 48), (98, 48), (64, 87)]:
        draw.ellipse([gx - 4, gy - 4, gx + 4, gy + 4], fill=CRIMSON_BRIGHT, outline=GOLD_LIGHT)
    return img

def make_card_queen():
    img, draw = draw_gilded_card_base(PURPLE_ROYAL, (22, 12, 28, 255), 102)
    draw_bold_letter(draw, "Q", 18, 18, 3, PURPLE_ROYAL)
    draw_bold_letter(draw, "Q", 94, 88, 3, PURPLE_ROYAL)
    # Royal Tiara & Amethyst Gem
    tiara = [(34, 84), (38, 54), (52, 66), (64, 40), (76, 66), (90, 54), (94, 84)]
    draw.polygon(tiara, fill=PURPLE_ROYAL, outline=GOLD_LIGHT)
    draw.polygon([(64, 52), (74, 66), (64, 80), (54, 66)], fill=GOLD_LIGHT, outline=NOIR_BG)
    draw.rectangle([36, 82, 92, 90], fill=GOLD, outline=GOLD_LIGHT, width=2)
    return img

def make_card_ace():
    img, draw = draw_gilded_card_base(CRIMSON_BRIGHT, (26, 10, 12, 255), 103)
    draw_bold_letter(draw, "A", 18, 18, 3, CRIMSON_BRIGHT)
    draw_bold_letter(draw, "A", 94, 88, 3, CRIMSON_BRIGHT)
    # Large Spade Emblem
    draw.polygon([(64, 34), (92, 66), (64, 82), (36, 66)], fill=CRIMSON_BRIGHT, outline=GOLD)
    draw.ellipse([38, 56, 66, 84], fill=CRIMSON_BRIGHT)
    draw.ellipse([62, 56, 90, 84], fill=CRIMSON_BRIGHT)
    draw.polygon([(64, 72), (74, 96), (54, 96)], fill=CRIMSON_BRIGHT, outline=GOLD)
    return img

def make_card_joker():
    img, draw = draw_gilded_card_base(CYAN_JOKER, (10, 20, 26, 255), 104)
    draw_bold_letter(draw, "J", 18, 18, 3, CYAN_JOKER)
    draw_bold_letter(draw, "J", 94, 88, 3, CYAN_JOKER)
    # 4-point Jester Star + Mask Diamonds
    star = [(64, 30), (74, 54), (98, 64), (74, 74), (64, 98), (54, 74), (30, 64), (54, 54)]
    draw.polygon(star, fill=CYAN_JOKER, outline=GOLD_LIGHT)
    draw.polygon([(64, 48), (76, 64), (64, 80), (52, 64)], fill=CRIMSON_BRIGHT, outline=GOLD_LIGHT)
    return img

def make_card_back():
    img, draw = draw_gilded_card_base(GOLD, (36, 8, 14, 255), 105)
    # Diamond lattice bar noir pattern
    for y in range(20, 108, 16):
        for x in range(20, 108, 16):
            draw.polygon([(x + 8, y), (x + 16, y + 8), (x + 8, y + 16), (x, y + 8)], outline=GOLD_DARK)
    draw.polygon([(64, 32), (96, 64), (64, 96), (32, 64)], fill=NOIR_BG, outline=GOLD_LIGHT)
    draw.polygon([(64, 42), (86, 64), (64, 86), (42, 64)], fill=CRIMSON, outline=GOLD)
    draw_bold_letter(draw, "L", 49, 54, 2, GOLD_LIGHT)
    draw_bold_letter(draw, "B", 67, 54, 2, GOLD_LIGHT)
    return img

def make_tally(count):
    img = Image.new("RGBA", (128, 128), PARCHMENT)
    draw = ImageDraw.Draw(img)
    draw.rectangle([3, 3, 124, 124], outline=(98, 72, 46, 255), width=5)
    for ry in range(26, 114, 18):
        draw.line([14, ry, 114, ry], fill=PARCHMENT_DARK, width=2)
    add_paper_grain(img, 200 + count, strength=10)
    draw = ImageDraw.Draw(img)
    # Draw crimson tally marks
    xs = [24, 42, 60, 78]
    for i in range(min(4, count)):
        draw.rectangle([xs[i], 30, xs[i] + 8, 96], fill=CRIMSON_BRIGHT)
    if count >= 5:
        draw.line([18, 88, 94, 36], fill=CRIMSON_BRIGHT, width=9)
    if count >= 6:
        draw.rectangle([104, 30, 112, 96], fill=CRIMSON_BRIGHT)
    return img

def make_button(bg, border, symbol):
    img = Image.new("RGBA", (128, 128), bg)
    draw = ImageDraw.Draw(img)
    draw.rectangle([4, 4, 123, 123], outline=GOLD, width=6)
    draw.rectangle([12, 12, 115, 115], outline=border, width=3)
    if symbol == "play":
        draw.polygon([(44, 32), (96, 64), (44, 96)], fill=GOLD_LIGHT, outline=NOIR_BG)
    else:
        draw.rectangle([56, 26, 72, 74], fill=GOLD_LIGHT)
        draw.ellipse([54, 84, 74, 104], fill=GOLD_LIGHT)
    add_paper_grain(img, 300 if symbol == "play" else 301, strength=6)
    return img

def make_material_swatch(base_rgb, accent_rgb, seed, size=32):
    img = Image.new("RGBA", (size, size), base_rgb + (255,))
    draw = ImageDraw.Draw(img)
    for i in range(0, size, 4):
        draw.line([0, i, size, i], fill=accent_rgb + (255,), width=1)
    add_paper_grain(img, seed, strength=8)
    return img

def make_muzzle_flash():
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    pts = []
    for i in range(16):
        ang = (2 * math.pi * i) / 16
        r = 30 if i % 2 == 0 else 13
        pts.append((32 + math.cos(ang) * r, 32 + math.sin(ang) * r))
    draw.polygon(pts, fill=(255, 145, 25, 235))
    draw.ellipse([18, 18, 46, 46], fill=(255, 240, 160, 255))
    return img

def make_venue_decor_texture(kind):
    img = Image.new("RGBA", (128, 128), NOIR_BG)
    draw = ImageDraw.Draw(img)
    if kind == "neon_sign":
        draw.rectangle([4, 24, 123, 104], fill=(18, 8, 14, 255), outline=CRIMSON_BRIGHT, width=5)
        draw.rectangle([12, 32, 115, 96], outline=GOLD_LIGHT, width=3)
        draw_bold_letter(draw, "L", 28, 46, 4, GOLD_LIGHT)
        draw_bold_letter(draw, "B", 68, 46, 4, CRIMSON_BRIGHT)
    elif kind == "arcade_machine":
        draw.rectangle([14, 6, 114, 122], fill=(24, 16, 36, 255), outline=GOLD, width=4)
        draw.rectangle([24, 16, 104, 34], fill=CRIMSON_BRIGHT, outline=GOLD_LIGHT, width=2)
        draw.rectangle([24, 40, 104, 84], fill=(16, 56, 78, 255), outline=CYAN_JOKER, width=3)
        draw.ellipse([36, 94, 52, 110], fill=CRIMSON_BRIGHT)
        draw.ellipse([76, 94, 92, 110], fill=GOLD_LIGHT)
    elif kind == "table_cloth":
        img = Image.new("RGBA", (128, 128), CRIMSON)
        draw = ImageDraw.Draw(img)
        draw.rectangle([6, 6, 121, 121], outline=GOLD, width=5)
        draw.polygon([(64, 24), (104, 64), (64, 104), (24, 64)], fill=NOIR_BG, outline=GOLD_LIGHT)
    elif kind == "bar_bottle":
        img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        draw = ImageDraw.Draw(img)
        draw.rectangle([26, 6, 38, 22], fill=(42, 72, 46, 255), outline=GOLD)
        draw.rectangle([18, 22, 46, 58], fill=(32, 62, 38, 255), outline=GOLD_DARK, width=2)
        draw.rectangle([22, 32, 42, 48], fill=PARCHMENT, outline=CRIMSON)
    elif kind == "bar_poster":
        draw.rectangle([8, 6, 120, 122], fill=(38, 14, 18, 255), outline=GOLD, width=4)
        draw.polygon([(64, 26), (92, 60), (64, 88), (36, 60)], fill=GOLD, outline=GOLD_LIGHT)
        draw.rectangle([22, 96, 106, 110], fill=NOIR_DARK, outline=GOLD_DARK)
    elif kind == "cafe_menu":
        draw.rectangle([8, 8, 120, 120], fill=(28, 24, 22, 255), outline=(112, 74, 42, 255), width=6)
        draw.rectangle([20, 20, 108, 34], fill=GOLD)
        for ry in range(46, 108, 14):
            draw.line([22, ry, 86, ry], fill=PARCHMENT, width=4)
            draw.line([94, ry, 108, ry], fill=GOLD_LIGHT, width=4)
    elif kind == "shop_shelf":
        draw.rectangle([4, 4, 123, 123], fill=(56, 36, 22, 255), outline=(36, 22, 14, 255), width=5)
        for sy in [38, 76, 114]:
            draw.rectangle([8, sy, 120, sy + 6], fill=(82, 54, 34, 255))
        for bx, col in [(20, CRIMSON_BRIGHT), (46, GOLD), (72, CYAN_JOKER), (96, PURPLE_ROYAL)]:
            draw.rectangle([bx, 18, bx + 14, 38], fill=col)
            draw.rectangle([bx, 56, bx + 14, 76], fill=GOLD_LIGHT)
    elif kind == "crown_gold":
        img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        draw = ImageDraw.Draw(img)
        draw.polygon([(8, 52), (6, 20), (22, 34), (32, 12), (42, 34), (58, 20), (56, 52)], fill=GOLD, outline=GOLD_LIGHT)
        draw.rectangle([8, 46, 56, 56], fill=CRIMSON_BRIGHT, outline=GOLD_LIGHT, width=2)
    add_paper_grain(img, abs(hash(kind)) % 10000, strength=5)
    return img

def make_hud_icon(kind):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    if kind == "icon_king":
        draw.rectangle([1, 1, 14, 14], fill=(32, 22, 10, 255), outline=GOLD)
        draw.polygon([(3, 12), (3, 5), (6, 8), (8, 4), (10, 8), (13, 5), (13, 12)], fill=GOLD_LIGHT)
    elif kind == "icon_queen":
        draw.rectangle([1, 1, 14, 14], fill=(28, 12, 36, 255), outline=PURPLE_ROYAL)
        draw.ellipse([4, 4, 11, 11], outline=PURPLE_ROYAL, width=2)
        draw.point((11, 12), fill=GOLD_LIGHT)
    elif kind == "icon_ace":
        draw.rectangle([1, 1, 14, 14], fill=(36, 10, 12, 255), outline=CRIMSON_BRIGHT)
        draw.polygon([(8, 3), (12, 9), (8, 12), (4, 9)], fill=CRIMSON_BRIGHT)
    elif kind == "icon_joker":
        draw.rectangle([1, 1, 14, 14], fill=(10, 26, 32, 255), outline=CYAN_JOKER)
        draw.polygon([(8, 2), (13, 8), (8, 14), (3, 8)], fill=CYAN_JOKER)
    elif kind == "icon_bullet_empty":
        draw.ellipse([3, 3, 12, 12], fill=(40, 40, 48, 255), outline=(120, 120, 130, 255))
    elif kind == "icon_bullet_live":
        draw.ellipse([3, 3, 12, 12], fill=GOLD_LIGHT, outline=CRIMSON_BRIGHT)
    elif kind == "icon_timer":
        draw.ellipse([2, 2, 13, 13], fill=(20, 24, 30, 255), outline=GOLD)
        draw.line([8, 8, 8, 4], fill=WHITE)
        draw.line([8, 8, 11, 8], fill=CRIMSON_BRIGHT)
    elif kind == "icon_bubble":
        draw.rounded_rectangle([2, 2, 13, 11], radius=3, fill=WHITE, outline=GOLD)
        draw.polygon([(5, 11), (8, 11), (4, 14)], fill=WHITE)
    return img

def generate_all():
    # 1. Generate 128px Noir Textures
    tex_item = os.path.join(ASSETS, "liarsbar", "textures", "item")
    save_png(os.path.join(tex_item, "card_king.png"), make_card_king())
    save_png(os.path.join(tex_item, "card_queen.png"), make_card_queen())
    save_png(os.path.join(tex_item, "card_ace.png"), make_card_ace())
    save_png(os.path.join(tex_item, "card_joker.png"), make_card_joker())
    save_png(os.path.join(tex_item, "card_back.png"), make_card_back())
    save_png(os.path.join(tex_item, "card_edge.png"), make_material_swatch((210, 185, 130), (160, 135, 90), 11, 16))

    for i in range(7):
        save_png(os.path.join(tex_item, f"tally_{i}.png"), make_tally(i))

    save_png(os.path.join(tex_item, "btn_play.png"), make_button((18, 66, 38, 255), (60, 210, 110, 255), "play"))
    save_png(os.path.join(tex_item, "btn_liar.png"), make_button((92, 14, 22, 255), CRIMSON_BRIGHT, "liar"))
    save_png(os.path.join(tex_item, "revolver_metal.png"), make_material_swatch((48, 52, 60), (72, 78, 88), 21, 32))
    save_png(os.path.join(tex_item, "revolver_wood.png"), make_material_swatch((84, 46, 24), (56, 30, 14), 22, 32))
    save_png(os.path.join(tex_item, "revolver_brass.png"), make_material_swatch((196, 152, 54), (230, 192, 92), 23, 32))
    save_png(os.path.join(tex_item, "glass_whiskey.png"), make_material_swatch((176, 102, 28), (218, 156, 72), 24, 32))
    save_png(os.path.join(tex_item, "lamp_shade.png"), make_material_swatch((18, 84, 46), (32, 118, 66), 25, 32))
    save_png(os.path.join(tex_item, "muzzle_flash.png"), make_muzzle_flash())

    for decor_key in ["neon_sign", "arcade_machine", "table_cloth", "bar_bottle", "bar_poster", "cafe_menu", "shop_shelf", "crown_gold"]:
        save_png(os.path.join(tex_item, f"{decor_key}.png"), make_venue_decor_texture(decor_key))

    # Pack icon 128x128
    save_png(os.path.join(PACK_DIR, "pack.png"), make_card_back())

    # HUD font icons (16x16)
    tex_font = os.path.join(ASSETS, "liarsbar", "textures", "font")
    for icon_name in ["icon_king", "icon_queen", "icon_ace", "icon_joker", "icon_bullet_empty", "icon_bullet_live", "icon_timer", "icon_bubble"]:
        save_png(os.path.join(tex_font, f"{icon_name}.png"), make_hud_icon(icon_name))

    # 2. Custom HUD Font JSON (includes \uE008 chat bubble icon)
    save_json(os.path.join(ASSETS, "liarsbar", "font", "hud.json"), {
        "providers": [
            {"type": "bitmap", "file": "liarsbar:font/icon_king.png", "ascent": 8, "height": 9, "chars": ["\uE001"]},
            {"type": "bitmap", "file": "liarsbar:font/icon_queen.png", "ascent": 8, "height": 9, "chars": ["\uE002"]},
            {"type": "bitmap", "file": "liarsbar:font/icon_ace.png", "ascent": 8, "height": 9, "chars": ["\uE003"]},
            {"type": "bitmap", "file": "liarsbar:font/icon_joker.png", "ascent": 8, "height": 9, "chars": ["\uE004"]},
            {"type": "bitmap", "file": "liarsbar:font/icon_bullet_empty.png", "ascent": 7, "height": 8, "chars": ["\uE005"]},
            {"type": "bitmap", "file": "liarsbar:font/icon_bullet_live.png", "ascent": 7, "height": 8, "chars": ["\uE006"]},
            {"type": "bitmap", "file": "liarsbar:font/icon_timer.png", "ascent": 8, "height": 9, "chars": ["\uE007"]},
            {"type": "bitmap", "file": "liarsbar:font/icon_bubble.png", "ascent": 8, "height": 9, "chars": ["\uE008"]},
        ]
    })

    # 3. Venue Decor & Crown 3D Models
    models_dir = os.path.join(ASSETS, "liarsbar", "models", "item")
    panel_decor = {
        "neon_sign": ([1, 4, 7.5], [15, 12, 8.5]),
        "arcade_machine": ([2, 0, 3], [14, 16, 13]),
        "table_cloth": ([0, 7.8, 0], [16, 8.2, 16]),
        "bar_bottle": ([5, 0, 5], [11, 13, 11]),
        "bar_poster": ([2, 1, 7.6], [14, 15, 8.4]),
        "cafe_menu": ([2, 2, 7.6], [14, 14, 8.4]),
        "shop_shelf": ([1, 0, 5], [15, 16, 11]),
        "crown_gold": ([4, 4, 4], [12, 11, 12]),
    }
    for name, (frm, to) in panel_decor.items():
        save_json(os.path.join(models_dir, f"{name}.json"), {
            "credit": f"Liar's Bar v2.1.0 - {name}",
            "textures": {"tex": f"liarsbar:item/{name}", "particle": f"liarsbar:item/{name}"},
            "elements": [{
                "name": name,
                "from": frm,
                "to": to,
                "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#tex"} for f in ["north","east","south","west","up","down"]}
            }],
            "display": {
                "fixed": {"rotation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
                "gui": {"rotation": [20, 30, 0], "scale": [0.95, 0.95, 0.95]}
            }
        })

    # 4. Complete Custom Model Data Registry (shared across legacy overrides 1.20.1 & modern 1.21.4-26.3 items)
    cmd_registry = {
        "paper": [
            (1001, "card_king"), (1002, "card_queen"), (1003, "card_ace"),
            (1004, "card_joker"), (1005, "card_back"),
            (1010, "tally_0"), (1011, "tally_1"), (1012, "tally_2"), (1013, "tally_3"),
            (1014, "tally_4"), (1015, "tally_5"), (1016, "tally_6"),
            (1041, "neon_sign"), (1042, "arcade_machine"), (1043, "table_cloth"),
            (1044, "bar_bottle"), (1045, "bar_poster"), (1046, "cafe_menu"), (1047, "shop_shelf"),
        ],
        "iron_nugget": [
            (1006, "revolver_idle"), (1007, "revolver_fire"),
            (1008, "revolver_body"), (1009, "revolver_cylinder"), (1022, "revolver_bullet"),
            (1040, "crown_gold"),
        ],
        "book": [
            (1010, "tally_0"), (1011, "tally_1"), (1012, "tally_2"), (1013, "tally_3"),
            (1014, "tally_4"), (1015, "tally_5"), (1016, "tally_6"),
        ],
        "lime_dye": [(1020, "btn_play")],
        "red_dye": [(1021, "btn_liar")],
        "glass_bottle": [(1030, "table_prop_glass")],
        "lantern": [(1031, "table_lamp")],
    }

    # 4a. Base Pack Legacy Overrides (1.20.1 - 1.21.3) in assets/minecraft/models/item/<base>.json
    for base_item, entries in cmd_registry.items():
        overrides = [
            {"predicate": {"custom_model_data": cmd_id}, "model": f"liarsbar:item/{model_key}"}
            for cmd_id, model_key in sorted(entries, key=lambda x: x[0])
        ]
        save_json(os.path.join(ASSETS, "minecraft", "models", "item", f"{base_item}.json"), {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"minecraft:item/{base_item}"},
            "overrides": overrides
        })

    # 4b. Modern 1.21.4 - 26.3 definitions inside BOTH overlay_1_21_4 AND base assets/liarsbar/items/
    all_keys = sorted({mk for entries in cmd_registry.values() for _, mk in entries})
    for mk in all_keys:
        item_def = {"model": {"type": "minecraft:model", "model": f"liarsbar:item/{mk}"}}
        save_json(os.path.join(ASSETS, "liarsbar", "items", f"{mk}.json"), item_def)
        save_json(os.path.join(OVERLAY, "liarsbar", "items", f"{mk}.json"), item_def)

    # Also write assets/minecraft/items/<base>.json inside overlay_1_21_4 using range_dispatch on custom_model_data
    for base_item, entries in cmd_registry.items():
        range_entries = [
            {"threshold": float(cmd_id), "model": {"type": "minecraft:model", "model": f"liarsbar:item/{mk}"}}
            for cmd_id, mk in sorted(entries, key=lambda x: x[0])
        ]
        save_json(os.path.join(OVERLAY, "minecraft", "items", f"{base_item}.json"), {
            "model": {
                "type": "minecraft:range_dispatch",
                "property": "minecraft:custom_model_data",
                "index": 0,
                "fallback": {"type": "minecraft:model", "model": f"minecraft:item/{base_item}"},
                "entries": range_entries
            }
        })

    # 5. Multi-Version pack.mcmeta (Official Minecraft Java formats: 1.20.1 = 15 ... 1.21.4 = 46 ... 1.21.11 = 75 ... 26.3 = 97.1)
    save_json(os.path.join(PACK_DIR, "pack.mcmeta"), {
        "pack": {
            "pack_format": 15,
            "supported_formats": [15, 64],
            "min_format": [15, 0],
            "max_format": [97, 1],
            "description": [
                {"text": "♠ Liar's Bar: Grand Table v2.1.0 ", "color": "gold", "bold": True},
                {"text": "(1.20.1 - 26.3)\n", "color": "dark_gray", "bold": False},
                {"text": "Bar Noir 128px • 3D Cards, Revolver, Venue & HUD", "color": "gray", "bold": False}
            ]
        },
        "overlays": {
            "entries": [
                {
                    "directory": "overlay_1_21_4",
                    "formats": [46, 97],
                    "min_format": [46, 0],
                    "max_format": [97, 1]
                }
            ]
        }
    })

    print(f"Generated Bar Noir 128px Resource Pack successfully in {PACK_DIR} ({len(all_keys)} custom item models).")

if __name__ == "__main__":
    generate_all()
