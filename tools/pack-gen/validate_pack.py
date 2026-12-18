#!/usr/bin/env python3
"""
Validator Resource Pack LiarsBarMC v2.1.0:
- Memeriksa sintaks JSON pada seluruh file .json dan pack.mcmeta
- Memverifikasi semua referensi parent/texture pada models/item/*.json
- Memverifikasi semua referensi model pada items/*.json & overrides
- Memverifikasi integritas & dimensi seluruh tekstur PNG via Pillow
- Memverifikasi struktur overlay 1.20.1 - 26.3
"""

import json
import os
import sys
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
PACK_DIR = os.path.join(ROOT, "LiarsBarPack")

def validate():
    errors = []
    json_count = 0
    png_count = 0

    mcmeta_path = os.path.join(PACK_DIR, "pack.mcmeta")
    if not os.path.exists(mcmeta_path):
        errors.append("pack.mcmeta tidak ditemukan!")
    else:
        with open(mcmeta_path, "r", encoding="utf-8") as f:
            meta = json.load(f)
        pack = meta.get("pack", {})
        if pack.get("pack_format") != 15:
            errors.append(f"pack_format base seharusnya 15 untuk 1.20.1+, dapat {pack.get('pack_format')}")
        if pack.get("max_format") != [97, 1]:
            errors.append(f"max_format seharusnya [97, 1] untuk 26.3, dapat {pack.get('max_format')}")
        for ov in meta.get("overlays", {}).get("entries", []):
            ov_dir = os.path.join(PACK_DIR, ov["directory"])
            if not os.path.isdir(ov_dir):
                errors.append(f"Direktori overlay hilang: {ov['directory']}")

    # Validate all JSON and PNG files
    for dirpath, _, filenames in os.walk(PACK_DIR):
        for fname in sorted(filenames):
            fpath = os.path.join(dirpath, fname)
            rel = os.path.relpath(fpath, PACK_DIR)
            if fname.endswith(".json") or fname.endswith(".mcmeta"):
                json_count += 1
                try:
                    with open(fpath, "r", encoding="utf-8") as f:
                        data = json.load(f)
                except Exception as e:
                    errors.append(f"JSON invalid ({rel}): {e}")
                    continue

                # Check model references
                if "models/item/" in rel.replace("\\", "/"):
                    parent = data.get("parent", "")
                    if parent.startswith("liarsbar:"):
                        p_rel = os.path.join(PACK_DIR, "assets", "liarsbar", "models", parent.split(":", 1)[1] + ".json")
                        if not os.path.exists(p_rel):
                            errors.append(f"Parent model hilang ({rel}): {parent}")
                    for k, v in data.get("textures", {}).items():
                        if isinstance(v, str) and v.startswith("liarsbar:"):
                            t_rel = os.path.join(PACK_DIR, "assets", "liarsbar", "textures", v.split(":", 1)[1] + ".png")
                            if not os.path.exists(t_rel):
                                errors.append(f"Tekstur hilang ({rel} -> {k}): {v}")
                    for ov in data.get("overrides", []):
                        m = ov.get("model", "")
                        if m.startswith("liarsbar:"):
                            m_rel = os.path.join(PACK_DIR, "assets", "liarsbar", "models", m.split(":", 1)[1] + ".json")
                            if not os.path.exists(m_rel):
                                errors.append(f"Model override hilang ({rel}): {m}")

                # Check 1.21.4+ items definitions
                if "/items/" in rel.replace("\\", "/"):
                    m_obj = data.get("model", {})
                    if m_obj.get("type") == "minecraft:model":
                        m = m_obj.get("model", "")
                        if m.startswith("liarsbar:"):
                            m_rel = os.path.join(PACK_DIR, "assets", "liarsbar", "models", m.split(":", 1)[1] + ".json")
                            if not os.path.exists(m_rel):
                                errors.append(f"Item model hilang ({rel}): {m}")
                    elif m_obj.get("type") == "minecraft:range_dispatch":
                        for ent in m_obj.get("entries", []):
                            m = ent.get("model", {}).get("model", "")
                            if m.startswith("liarsbar:"):
                                m_rel = os.path.join(PACK_DIR, "assets", "liarsbar", "models", m.split(":", 1)[1] + ".json")
                                if not os.path.exists(m_rel):
                                    errors.append(f"Range dispatch model hilang ({rel}): {m}")

            elif fname.endswith(".png"):
                png_count += 1
                try:
                    with Image.open(fpath) as im:
                        im.verify()
                except Exception as e:
                    errors.append(f"PNG korup ({rel}): {e}")

    # Verify high-res 128px cards
    for card in ["card_king", "card_queen", "card_ace", "card_joker", "card_back"]:
        cpath = os.path.join(PACK_DIR, "assets", "liarsbar", "textures", "item", f"{card}.png")
        with Image.open(cpath) as im:
            if im.size[0] < 128 or im.size[1] < 128:
                errors.append(f"Resolusi {card}.png ({im.size}) di bawah target 128x128!")

    print(f"Validated {json_count} JSON files and {png_count} PNG files.")
    if errors:
        print("VALIDATION FAILED:")
        for err in errors:
            print("  -", err)
        sys.exit(1)
    print("VALIDATION PASSED: 0 errors!")

if __name__ == "__main__":
    validate()
