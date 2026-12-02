#!/usr/bin/env python3
"""
تبدیل فایل decode_state_init.npz به پوشه decoder_state/ (شامل meta.txt و state_0.bin .. state_25.bin)
اجرا در Termux داخل پوشه مدل (/sdcard/PocketTTS/model):
    python3 extract_decoder_state.py
"""
import os
import numpy as np

def main():
    npz_path = "decode_state_init.npz"
    if not os.path.exists(npz_path):
        print(f"Error: {npz_path} not found in current directory.")
        return
    os.makedirs("decoder_state", exist_ok=True)
    d = np.load(npz_path)
    meta = []
    for k in sorted(d.files):
        arr = d[k]
        if k in ("EMB_STD", "EMB_MEAN"):
            vals = " ".join(str(float(x)) for x in arr.flatten())
            meta.append(f"{k} {vals}")
        else:
            idx = k.split("_")[-1]
            dt = "f32" if arr.dtype == np.float32 else ("i64" if arr.dtype == np.int64 else "bool")
            sh = ",".join(str(s) for s in arr.shape)
            meta.append(f"state_{idx} {dt} {sh}")
            arr.astype(arr.dtype.newbyteorder(">")).tofile(f"decoder_state/state_{idx}.bin")
    with open("decoder_state/meta.txt", "w", encoding="utf-8") as f:
        f.write("\n".join(meta))
    print("decoder_state/ generated successfully (26 state tensors + meta.txt).")

if __name__ == "__main__":
    main()
