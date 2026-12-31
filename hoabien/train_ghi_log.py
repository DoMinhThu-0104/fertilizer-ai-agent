"""Train bộ XGBoost đoán loại câu hỏi và ghi lịch sử huấn luyện thật, mỗi lần chạy một thư mục riêng.

Chạy:  python train_ghi_log.py            (cần hoabien_tu_van.py và thư mục du_lieu bên cạnh)
Script này chỉ để theo dõi quá trình học. Nó không ghi đè mô hình trong hoabien_model.

Train       80% câu huấn luyện
Validation  20% câu huấn luyện, chia theo nhóm để câu trùng không nằm ở cả hai phần, dùng chọn vòng tốt nhất
Kiểm tra    132 câu để riêng, chỉ để xem, không dùng chọn vòng
"""
import csv, json, os, subprocess, sys, time

import numpy as np
from sklearn.model_selection import GroupShuffleSplit

import hoabien_tu_van as H

sys.stdout.reconfigure(encoding="utf-8")
DATA = "du_lieu"

_, hang, _ = H.chuan_bi(DATA, in_ra=False)
X = [h["cau_hoi"] for h in hang]
nhan = sorted({h["loai"] for h in hang})
y = np.array([nhan.index(h["loai"]) for h in hang])
tr, va = next(GroupShuffleSplit(1, test_size=0.2, random_state=0).split(X, y, [H.bo_dau(q) for q in X]))
assert len(set(y[tr])) == len(nhan), "Phần Train thiếu loại câu hỏi, đổi random_state"
kt = [(q, l) for q, l in H.bo_cham_loai(DATA) if l in nhan]

ong = H.tao_phan_loai("xgb")                       # đúng cấu hình đang dùng trong dự án
dac_trung, xgb = ong.steps[0][1], ong.steps[1][1]
bo = {
    "train": (dac_trung.fit_transform([X[i] for i in tr]), y[tr]),   # TF-IDF chỉ học từ phần Train
    "val": (dac_trung.transform([X[i] for i in va]), y[va]),
    "test": (dac_trung.transform([q for q, _ in kt]), np.array([nhan.index(l) for _, l in kt])),
}
# Tương đương truyền eval_metric trong constructor XGBClassifier
xgb.set_params(eval_metric=["mlogloss", "merror"])
print("Đang train... validation_0 = Train, validation_1 = Validation, validation_2 = Kiểm tra", flush=True)
bd = time.time()
xgb.fit(*bo["train"], eval_set=list(bo.values()), verbose=10)  # in ra mỗi 10 vòng
ls = {t: xgb.evals_result()[f"validation_{i}"] for i, t in enumerate(bo)}

tm = os.path.join("lich_su_train", time.strftime("%Y%m%d_%H%M%S"))
os.makedirs(tm)
cot = [(t, m) for t in bo for m in ("mlogloss", "merror")]
with open(os.path.join(tm, "xgb_training_log.csv"), "w", encoding="utf-8-sig", newline="") as f:
    w = csv.writer(f)
    w.writerow(["vong"] + [f"{t}_{m}" for t, m in cot])
    for i in range(len(ls["train"]["mlogloss"])):
        w.writerow([i + 1] + [f"{ls[t][m][i]:.6f}" for t, m in cot])
tot = int(np.argmin(ls["val"]["mlogloss"]))
tt = {"thoi_diem": time.strftime("%Y-%m-%d %H:%M:%S"), "so_lop": len(nhan), "cac_lop": nhan,
      "so_cau": {t: len(v[1]) for t, v in bo.items()}, "vong_tot_nhat": tot + 1,
      "tham_so": {k: xgb.get_params()[k] for k in ("n_estimators", "max_depth", "learning_rate", "colsample_bytree")},
      "giay_train": round(time.time() - bd, 1)}
with open(os.path.join(tm, "thong_tin.json"), "w", encoding="utf-8") as f:
    json.dump(tt, f, ensure_ascii=False, indent=1)
print(f"{len(nhan)} lớp, số câu {tt['so_cau']}, vòng tốt nhất theo Validation: {tot + 1}")
for t in bo:
    print(f"  {t:5s} vòng {tot + 1}: loss {ls[t]['mlogloss'][tot]:.3f}, đúng {1 - ls[t]['merror'][tot]:.1%}"
          f" | vòng cuối: loss {ls[t]['mlogloss'][-1]:.3f}, đúng {1 - ls[t]['merror'][-1]:.1%}")
print("Đã lưu:", tm)

# Train xong thì tự vẽ biểu đồ từ log vừa lưu rồi mở ảnh. Thêm --khong-mo nếu không muốn mở ảnh.
print("Đang vẽ biểu đồ...", flush=True)
ve = os.path.join(os.path.dirname(os.path.abspath(__file__)), "ve_bieu_do.py")
anh = os.path.join(tm, "bieu_do_huan_luyen_xgb.png")
if subprocess.run([sys.executable, ve, tm]).returncode or not os.path.exists(anh):
    print("Chưa vẽ được biểu đồ, nhưng log đã lưu nên không cần train lại. Nếu báo thiếu matplotlib thì chạy:")
    print(r"  .\.venv\Scripts\python.exe -m pip install matplotlib")
    print(r"  .\.venv\Scripts\python.exe ve_bieu_do.py")
elif "--khong-mo" not in sys.argv and hasattr(os, "startfile"):
    os.startfile(os.path.abspath(anh))
