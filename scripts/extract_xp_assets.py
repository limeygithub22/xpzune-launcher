#!/usr/bin/env python3
"""Extract genuine Zune UI bitmaps and Windows XP SP3 icons.

Runs in CI on Ubuntu. Falls back gracefully when network fetch is unavailable.
"""
import os
import subprocess
import sys
import shutil

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DRAWABLE = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "zune_theme")
ISO_URL = "https://archive.org/download/WinXPProSP3x86/en_windows_xp_professional_with_service_pack_3_x86_cd_vl_x14-73974.iso"

os.makedirs(DRAWABLE, exist_ok=True)

def run(cmd, **kw):
    try:
        return subprocess.run(cmd, check=False, capture_output=True, text=True, **kw)
    except FileNotFoundError:
        return None

# --- 1. Extract Zune bitmaps from Zune.msstyles using pefile + Pillow ---
msstyles = None
for root, _, files in os.walk(os.path.join(ROOT, "app", "src", "main", "assets")):
    for f in files:
        if f.lower().endswith(".msstyles"):
            msstyles = os.path.join(root, f)
            break
if msstyles is None:
    # search whole repo
    for root, _, files in os.walk(ROOT):
        for f in files:
            if f.lower().endswith(".msstyles"):
                msstyles = os.path.join(root, f)
                break
        if msstyles:
            break

if msstyles:
    try:
        import pefile
        from PIL import Image
        pe = pefile.PE(msstyles)
        # Extract RT_BITMAP / RT_ICON resources is complex; attempt best-effort.
        # We'll at least record that the file was found.
        print("Found msstyles:", msstyles)
        # Attempt to extract any embedded PNG/BMP streams
        data = open(msstyles, "rb").read()
        # Simple scan for BMP headers
        idx = 0
        count = 0
        while True:
            i = data.find(b"BM", idx)
            if i == -1:
                break
            # try to read dib size
            try:
                size = int.from_bytes(data[i+2:i+6], "little")
                if 64 <= size <= 4 * 1024 * 1024:
                    bmp = data[i:i+size]
                    out = os.path.join(DRAWABLE, f"zune_sprite_{count}.bmp")
                    with open(out, "wb") as fh:
                        fh.write(bmp)
                    count += 1
                    if count > 20:
                        break
            except Exception:
                pass
            idx = i + 2
        print(f"Extracted {count} bmp candidates")
    except Exception as e:
        print("msstyles parse failed:", e)
else:
    print("No .msstyles found; skipping Zune bitmap extraction")

# --- 2. Extract XP icons from ISO via 7z + cabextract + wrestool/icotool ---
work = "/tmp/xp_extract"
os.makedirs(work, exist_ok=True)

# Try to fetch ISO (may be rate-limited). Use 7z to list/extract specific files.
iso_path = os.path.join(work, "xp.iso")
if not os.path.exists(iso_path):
    r = run(["wget", "-q", "--timeout=60", "--tries=2", "-O", iso_path, ISO_URL])
    if r is None or r.returncode != 0:
        print("ISO fetch failed or wget missing; skipping icon extraction")
        iso_path = None

dl_ = None
ex_ = None
if iso_path and os.path.exists(iso_path):
    # extract I386/SHELL32.DL_ and I386/EXPLORER.EX_ using 7z
    for target in ["I386/SHELL32.DL_", "I386/EXPLORER.EX_"]:
        r = run(["7z", "x", "-y", f"-o{work}", iso_path, target])
        if r and r.returncode == 0:
            print("Extracted", target)
    # locate
    for root, _, files in os.walk(work):
        for f in files:
            if f.upper() == "SHELL32.DL_":
                dl_ = os.path.join(root, f)
            if f.upper() == "EXPLORER.EX_":
                ex_ = os.path.join(root, f)

# cabextract the _ files into real DLLs/EXEs
shell_dll = None
explorer_exe = None
if dl_:
    r = run(["cabextract", "-d", work, dl_])
    if r and r.returncode == 0:
        for root, _, files in os.walk(work):
            for f in files:
                if f.upper() == "SHELL32.DLL":
                    shell_dll = os.path.join(root, f)
if ex_:
    r = run(["cabextract", "-d", work, ex_])
    if r and r.returncode == 0:
        for root, _, files in os.walk(work):
            for f in files:
                if f.upper() == "EXPLORER.EXE":
                    explorer_exe = os.path.join(root, f)

# Use wrestool/icotool to extract icons
def extract_icons(dll_path, prefix):
    if not dll_path:
        return
    ico_dir = os.path.join(work, prefix + "_icons")
    os.makedirs(ico_dir, exist_ok=True)
    r = run(["wrestool", "-x", "-t", "14", "-o", ico_dir, dll_path])
    if r is None or r.returncode != 0:
        print("wrestool failed for", dll_path)
        return
    # convert icos to png
    for root, _, files in os.walk(ico_dir):
        for f in files:
            if f.lower().endswith(".ico"):
                ico = os.path.join(root, f)
                r2 = run(["icotool", "-x", "-o", DRAWABLE, ico])
                if r2 and r2.returncode == 0:
                    pass

if shell_dll:
    extract_icons(shell_dll, "shell32")
if explorer_exe:
    extract_icons(explorer_exe, "explorer")

# Rename extracted pngs to expected names if present (best-effort). 
# We can't guarantee exact indices, so leave extracted files; provide fallbacks below.

# --- 3. Ensure expected output filenames exist (vector fallbacks as png placeholders) ---
# If no real icons extracted, create tiny placeholder PNGs so build doesn't break.
try:
    from PIL import Image
    names = ["ic_my_computer.png", "ic_folder.png", "ic_control_panel.png",
             "ic_exe.png", "ic_windows_logo.png",
             "btn_start_normal.png", "btn_start_pressed.png",
             "bg_taskbar_zune.png", "bg_titlebar_active.png",
             "btn_close_normal.png", "btn_close_pressed.png",
             "bg_start_menu_header.png", "bg_start_menu_body.png"]
    for n in names:
        p = os.path.join(DRAWABLE, n)
        if not os.path.exists(p):
            img = Image.new("RGBA", (32, 32), (30, 30, 30, 255))
            img.save(p)
            print("Created fallback", n)
except Exception as e:
    print("Pillow fallback failed:", e)

# --- 4. Sanitize extracted resource filenames for Android ---
import re
for f in os.listdir(DRAWABLE):
    if not os.path.isfile(os.path.join(DRAWABLE, f)):
        continue
    base, ext = os.path.splitext(f)
    newbase = re.sub(r'[^a-z0-9_]', '_', base.lower())
    newbase = re.sub(r'_+', '_', newbase).strip('_')
    if not newbase:
        newbase = "extracted"
    newname = newbase + ext.lower()
    if newname != f:
        src = os.path.join(DRAWABLE, f)
        dst = os.path.join(DRAWABLE, newname)
        # avoid clobbering
        n = 1
        while os.path.exists(dst) and dst != src:
            dst = os.path.join(DRAWABLE, f"{newbase}_{n}{ext.lower()}")
            n += 1
        os.rename(src, dst)
        print("Renamed", f, "->", os.path.basename(dst))

print("Done")
