"""Train bộ đoán loại câu hỏi bản nâng cấp và tự vẽ biểu đồ. Không ghi đè mô hình web đang dùng.

Chạy:  python train_nang_cap.py            (thêm --khong-mo nếu không muốn tự mở ảnh)
Mô hình được train 5 lần với lượng câu tăng dần, để thấy thêm câu hỏi giúp được bao nhiêu.
Validation: 20% kiểu câu giữ riêng, câu cùng một kiểu không nằm ở cả hai phần.
Kiểm tra:   132 câu để riêng, không dùng khi train.
"""
import csv, json, os, random, re, sys, time

import hoabien_tu_van as H

sys.stdout.reconfigure(encoding="utf-8")
DATA = "du_lieu"
kt, hang, _ = H.chuan_bi(DATA, in_ra=False)
ten = H.danh_sach_ten(DATA, kt)
kieu_soan = {H.chuan_hoa(r["cau_hoi"]): "soan" + r["nhom_goc"] for r in H.doc_csv_phu(DATA, "cau_hoi_soan_them.csv")}


def kieu(q):
    """Kiểu câu: câu nhóm soạn đã đánh số kiểu, câu cũ thì bỏ tên phân, lời đầu và lời cuối."""
    return kieu_soan.get(q) or re.sub(r"^(da cho hoi|da|cho hoi) | (a|em|shop|vay)$", "", H.che_ten(q, ten))


X, y = [h["cau_hoi"] for h in hang], [h["loai"] for h in hang]
k = [kieu(q) for q in X]
thu_tu = sorted(set(k))
random.Random(0).shuffle(thu_tu)
giu = set(thu_tu[:len(thu_tu) // 5])
va = [i for i in range(len(X)) if k[i] in giu]
con = thu_tu[len(thu_tu) // 5:]
test = H.bo_cham_loai(DATA)


def dung(m, nhan, cau, loai):
    doan = m.predict([H.che_ten(q, ten) for q in cau])
    return sum(nhan[d] == l for d, l in zip(doan, loai)) / len(loai)


bd, dong = time.time(), []
print(f"{len(X)} câu, {len(thu_tu)} kiểu câu, giữ riêng {len(va)} câu làm Validation")
for phan in (0.2, 0.4, 0.6, 0.8, 1.0):
    dung_kieu = set(con[:int(len(con) * phan)])
    tr = [i for i in range(len(X)) if k[i] in dung_kieu]
    m, nhan = H.hoc_loai([X[i] for i in tr], [y[i] for i in tr], ten)
    d = [len(dung_kieu), len(tr), dung(m, nhan, [X[i] for i in tr], [y[i] for i in tr]),
         dung(m, nhan, [X[i] for i in va], [y[i] for i in va]), dung(m, nhan, [q for q, _ in test], [l for _, l in test])]
    dong.append(d)
    print(f"  {d[0]:4} kiểu câu, {d[1]:5} câu: Train {d[2]:.1%}, Validation {d[3]:.1%}, Kiểm tra {d[4]:.1%}", flush=True)
print(f"Train xong sau {time.time() - bd:.0f} giây")

tm = os.path.join("lich_su_train", time.strftime("%Y%m%d_%H%M%S") + "_nang_cap")
os.makedirs(tm)
with open(os.path.join(tm, "log.csv"), "w", encoding="utf-8-sig", newline="") as f:
    w = csv.writer(f)
    w.writerow(["so_kieu_cau", "so_cau", "train", "validation", "kiem_tra"])
    w.writerows(dong)
print("Đã lưu log:", tm)
try:
    import matplotlib
except ImportError:
    sys.exit(r"Chưa có matplotlib. Chạy: .\.venv\Scripts\python.exe -m pip install matplotlib")
matplotlib.use("Agg")
import matplotlib.pyplot as plt
plt.rcParams.update({"axes.labelsize": 14, "axes.titlesize": 16, "xtick.labelsize": 13, "ytick.labelsize": 13, "legend.fontsize": 12})
fig, ax = plt.subplots(figsize=(9, 5.6))
for j, (t, mau, net) in enumerate((("Train", "#1f5fa8", "-"), ("Validation, kiểu câu mới", "#d9601a", "-"), ("Kiểm tra, 132 câu để riêng", "#5e5e5e", "-.")), 2):
    ax.plot([d[0] for d in dong], [100 * d[j] for d in dong], net, marker="o", color=mau, lw=2.2, label=t)
    ax.annotate(f"{100 * dong[-1][j]:.1f}%", (dong[-1][0], 100 * dong[-1][j]), xytext=(8, {2: -4, 3: 4, 4: -13}[j]), textcoords="offset points", fontsize=12)
ax.set(title="Thêm kiểu câu hỏi thì mô hình đúng hơn", xlabel="Số kiểu câu dùng để train", ylabel="Đoán đúng loại câu hỏi (%)", ylim=(0, 105))
ax.margins(x=0.14)
ax.grid(alpha=0.3)
ax.legend(loc="lower right")
anh = os.path.join(tm, "bieu_do_nang_cap.png")
fig.savefig(anh, dpi=300, bbox_inches="tight")
print("Đã vẽ:", anh)
if "--khong-mo" not in sys.argv and hasattr(os, "startfile"):
    os.startfile(os.path.abspath(anh))
