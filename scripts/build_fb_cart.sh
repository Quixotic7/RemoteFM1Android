#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Copyright (C) 2026 RemoteFM1 contributors
# The wide-screen test cart ("fb1"): app/src/androidTest/assets/fb/fb_cart.c (the website's
# web/engines/rfm1/fixtures/fb_cart.c, RemoteFM1 b6a3d6c) built as the website's build_fb.sh builds it, a module without
# a manifest (fb_cart.wasm, committed: WideScreenTest adds one per case; the same bytes as the website's). With
# OUT=<file>.rfm1 it also writes an .rfm1 with "wants": ["fb1"] and the test sizes in "screens" (for trying it in the
# app; never committed). A test fixture only.
#   scripts/build_fb_cart.sh [OUT.rfm1]          (emcc from ~/emsdk when it isn't on PATH)
set -euo pipefail
DIR="$(cd "$(dirname "$0")/.." && pwd)/app/src/androidTest/assets/fb"
command -v emcc >/dev/null || source "${EMSDK:-$HOME/emsdk}/emsdk_env.sh" >/dev/null 2>&1
emcc -O2 "$DIR/fb_cart.c" -o "$DIR/fb_cart.wasm" --no-entry -sSTANDALONE_WASM -sINITIAL_MEMORY=2MB -sALLOW_MEMORY_GROWTH=0 \
     -sSTACK_SIZE=65536 -sERROR_ON_UNDEFINED_SYMBOLS=0
if [ $# -ge 1 ]; then
python3 - "$DIR/fb_cart.wasm" "$1" <<'EOF'
import json, sys
wasm, out = sys.argv[1], sys.argv[2]
def leb(v):
    o = bytearray()
    while True:
        c = v & 0x7F
        v >>= 7
        o.append(c | (0x80 if v else 0))
        if not v:
            return bytes(o)
m = {"rfm1": 1, "abi": 6, "id": "fbtest", "name": "Wide Screen Test", "version": "1.0", "license": "GPL-3.0-only",
     "source_url": "https://github.com/Quixotic7/RemoteFM1@0000000000000000000000000000000000000000",
     "authors": ["RemoteFM1 tests"], "virtual": True, "wants": ["fb1"],
     "screens": [[480, 272], [400, 240], [320, 240], [240, 240]]}
body = leb(4) + b"rfm1" + json.dumps(m, separators=(",", ":")).encode()
open(out, "wb").write(open(wasm, "rb").read() + b"\0" + leb(len(body)) + body)
EOF
echo "build_fb_cart: $1"
fi
echo "build_fb_cart: $DIR/fb_cart.wasm"
