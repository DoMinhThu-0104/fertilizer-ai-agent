"""Vẽ biểu đồ quá trình huấn luyện từ log đã lưu, không train lại.

Chạy:  python ve_bieu_do.py                      vẽ lần chạy mới nhất
       python ve_bieu_do.py lich_su_train/<tên>  vẽ một lần chạy cụ thể
"""
import csv, glob, os, sys

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

sys.stdout.reconfigure(encoding="utf-8")
tm = sys.argv[1] if len(sys.argv) > 1 else max(glob.glob(os.path.join("lich_su_train", "*")))
with open(os.path.join(tm, "xgb_training_log.csv"), encoding="utf-8-sig") as f:
    hang = list(csv.DictReader(f))
d = {c: [float(h[c]) for h in hang] for c in hang[0]}
tot = min(range(len(hang)), key=lambda i: d["val_mlogloss"][i])
vong = d["vong"]

plt.rcParams.update({"font.family": "DejaVu Sans", "axes.labelsize": 14, "axes.titlesize": 16,
                     "xtick.labelsize": 13, "ytick.labelsize": 13, "legend.fontsize": 12})
DUONG = [("train", "Train", "#1f5fa8", "-"), ("val", "Validation", "#d9601a", "-"),
         ("test", "Kiểm tra, câu kiểu mới", "#5e5e5e", "-.")]
fig, (a, b) = plt.subplots(1, 2, figsize=(14, 5.6))
for t, ten, mau, net in DUONG:
    a.plot(vong, d[f"{t}_mlogloss"], net, color=mau, lw=2.2, label=ten)
    b.plot(vong, [100 * (1 - e) for e in d[f"{t}_merror"]], net, color=mau, lw=2.2, label=ten)
for ax in (a, b):
    ax.axvline(vong[tot], color="#2c2c2c", ls="--", lw=1.4, label=f"Vòng tốt nhất: {int(vong[tot])}")
    ax.set_xlabel("Vòng lặp (số cây đã thêm)")
    ax.set_xlim(1, vong[-1])
    ax.grid(alpha=0.3)
a.set(title="Sai số phân loại (Log Loss)", ylabel="Multi-class Log Loss", ylim=(0, None))
b.set(title="Tỷ lệ đoán đúng loại câu hỏi", ylabel="Độ chính xác (%)", ylim=(0, 103))
v = d["val_mlogloss"][tot]
a.annotate(f"Val loss = {v:.3f}", (vong[tot], v), xytext=(-20, 45), textcoords="offset points", ha="right",
           fontsize=12, arrowprops={"arrowstyle": "->"})
dung = 100 * (1 - d["val_merror"][tot])
b.annotate(f"Val đúng {dung:.1f}%", (vong[tot], dung), xytext=(-20, -50), textcoords="offset points", ha="right",
           fontsize=12, arrowprops={"arrowstyle": "->"})
fig.tight_layout(rect=(0, 0.08, 1, 1))
h, l = a.get_legend_handles_labels()
fig.legend(h, l, loc="lower center", ncol=4, frameon=False)
ra = os.path.join(tm, "bieu_do_huan_luyen_xgb.png")
fig.savefig(ra, dpi=300, bbox_inches="tight")
print("Đã lưu:", ra)
