import os, shutil, subprocess, tarfile, zipfile

BASE_CPP = os.path.join("app", "src", "main", "cpp")
FLUID_DIR = os.path.join(BASE_CPP, "fluidsynth")
LAME_DIR = os.path.join(BASE_CPP, "lame")

FLUID_URL = "https://github.com/FluidSynth/fluidsynth/releases/download/v2.6.4/fluidsynth-v2.6.4-android24.zip"
LAME_URL = "https://downloads.sourceforge.net/project/lame/lame/3.100/lame-3.100.tar.gz"

os.makedirs(BASE_CPP, exist_ok=True)

print("1. Mengunduh FluidSynth Android...")
subprocess.run(["curl", "-fSL", "-o", "fluidsynth.zip", FLUID_URL], check=True)
with zipfile.ZipFile("fluidsynth.zip", "r") as z:
    z.extractall("tmp_fluid")

os.makedirs(os.path.join(FLUID_DIR, "include"), exist_ok=True)
os.makedirs(os.path.join(FLUID_DIR, "lib"), exist_ok=True)

for root, dirs, files in os.walk("tmp_fluid"):
    if "fluidsynth.h" in files:
        shutil.copytree(root, os.path.join(FLUID_DIR, "include"), dirs_exist_ok=True)
    for abi in ("arm64-v8a", "armeabi-v7a"):
        if os.path.basename(root) == abi and any(f.endswith(".so") for f in files):
            shutil.copytree(root, os.path.join(FLUID_DIR, "lib", abi), dirs_exist_ok=True)

shutil.rmtree("tmp_fluid")
os.remove("fluidsynth.zip")

print("2. Mengunduh & mem-patch LAME 3.100...")
subprocess.run(["curl", "-fSL", "-A", "curl/8.5.0", "-o", "lame.tar.gz", LAME_URL], check=True)
with tarfile.open("lame.tar.gz", "r:gz") as t:
    t.extractall("tmp_lame")

os.makedirs(LAME_DIR, exist_ok=True)
src_lib = os.path.join("tmp_lame", "lame-3.100", "libmp3lame")
for f in os.listdir(src_lib):
    if f.endswith((".c", ".h")):
        shutil.copy2(os.path.join(src_lib, f), os.path.join(LAME_DIR, f))
shutil.copy2(os.path.join("tmp_lame", "lame-3.100", "include", "lame.h"), os.path.join(LAME_DIR, "lame.h"))

def patch(fname, old, new):
    p = os.path.join(LAME_DIR, fname)
    with open(p, "r", encoding="utf-8", errors="ignore") as fp:
        txt = fp.read()
    with open(p, "w", encoding="utf-8") as fp:
        fp.write(txt.replace(old, new))

patch("fft.c", '#include "vector/lame_intrin.h"', "")
patch("set_get.h", "#include <lame.h>", '#include "lame.h"')
patch("util.h", "extern ieee754_float32_t fast_log2(ieee754_float32_t x);", "extern float fast_log2(float x);")

shutil.rmtree("tmp_lame")
os.remove("lame.tar.gz")
print("Selesai!")
