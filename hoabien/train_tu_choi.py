"""Train bộ đoán nhỏ: khách không mua, khách muốn giữ thông tin riêng, hay câu bình thường.
Chạy: python train_tu_choi.py          train và lưu hoabien_model/tu_choi.joblib
Mỗi bộ câu A đến E được để riêng một lần để chấm, nên điểm in ra là trên câu mô hình chưa học.
Câu trong cau_tu_choi.csv do AI viết, đã rà nhãn bằng tay, không phải tin nhắn thật của khách."""
import csv, os, sys, time
import numpy as np
import hoabien_tu_van as H

def nap():
    kt, hang, _ = H.chuan_bi("du_lieu", in_ra=False)
    rieng = [r for r in csv.DictReader(open("du_lieu/cau_tu_choi.csv", encoding="utf-8-sig"))]
    ban = sorted({h["cau_hoi"] for h in hang})  # câu hỏi mua hàng bình thường, bỏ câu lặp
    return H.danh_sach_ten("du_lieu", kt), ban, rieng

def hoc(ten, ban, rieng):
    return H.hoc_loai(ban + [H.chuan_hoa(r["cau_hoi"]) for r in rieng], ["binh_thuong"] * len(ban) + [r["nhan"] for r in rieng], ten)

def goi_mo_hinh(bo_ra=None):
    ten, ban, rieng = nap()
    m, nhan = hoc(ten, ban, [r for r in rieng if r["bo"] != bo_ra])
    return {"mo_hinh": m, "nhan": nhan, "ten": ten}, rieng

def main():
    t = time.time()
    bo = sys.argv[1] if len(sys.argv) > 1 else None
    goi, rieng = goi_mo_hinh(bo)
    if bo:  # chấm trên bộ để riêng
        ds = [r for r in rieng if r["bo"] == bo]
        p = goi["mo_hinh"].predict_proba([H.che_ten(H.chuan_hoa(r["cau_hoi"]), goi["ten"]) for r in ds])
        co = np.array([r["nhan"] != "binh_thuong" for r in ds]); tc = 1 - p[:, goi["nhan"].index("binh_thuong")] > 0.6
        dung = sum(goi["nhan"][i] == r["nhan"] for i, r, c in zip(p.argmax(1), ds, co) if c)
        print(f"Để riêng bộ {bo}: nhận ra {(tc & co).sum()}/{co.sum()} câu từ chối, đúng kiểu {dung}/{co.sum()}, bắt nhầm {(tc & ~co).sum()}/{(~co).sum()}")
        return
    import joblib
    joblib.dump(goi, os.path.join(H.THU_MUC, "tu_choi.joblib"))
    print(f"Đã train trên {len(rieng)} câu rà tay cùng câu hỏi mua hàng, {time.time() - t:.0f} giây. Đã lưu {H.THU_MUC}/tu_choi.joblib")

if __name__ == "__main__":
    main()
