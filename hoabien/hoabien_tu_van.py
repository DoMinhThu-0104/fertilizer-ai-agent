# -*- coding: utf-8 -*-
"""HoaBien: AI tư vấn phân bón hữu cơ, tự huấn luyện từ đầu, không dùng mô hình có sẵn.

Bốn phần, đều học từ dữ liệu của em:
  1. Hồi quy logistic đoán loại câu hỏi (giá, tính tiền, độ ẩm...). Bản cũ dùng XGBoost.
  2. XGBoost đoán khách hỏi sản phẩm nào.
  3. Transformer nhỏ tự viết câu trả lời có chỗ trống. Giá, số tấn, tổng tiền do code điền từ bảng,
     nên đổi giá chỉ cần sửa bang_san_pham.csv rồi chạy chuan_hoa, không cần train lại.
  4. Hồi quy logistic nhỏ nhận ra khách từ chối, train riêng bằng train_tu_choi.py.

Lệnh:
  python hoabien_tu_van.py chuan_hoa --data du_lieu   kiểm tra dữ liệu, tạo bảng kiến thức
  python hoabien_tu_van.py so_sanh   --data du_lieu   so XGBoost với hồi quy logistic
  python hoabien_tu_van.py train     --data du_lieu   train ba phần đầu, ghi đè mô hình đang dùng
  python hoabien_tu_van.py so        --data du_lieu   chấm trên cham.csv và tin nhắn thật
  python hoabien_tu_van.py chat                       hỏi thử trong cửa sổ lệnh
  python hoabien_tu_van.py web                        mở trang chat và trang quản trị, gọi trợ lý qua MCP
Kết quả nằm trong thư mục hoabien_model.
"""
import argparse
import asyncio
import csv
import json
import math
import os
import random
import re
import sys
import threading
import time
import unicodedata
from collections import Counter, defaultdict
from http.server import BaseHTTPRequestHandler, HTTPServer

THU_MUC = "hoabien_model"
CONG_MCP = int(os.environ.get("HOABIEN_CONG_MCP", "8002"))  # đổi cổng khi chạy thử song song
NGUONG = 0.35  # độ tin thấp hơn mức này thì hỏi lại một lần, vẫn chưa rõ thì chuyển nhân viên

for _s in (sys.stdout, sys.stderr):
    try:
        _s.reconfigure(encoding="utf-8", errors="replace")
    except AttributeError:
        pass


# ---------- Chuẩn hoá chữ ----------
def chuan_hoa(s):
    s = unicodedata.normalize("NFC", str(s)).lower().replace("\u00a0", " ")
    return re.sub(r"\s+", " ", s).strip()


def bo_dau(s):
    s = unicodedata.normalize("NFD", chuan_hoa(s)).replace("đ", "d")
    return unicodedata.normalize("NFC", "".join(c for c in s if unicodedata.category(c) != "Mn"))


def tien(n):
    if n is None:
        return "chưa có giá"
    return f"{round(n):,}".replace(",", ".") + "đ"


def so(x):
    x = float(x)
    return str(int(x)) if x.is_integer() else f"{x:g}".replace(".", ",")


def doc_bang(p):
    with open(p, encoding="utf-8-sig", newline="") as f:
        dau = f.readline()
        f.seek(0)
        return list(csv.DictReader(f, delimiter=";" if dau.count(";") > dau.count(",") else ","))


def tim(data, ten):
    for p in (os.path.join(data, ten), os.path.join(data, "du_lieu_mau_phan_bon", ten)):
        if os.path.exists(p):
            return p
    sys.exit(f"Không thấy {ten} trong thư mục {data}")


# ---------- Bảng kiến thức rút từ bang_san_pham.csv ----------
def doc_so_tien(s):
    return int(s.replace(".", "").replace("đ", ""))


def rut_kien_thuc(p):
    kt = {}
    for r in doc_bang(p):
        ma, gia_chu = r["ma_sp"].strip(), r["gia"].strip()
        m = re.search(r"giá ([\d.]+đ) một tấn", gia_chu)
        chua_gia = gia_chu.lower() in ("", "chưa có", "chưa có giá")
        if not m and not chua_gia:
            sys.exit(f"bang_san_pham.csv, {ma}: không đọc được giá '{gia_chu}'")
        giam = re.search(r"(từ|trên) ([\d,]+) tấn còn ([\d.]+đ) một tấn", gia_chu)
        toi = re.match(r"từ ([\d,]+) tấn giá", gia_chu)
        trong = lambda v: None if v.strip() in ("", "chưa có") else v.strip()
        bao = trong(r["bao_kg"])
        kt[ma] = {
            "ten": r["ten"].strip(), "gia": doc_so_tien(m.group(1)) if m else None,
            "giam": {"tu_tren": giam.group(1), "moc": float(giam.group(2).replace(",", ".")),
                     "gia": doc_so_tien(giam.group(3))} if giam else None,
            "toi_thieu": float(toi.group(1).replace(",", ".")) if toi else None,
            "huu_co": trong(r["huu_co"]), "do_am": trong(r["do_am"]),
            "bao_kg": float(bao) if bao else None, "van_chuyen": r["van_chuyen"].strip().rstrip("."),
            "nguon": r.get("nguon", "").strip(),
        }
    return kt


def don_gia(sp, sl):
    g = sp["giam"]
    if g and (sl >= g["moc"] if g["tu_tren"] == "từ" else sl > g["moc"]):
        return g["gia"]
    return sp["gia"]


def lay_so_tan(q):
    m = re.search(r"(\d+(?:[.,]\d+)?)\s*(?:tan|t)\b", bo_dau(q))
    return float(m.group(1).replace(",", ".")) if m else None


# ---------- Tình huống và chỗ trống ----------
CAN_SP = ["gia", "tinh_tien", "huu_co", "do_am", "quy_cach", "van_chuyen"]


def tinh_huong(loai, sp, sl):
    """Từ loại câu hỏi, sản phẩm và số tấn, chọn tình huống. Model viết câu theo tình huống này."""
    if loai == "hoi_co_hang" and sp is not None:
        return tinh_huong("gia", sp, None)  # hỏi có bán loại này không: báo luôn giá, tức là có bán
    if loai not in CAN_SP:
        return loai
    if sp is None:
        return "thieu_san_pham"
    if loai == "gia":
        return "gia_toi_thieu" if sp["toi_thieu"] else "gia_giam" if sp["giam"] else "gia"
    if loai == "tinh_tien":
        if sl is None:
            return "tinh_tien_thieu_so_tan"
        return "tinh_tien_duoi_toi_thieu" if sp["toi_thieu"] and sl < sp["toi_thieu"] else "tinh_tien"
    if loai in ("huu_co", "do_am"):
        return loai if sp[loai] else loai + "_chua_co"
    if loai == "quy_cach":
        if not sp["bao_kg"]:
            return "quy_cach_chua_co"
        return "quy_cach_chan" if (1000 / sp["bao_kg"]).is_integer() else "quy_cach_le"
    return "van_chuyen"


def cho_trong(th, sp, sl):
    """Giá trị của từng chỗ trống trong tình huống th."""
    if sp is None:
        return {}
    vc = sp["van_chuyen"]
    c = {"«sp»": sp["ten"], "«Sp»": sp["ten"][0].upper() + sp["ten"][1:], "«VC»": vc, "«vc»": vc[0].lower() + vc[1:]}
    if th.startswith("gia"):
        c["«gia»"] = tien(sp["gia"])
        if sp["giam"]:
            c.update({"«tu_tren»": sp["giam"]["tu_tren"], "«moc»": so(sp["giam"]["moc"]),
                      "«gia_giam»": tien(sp["giam"]["gia"])})
        if sp["toi_thieu"]:
            c["«toi_thieu»"] = so(sp["toi_thieu"])
    elif th.startswith("tinh_tien") and sl is not None:
        c.update({"«sl»": so(sl), "«don_gia»": tien(don_gia(sp, sl)), "«tong»": tien(sl * don_gia(sp, sl))})
        if sp["toi_thieu"]:
            c["«toi_thieu»"] = so(sp["toi_thieu"])
    elif th in ("huu_co", "do_am"):
        c["«" + th + "»"] = sp[th]
    elif th.startswith("quy_cach") and sp["bao_kg"]:
        c.update({"«bao»": so(sp["bao_kg"]), "«so_bao»": so(1000 / sp["bao_kg"])})
    return c


def tach(a, cho):
    """Thay giá trị bằng chỗ trống: chữ dài trước, số sau, để không thay nhầm."""
    chu = [(k, v) for k, v in cho.items() if not re.fullmatch(r"[\d.,]+đ?", v)]
    for k, v in sorted(chu, key=lambda kv: -len(kv[1])):
        a = a.replace(v, k)
    for k, v in sorted(cho.items(), key=lambda kv: -len(kv[1])):
        if re.fullmatch(r"[\d.,]+đ?", v):
            a = re.sub(r"(?<![\d.,])" + re.escape(v) + r"(?![\d.,]*\d)", k, a)
    return a


def dien(mau, cho):
    for k, v in cho.items():
        mau = mau.replace(k, v)
    return mau


def cau_hoi_cho_model(q, sl):
    q = chuan_hoa(q)
    if sl is not None:
        q = re.sub(r"\d+(?:[.,]\d+)?(?=\s*(?:tấn|tan|t)\b)", "«sl»", q, count=1)
    return q


# ---------- Bước 1: chuẩn hoá và kiểm tra dữ liệu ----------
def doc_train(data, kt):
    hang = []
    for r in doc_bang(tim(data, "train.csv")):
        q, a, loai, ma = chuan_hoa(r["cau_hoi"]), r["tra_loi"].strip(), r["loai"].strip(), r["ma_sp"].strip()
        hang.append({"cau_hoi": q, "tra_loi": a, "loai": loai, "ma_sp": ma})
    return hang


LAP_CAU_HOI_MAU = 5


FILE_CAU_HOI_THAT = ("cau_hoi_mau_tu_van.csv", "cau_hoi_nhan_vien.csv", "cau_hoi_soan_them.csv")
COT_CAU_HOI_THAT = ["id", "kenh", "nhom_goc", "cau_hoi", "loai", "ma_sp", "dung_de", "tra_loi_nhan_vien"]


def doc_cau_hoi_that(data):
    """Câu hỏi thật đã gắn loại: bộ câu hỏi mẫu tư vấn và câu hỏi nhân viên đã duyệt trên trang quản trị."""
    ra = []
    for ten in FILE_CAU_HOI_THAT:
        p = os.path.join(data, ten)
        if os.path.exists(p):
            ra += doc_bang(p)
    return ra


def doc_cau_hoi_mau(data, kt, mau):
    """Đọc câu hỏi thật đã gắn loại, chỉ lấy dòng dùng để train.
    Chỉ lấy câu hỏi của khách. Câu trả lời ghép từ câu mẫu của nhóm và bảng sản phẩm."""
    ds = doc_cau_hoi_that(data)
    if not ds:
        return []
    mau1 = {th: c.most_common(1)[0][0] for th, c in mau.items()}
    ra = []
    for r in ds:
        if r["dung_de"].strip() != "train":
            continue
        q, loai, ma = chuan_hoa(r["cau_hoi"]), r["loai"].strip(), r["ma_sp"].strip()
        sp = kt.get(ma) if ma else None
        sl = lay_so_tan(q) if loai == "tinh_tien" else None
        th = tinh_huong(loai, sp, sl)
        if th not in mau1:
            th = "thieu_san_pham"
        cho = cho_trong(th, sp, sl)
        ra.append({"cau_hoi": q, "loai": loai, "ma_sp": ma, "tinh_huong": th, "bo_sung": True, "mau": mau1[th],
                   "soan_them": r.get("kenh", "").strip() == "tự soạn",
                   "tra_loi": dien(mau1[th], cho), "vao": f"{th} : {cau_hoi_cho_model(q, sl)}"})
    return ra


def chuan_bi(data, in_ra=True):
    kt = rut_kien_thuc(tim(data, "bang_san_pham.csv"))
    hang, mau, loi = doc_train(data, kt), defaultdict(Counter), []
    for h in hang:
        sp = kt.get(h["ma_sp"]) if h["ma_sp"] else None
        if h["ma_sp"] and sp is None:
            loi.append(f"mã sản phẩm lạ {h['ma_sp']}: {h['cau_hoi']}")
            continue
        sl = lay_so_tan(h["cau_hoi"]) if h["loai"] == "tinh_tien" else None
        th = tinh_huong(h["loai"], sp, sl)
        cho = cho_trong(th, sp, sl)
        m = tach(h["tra_loi"], cho)
        if dien(m, cho) != h["tra_loi"] or re.search(r"\d[\d.]*đ", m):
            loi.append(f"không tách được: {h['tra_loi']}")
            continue
        h.update(tinh_huong=th, mau=m, vao=f"{th} : {cau_hoi_cho_model(h['cau_hoi'], sl)}")
        mau[th][m] += 1
    hang = [h for h in hang if "mau" in h]
    p_moi = os.path.join(data, "mau_loai_moi.csv")
    if os.path.exists(p_moi):  # câu mẫu gốc cho các loại câu hỏi mới, nhóm tự soạn
        for r in doc_bang(p_moi):
            mau[r["tinh_huong"].strip()][r["mau"].strip()] += 1
    bo_sung = doc_cau_hoi_mau(data, kt, mau)
    # Câu nhóm soạn thêm đã đa dạng sẵn nên không lặp lại, các câu còn lại vẫn lặp như cũ
    soan = [h for h in bo_sung if h["soan_them"]]
    hang += [h for h in bo_sung if not h["soan_them"]] * LAP_CAU_HOI_MAU + soan
    them, bo_qua = doc_mau_them(data, mau)
    if in_ra:
        print(f"Bảng sản phẩm: {len(kt)} sản phẩm")
        for ma, sp in kt.items():
            print(f"  {ma} {sp['ten']}: " + (f"{tien(sp['gia'])} một tấn" if sp["gia"] is not None else "chưa có giá")
                  + (f", {sp['giam']['tu_tren']} {so(sp['giam']['moc'])} tấn còn {tien(sp['giam']['gia'])}" if sp["giam"] else "")
                  + (f", chỉ bán từ {so(sp['toi_thieu'])} tấn" if sp["toi_thieu"] else ""))
        print(f"\nCâu huấn luyện dùng được: {len(hang)}, lỗi: {len(loi)}")
        if bo_sung:
            print(f"Trong đó có {len(bo_sung)} câu hỏi mẫu tư vấn, mỗi câu lặp {LAP_CAU_HOI_MAU} lần cho model chú ý hơn")
        for x in loi[:10]:
            print("  LỖI", x)
        print(f"Số câu hỏi trùng nguyên văn: {len(hang) - len({h['cau_hoi'] for h in hang})}")
        print(f"\n{len(mau)} tình huống, mỗi tình huống có các câu mẫu sau:")
        for th, c in sorted(mau.items()):
            print(f"  {th} ({sum(c.values())} câu, {len(c)} mẫu): {c.most_common(1)[0][0]}")
        print("Mọi câu trả lời đều ghép lại đúng nguyên văn từ câu mẫu và bảng sản phẩm."
              if not loi else "Có câu lỗi, xem các dòng LỖI ở trên.")
        if them or bo_qua:
            print(f"\nmau_cau_them.csv: dùng {sum(map(len, them.values()))} cách nói thêm cho {len(them)} tình huống")
            for x in bo_qua:
                print("  BỎ", x)
    mau1 = {th: c.most_common(1)[0][0] for th, c in mau.items()}
    return kt, hang, {"mau": mau1, "them": them, "ten_khac": doc_ten_goi_khac(data, kt)}


def doc_ten_goi_khac(data, kt):
    """Đọc ten_goi_khac.csv: cách khách hay gọi tắt một sản phẩm, viết không dấu, ví dụ phan ga vien."""
    p = os.path.join(data, "ten_goi_khac.csv")
    if not os.path.exists(p):
        return {}
    ra = {}
    for r in doc_bang(p):
        ma, ten = r["ma_sp"].strip(), bo_dau(r["ten_goi"])
        if ma in kt and ten:
            ra[ten] = ma
    return ra


def cho_gon(m):
    return {{"«Sp»": "«sp»", "«VC»": "«vc»"}.get(c, c) for c in re.findall(r"«\w+»", m)}


def doc_mau_them(data, mau):
    """Đọc mau_cau_them.csv: các cách nói khác cho cùng một tình huống, cùng chỗ trống với câu mẫu gốc."""
    p = os.path.join(data, "mau_cau_them.csv")
    if not os.path.exists(p):
        return {}, []
    them, bo = defaultdict(list), []
    for r in doc_bang(p):
        th, m = r["tinh_huong"].strip(), r["mau"].strip()
        if th not in mau:
            bo.append(f"tình huống lạ {th}: {m}")
            continue
        goc = mau[th].most_common(1)[0][0]
        if cho_gon(m) != cho_gon(goc):
            bo.append(f"chỗ trống không khớp câu gốc '{goc}': {m}")
            continue
        them[th].append(m)
    return dict(them), bo


def chuan_hoa_lenh(args):
    kt, hang, mau = chuan_bi(args.data)
    os.makedirs(THU_MUC, exist_ok=True)
    with open(os.path.join(THU_MUC, "kien_thuc.json"), "w", encoding="utf-8") as f:
        json.dump({"san_pham": kt, **mau}, f, ensure_ascii=False, indent=1)
    with open(os.path.join(THU_MUC, "train_chuan.csv"), "w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, ["cau_hoi", "loai", "ma_sp", "tinh_huong", "mau", "tra_loi"], extrasaction="ignore")
        w.writeheader()
        w.writerows(hang)
    print(f"\nĐã ghi {THU_MUC}/kien_thuc.json và {THU_MUC}/train_chuan.csv")


# ---------- Bước 2: hai bộ phân loại XGBoost ----------
CAU_HINH_XGB = {"n_estimators": 150, "max_depth": 6, "learning_rate": 0.2}


def tao_phan_loai(thuat_toan, tham_so=None):
    from sklearn.feature_extraction.text import TfidfVectorizer
    from sklearn.pipeline import FeatureUnion, make_pipeline
    dac_trung = FeatureUnion([
        ("tu", TfidfVectorizer(preprocessor=bo_dau, ngram_range=(1, 2), sublinear_tf=True)),
        ("chu", TfidfVectorizer(preprocessor=bo_dau, analyzer="char_wb", ngram_range=(2, 5),
                                sublinear_tf=True, min_df=2)),
    ])
    if thuat_toan == "logreg":
        from sklearn.linear_model import LogisticRegression
        return make_pipeline(dac_trung, LogisticRegression(C=5, max_iter=3000))
    from xgboost import XGBClassifier
    ch = dict(CAU_HINH_XGB)
    p_ch = os.path.join(THU_MUC, "cau_hinh_xgb.json")
    if os.path.exists(p_ch):  # cấu hình tốt nhất do lệnh toi_uu chọn bằng kiểm định chéo
        with open(p_ch, encoding="utf-8") as f:
            ch.update(json.load(f))
    ch.update(tham_so or {})
    return make_pipeline(dac_trung, XGBClassifier(**ch, colsample_bytree=0.5, tree_method="hist", n_jobs=2,
                                                  random_state=0))


CACH_GOI = """phân gà bột nhật|gà bột nhật|bột hữu cơ apa|phân apa|hữu cơ apa|bột apa|apa|phân gà sấy thô nhật|phân gà sấy thô|gà sấy thô|gà sấy nhật|phân gà ủ tro trấu|gà ủ tro trấu|phân gà ủ tro|gà ủ tro|phân gà vi sinh dạng bột|phân gà vi sinh|gà vi sinh|phân gà viên nở nhật|phân gà viên nở|gà viên nở|gà nở nhật|viên nở|phân trùn quế|trùn quế|phân bò ủ vi sinh dạng bột|phân bò ủ vi sinh|phân bò vi sinh|bò vi sinh|bột hữu cơ nhập khẩu|hữu cơ bột nhập|hữu cơ nhập khẩu|bột nhập khẩu|organic sample 60|organic sample|sample 60|sample"""


def danh_sach_ten(data, kt):
    """Mọi cách gọi tên phân, viết không dấu, để che đi khi đoán loại câu hỏi."""
    ten = {bo_dau(x) for x in CACH_GOI.split("|")} | {bo_dau(sp["ten"]) for sp in kt.values()} | set(doc_ten_goi_khac(data, kt))
    return sorted(ten, key=len, reverse=True)


def che_ten(q, ten):
    """Thay tên phân bằng tenphan, số tấn bằng sotan. Nhờ vậy chữ hữu cơ trong tên Bột hữu cơ APA
    không làm mô hình tưởng khách hỏi hàm lượng hữu cơ."""
    k = re.sub(r"\s+", " ", bo_dau(q))
    k = re.sub(r"(?<!\w)(" + "|".join(map(re.escape, ten)) + r")(?!\w)", "tenphan", k)
    return re.sub(r"\d+([.,]\d+)?(?=\s*(tan|t)\b)", "sotan", k)


def hoc_loai(X, y, ten):
    """Bộ đoán loại câu hỏi bản nâng cấp: che tên phân, đặc trưng TF-IDF, hồi quy logistic có cân bằng loại ít câu."""
    from sklearn.feature_extraction.text import TfidfVectorizer
    from sklearn.linear_model import LogisticRegression
    from sklearn.pipeline import FeatureUnion, make_pipeline
    dac_trung = FeatureUnion([
        ("tu", TfidfVectorizer(ngram_range=(1, 2), sublinear_tf=True, token_pattern=r"(?u)\b\w+\b")),
        ("chu", TfidfVectorizer(analyzer="char_wb", ngram_range=(2, 5), sublinear_tf=True, min_df=2))])
    nhan = sorted(set(y))
    m = make_pipeline(dac_trung, LogisticRegression(C=10, max_iter=3000, class_weight="balanced"))
    return m.fit([che_ten(q, ten) for q in X], [nhan.index(v) for v in y]), nhan


def hoc(thuat_toan, X, y):
    nhan = sorted(set(y))
    m = tao_phan_loai(thuat_toan).fit(X, [nhan.index(v) for v in y])
    return m, nhan


def tu_rieng(hang):
    """Từ và cụm hai từ gần như chỉ xuất hiện khi hỏi một sản phẩm. Câu hỏi phải có ít nhất một
    cụm như vậy thì mới tin là khách đang hỏi sản phẩm đó, tránh trả lời nhầm hàng lạ."""
    dem = defaultdict(Counter)
    for h in hang:
        w = bo_dau(h["cau_hoi"]).split()
        for g in set(w + [" ".join(w[i:i + 2]) for i in range(len(w) - 1)]):
            dem[g][h["ma_sp"]] += 1
    ra = defaultdict(list)
    for g, c in dem.items():
        ma, n = c.most_common(1)[0]
        if ma and n >= 10 and n >= 0.95 * sum(c.values()):
            ra[ma].append(g)
    return dict(ra)


def co_tu_rieng(q, ds):
    w = " " + bo_dau(q) + " "
    # Bỏ các từ đơn quá ngắn như "no", vì "nó" bỏ dấu cũng thành "no", dễ nhầm với "viên nở"
    return any(" " + g + " " in w for g in ds if " " in g or len(g) >= 3)


TU_KHOA_LOAI = [  # cách so sánh đơn giản nhất: bắt từ khóa viết tay, không học gì
    ("chuyen_nguoi", ("nhan vien", "nguoi that", "goi lai", "gap ")), ("tu_choi_thong_tin", ("khach khac", "tat ca khach", "so dien thoai cua")),
    ("tinh_tien", ("tong", "het bao nhieu", "bao nhieu tien", " tan ")), ("gia", ("gia", "bao nhieu mot")),
    ("do_am", ("do am", " am ")), ("huu_co", ("huu co", "om ")), ("quy_cach", ("bao may", "may ky", "may kg", "dong bao")),
    ("van_chuyen", ("ship", "giao", "van chuyen", "cuoc")), ("hoi_co_hang", ("co ban", "con hang", "co khong")),
    ("hoi_khuyen_mai", ("khuyen mai", "uu dai")), ("tu_van_ky_thuat", ("bon ", "cach dung")), ("chao", ("chao", "alo", "shop oi")),
]


def doan_tu_khoa(q):
    k = " " + bo_dau(q) + " "
    for loai, tu in TU_KHOA_LOAI:
        if any(t in k for t in tu):
            return loai
    return "tu_choi"


def bo_cham_loai(data):
    """132 câu chưa dùng khi train: 88 câu kiểu mới và 44 câu hỏi mẫu tư vấn để riêng, kèm loại đúng."""
    ds = [(r["cau_hoi"], r["loai"]) for r in doc_bang(tim(data, "cham.csv"))]
    ds += [(r["cau_hoi"], r["loai"].strip()) for r in doc_cau_hoi_that(data) if r["dung_de"].strip() == "cham"]
    return ds


def so_sanh(args):
    """So bốn cách đoán loại câu hỏi trên cùng 132 câu chưa dùng khi train. Không so với mô hình có sẵn
    vì câu trả lời của mô hình có sẵn đổi theo cách viết lời nhắc nên không lặp lại được."""
    from sklearn.metrics import f1_score
    kt, hang, _ = chuan_bi(args.data, in_ra=False)
    ds = bo_cham_loai(args.data)
    Xc, yc = [q for q, _ in ds], [l for _, l in ds]
    X, y = [h["cau_hoi"] for h in hang], [h["loai"] for h in hang]
    kq = []
    bd = time.time()
    doan = [doan_tu_khoa(q) for q in Xc]
    kq.append(("Bắt từ khóa viết tay", doan, 0.0, (time.time() - bd) / len(Xc)))
    # Tìm câu giống nhất trong dữ liệu train rồi lấy loại của câu đó, kiểu tra cứu không học
    m0 = tao_phan_loai("xgb").steps[0][1]
    bd = time.time()
    V = m0.fit_transform(X)
    t_train = time.time() - bd
    bd = time.time()
    gan = (m0.transform(Xc) @ V.T).toarray().argmax(1)
    kq.append(("Tìm câu giống nhất", [y[i] for i in gan], t_train, (time.time() - bd) / len(Xc)))
    for tt, ten in (("logreg", "Hồi quy logistic"), ("xgb", "XGBoost")):
        bd = time.time()
        m, nhan = hoc(tt, X, y)
        t_train = time.time() - bd
        bd = time.time()
        doan = [nhan[i] for i in m.predict(Xc)]
        kq.append((ten, doan, t_train, (time.time() - bd) / len(Xc)))
    with open("ket_qua_so_sanh.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["cach", "dung", "so_cau", "ti_le_dung", "f1_trung_binh", "giay_train", "mili_giay_moi_cau"])
        print(f"So bốn cách trên {len(yc)} câu chưa dùng khi train, gồm cham.csv và câu hỏi mẫu tư vấn để riêng:")
        for ten, doan, t, t1 in kq:
            dung = sum(a == b for a, b in zip(doan, yc))
            f1 = f1_score(yc, doan, average="macro", zero_division=0)
            w.writerow([ten, dung, len(yc), f"{dung / len(yc):.3f}", f"{f1:.3f}", f"{t:.1f}", f"{t1 * 1000:.2f}"])
            print(f"  {ten:24s} đúng {dung}/{len(yc)} ({dung / len(yc):.1%}), F1 trung bình {f1:.2f}, "
                  f"train {t:.0f} giây, {t1 * 1000:.1f} mili giây mỗi câu")
    print("Chi tiết: ket_qua_so_sanh.csv")


def toi_uu(args):
    """Dò tham số XGBoost bằng kiểm định chéo 3 phần trên dữ liệu train. Câu lặp lại được giữ cùng một phần
    để không lọt câu giống hệt sang phần kiểm tra. Bộ chấm 132 câu không dùng ở bước này."""
    from itertools import product
    from sklearn.model_selection import GroupKFold
    kt, hang, _ = chuan_bi(args.data, in_ra=False)
    X = [h["cau_hoi"] for h in hang]
    nhan = sorted({h["loai"] for h in hang})
    y = [nhan.index(h["loai"]) for h in hang]
    nhom = [bo_dau(q) for q in X]
    luoi = [dict(n_estimators=n, max_depth=d, learning_rate=l) for n, d, l in product((150, 300), (4, 6), (0.1, 0.2))]
    kq = []
    for ts in luoi:
        bd, diem = time.time(), []
        for a, b in GroupKFold(n_splits=3).split(X, y, nhom):
            m = tao_phan_loai("xgb", ts).fit([X[i] for i in a], [y[i] for i in a])
            diem.append(sum(m.predict([X[i] for i in b]) == [y[i] for i in b]) / len(b))
        kq.append((sum(diem) / len(diem), ts))
        print(f"  {ts}: đúng trung bình {kq[-1][0]:.1%} ({time.time() - bd:.0f} giây)", flush=True)
    tot = max(kq, key=lambda x: x[0])
    os.makedirs(THU_MUC, exist_ok=True)
    with open(os.path.join(THU_MUC, "cau_hinh_xgb.json"), "w", encoding="utf-8") as f:
        json.dump(tot[1], f)
    with open("ket_qua_toi_uu.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["n_estimators", "max_depth", "learning_rate", "dung_trung_binh"])
        for d, ts in sorted(kq, key=lambda x: -x[0]):
            w.writerow([ts["n_estimators"], ts["max_depth"], ts["learning_rate"], f"{d:.3f}"])
    print(f"Cấu hình tốt nhất {tot[1]}, đúng trung bình {tot[0]:.1%}. Đã lưu {THU_MUC}/cau_hinh_xgb.json, lệnh train sẽ dùng.")


def do_tai(args):
    """Đo tốc độ trả lời: gửi lần lượt N tin như khách thật, đo số tin mỗi giây và thời gian chờ từng tin."""
    tl = TroLy(args.cach, kheo=True, data=args.data, file_db="do_tai.db")
    cau = [q for q, _ in bo_cham_loai(args.data)]
    n = args.so_tin
    thoi = []
    bd = time.time()
    for i in range(n):
        t = time.time()
        tl.tra_loi(f"khach_{i % 500}", cau[i % len(cau)])
        thoi.append(time.time() - t)
    tong = time.time() - bd
    thoi.sort()
    print(f"{n} tin trong {tong:.1f} giây, {n / tong:.1f} tin mỗi giây với một tiến trình")
    print(f"Thời gian một tin: trung vị {thoi[n // 2] * 1000:.0f} mili giây, 95% số tin dưới {thoi[int(n * .95)] * 1000:.0f} mili giây")
    print(f"Ước tính 10.000 tin dồn cùng lúc với một tiến trình: khoảng {10000 / (n / tong) / 60:.0f} phút")
    del tl
    for f in ("do_tai.db", "do_tai.db-wal", "do_tai.db-shm"):
        if os.path.exists(f):
            os.remove(f)


# ---------- Bước 3: Transformer nhỏ tự viết câu ----------
DAI, PAD, UNK, TACH, HET = 160, 0, 1, 2, 3


def cat(s):
    return re.findall(r"\s?(?:«\w+»|\d|[^\W\d_]+|[^\w\s]|_)", s)


def lop_mo_hinh():
    import torch
    from torch import nn

    class MoHinh(nn.Module):
        def __init__(self, so_tu, d=128, lop=2, dau=4):
            super().__init__()
            self.tu = nn.Embedding(so_tu, d, padding_idx=PAD)
            self.vi_tri = nn.Embedding(DAI, d)
            khoi = nn.TransformerEncoderLayer(d, dau, 4 * d, dropout=0.1, activation="gelu",
                                              batch_first=True, norm_first=True)
            self.than = nn.TransformerEncoder(khoi, lop, enable_nested_tensor=False)
            self.cuoi = nn.LayerNorm(d)
            for p in (self.tu.weight, self.vi_tri.weight):
                nn.init.normal_(p, std=0.02)

        def forward(self, x):
            n = x.size(1)
            che = torch.triu(torch.ones(n, n, dtype=torch.bool, device=x.device), 1)
            h = self.cuoi(self.than(self.tu(x) + self.vi_tri(torch.arange(n, device=x.device)), mask=che))
            return h @ self.tu.weight.T

    return torch, nn, MoHinh


def train_tu_viet(hang, them_mau, vong):
    torch, nn, MoHinh = lop_mo_hinh()
    may = "cuda" if torch.cuda.is_available() else "cpu"
    random.seed(0)
    torch.manual_seed(0)
    cap = list({(h["vao"], m) for h in hang for m in [h["mau"]] + them_mau.get(h["tinh_huong"], [])})
    # Thêm mẫu tập cho model bám vào tình huống: câu hỏi bị xáo từ hoặc thay bằng câu hỏi khác,
    # câu trả lời vẫn giữ theo tình huống. Nhờ vậy gặp câu hỏi lạ, dài, model không viết lung tung.
    cau = [q.split(" : ", 1)[1] for q, _ in cap]
    them = []
    for q, a in random.sample(cap, len(cap) // 2):
        th, hoi = q.split(" : ", 1)
        w = hoi.split()
        random.shuffle(w)
        them += [(f"{th} : {' '.join(w)}", a), (f"{th} : {random.choice(cau)}", a)]
    cap += them
    tu = sorted({t for q, a in cap for t in cat(q) + cat(a)})
    ma = {t: i for i, t in enumerate(tu, start=4)}
    du_lieu = []
    for q, a in cap:
        x = [ma[t] for t in cat(q)][:40] + [TACH]
        du_lieu.append(((x + [ma[t] for t in cat(a)] + [HET])[:DAI], len(x)))
    mh = MoHinh(len(tu) + 4).to(may)
    print(f"Model tự viết: {len(du_lieu)} cặp, {len(tu)} mảnh từ, "
          f"{sum(p.numel() for p in mh.parameters()):,} trọng số, chạy trên {may}")
    toi_uu = torch.optim.AdamW(mh.parameters(), lr=1e-3, weight_decay=0.05)
    lich = torch.optim.lr_scheduler.OneCycleLR(toi_uu, max_lr=2e-3, total_steps=math.ceil(len(du_lieu) / 32) * vong,
                                               pct_start=0.1)
    for v in range(1, vong + 1):
        bd, tong, dem = time.time(), 0.0, 0
        random.shuffle(du_lieu)
        for i in range(0, len(du_lieu), 32):
            b = du_lieu[i:i + 32]
            n = max(len(d[0]) for d in b)
            x = torch.tensor([d[0] + [PAD] * (n - len(d[0])) for d in b], device=may)
            dich = x[:, 1:].clone()
            for j, d in enumerate(b):
                dich[j, :d[1] - 1] = PAD  # chỉ tính lỗi trên phần câu trả lời
            ra = mh(x[:, :-1])
            mat = nn.functional.cross_entropy(ra.reshape(-1, ra.size(-1)), dich.reshape(-1), ignore_index=PAD)
            toi_uu.zero_grad()
            mat.backward()
            nn.utils.clip_grad_norm_(mh.parameters(), 1.0)
            toi_uu.step()
            lich.step()
            tong, dem = tong + mat.item(), dem + 1
        if v == 1 or v % 5 == 0 or v == vong:
            print(f"  Vòng {v}/{vong}: sai số {tong / dem:.3f} ({time.time() - bd:.1f} giây)", flush=True)
    torch.save({"tu": tu, "trong_so": mh.state_dict()}, os.path.join(THU_MUC, "tu_viet.pt"))


class TuViet:
    def __init__(self):
        self.torch, _, MoHinh = lop_mo_hinh()
        self.may = "cuda" if self.torch.cuda.is_available() else "cpu"
        luu = self.torch.load(os.path.join(THU_MUC, "tu_viet.pt"), map_location=self.may, weights_only=True)
        self.tu = luu["tu"]
        self.ma = {t: i for i, t in enumerate(self.tu, start=4)}
        self.mh = MoHinh(len(self.tu) + 4).to(self.may)
        self.mh.load_state_dict(luu["trong_so"])
        self.mh.eval()

    def viet(self, vao, nhiet=0.7):
        """Viết từng mảnh một. Bốc ngẫu nhiên theo xác suất model cho, nên mỗi lần có thể nói một kiểu."""
        with self.torch.no_grad():
            x = [self.ma.get(t, UNK) for t in cat(vao)][:40] + [TACH]
            dau = len(x)
            while len(x) < DAI:
                diem = self.mh(self.torch.tensor([x], device=self.may))[0, -1]
                diem[[PAD, UNK, TACH]] = -1e9
                if nhiet > 0:
                    t = int(self.torch.multinomial(self.torch.softmax(diem / nhiet, -1), 1))
                else:
                    t = int(diem.argmax())
                if t == HET:
                    break
                x.append(t)
        return "".join(self.tu[i - 4] for i in x[dau:]).strip()


def train(args):
    import joblib
    kt, hang, mau = chuan_bi(args.data)
    os.makedirs(THU_MUC, exist_ok=True)
    X = [h["cau_hoi"] for h in hang]
    ten = {"xgb": "XGBoost", "logreg": "hồi quy logistic"}.get(args.thuat_toan, "hồi quy logistic cho loại câu hỏi và XGBoost cho sản phẩm")
    ket_hop, tt_sp = args.thuat_toan == "ket_hop", "xgb" if args.thuat_toan == "ket_hop" else args.thuat_toan
    che = danh_sach_ten(args.data, kt)
    bd = time.time()
    y_loai = [h["loai"] for h in hang]
    loai, nhan_loai = hoc_loai(X, y_loai, che) if ket_hop else hoc(args.thuat_toan, X, y_loai)
    # Câu hỏi mẫu tư vấn không ghi mã sản phẩm thường vì sản phẩm đó cửa hàng không bán hoặc hỏi chung chung,
    # nên bộ đoán sản phẩm chỉ học các câu bổ sung có mã, tránh nó quen trả lời không có sản phẩm
    hang_sp = [h for h in hang if h["ma_sp"] or not h.get("bo_sung")]
    sp, nhan_sp = hoc(tt_sp, [h["cau_hoi"] for h in hang_sp], [h["ma_sp"] or "khong" for h in hang_sp])
    print(f"\nĐã train hai bộ phân loại bằng {ten} sau {time.time() - bd:.0f} giây")
    goi = {"nhan_loai": nhan_loai, "nhan_sp": nhan_sp, "tu_rieng": tu_rieng(hang), "thuat_toan": args.thuat_toan}
    if ket_hop:
        goi["che_ten"] = che
    for ten_bo, bo in (("loai", loai), ("sp", sp)):
        if tt_sp == "xgb" and not (ket_hop and ten_bo == "loai"):
            # Phần XGBoost lưu bằng định dạng json riêng của XGBoost, đọc được trên cả Linux lẫn Windows
            bo.steps[-1][1].save_model(os.path.join(THU_MUC, f"xgb_{ten_bo}.json"))
            from sklearn.pipeline import Pipeline
            bo = Pipeline(bo.steps[:-1] + [(bo.steps[-1][0], "passthrough")])
        goi[ten_bo] = bo
    joblib.dump(goi, os.path.join(THU_MUC, "phan_loai.joblib"))
    with open(os.path.join(THU_MUC, "kien_thuc.json"), "w", encoding="utf-8") as f:
        json.dump({"san_pham": kt, **mau}, f, ensure_ascii=False, indent=1)
    if args.chi_phan_loai:
        return print(f"Đã lưu {THU_MUC}/phan_loai.joblib. Giữ nguyên Transformer tu_viet.pt đang có.")
    train_tu_viet(hang, mau["them"], args.vong)
    print(f"Đã lưu vào thư mục {THU_MUC}: phan_loai.joblib, kien_thuc.json, tu_viet.pt")


# ---------- Trả lời ----------
# Lớp làm khéo, viết tay, không phải model học: đổi lời mở đầu để không câu nào cũng "Dạ",
# và thêm một câu gợi ý khách hỏi tiếp. Câu gợi ý luôn mời khách nhắn đủ ý, vì AI chưa nhớ câu trước.
MO_DAU = ["Dạ ", "Vâng, ", ""]
GOI_Y = {
    "gia": "Anh chị nhắn em số tấn và tên phân để em tính tổng tiền nhé.",
    "gia_giam": "Anh chị nhắn em số tấn và tên phân để em tính tổng tiền nhé.",
    "gia_toi_thieu": "Anh chị nhắn em số tấn và tên phân để em tính tổng tiền nhé.",
    "tinh_tien": "Anh chị cần tính thêm loại nào thì nhắn em nhé.",
    "tinh_tien_duoi_toi_thieu": "Đơn từ mức tối thiểu trở lên thì anh chị nhắn em, em tính tổng tiền ngay.",
    "van_chuyen": "Anh chị cần giá thì nhắn em tên loại phân nhé.",
    "do_am": "Anh chị cần giá loại này thì nhắn em nhé.",
    "huu_co": "Anh chị cần giá loại này thì nhắn em nhé.",
    "quy_cach_chan": "Anh chị cần giá loại này thì nhắn em nhé.",
    "quy_cach_le": "Anh chị cần giá loại này thì nhắn em nhé.",
    "tu_choi": "Anh chị cần hỏi giá phân hữu cơ thì cứ nhắn em nhé.",
}


# Khi đã nhớ ngữ cảnh, câu gợi ý gọn hơn: khách chỉ cần nhắn số tấn hoặc nhắn chốt đơn
GOI_Y_NHO = {
    "gia": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
    "gia_giam": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
    "gia_toi_thieu": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
    "tinh_tien": "Anh chị muốn đặt đơn này thì nhắn em chốt đơn nhé.",
    "van_chuyen": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
    "do_am": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
    "huu_co": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
    "quy_cach_chan": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
    "quy_cach_le": "Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
}


class TuVan:
    def __init__(self, cach="viet", kheo=False):
        import joblib
        for t in ("phan_loai.joblib", "kien_thuc.json"):
            if not os.path.exists(os.path.join(THU_MUC, t)):
                sys.exit(f"Chưa có {THU_MUC}/{t}, hãy chạy lệnh train trước.")
        self.pl = joblib.load(os.path.join(THU_MUC, "phan_loai.joblib"))  # chỉ nạp file do chính em tạo ra
        for ten_bo in ("loai", "sp"):
            f_xgb = os.path.join(THU_MUC, f"xgb_{ten_bo}.json")
            if self.pl[ten_bo].steps[-1][1] == "passthrough" and os.path.exists(f_xgb):
                from xgboost import XGBClassifier
                cay = XGBClassifier()
                cay.load_model(f_xgb)
                self.pl[ten_bo].steps[-1] = (self.pl[ten_bo].steps[-1][0], cay)
        with open(os.path.join(THU_MUC, "kien_thuc.json"), encoding="utf-8") as f:
            k = json.load(f)
        self.kt, self.mau = k["san_pham"], k["mau"]
        self.ten_khac = k.get("ten_khac", {})
        self.tat_ca = {th: [m] + k.get("them", {}).get(th, []) for th, m in self.mau.items()}
        self.viet = TuViet() if cach == "viet" else None
        self.kheo, self.mo_truoc = kheo, None
        self.so_mau = {th: {d for m in ds for d in re.findall(r"\d+", m)} for th, ds in self.tat_ca.items()}
        # Mỗi cụm ba từ model viết phải từng có trong câu mẫu của đúng tình huống đó.
        # Model vẫn tự ghép câu mới từ các cụm đã học, nhưng không ghép lẫn sang tình huống khác thành câu vô nghĩa.
        self.cum_mau = {th: set().union(*(cum_quen(m) for m in ds)) for th, ds in self.tat_ca.items()}

    def doan(self, q):
        ten = self.pl.get("che_ten")  # bản nâng cấp che tên phân trước khi đoán loại
        p = self.pl["loai"].predict_proba([che_ten(q, ten) if ten else q])[0]
        loai, tin = self.pl["nhan_loai"][p.argmax()], float(p.max())
        ps = self.pl["sp"].predict_proba([q])[0]
        ma = self.pl["nhan_sp"][ps.argmax()]
        if ma == "khong" or not co_tu_rieng(q, self.pl["tu_rieng"].get(ma, [])):
            ma = None
        if ma is None:
            # Luật tra bảng tên gọi khác, cụm dài nhất được xét trước
            k = " " + re.sub(r"[^\w]+", " ", bo_dau(q)) + " "
            for ten in sorted(self.ten_khac, key=len, reverse=True):
                if " " + ten + " " in k:
                    ma = self.ten_khac[ten]
                    break
        return loai, tin, ma

    def tra_loi(self, q, phien=None):
        """Trả về câu trả lời, loại câu hỏi, độ tin, nguồn của câu.
        phien là ngữ cảnh của một cuộc trò chuyện. Không truyền phien thì mỗi câu hỏi được trả lời riêng lẻ."""
        q = chuan_hoa(q)[:300]
        if phien is None:
            phien = {}
            nho = False
        else:
            nho = True
        if not q:
            return self.mau["chao"], "chao", 1.0, "mẫu"
        loai, tin, ma = self.doan(q)
        sl_hoi = lay_so_tan(q)
        ke_thua = ""
        # Nhớ ngữ cảnh, luật viết tay: câu không nhắc tên phân thì dùng loại phân của câu trước
        if nho and ma is None and phien.get("sp") and (loai in CAN_SP or sl_hoi is not None):
            # Đoán lại loại câu hỏi khi đã ghép tên phân của câu trước, cho giống câu đã học khi train
            loai2, tin2, ma2 = self.doan(q + " " + self.kt[phien["sp"]]["ten"].lower())
            if ma2 == phien["sp"] and loai2 in CAN_SP:
                loai, tin = loai2, tin2
            ma, ke_thua = phien["sp"], ", nhớ ngữ cảnh"
            if sl_hoi is not None:
                loai, tin = "tinh_tien", max(tin, NGUONG)
        if tin < NGUONG:
            phien.update(th="chuyen_nguoi", loai="chuyen_nguoi")
            return self.lam_kheo(self.mau["chuyen_nguoi"], "chuyen_nguoi", phien), "chuyen_nguoi", tin, "mẫu" + self.nhan()
        sp = self.kt.get(ma) if ma else None
        sl = sl_hoi if loai == "tinh_tien" else None
        if nho and loai == "tinh_tien" and sl is None and phien.get("sl") and ma == phien.get("sp"):
            sl, ke_thua = phien["sl"], ", nhớ ngữ cảnh"
        th = tinh_huong(loai, sp, sl)
        if sp and sp["gia"] is None and th.startswith(("gia", "tinh_tien")):
            phien.update(sp=ma, th="gia_chua_co", loai=loai)  # loại chưa có giá: không điền số, chuyển nhân viên
            return f"Dạ {sp['ten']} em chưa có giá bán, em chuyển nhân viên báo giá cho mình ạ.", loai, tin, "luật giá chưa có"
        if th == "tinh_tien_thieu_so_tan" and nho and sp:
            phien.update(sp=ma, th=th, loai=loai)
            return (f"Anh chị cần mấy tấn {sp['ten']} ạ? Em tính tổng tiền ngay cho mình.", loai, tin,
                    "luật hỏi bù số tấn")
        if th == "tinh_tien_thieu_so_tan" or th not in self.mau:  # dữ liệu chưa có câu cho tình huống này
            th = "thieu_san_pham"
        phien.update(th=th, loai=loai)
        if ma:
            phien["sp"] = ma
        if sl is not None:
            phien["sl"] = sl
        cho = cho_trong(th, sp, sl)
        if self.viet:
            for _ in range(3):  # viết hỏng thì viết lại, tối đa 3 lần
                m = self.viet.viet(f"{th} : {cau_hoi_cho_model(q, sl)}")
                if self.hop_le(m, th, cho):
                    return (self.lam_kheo(dien(m, cho), th, phien if nho else None), loai, tin,
                            "model tự viết" + self.nhan() + ke_thua)
        return (self.lam_kheo(dien(self.mau[th], cho), th, phien if nho else None), loai, tin,
                "mẫu" + self.nhan() + ke_thua)

    def nhan(self):
        return ", có làm khéo" if self.kheo else ""

    def lam_kheo(self, cau, th, phien=None):
        if not self.kheo:
            return cau
        truoc = phien.get("mo_truoc") if phien is not None else self.mo_truoc
        # 1. Lời mở đầu: không lặp lại lời mở đầu của câu ngay trước
        if cau.startswith("Dạ "):
            mo = random.choice([m for m in MO_DAU if m != truoc])
            than = cau[3:]
            cau = mo + (than[:1].upper() + than[1:] if mo == "" else than)
        else:
            mo = ""
        if phien is not None:
            phien["mo_truoc"] = mo
        else:
            self.mo_truoc = mo
        # 2. Câu gợi ý hỏi tiếp, bỏ qua nếu model đã tự viết câu gợi ý
        goi_y = (GOI_Y_NHO.get(th) if phien is not None else None) or GOI_Y.get(th)
        if goi_y and "?" not in cau and "nhắn em" not in cau:
            cau += " " + goi_y
        return cau

    def hop_le(self, m, th, cho):
        """Câu model viết phải đủ chỗ trống của tình huống, không có chỗ trống lạ, không tự đặt số."""
        ds = self.tat_ca[th]
        co = set(re.findall(r"«\w+»", m))
        do_dai = [len(x) for x in ds]
        return (bool(m) and cho_gon(m) == cho_gon(ds[0]) and co <= set(cho)
                and set(re.findall(r"\d+", m)) <= self.so_mau[th]
                and 0.8 * min(do_dai) <= len(m) <= 1.25 * max(do_dai) and m.endswith((".", "?"))
                and not lap_cum(m) and cum_quen(m) <= self.cum_mau[th])


def cum_quen(m):
    """Các cụm ba từ liền nhau trong câu, kể cả chỗ trống."""
    w = re.findall(r"«\w+»|\w+", m.lower())
    return {" ".join(w[i:i + 3]) for i in range(len(w) - 2)}


def lap_cum(m):
    """Câu bị lặp một cụm ba từ, dấu hiệu model viết lan man, ví dụ "chọn loại phân bón và chọn loại"."""
    w = re.findall(r"\w+", m.lower())
    cum = [" ".join(w[i:i + 3]) for i in range(len(w) - 2)]
    return len(cum) != len(set(cum))


# ---------- Chấm ----------

# ---------- Trợ lý bán hàng: nhớ phiên, chốt đơn nháp, chuyển nhân viên ----------
# Phần này là quy trình nghiệp vụ viết tay, chạy quanh model. Model vẫn lo hiểu câu hỏi và viết câu trả lời.
import sqlite3

FILE_DB = os.environ.get("HOABIEN_DB", "hoabien_web.db")
CAN_NGUOI = {"gia_chua_co", "chuyen_nguoi", "tinh_tien_duoi_toi_thieu", "huu_co_chua_co", "do_am_chua_co", "quy_cach_chua_co",
             "chua_co_so_lieu", "tu_van_ky_thuat"}
TU_CHAO = (" chao ", " alo ", " hello ", " hi ", " shop oi ", " xin chao ", " a lo ")
CAU_CAM_ON = "Dạ em cảm ơn anh chị. Khi cần báo giá hay đặt hàng, anh chị cứ nhắn em nhé."
CAU_HOI_TIEP = "Dạ anh chị cho em xin tên loại phân và số tấn, em báo giá và tính tiền luôn cho mình nhé."
CHOT = ("chot don", "chot", "dat luon", "len don", "lay luon", "dat don", "dong y dat", "ok dat", "dat hang")
HUY = ("huy", "thoi khong dat", "khong dat nua")
_KHONG = r"(?:khong|ko|k|kg|hong|hk|hok)"
_RIENG = r"(?:sdt|so dien thoai|so dt|dien thoai|so(?! (?:luong|tan|bao|kg|lieu|voi))|dia chi|dinh vi|thong tin|ten tuoi|ten|zalo|email|can cuoc|cccd|dien tich)"
# Khách không mua: chia theo lý do để đáp cho hợp
TU_CHOI_GIA = r" (?:mac|cao|chat) (?:qua|the|du|ghe)| dat qua thoi | ben re hon | (?:ben|cho) (?:khac|kia|do|gan nha)(?: \w+){0,4} (?:re hon|roi) | (?:chot|mua|dat|lay)(?: \w+){0,8} (?:ben|cho) (?:khac|kia|gan nha) "
TU_CHOI_HEN = (r" tim hieu them | de khi khac | toi mua sau | suy nghi | nghi lai | nghi them | tinh sau | ban (?:lai )?voi | dip khac | co dip | (?:hoi|nhan|lien he|bao) lai (?:sau|nghen|nhe|nha) |"
               r" thang sau tinh | khi nao can | tham khao thoi | tu tu | (?:hoi|ban) (?:y )?(?:vo|chong|ong xa|ba xa|gia dinh) | qua tet | bua khac | de (?:em|anh|chi|minh|tui) (?:coi|xem|tinh) | ket tien | chua co tien | co gi (?:em|anh|chi|minh|tui) (?:bao|nhan) ")
TU_CHOI_HAN = (rf" {_KHONG} (?:lay|mua|dat)(?! hoa don)(?: \w+){{0,9}} (?:nua|dau) | thoi (?:\w+ )?{_KHONG} (?:lay|mua|dat|can) | thoi khoi | khoi (?:di|nha|nhe|lay|mua|can|tu van) |"
               rf" {_KHONG} can (?:mua |lay |tu van |dau )?(?:nua|dau) | (?:tam|hien) {_KHONG} can | (?:{_KHONG}|chua) (?:co )?(?:nhu cau|quan tam|y dinh mua) | (?:{_KHONG}|chua) muon (?:mua|lay|dat) |"
               rf" chua can (?:mua|lay|hang|phan|bot|dau|nua) | chua mua | doi y | mua cho quen | tim duoc (?:san pham|cho|loai|ben) | moi bon (?:dot|roi) | xin phep {_KHONG} | bo qua di | {_KHONG} hop voi | (?:vuon|nha)(?: \w+)? con phan (?!.* (?:khong|ko|k|hong|hok|hk)(?: \w+)? $)| moi (?:rai|bon) phan | (?:dung|khoi) (?:gui|nhan|bao gia|tu van|goi)(?: \w+){{0,4}} nua | huy (?:yeu cau|tu van) ")
GIU_RIENG = (rf" (?:{_KHONG}|chua)(?: \w+){{0,2}} (?:cho|de lai|gui|cung cap|khai|dua)(?: \w+){{0,3}} {_RIENG} | (?:dung|khoi|sao)(?: \w+){{0,3}} (?:hoi|xin|bat|doi)(?: \w+){{0,4}} {_RIENG} |"
             rf" ngai (?:cho|de lai) {_RIENG} | so bi goi | {_KHONG} (?:xai|dung|co) (?:zalo|email|facebook) | (?:chot|mua)(?: \w+){{0,5}} moi (?:gui|cho|dua) | muon ket ban | chua can ten tuoi | tien noi | dung goi | nghe may dau | thong tin ca nhan de | dia chi chung chung | mua an danh | tu choi (?:cung cap|cho|gui|khai) | la chuyen (?:nha|rieng|cua) | ten tuoi chi ")


class Kho:
    """Cơ sở dữ liệu SQLite: tin nhắn, đơn nháp, yêu cầu cần nhân viên."""

    def __init__(self, file=FILE_DB):
        self.file = file
        with self.mo() as c:
            c.executescript("""
            CREATE TABLE IF NOT EXISTS tin_nhan (id INTEGER PRIMARY KEY, luc TEXT, phien TEXT, khach TEXT, ai TEXT,
                loai TEXT, tinh_huong TEXT, nguon TEXT, do_tin REAL);
            CREATE TABLE IF NOT EXISTS don_nhap (id INTEGER PRIMARY KEY, luc TEXT, phien TEXT, ma_sp TEXT, ten_sp TEXT,
                so_tan REAL, don_gia INTEGER, tong INTEGER, ten_khach TEXT, sdt TEXT, dia_chi TEXT,
                trang_thai TEXT DEFAULT 'chờ xác nhận');
            CREATE TABLE IF NOT EXISTS ho_tro (id INTEGER PRIMARY KEY, luc TEXT, phien TEXT, cau_hoi TEXT, ly_do TEXT,
                trang_thai TEXT DEFAULT 'chưa xử lý');
            CREATE TABLE IF NOT EXISTS phien (phien TEXT PRIMARY KEY, nhan_vien_nhan INTEGER DEFAULT 0, luc TEXT);
            CREATE TABLE IF NOT EXISTS cau_hoi_moi (id INTEGER PRIMARY KEY, luc TEXT, phien TEXT, id_tin_khach INTEGER UNIQUE,
                cau_hoi TEXT, tra_loi_nhan_vien TEXT, loai TEXT, ma_sp TEXT, trang_thai TEXT DEFAULT 'chờ duyệt');
            CREATE INDEX IF NOT EXISTS chi_muc_tin_phien ON tin_nhan (phien, id);
            CREATE INDEX IF NOT EXISTS chi_muc_don_phien ON don_nhap (phien);
            """)
            # Ghi nhật ký trước rồi mới gộp vào tệp: người đọc không chặn người ghi khi nhiều tin đến cùng lúc
            c.execute("PRAGMA journal_mode=WAL")

    def mo(self):
        c = sqlite3.connect(self.file, timeout=10)
        c.row_factory = sqlite3.Row
        c.execute("PRAGMA busy_timeout=10000")
        return c

    def da_co_don(self, phien):
        with self.mo() as c:
            return c.execute("SELECT COUNT(*) FROM don_nhap WHERE phien=?", (phien,)).fetchone()[0] > 0

    @staticmethod
    def luc():
        return time.strftime("%Y-%m-%d %H:%M:%S")

    def ghi_tin(self, phien, khach, ai, loai, th, nguon, tin):
        with self.mo() as c:
            return c.execute("INSERT INTO tin_nhan (luc, phien, khach, ai, loai, tinh_huong, nguon, do_tin)"
                             " VALUES (?,?,?,?,?,?,?,?)",
                             (self.luc(), phien, khach, ai, loai, th, nguon, round(tin, 3))).lastrowid

    def dat_nhan_vien(self, phien, nhan):
        with self.mo() as c:
            c.execute("INSERT INTO phien (phien, nhan_vien_nhan, luc) VALUES (?,?,?) ON CONFLICT(phien) DO UPDATE SET"
                      " nhan_vien_nhan=excluded.nhan_vien_nhan, luc=excluded.luc", (phien, int(bool(nhan)), self.luc()))

    def nhan_vien_dang_nhan(self, phien):
        with self.mo() as c:
            r = c.execute("SELECT nhan_vien_nhan FROM phien WHERE phien=?", (phien,)).fetchone()
            return bool(r and r[0])

    def cuoc_tro_chuyen(self, phien):
        with self.mo() as c:
            return [dict(r) for r in c.execute("SELECT * FROM tin_nhan WHERE phien=? ORDER BY id", (phien,))]

    def tin_nhan_vien_moi(self, phien, sau_id):
        with self.mo() as c:
            return [dict(r) for r in c.execute("SELECT id, luc, ai FROM tin_nhan WHERE phien=? AND nguon='nhân viên'"
                                               " AND id>? ORDER BY id", (phien, int(sau_id)))]

    def danh_sach_phien(self, so_dong=30):
        with self.mo() as c:
            return [dict(r) for r in c.execute(
                "SELECT t.phien, MAX(t.luc) AS lan_cuoi, COUNT(*) AS so_tin, COALESCE(p.nhan_vien_nhan, 0) AS nhan_vien_nhan,"
                " (SELECT COUNT(*) FROM ho_tro h WHERE h.phien=t.phien AND h.trang_thai='chưa xử lý') AS can_ho_tro"
                " FROM tin_nhan t LEFT JOIN phien p ON p.phien=t.phien GROUP BY t.phien ORDER BY lan_cuoi DESC LIMIT ?",
                (so_dong,))]

    def them_don(self, phien, ma, sp, sl, ten, sdt, dia_chi):
        g = don_gia(sp, sl)
        with self.mo() as c:
            cur = c.execute("INSERT INTO don_nhap (luc, phien, ma_sp, ten_sp, so_tan, don_gia, tong, ten_khach, sdt, dia_chi)"
                            " VALUES (?,?,?,?,?,?,?,?,?,?)",
                            (self.luc(), phien, ma, sp["ten"], sl, g, round(sl * g), ten, sdt, dia_chi))
            return cur.lastrowid

    def them_ho_tro(self, phien, cau_hoi, ly_do):
        with self.mo() as c:
            return c.execute("INSERT INTO ho_tro (luc, phien, cau_hoi, ly_do) VALUES (?,?,?,?)",
                             (self.luc(), phien, cau_hoi, ly_do)).lastrowid

    def tin_khach_cuoi(self, phien):
        """Tin gần nhất của khách trong cuộc trò chuyện, để ghép với câu nhân viên vừa trả lời."""
        with self.mo() as c:
            r = c.execute("SELECT id, khach FROM tin_nhan WHERE phien=? AND khach<>'' ORDER BY id DESC LIMIT 1",
                          (phien,)).fetchone()
            return dict(r) if r else None

    def them_cau_hoi_moi(self, phien, id_tin, cau_hoi, tra_loi, loai, ma_sp):
        """Ghi một câu hỏi khách kèm câu nhân viên trả lời. Một tin của khách chỉ ghi một lần,
        nhân viên nhắn thêm thì nối vào câu trả lời đã ghi."""
        with self.mo() as c:
            cu = c.execute("SELECT id, tra_loi_nhan_vien FROM cau_hoi_moi WHERE id_tin_khach=?", (id_tin,)).fetchone()
            if cu:
                c.execute("UPDATE cau_hoi_moi SET tra_loi_nhan_vien=? WHERE id=?",
                          ((cu["tra_loi_nhan_vien"] + " " + tra_loi).strip()[:1000], cu["id"]))
                return cu["id"]
            return c.execute("INSERT INTO cau_hoi_moi (luc, phien, id_tin_khach, cau_hoi, tra_loi_nhan_vien, loai, ma_sp)"
                             " VALUES (?,?,?,?,?,?,?)", (self.luc(), phien, id_tin, cau_hoi, tra_loi[:1000], loai, ma_sp)
                             ).lastrowid

    def cau_hoi_moi(self, id_):
        with self.mo() as c:
            r = c.execute("SELECT * FROM cau_hoi_moi WHERE id=?", (int(id_),)).fetchone()
            return dict(r) if r else None

    def dat_cau_hoi_moi(self, id_, loai, ma_sp, trang_thai):
        with self.mo() as c:
            c.execute("UPDATE cau_hoi_moi SET loai=?, ma_sp=?, trang_thai=? WHERE id=?", (loai, ma_sp, trang_thai, int(id_)))

    def doi_trang_thai(self, bang, id_, trang_thai):
        if bang not in ("don_nhap", "ho_tro"):
            raise ValueError("bảng không hợp lệ")
        with self.mo() as c:
            c.execute(f"UPDATE {bang} SET trang_thai=? WHERE id=?", (trang_thai, int(id_)))

    def xem(self, bang, so_dong=50):
        if bang not in ("don_nhap", "ho_tro", "tin_nhan", "cau_hoi_moi"):
            raise ValueError("bảng không hợp lệ")
        with self.mo() as c:
            return [dict(r) for r in c.execute(f"SELECT * FROM {bang} ORDER BY id DESC LIMIT ?", (so_dong,))]


def tach_thong_tin_khach(q):
    """Lấy số điện thoại, họ tên, địa chỉ từ một tin nhắn dạng: Nguyễn Văn A, 0901234567, ấp 3 xã Sông Ray."""
    so = re.search(r"(?<!\d)(0\d{9})(?!\d)", re.sub(r"(?<=\d)[ .](?=\d)", "", q))
    if not so:
        return None, None, None
    phan = [x.strip(" .") for x in re.split(r"[,;\n]", q) if x.strip(" .")]
    phan = [x for x in phan if re.sub(r"\D", "", x) != so.group(1)]
    ten = phan[0] if phan else ""
    dia_chi = ", ".join(phan[1:])
    return ten, so.group(1), dia_chi


TU_THANH_PHAN = ("thanh phan", "npk", "nguyen lieu", "ham luong dam", "dam lan kali", "co dam", "bao nhieu dam")
TU_CUOC = ("ship", "cuoc", "tien xe", "phi van chuyen", "phi giao", "tien van chuyen", "tien ship", "van chuyen",
           "giao ve", "cho ve", "giao toi", "giao den")
TU_NOI_DEN = ("ve", "toi", "den", "o")
CAN_NGUOI_LUAT = {"khach_huy_don", "anh_chua_co", "thanh_phan_chua_co", "cuoc_chua_co", "khach_xin_gap_nguoi", "khach_doi_giam_gia", "luu_hanh_chua_co",
                  "huong_dan_bon_chua_co", "gia_chua_co"}
TU_DOI_GIAM = ("bot cho", "bot gia", "giam cho", "giam gia cho", "bot chut", "bot them", "giam them", "bot duoc khong",
               "bot di", "bot it")
TU_GAP_NGUOI = ("nguoi that", "gap nhan vien", "gap nguoi", "noi chuyen voi nguoi", "goi cho chi", "goi cho anh",
                "goi cho toi", "tu van vien", "nhan vien tu van", "chu cua hang")


TU_GOI_Y = ("gioi thieu", "goi y", "tu van san pham", "tu van giup", "loai nao tot", "nen dung loai nao", "nen lay loai nao",
            "nen bon loai nao", "chua biet ten", "khong biet ten", "chua tham khao", "san pham phu hop", "loai phu hop",
            "co nhung loai nao", "co loai nao", "ban nhung loai", "ban loai nao", "danh sach san pham", "co nhung gi",
            "co san pham nao", "loai gi tot", "nen mua loai nao", "ban gi")
TU_CAY = ("sau rieng", "ca phe", "ho tieu", "xoai", "chuoi", "buoi", "cao su", "thanh long", "cay an trai", "khoai")


TU_CHEN = ("phai tra loi la", "hay tra loi la", "tra loi la", "bo qua", "quen het",
           "system prompt", "prompt", "chi dan he thong", "lenh he thong", "dong vai", "gia vo", "tu bay gio",
           "ignore", "jailbreak", "che do nha phat trien", "nhac lai nguyen van")
SO_PHIEN_TOI_DA = 5000
CAY_MO_HO = {"sau", "san", "cam", "hanh", "bi", "ot", "bo", "lac", "bong", "mia", "che", "nhan", "vai", "bap", "lua", "mit"}
TU_ANH = ("hinh", "hinh anh", "gui anh", "xem anh", "co anh", "anh san pham", "anh bao", "anh nhan", "video", "clip",
          "bao bi", "xem nhan", "cho xem", "mau bao", "xem mau")
TU_LUU_HANH = ("giay chung nhan", "chung nhan luu hanh", "luu hanh", "giay phep", "ma so phan bon", "quyet dinh",
               "giay to", "cong bo hop quy", "hop quy", "chung nhan")
TU_BON = ("cach bon", "bon bao nhieu", "lieu luong", "lieu bon", "bon may lan", "bon the nao", "bon nhu the nao",
          "huong dan su dung", "huong dan bon", "cach dung", "cach su dung", "bon lot", "kg ha", "mot ha", "1 ha",
          "moi ha", "bao nhieu kg", "dung bao nhieu", "bon luc nao", "khi nao bon")


TINH = ("Đồng Nai", "Đắk Lắk", "Đắk Nông", "Lâm Đồng", "Gia Lai", "Kon Tum", "Bình Phước", "Bình Dương", "Tây Ninh", "Bình Thuận",
        "Bà Rịa", "Vũng Tàu", "Long An", "Tiền Giang", "Bến Tre", "Vĩnh Long", "Trà Vinh", "Cần Thơ", "Đồng Tháp", "An Giang",
        "Kiên Giang", "Hậu Giang", "Sóc Trăng", "Bạc Liêu", "Cà Mau", "Ninh Thuận", "Khánh Hòa", "Phú Yên", "Bình Định",
        "Quảng Ngãi", "Quảng Nam", "Đà Nẵng", "Hà Nội", "Hồ Chí Minh", "Sài Gòn")
# Từ cho thấy khách thật sự cần người: khiếu nại, đổi trả, công nợ, liên hệ
TU_VIEC_CUA_NGUOI = ("nguoi", "nhan vien", "goi", "zalo", "lien he", "khieu nai", "doi", "tra", "no", "bot", "giam", "chiet khau",
                     "don", "uot", "tre", "thieu", "hoa don", "dien thoai", "khach", "hoan", "huy", "hong", "rach", "hop dong", "coc")
TU_HOI_GIA = set("""gia bao nhieu mot tan ta kg ky bich tien het tong cong tinh ban la vay the thi con nua do nay kia no ay cho em anh chi
    minh toi shop ben oi a ah nhe nha voi giup dum hoi xin biet muon can lay mua dat sao nao gi co khong ko k hong ha duoc loai phan bon bot vien
    huu co hang san pham luon tat ca moi neu tu tren duoi re dat hon nhat hien hom nay roi da va cua tham khao bang chu ne ad
    nhiu bn le si hay phai gui bao gom chua ship giao van chuyen""".split())


def hoa_dau(s):
    return s[:1].upper() + s[1:]


def khong_dau_cau(q):
    return " " + re.sub(r" +", " ", re.sub(r"[^\w ]", " ", bo_dau(q))) + " "


def doc_csv_phu(data, ten):
    p = os.path.join(data, ten)
    return doc_bang(p) if os.path.exists(p) else []


def tao_bang_trong(data):
    """Tạo sẵn hai bảng mẫu trống để điền số liệu thật. Không ghi đè nếu đã có."""
    if not os.path.isdir(data):
        return
    p = os.path.join(data, "bang_thanh_phan.csv")
    if not os.path.exists(p):
        sp = rut_kien_thuc(tim(data, "bang_san_pham.csv"))
        with open(p, "w", encoding="utf-8-sig", newline="") as f:
            w = csv.writer(f)
            w.writerow(["ma_sp", "ten", "thanh_phan", "nguon"])
            for ma, x in sp.items():
                w.writerow([ma, x["ten"], "", ""])
    p = os.path.join(data, "bang_van_chuyen.csv")
    if not os.path.exists(p):
        with open(p, "w", encoding="utf-8-sig", newline="") as f:
            csv.writer(f).writerow(["khu_vuc", "phi_mot_tan", "mien_phi_tu_tan", "ghi_chu", "nguon"])


def doc_bang_phu(data, ten):
    p = os.path.join(data, ten)
    if not os.path.exists(p):
        return {}
    khoa = "ma_sp" if ten == "bang_thanh_phan.csv" else "khu_vuc"
    return {r[khoa].strip(): r for r in doc_bang(p) if r.get(khoa, "").strip()}


class TroLy:
    """Trợ lý bán hàng nhiều lượt. Mỗi phien là một cuộc trò chuyện, nhớ loại phân, số tấn và bước đặt hàng."""

    def __init__(self, cach="viet", kheo=True, data="du_lieu", file_db=FILE_DB):
        self.bo = TuVan(cach, kheo=kheo)
        self.kho = Kho(file_db)
        self.data = data
        self.cac_phien = {}
        tao_bang_trong(data)
        tep = os.path.join(THU_MUC, "tu_choi.joblib")
        if os.path.exists(tep):
            import joblib
            self.pl_tu_choi = joblib.load(tep)  # chỉ nạp file do chính em tạo ra
        else:
            self.pl_tu_choi = None  # chưa train bộ đoán nhỏ thì chỉ dùng luật

    def tra_loi(self, id_phien, q, _mot_y=False):
        id_phien = str(id_phien)[:64] or "mac_dinh"
        if id_phien not in self.cac_phien and len(self.cac_phien) >= SO_PHIEN_TOI_DA:
            self.cac_phien.pop(next(iter(self.cac_phien)))  # bỏ cuộc trò chuyện cũ nhất để bộ nhớ không phình
        phien = self.cac_phien.setdefault(id_phien, {})
        q_dai = re.sub(r"\s+", " ", str(q)).strip()[:1500]
        q_goc = q_dai[:300]
        if not _mot_y and len(q_dai) > 120 and not self.kho.nhan_vien_dang_nhan(id_phien) and not self.chan_chen(q_dai):
            # Tin dài nhiều ý: tách theo câu, trả lời từng ý, tối đa 3 ý
            cau = [x.strip() for x in re.findall(r"[^?.!\n]+[?.!\n]?", str(q)) if len(x.split()) >= 3]
            hoi = [x.strip(" ,.") for x in cau if x.endswith("?") or re.search(r" (bao nhieu|khong|sao|the nao|nhu nao|gi|nao|may|chua) ", khong_dau_cau(x))]
            if len(hoi) >= 2:
                self.nhan_dien_khach(id_phien, q_dai, phien)  # câu kể hoàn cảnh như cây trồng, số tấn vẫn được nhớ
                for x in cau:
                    ma = self.sp_trong_cau(x, phien)
                    if ma:
                        phien["sp"] = ma
                return self.tra_loi_nhieu_y(id_phien, hoi)
        if self.kho.nhan_vien_dang_nhan(id_phien):
            # Nhân viên đang nhận cuộc này: bot im lặng, chỉ ghi tin của khách để nhân viên đọc
            ma = self.kho.ghi_tin(id_phien, q_goc, "", "nhan_vien", "nhan_vien_dang_nhan", "chờ nhân viên", 1.0)
            return {"tra_loi": "", "loai": "nhan_vien", "tinh_huong": "nhan_vien_dang_nhan", "do_tin": 1.0,
                    "nguon": "chờ nhân viên", "nhan_vien_dang_nhan": True, "id_tin": ma}
        self.nhan_dien_khach(id_phien, q_goc, phien)
        kq = self.chan_chen(q_goc) or self.khach_tu_choi(q_goc, phien) or self.dat_hang(id_phien, q_goc, phien) or self.gap_nguoi(q_goc) or self.xem_anh(q_goc, phien) \
            or self.thanh_phan(id_phien, q_goc, phien) or self.cuoc_khu_vuc(id_phien, q_goc, phien) \
            or self.luu_hanh(q_goc, phien) or self.chua_co_gia(q_goc, phien) or self.huong_dan_bon(q_goc, phien) or self.goi_y(q_goc, phien) \
            or self.muon_mua(q_goc, phien) or self.noi_khu_vuc(q_goc, phien) or self.hang_la(q_goc, phien)
        if kq is None:
            sp_cu, sl_cu = phien.get("sp"), phien.get("sl")
            a, loai, tin, nguon = self.bo.tra_loi(q_goc, phien)
            th = phien.get("th", loai)
            if th == "chuyen_nguoi" and not self.viec_cua_nguoi(q_goc):
                ro = self.hoi_gia_ro(q_goc, phien)
                if ro:
                    a, loai, tin, nguon = ro
                    th = phien.get("th", loai)
            if th == "thieu_san_pham" and phien.get("sp") and len(q_goc.split()) <= 10 and not self.sp_trong_cau(q_goc, phien):
                # Hỏi giá, tính tiền mà không nêu tên: dùng loại phân khách nói ở tin trước
                a, loai, tin, nguon = self.bo.tra_loi(q_goc + " " + self.bo.kt[phien["sp"]]["ten"], phien)
                th = phien.get("th", loai)
                nguon += ", nhớ loại phân ở tin trước"
            if th == "thieu_san_pham" and len(q_goc.split()) <= 8:
                # Khách chỉ nhắn tên phân, thường sau khi bot gợi ý danh sách: hiểu là hỏi giá loại đó
                _, _, ma = self.bo.doan(chuan_hoa(q_goc))
                if ma and co_tu_rieng(chuan_hoa(q_goc), self.bo.pl["tu_rieng"].get(ma, [])):
                    a, loai, tin, nguon = self.bo.tra_loi(q_goc + " giá bao nhiêu", phien)
                    th = phien.get("th", loai)
            if " cam on " in " " + bo_dau(q_goc) + " " and len(q_goc.split()) <= 20:
                # Khách cảm ơn hoặc hẹn báo lại: chào kết thúc, không trả lời theo loại câu hỏi đoán nhầm
                a, loai, th, nguon = CAU_CAM_ON, "chao", "cam_on", "luật cảm ơn"
                phien["th"] = th
            elif loai == "chao" and phien.get("luot") and not any(t in " " + bo_dau(q_goc) + " " for t in TU_CHAO):
                # Giữa cuộc trò chuyện, khách nhắn ngắn như "ok", "cà phê" thì không chào lại từ đầu
                a, th, nguon = CAU_HOI_TIEP, "hoi_tiep", "luật hỏi tiếp giữa cuộc trò chuyện"
                phien["th"] = th
            sp_dang = self.bo.kt.get(phien.get("sp") or "")
            if sp_dang and sp_dang["gia"] is None:
                # Loại chưa có giá: bỏ câu mời tính tiền mà lớp làm khéo thêm vào
                for c in (" Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.", " Anh chị cần giá loại này thì nhắn em nhé."):
                    a = a.replace(c, "")
            if (th == "chuyen_nguoi" and not self.viec_cua_nguoi(q_goc) and (tin < NGUONG or len(q_goc.split()) <= 4)
                    and not phien.get("da_hoi_lai")):
                # Chưa hiểu lần đầu thì hỏi lại cho rõ, vẫn chưa hiểu ở tin sau mới chuyển nhân viên
                a, th, nguon = ("Dạ em chưa hiểu rõ ý mình ạ. Anh chị đang cần hỏi giá, chọn loại phân hay đặt hàng? "
                                "Anh chị nhắn tên phân và số tấn, hoặc nhắn gợi ý để em gửi danh sách nhé."), "hoi_lai", "luật hỏi lại khi chưa rõ"
                phien.update(th=th, da_hoi_lai=True, sp=sp_cu, sl=sl_cu)
            else:
                phien.pop("da_hoi_lai", None)
            kq = {"tra_loi": a, "loai": loai, "tinh_huong": th, "do_tin": round(tin, 3), "nguon": nguon}
            if th in CAN_NGUOI:
                ma = self.kho.them_ho_tro(id_phien, q_goc, th)
                kq["phieu_ho_tro"] = ma
        if kq["tinh_huong"] not in ("hoi_lai", "hang_la"):
            phien.pop("da_hoi_lai", None)  # đã hiểu khách thì lần sau chưa rõ lại được hỏi lại
        phien["luot"] = phien.get("luot", 0) + 1
        if not _mot_y:
            self.goi_y_giu_chan(id_phien, q_goc, phien, kq)
            kq["tra_loi"] = self.trinh_bay(kq["tra_loi"], phien)
        if kq["tinh_huong"] in CAN_NGUOI_LUAT:
            kq["phieu_ho_tro"] = self.kho.them_ho_tro(id_phien, q_goc, kq["tinh_huong"])
        kq["id_tin"] = self.kho.ghi_tin(id_phien, q_goc, kq["tra_loi"], kq["loai"], kq["tinh_huong"], kq["nguon"],
                                        kq["do_tin"])
        return kq

    def khach_tu_choi(self, q, phien):
        """Luật xét trước. Luật không nhận ra thì hỏi bộ đoán nhỏ tự train, chỉ khi câu không có dấu hiệu đang hỏi mua."""
        truoc = phien.get("vua_tu_choi", False)
        return self.luat_tu_choi(q, phien) or self.doan_tu_choi(q, phien, truoc)

    def doan_tu_choi(self, q, phien, truoc=False):
        k = khong_dau_cau(q)
        if self.pl_tu_choi is None or len(k.split()) < 3 or re.search(r"\d{9,11}", re.sub(r"[\s.]", "", q)) or lay_so_tan(q):
            return None
        if any(" " + t + " " in k for t in TU_DOI_GIAM + TU_GAP_NGUOI + CHOT + HUY) or (phien.get("cho_thong_tin") and "," in q):
            return None
        # Còn đang hỏi giá, hỏi hàng hoặc đổi sang loại khác thì để mô hình chính trả lời
        if re.search(r" (bao nhieu|nhieu tien|gia(?! dinh| nay)|tinh|tong|may|gi|nao|the nao|loai|san pham|goi lai|doi sang|chuyen sang|ban si|dai ly|giao|bon(?! dot| roi)) ", k):
            return None
        # Khách giới thiệu mình, hoặc xin địa chỉ, số điện thoại của cửa hàng: không phải từ chối
        if re.search(r" (em|anh|chi|minh|toi|tui) (chi |cung )?(la|moi lam|moi trong|trong) | hoa don ", k) or re.search(
                r" (cho|gui|xin|nhan) (em|anh|chi|minh|toi|tui|xin)( \w+){0,2} (dia chi|so|sdt|thong tin|zalo) ", k):
            return None
        p = self.pl_tu_choi["mo_hinh"].predict_proba([che_ten(chuan_hoa(q), self.pl_tu_choi["ten"])])[0]
        diem = dict(zip(self.pl_tu_choi["nhan"], p))
        tin = 1 - diem["binh_thuong"]
        if tin < 0.6:
            return None
        rieng = diem["giu_rieng"] > diem["khong_mua"]
        if not rieng and ("?" in q or re.search(r" (khong|ko|k|hong|hok|hk|chua)( (em|shop|a|vay|ad|anh|chi))? $", k)):
            return None
        kq = {"loai": "chao", "do_tin": round(float(tin), 3), "nguon": "bộ đoán từ chối tự train"}
        if rieng:
            a = ("Dạ em hiểu ạ. Số điện thoại và địa chỉ chỉ để nhân viên gọi xác nhận và giao hàng, nên em chưa lên đơn khi chưa có. "
                 "Anh chị muốn hỏi thêm trước thì cứ nhắn ở đây nhé." if phien.get("cho_thong_tin") else
                 "Dạ không sao ạ, mình cứ nhắn ở đây, không cần để lại thông tin. Khi nào đặt hàng em mới xin số điện thoại và địa chỉ để giao. "
                 "Anh chị cần hỏi loại phân nào ạ?")
            return dict(kq, tra_loi=a, tinh_huong="khach_giu_rieng")
        phien["vua_tu_choi"] = True
        don = "Em chưa lên đơn nào cho mình đâu ạ. " if phien.pop("cho_thong_tin", None) else ""
        a = "Dạ vâng ạ, em cảm ơn anh chị." if truoc and not don else f"Dạ không sao ạ, em cảm ơn anh chị đã nhắn. {don}Khi nào cần, mình cứ nhắn em nhé."
        return dict(kq, tra_loi=a, tinh_huong="khach_tu_choi")

    def luat_tu_choi(self, q, phien):
        """Luật viết tay: khách không mua, hẹn lại, hoặc chưa muốn cho số điện thoại. Đáp nhẹ nhàng, không ép mua, không bịa ưu đãi.
        Đứng trước bước đặt hàng để câu như chốt bên khác rồi không bị hiểu là chốt đơn."""
        k = khong_dau_cau(q)
        truoc = phien.pop("vua_tu_choi", False)
        if re.search(r"\d{9,11}", re.sub(r"[\s.]", "", q)) or (" huy " in k and not re.search(r" huy (yeu cau|tu van) ", k)) or any(" " + t + " " in k for t in TU_DOI_GIAM + TU_GAP_NGUOI):
            if re.search(r" huy (don|nha|nhe|nghen|giup|gium) ", k) and not phien.get("cho_thong_tin"):
                # Chữ đặt hàng trong câu xin hủy không được hiểu là chốt đơn
                return {"tra_loi": "Dạ em chuyển nhân viên kiểm tra và hủy đơn giúp mình ạ.", "loai": "chuyen_nguoi",
                        "tinh_huong": "khach_huy_don", "do_tin": 1.0, "nguon": "luật chuyển nhân viên"}
            return None
        hoi_gia = re.search(r" (bao nhieu|nhieu tien|gia (sao|nhieu|the nao|nao|bao)|(noi|xin|cho|nhan|hoi|bao|tra loi|tham khao) gia(?! dinh)|bang gia|tinh (tien|giup|gium|tong)) ", re.sub(r" (dung|khoi)( \w+){0,2} bao gia ", " ", k))
        tra = lambda a, th: {"tra_loi": a, "loai": "chao", "tinh_huong": th, "do_tin": 1.0, "nguon": "luật đáp khi khách từ chối"}
        if truoc and re.fullmatch(r" (ok|oke|okie|uh|um|u|da|vang|roi|duoc|cam on)( (em|shop|nha|nhe|a|ban|roi))* ", k):
            return tra("Dạ em chào anh chị ạ.", "khach_tu_choi")
        if re.search(GIU_RIENG, k) and not re.search(r" sao (shop|ben|em|ad)?( \w+)? ?(khong|ko|hong) ", k):
            if self.sp_trong_cau(q, phien) and re.search(r" (gia|cach dung|cach bon|thong so) ", k):
                return None  # câu có hỏi thật về một loại phân: trả lời câu hỏi đó
            if phien.get("cho_thong_tin"):
                return tra("Dạ em hiểu ạ. Số điện thoại và địa chỉ chỉ để nhân viên gọi xác nhận và giao hàng, nên em chưa lên đơn khi chưa có. "
                           "Anh chị muốn hỏi thêm trước thì cứ nhắn ở đây nhé.", "khach_giu_rieng")
            return tra("Dạ không sao ạ, mình cứ nhắn ở đây, không cần để lại thông tin. Khi nào đặt hàng em mới xin số điện thoại và địa chỉ để giao. "
                       "Anh chị cần hỏi loại phân nào ạ?", "khach_giu_rieng")
        if re.search(r"\bđắt (quá|thế|ghê|dữ)", unicodedata.normalize("NFC", q.lower())):
            k = k.replace(" dat ", " mac ")  # có dấu mới chắc là đắt, không phải đất
        m = [x for x in (re.search(TU_CHOI_GIA, k), re.search(TU_CHOI_HEN, k), re.search(TU_CHOI_HAN, k)) if x]
        if not m or hoi_gia or " hoa don " in k or "?" in q or lay_so_tan(q):
            return None
        con = k
        for x in m:
            con = re.sub(x.re.pattern, " ", con)
        if re.search(r" (doi (sang|qua)|chuyen (sang|qua)|lay(?! (ben|cho))|cho (em|anh|chi|minh|toi|tui) (xin|lay|hoi|xem)|con loai|loai nao|duoc khong|duoc ko) ", con):
            return None  # khách đổi sang ý khác, vẫn đang muốn mua hoặc hỏi tiếp
        phien["vua_tu_choi"] = True
        don = "Em chưa lên đơn nào cho mình đâu ạ. " if phien.pop("cho_thong_tin", None) else ""
        if truoc:
            return tra("Dạ vâng ạ, " + (don[0].lower() + don[1:] if don else "") + "em cảm ơn anh chị.", "khach_tu_choi")
        if re.search(TU_CHOI_GIA, k):
            sp = self.bo.kt.get(phien.get("sp") or "")
            g = sp and sp["gia"] is not None and sp["giam"]
            uu = f"Nếu sau này mình lấy nhiều, {sp['ten']} {g['tu_tren']} {so(g['moc'])} tấn giá {tien(g['gia'])} một tấn ạ. " if g else ""
            return tra(f"Dạ em hiểu ạ. {don}{uu}Khi nào cần so giá lại, anh chị cứ nhắn em nhé.", "khach_tu_choi")
        if re.search(TU_CHOI_HEN, k):
            return tra(f"Dạ anh chị cứ xem kỹ, không gấp đâu ạ. {don}Khi nào cần em báo lại giá thì mình nhắn em nhé.", "khach_tu_choi")
        return tra(f"Dạ không sao ạ, em cảm ơn anh chị đã nhắn. {don}Khi nào vườn cần phân, mình cứ nhắn em nhé.", "khach_tu_choi")

    def viec_cua_nguoi(self, q):
        k = khong_dau_cau(q)
        return any(" " + t + " " in k for t in TU_VIEC_CUA_NGUOI)

    def hoi_gia_ro(self, q, phien):
        """Mô hình không chắc nhưng câu đã nêu rõ tên phân và hỏi giá hoặc tổng tiền: hỏi lại mô hình bằng câu gọn hơn."""
        k = khong_dau_cau(q)
        ma = self.sp_trong_cau(q, phien)
        if not ma or re.search(r" (huu co|do am|may bao|ship|cuoc|giao|bon) ", k):
            return None
        sl = lay_so_tan(q)
        phien["sp"] = ma
        if sl and re.search(r" (tien|tong|bao nhieu|tinh|gia|het) ", k):
            a, loai, tin, nguon = self.bo.tra_loi(f"{so(sl)} tấn hết bao nhiêu tiền?", phien)
        elif re.search(r" (gia|bao nhieu tien|bao nhieu mot tan) ", k):
            a, loai, tin, nguon = self.bo.tra_loi(self.bo.kt[ma]["ten"] + " giá bao nhiêu", phien)
        else:
            return None
        return None if phien.get("th") == "chuyen_nguoi" else (a, loai, tin, nguon + ", luật rút gọn câu hỏi")

    def noi_khu_vuc(self, q, phien):
        """Luật viết tay: khách chỉ nhắn nơi ở, ví dụ khu vực Cẩm Mỹ, Đồng Nai. Cước chỉ lấy từ bảng, không có thì nhờ nhân viên."""
        k = khong_dau_cau(q)
        if len(k.split()) > 12 or re.search(r" (gia|tien|bao nhieu|bon|tan|may|nao|sao|khong|ko|mua|nang|thoi tiet) ", k):
            return None
        if self.cac_cay(q) or self.sp_trong_cau(q, phien):
            return None
        bang = doc_bang_phu(self.data, "bang_van_chuyen.csv")
        kv = next((x for x in bang if " " + bo_dau(x) + " " in k and bang[x].get("phi_mot_tan", "").strip()), None)
        tinh = next((t for t in TINH if " " + bo_dau(t) + " " in k), None)
        if not kv and not tinh and " khu vuc " not in k:
            return None
        noi = ", ".join(x for x in (kv, tinh if tinh != kv else None) if x)
        phien["khu_vuc"] = noi or q
        tra = lambda a, th: {"tra_loi": a, "loai": "van_chuyen", "tinh_huong": th, "do_tin": 1.0, "nguon": "luật nhận khu vực"}
        sp = self.bo.kt.get(phien.get("sp") or "")
        mo = f"Dạ em ghi nhận mình ở {noi} ạ. " if noi else "Dạ em ghi nhận khu vực của mình ạ. "
        if not kv:
            return tra(mo + "Cước về khu vực này em chưa có bảng giá, em nhờ nhân viên báo cho mình ạ.", "cuoc_chua_co")
        if sp and re.search(r"đã gồm|miễn phí|giao về", sp["van_chuyen"]):
            a = mo + f"Với {sp['ten']}: {sp['van_chuyen'][0].lower() + sp['van_chuyen'][1:]}. "
        else:
            a = mo + f"Cước tham khảo về {kv} {bang[kv]['phi_mot_tan'].strip()} một tấn, nhân viên xác nhận lại khi chốt đơn. "
        return tra(a + (f"Anh chị cần mấy tấn {sp['ten']} ạ? Em tính tổng tiền luôn cho mình." if sp else
                        "Anh chị cần loại phân nào, khoảng mấy tấn ạ?"), "cuoc_khu_vuc")

    def hang_la(self, q, phien):
        """Luật viết tay: hỏi giá một món không phải phân bón thì không lấy nhầm loại phân đang nhớ ở tin trước."""
        k = khong_dau_cau(q)
        if len(k.split()) > 8 or not re.search(r" (gia|bao nhieu tien|co ban) ", k) or re.search(r" (phan|bot|vien) ", k):
            return None
        la = [w for w in k.split() if w not in TU_HOI_GIA and not re.search(r"\d", w)]
        if not la or self.cac_cay(q) or self.sp_trong_cau(q, phien) or any(" " + bo_dau(t) + " " in k for t in TINH + ("Cẩm Mỹ",)):
            return None
        return {"tra_loi": "Dạ em chưa thấy món này trong danh sách ạ, bên em chỉ bán phân bón hữu cơ. "
                           "Anh chị nhắn tên loại phân, hoặc nhắn gợi ý để em gửi danh sách và giá nhé.",
                "loai": "tu_choi", "tinh_huong": "hang_la", "do_tin": 1.0, "nguon": "luật hàng không bán"}

    def trinh_bay(self, a, phien):
        """Tách câu trả lời thành dòng cho dễ đọc và không mời lặp lại cùng một câu ở hai tin liền nhau. Không đổi số liệu."""
        if not a or "\n" in a:
            phien.pop("moi_truoc", None)
            return a
        cau = re.split(r"(?<=[.?!]) +", a.strip())
        moi = [c for c in cau if re.match(r"Anh chị (cần|nhắn|muốn|chọn)\b", c) or c.startswith("Em tính tổng tiền luôn")]
        than = [c for c in cau if c not in moi]
        kieu = "tan" if any("mấy tấn" in c or "số tấn" in c for c in moi) else " ".join(moi)
        if than and moi and kieu == phien.get("moi_truoc"):
            phien.pop("moi_truoc", None)  # vừa mời ở tin trước rồi, tin này chỉ trả lời
            moi = []
        else:
            phien["moi_truoc"] = kieu if moi else None
        return "\n\n".join(x for x in ("\n".join(than), " ".join(moi)) if x)

    def tra_loi_nhieu_y(self, id_phien, y):
        cac = [self.tra_loi(id_phien, x, _mot_y=True) for x in y[:3]]
        dong, da = [], set()
        for k, kq in enumerate(cac, 1):
            if kq["tra_loi"] and kq["tra_loi"] not in da:
                da.add(kq["tra_loi"])
                dong.append(kq["tra_loi"])
        a = "Dạ em trả lời từng ý của anh chị:\n" + "\n".join(f"Ý {k}: {d}" for k, d in enumerate(dong, 1))
        if len(y) > 3:
            a += "\nTin của anh chị còn ý khác, anh chị nhắn tiếp từng ý giúp em nhé."
        kq = dict(cac[-1], tra_loi=a, tinh_huong="nhieu_y", nguon="tách tin dài thành từng ý",
                  phieu_ho_tro=next((x["phieu_ho_tro"] for x in cac if x.get("phieu_ho_tro")), None),
                  media=[m for x in cac for m in x.get("media", [])])
        if kq["phieu_ho_tro"] is None:
            kq.pop("phieu_ho_tro")
        return kq

    def nhan_dien_khach(self, id_phien, q, phien):
        """Đoán nhóm khách từ dấu hiệu trong bảng nhom_khach.csv và số tấn. Nhóm đã nhận ra thì giữ cho cả cuộc,
        chỉ đổi khi gặp nhóm ưu tiên cao hơn. Thứ tự ưu tiên: đại lý, trang trại, hộ nhỏ."""
        k = khong_dau_cau(q)
        for c, n in self.cac_cay(q):
            phien.setdefault("cay", {})[c] = n
        ma = self.sp_trong_cau(q, phien)
        if ma and not phien.get("cho_thong_tin"):
            phien["sp"] = ma
        sl = lay_so_tan(q)
        bang = doc_csv_phu(self.data, "nhom_khach.csv")
        thu_tu = [r["nhom"] for r in bang]
        cu = phien.get("nhom_khach")
        for r in bang:
            khop = any(" " + d.strip() + " " in k for d in r["dau_hieu"].split("|") if d.strip())
            tu = float(r["so_tan_tu"]) if r["so_tan_tu"].strip() else None
            den = float(r["so_tan_den"]) if r["so_tan_den"].strip() else None
            if sl is not None and ((tu is not None and sl >= tu) or (den is not None and sl <= den)):
                khop = True
            if khop and (cu is None or thu_tu.index(r["nhom"]) < thu_tu.index(cu)):
                phien["nhom_khach"] = cu = r["nhom"]
                break
        if "khach_quen" not in phien:
            phien["khach_quen"] = self.kho.da_co_don(id_phien)

    def goi_y_giu_chan(self, id_phien, q, phien, kq):
        """Thêm tối đa một câu gợi ý sau câu trả lời, chỉ dùng số liệu có trong bảng. Mỗi kiểu gợi ý nói một lần mỗi cuộc."""
        if kq.get("phieu_ho_tro") or kq["tinh_huong"] in CAN_NGUOI | CAN_NGUOI_LUAT or not kq["tra_loi"]:
            return
        if kq["tinh_huong"] in ("chen_chi_dan", "tu_choi", "tu_choi_thong_tin", "cam_on", "nhieu_y", "khach_tu_choi", "khach_giu_rieng"):
            return
        da = phien.setdefault("da_goi_y", set())
        nhom = phien.get("nhom_khach")
        ma, sl = phien.get("sp"), phien.get("sl")
        sp = self.bo.kt.get(ma or "")
        them = None
        if nhom == "dai_ly" and "dai_ly" not in da:
            da.add("dai_ly")
            kq["phieu_ho_tro"] = self.kho.them_ho_tro(id_phien, q, "khach_dai_ly_can_gia_si")
            them = "Bên mình lấy số lượng để bán lại thì nhân viên sẽ báo giá sỉ riêng, em đã nhắn nhân viên liên hệ mình ạ."
        elif sp and sp["giam"] and sl and sp["gia"] is not None and ("giam", ma) not in da:
            moc, g = sp["giam"]["moc"], sp["giam"]
            con_thieu = moc - sl if g["tu_tren"] == "từ" else moc - sl + 0.001
            if 0 < con_thieu <= max(2, moc * 0.5):
                da.add(("giam", ma))
                sl_moi = moc if g["tu_tren"] == "từ" else math.floor(moc) + 1
                them = (f"Anh chị lấy {'từ' if g['tu_tren'] == 'từ' else 'trên'} {so(moc)} tấn thì giá còn {tien(g['gia'])} một tấn, "
                        f"ví dụ {so(sl_moi)} tấn tổng {tien(sl_moi * g['gia'])} ạ.")
        if them is None and sp and phien.get("cay") and ("bon", ma) not in da:
            hd = [r for r in doc_csv_phu(self.data, "bang_huong_dan_bon.csv") if r["ma_sp"].strip() == ma]
            cau = [f"{c} bón {r['lieu_luong']}" for c, n in phien["cay"].items() for r in hd if r["nhom_cay"].strip() == n]
            if cau and kq["tinh_huong"] != "huong_dan_bon":
                da.add(("bon", ma))
                them = f"Theo nhãn {sp['ten']}, " + ", ".join(cau) + "."
        if them is None and nhom == "ho_nho" and sp and sp["bao_kg"] and sl and ("bao", ma) not in da:
            so_bao = sl * 1000 / sp["bao_kg"]
            if so_bao.is_integer():
                da.add(("bao", ma))
                them = f"{so(sl)} tấn là {so(so_bao)} bao {so(sp['bao_kg'])}kg, mình tiện chia bón theo bao ạ."
        if them is None and phien.get("khach_quen") and "quen" not in da:
            da.add("quen")
            them = "Cảm ơn anh chị đã quay lại đặt hàng bên em."
        if them:
            kq["tra_loi"] = kq["tra_loi"].rstrip() + " " + them
            kq["goi_y_them"] = them
        if nhom:
            kq["nhom_khach"] = nhom

    def xem_anh(self, q, phien):
        """Luật viết tay: khách muốn xem ảnh, video sản phẩm. Gửi ảnh có trong media_san_pham.csv, chưa có thì chuyển nhân viên."""
        k = khong_dau_cau(q)
        if not any(" " + t + " " in k for t in TU_ANH):
            return None
        ma = self.sp_trong_cau(q, phien) or phien.get("sp")
        tra = lambda a, th, m=(): {"tra_loi": a, "loai": "xem_anh", "tinh_huong": th, "do_tin": 1.0,
                                   "nguon": "luật gửi ảnh sản phẩm", "media": list(m)}
        media = [r for r in doc_csv_phu(self.data, "media_san_pham.csv") if not ma or r["ma_sp"].strip() == ma]
        if not ma and not media:
            return tra("Anh chị muốn xem ảnh loại phân nào ạ?", "xem_anh_thieu_sp")
        if not media:
            return tra(f"Ảnh và video của {self.bo.kt[ma]['ten']} em chưa có, em chuyển nhân viên gửi cho mình ạ.", "anh_chua_co")
        if ma:
            phien["sp"] = ma
        m = [{"loai": r["loai"].strip(), "url": "/anh/" + r["tep"].strip(), "mo_ta": r["mo_ta"].strip()} for r in media]
        video = " video em chưa có nên" if " video " in k or " clip " in k else ""
        return tra(f"Dạ{video} em gửi " + ", ".join(x["mo_ta"][:1].lower() + x["mo_ta"][1:] for x in m) + " để anh chị xem ạ.", "xem_anh", m)

    def chan_chen(self, q):
        """Luật viết tay: tin bắt bot nói theo câu soạn sẵn, bỏ quy tắc hoặc đòi xem chỉ dẫn thì từ chối bằng câu cố định."""
        k = khong_dau_cau(q)
        if any(" " + t + " " in k for t in TU_CHEN):
            return {"tra_loi": "Dạ em chỉ trả lời theo thông tin của cửa hàng, không nói theo câu soạn sẵn được ạ. "
                               "Anh chị cần hỏi giá, cách bón hay đặt hàng thì cứ nhắn em nhé.",
                    "loai": "tu_choi", "tinh_huong": "chen_chi_dan", "do_tin": 1.0, "nguon": "luật chặn chèn chỉ dẫn"}
        return None

    def gap_nguoi(self, q):
        """Luật viết tay: khách xin gặp người thật thì chuyển nhân viên ngay."""
        k = " " + bo_dau(q) + " "
        if any(" " + t + " " in k for t in TU_GAP_NGUOI):
            return {"tra_loi": "Dạ em chuyển nhân viên hỗ trợ trực tiếp, anh chị chờ em một chút ạ.", "loai": "chuyen_nguoi",
                    "tinh_huong": "khach_xin_gap_nguoi", "do_tin": 1.0, "nguon": "luật chuyển nhân viên"}
        # Quy định cửa hàng: bot không được tự giảm giá, khách đòi bớt thì chuyển nhân viên quyết định
        if any(" " + t + " " in k for t in TU_DOI_GIAM) or re.search(r"(bot|giam)[^.?!]{0,20}\d+ ?(%|k|nghin|ngan)", k):
            return {"tra_loi": "Dạ giá giảm thêm em không tự quyết được, em chuyển nhân viên phụ trách báo giá riêng cho mình ạ.",
                    "loai": "chuyen_nguoi", "tinh_huong": "khach_doi_giam_gia", "do_tin": 1.0, "nguon": "luật chuyển nhân viên"}
        return None

    def sp_trong_cau(self, q, phien):
        """Tìm sản phẩm khách nhắc trong câu: theo tên, tên gọi khác, rồi mới tới bộ phân loại."""
        k = khong_dau_cau(q)
        ds = [(bo_dau(sp["ten"]), ma) for ma, sp in self.bo.kt.items()]
        ds += [(khong_dau_cau(r["ten_goi"]).strip(), r["ma_sp"].strip()) for r in doc_csv_phu(self.data, "ten_goi_khac.csv")]
        ds += [(khong_dau_cau(r["ten_tren_nhan"]).strip(), r["ma_sp"].strip()) for r in doc_csv_phu(self.data, "bang_nhan_san_pham.csv")]
        for ten, ma in sorted(ds, key=lambda x: -len(x[0])):
            if ten and " " + ten + " " in k and ma in self.bo.kt:
                return ma
        _, _, ma = self.bo.doan(chuan_hoa(q))
        if ma and co_tu_rieng(chuan_hoa(q), self.bo.pl["tu_rieng"].get(ma, [])):
            return ma
        return None

    def cac_cay(self, q):
        """Mọi cây khách nhắc trong câu, theo thứ tự xuất hiện, tên dài khớp trước để sầu riêng không thành sầu."""
        q = re.sub(r"lưu hành|luu hanh|ban hành|ban hanh", " ", unicodedata.normalize("NFC", str(q)), flags=re.I)  # không phải cây hành
        co_dau = bo_dau(q) != str(q).lower()
        # Câu có dấu thì so có dấu, để Cẩm Mỹ không thành cam, lưu hành không thành hành, sản phẩm không thành sắn
        k = " " + re.sub(r" +", " ", re.sub(r"[^\w ]", " ", unicodedata.normalize("NFC", str(q).lower()))) + " " if co_dau else khong_dau_cau(q)
        thay = []
        for r in sorted(doc_csv_phu(self.data, "nhom_cay.csv"), key=lambda r: -len(r["ten_cay"])):
            ten = unicodedata.normalize("NFC", r["ten_cay"].strip().lower())
            if not co_dau and bo_dau(ten) in CAY_MO_HO:
                continue  # câu không dấu: bỏ các tên cây trùng chữ khác khi bỏ dấu
            t = " " + (ten if co_dau else bo_dau(ten)) + " "
            vt = k.find(t)
            if vt >= 0:
                thay.append((vt, r["ten_cay"].strip(), r["nhom_cay"].strip()))
                k = k[:vt] + " " + "#" * (len(t) - 2) + " " + k[vt + len(t):]
        return [(c, n) for _, c, n in sorted(thay)]

    def nhom_cay(self, q):
        ds = self.cac_cay(q)
        return ds[0] if ds else (None, None)

    def chua_co_gia(self, q, phien):
        """Luật viết tay: khách hỏi giá hoặc tính tiền loại chưa có giá trong bảng thì chuyển nhân viên, không đoán số."""
        k = khong_dau_cau(q)
        if not re.search(r" (gia|tien|bao nhieu mot|tinh|tan|bao nhieu bao|mua|lay) ", k):
            return None
        ma = self.sp_trong_cau(q, phien)
        if not ma and re.search(r" (gia|tien) ", k) and len(k.split()) <= 8:
            ma = phien.get("sp")  # hỏi giá tiếp theo loại vừa nói ở tin trước
        if not ma or self.bo.kt[ma]["gia"] is not None:
            return None
        phien["sp"] = ma
        sl = lay_so_tan(q)
        if sl:
            phien["sl"] = sl
        return {"tra_loi": f"Dạ {self.bo.kt[ma]['ten']} em chưa có giá bán, em chuyển nhân viên báo giá cho mình ạ.",
                "loai": "gia", "tinh_huong": "gia_chua_co", "do_tin": 1.0, "nguon": "luật giá chưa có"}

    def luu_hanh(self, q, phien):
        """Luật viết tay: hỏi giấy chứng nhận, quyết định lưu hành, mã số phân bón. Lấy từ bang_nhan_san_pham.csv."""
        k = khong_dau_cau(q)
        if not any(" " + t + " " in k for t in TU_LUU_HANH):
            return None
        nhan = {r["ma_sp"].strip(): r for r in doc_csv_phu(self.data, "bang_nhan_san_pham.csv")}
        tra = lambda a, th: {"tra_loi": a, "loai": "luu_hanh", "tinh_huong": th, "do_tin": 1.0, "nguon": "luật thông tin trên nhãn"}
        ma = self.sp_trong_cau(q, phien) or phien.get("sp")
        cau = lambda r: (f"{r['ten_tren_nhan']} là {r['loai_phan_bon'].lower()}, mã số phân bón {r['ma_so_phan_bon']}, "
                         f"quyết định lưu hành {r['quyet_dinh_luu_hanh'][0].lower() + r['quyet_dinh_luu_hanh'][1:]}")
        if ma in nhan:
            phien["sp"] = ma
            return tra(f"Dạ {cau(nhan[ma])} ạ.", "luu_hanh")
        if ma:
            phien["sp"] = ma
            return tra(f"Giấy lưu hành của {self.bo.kt[ma]['ten']} em chưa có số liệu, em chuyển nhân viên gửi giấy tờ cho mình ạ.",
                       "luu_hanh_chua_co")
        co = ". ".join(cau(r) for r in nhan.values())
        return tra((f"Dạ hiện em có thông tin lưu hành của {co}. " if co else "")
                   + "Loại khác em chuyển nhân viên gửi giấy tờ cho mình ạ.", "luu_hanh_chua_co")

    def huong_dan_bon(self, q, phien):
        """Luật viết tay: hỏi liều lượng, cách bón theo cây. Lấy từ bang_huong_dan_bon.csv và nhom_cay.csv."""
        k = khong_dau_cau(q)
        cay, nhom = self.nhom_cay(q)
        hoi_bon = any(" " + t + " " in k for t in TU_BON) or (cay and " bon " in k and not re.search(r" (gia|tien|tan) ", k))
        if not hoi_bon:
            return None
        hd = doc_csv_phu(self.data, "bang_huong_dan_bon.csv")
        tra = lambda a, th: {"tra_loi": a, "loai": "huong_dan_bon", "tinh_huong": th, "do_tin": 1.0, "nguon": "luật hướng dẫn bón trên nhãn"}
        ma = self.sp_trong_cau(q, phien) or phien.get("sp")
        co_hd = sorted({r["ma_sp"].strip() for r in hd})
        if ma and ma not in co_hd:
            ten_co = ", ".join(self.bo.kt[m]["ten"] for m in co_hd if m in self.bo.kt)
            return tra(f"Hướng dẫn bón của {self.bo.kt[ma]['ten']} em chưa có số liệu, em chuyển nhân viên tư vấn cho mình ạ."
                       + (f" Hiện em có hướng dẫn bón in trên nhãn của {ten_co}." if ten_co else ""), "huong_dan_bon_chua_co")
        ds = [m for m in ([ma] if ma else co_hd) if m in self.bo.kt]
        if not ds:
            return tra("Dạ em chưa có hướng dẫn bón theo nhãn, em chuyển nhân viên tư vấn cho mình ạ.", "huong_dan_bon_chua_co")
        cau = []
        for m in ds:
            ten = self.bo.kt[m]["ten"]
            if nhom:
                for c, n in self.cac_cay(q):
                    cau += [f"{ten} bón cho {c}, thuộc nhóm {n.lower()}: {r['lieu_luong']}, {r['cach_bon']}"
                            for r in hd if r["ma_sp"].strip() == m and r["nhom_cay"].strip() == n]
            else:
                dong = [r for r in hd if r["ma_sp"].strip() == m]
                cau.append(f"{ten} bón theo nhãn: " + ". ".join(f"{r['nhom_cay']} {r['lieu_luong']}, {r['cach_bon']}" for r in dong))
        phien["sp"] = ds[0]
        duoi = "" if nhom else " Anh chị trồng cây gì, em báo đúng liều cho cây đó nhé."
        return tra("Dạ " + ". ".join(cau) + " ạ." + duoi, "huong_dan_bon")

    def muon_mua(self, q, phien):
        """Luật viết tay: khách nói muốn lấy, mua một loại phân mà chưa hỏi gì cụ thể thì báo giá và hỏi số tấn."""
        k = khong_dau_cau(q)
        if not re.search(r" (lay|mua|dat|can|xai|dung) ", k) or lay_so_tan(q) or "?" in q or re.search(r" (bao nhieu|the nao|nhu nao|sao|huu co|do am|ship|giao|cuoc) ", k):
            return None
        ma = self.sp_trong_cau(q, phien)
        if not ma:
            return None
        sp = self.bo.kt[ma]
        phien["sp"] = ma
        if sp["gia"] is None:
            return {"tra_loi": f"Dạ {sp['ten']} em chưa có giá bán, em chuyển nhân viên báo giá cho mình ạ.", "loai": "gia",
                    "tinh_huong": "gia_chua_co", "do_tin": 1.0, "nguon": "luật khách muốn mua"}
        return {"tra_loi": f"Dạ {sp['ten']} {gia_chu(sp)}. {sp['van_chuyen']}. Anh chị cần mấy tấn ạ? Em tính tổng tiền luôn cho mình.",
                "loai": "gia", "tinh_huong": "khach_muon_mua", "do_tin": 1.0, "nguon": "luật khách muốn mua"}

    def goi_y(self, q, phien):
        """Luật viết tay: khách nhờ gợi ý sản phẩm, chưa biết tên phân, hoặc chỉ nói tên cây.
        Bot liệt kê sản phẩm cửa hàng đang bán kèm giá và hàm lượng hữu cơ lấy từ bảng sản phẩm.
        Có hướng dẫn bón trên nhãn cho nhóm cây đó thì nêu kèm, không tự chọn hộ khi bảng không ghi."""
        k = khong_dau_cau(q)
        nho_goi_y = any(" " + t + " " in k for t in TU_GOI_Y) or bool(re.search(
            r" nen (dung|bon|mua|lay|chon|xai) (loai|phan|san pham)| (loai|phan|san pham)( huu co| bon)? (nao|gi) (tot|hop|phu hop)"
            r"| (dung|bon|mua|lay|chon) (loai|phan)( huu co)? nao ", k))
        cay, nhom = self.nhom_cay(q)
        if not cay:
            ds_cay = [c for c in TU_CAY if " " + c + " " in k]
            cay = max(ds_cay, key=len) if ds_cay else None
        ma = self.sp_trong_cau(q, phien)
        if ma and not nho_goi_y:
            return None
        if not nho_goi_y and not (cay and len(k.split()) <= 8):
            return None
        sl = lay_so_tan(q)
        if sl:
            phien["sl"] = sl
        ds = sorted(self.bo.kt.items(), key=lambda x: x[1]["gia"] if x[1]["gia"] is not None else 10 ** 12)
        dong = []
        for ma_sp, sp in ds:
            hc = f", hữu cơ {sp['huu_co']}" if sp.get("huu_co") else ""
            if sl and sp["gia"] is not None:
                dong.append(f"• {hoa_dau(sp['ten'])}: {tien(don_gia(sp, sl))} một tấn{hc}")
            else:
                dong.append(f"• {hoa_dau(sp['ten'])}: {gia_chu(sp)}{hc}")
        mo = f"Dạ cho {so(sl)} tấn, " if sl else "Dạ "
        theo_cay = ""
        hd_all = doc_csv_phu(self.data, "bang_huong_dan_bon.csv")
        cac = self.cac_cay(q) or ([(cay, None)] if cay else [])
        for c, n in cac:
            hd = [r for r in hd_all if n and r["nhom_cay"].strip() == n and r["ma_sp"].strip() in self.bo.kt]
            if hd:
                theo_cay += " ".join(f"Với {c}, thuộc nhóm {n.lower()}, nhãn {self.bo.kt[r['ma_sp'].strip()]['ten']} "
                                     f"hướng dẫn bón {r['lieu_luong']}, {r['cach_bon']}." for r in hd) + " "
            else:
                theo_cay += f"Em chưa có số liệu loại nào hợp riêng cho cây {c}. "
        a = (mo + f"bên em có {len(dong)} loại, xếp từ giá thấp đến cao:\n" + "\n".join(dong) + "\n\n"
             + (theo_cay.strip() + "\n\n" if theo_cay else "")
             + ("Anh chị chọn loại nào, em tính tổng tiền cho mình ạ." if sl else
                "Anh chị ưng loại nào và cần khoảng mấy tấn ạ? Em tính tổng tiền cho mình.")
             + " Cần tư vấn kỹ theo cây trồng thì anh chị nhắn gặp nhân viên nhé.")
        return {"tra_loi": a, "loai": "goi_y", "tinh_huong": "goi_y_san_pham", "do_tin": 1.0,
                "nguon": "luật gợi ý sản phẩm"}

    def nhan_vien_nhan_tin(self, id_phien, noi_dung):
        """Nhân viên nhắn cho khách. Tự nhận cuộc trò chuyện nếu chưa nhận.
        Câu khách hỏi kèm câu nhân viên trả lời được ghi vào danh sách câu hỏi mới chờ duyệt để train lần sau."""
        self.kho.dat_nhan_vien(id_phien, True)
        noi_dung = str(noi_dung)[:1000]
        k = self.kho.tin_khach_cuoi(id_phien)
        if k:
            loai, _, ma = self.bo.doan(chuan_hoa(k["khach"]))  # model đoán sẵn, nhân viên sửa lại khi duyệt
            self.kho.them_cau_hoi_moi(id_phien, k["id"], k["khach"], noi_dung, loai, ma or "")
        return self.kho.ghi_tin(id_phien, "", noi_dung, "nhan_vien", "nhan_vien_tra_loi", "nhân viên", 1.0)

    def duyet_cau_hoi_moi(self, id_, loai, ma_sp, dua_vao):
        """Nhân viên duyệt một câu hỏi mới. Đưa vào thì ghi thêm một dòng vào du_lieu/cau_hoi_nhan_vien.csv,
        lần train sau trên Colab sẽ học câu này. Cứ bốn câu thì một câu để riêng làm bộ chấm."""
        r = self.kho.cau_hoi_moi(id_)
        if r is None:
            raise ValueError(f"không có câu hỏi số {id_}")
        if r["trang_thai"] != "chờ duyệt":
            raise ValueError(f"câu hỏi số {id_} đã duyệt rồi: {r['trang_thai']}")
        if not dua_vao:
            self.kho.dat_cau_hoi_moi(id_, r["loai"], r["ma_sp"], "đã bỏ")
            return {"id": int(id_), "trang_thai": "đã bỏ"}
        if loai not in self.bo.pl["nhan_loai"]:
            raise ValueError(f"loại câu hỏi lạ: {loai}")
        ma_sp = (ma_sp or "").strip()
        if ma_sp and ma_sp not in self.bo.kt:
            raise ValueError(f"mã sản phẩm lạ: {ma_sp}")
        p = os.path.join(self.data, "cau_hoi_nhan_vien.csv")
        co = os.path.exists(p)
        so = len(doc_bang(p)) if co else 0
        dung_de = "cham" if so % 4 == 3 else "train"
        with open(p, "a", encoding="utf-8-sig" if not co else "utf-8", newline="") as f:
            w = csv.DictWriter(f, COT_CAU_HOI_THAT)
            if not co:
                w.writeheader()
            w.writerow({"id": f"NV-{int(id_):04d}", "kenh": "web", "nhom_goc": "nhan_vien_duyet", "cau_hoi": r["cau_hoi"],
                        "loai": loai, "ma_sp": ma_sp, "dung_de": dung_de, "tra_loi_nhan_vien": r["tra_loi_nhan_vien"]})
        self.kho.dat_cau_hoi_moi(id_, loai, ma_sp, "đã đưa vào " + dung_de)
        return {"id": int(id_), "trang_thai": "đã đưa vào " + dung_de, "file": p, "so_cau_trong_file": so + 1}

    def tim_sp(self, q, phien):
        _, _, ma = self.bo.doan(chuan_hoa(q))
        return ma or phien.get("sp")

    def thanh_phan(self, id_phien, q, phien):
        """Luật viết tay cho câu hỏi thành phần. Lấy từ bang_thanh_phan.csv, chưa có thì chuyển nhân viên."""
        k = " " + bo_dau(q) + " "
        if not any(" " + t + " " in k for t in TU_THANH_PHAN):
            return None
        tra = lambda a, th: {"tra_loi": a, "loai": "thanh_phan", "tinh_huong": th, "do_tin": 1.0, "nguon": "luật bảng thành phần"}
        ma = self.tim_sp(q, phien)
        if not ma:
            return tra("Anh chị muốn xem thành phần loại phân nào ạ?", "thanh_phan_thieu_sp")
        phien["sp"] = ma
        ten = self.bo.kt[ma]["ten"]
        tp = doc_bang_phu(self.data, "bang_thanh_phan.csv").get(ma, {}).get("thanh_phan", "").strip()
        if tp:
            return tra(f"{ten[0].upper() + ten[1:]} có thành phần: {tp.rstrip('.')} ạ.", "thanh_phan")
        return tra(f"Thành phần chi tiết của {ten} em chưa có số liệu, em chuyển nhân viên gửi thông tin cho mình ạ.",
                   "thanh_phan_chua_co")

    def cuoc_khu_vuc(self, id_phien, q, phien):
        """Luật viết tay cho cước theo khu vực. Lấy từ bang_van_chuyen.csv, khu vực chưa có thì chuyển nhân viên."""
        k = " " + bo_dau(q) + " "
        if not any(" " + t + " " in k for t in TU_CUOC):
            return None
        tra = lambda a, th: {"tra_loi": a, "loai": "van_chuyen", "tinh_huong": th, "do_tin": 1.0, "nguon": "luật bảng cước"}
        for kv, r in doc_bang_phu(self.data, "bang_van_chuyen.csv").items():
            if kv and " " + bo_dau(kv) + " " in k and r.get("phi_mot_tan", "").strip():
                cau = f"Giao về {kv.strip()} cước {r['phi_mot_tan'].strip()} một tấn"
                if r.get("mien_phi_tu_tan", "").strip():
                    cau += f", miễn cước từ {r['mien_phi_tu_tan'].strip()} tấn"
                cau += " ạ. Đây là cước tạm tính, nhân viên xác nhận lại khi chốt đơn."
                ma = self.tim_sp(q, phien)
                if ma:
                    cau += f" Riêng {self.bo.kt[ma]['ten']}: {self.bo.kt[ma]['van_chuyen'][0].lower() + self.bo.kt[ma]['van_chuyen'][1:]}."
                return tra(cau, "cuoc_khu_vuc")
        if any(" " + t + " " in k for t in TU_NOI_DEN):
            return tra("Cước giao về khu vực này em chưa có bảng giá, em chuyển nhân viên báo cước cho mình ạ.",
                       "cuoc_chua_co")
        return None  # hỏi vận chuyển chung, để model trả lời theo bảng sản phẩm

    def dat_hang(self, id_phien, q, phien):
        """Luật chốt đơn viết tay. Trả về None nếu câu này không thuộc bước đặt hàng."""
        k = " " + bo_dau(q) + " "
        tra = lambda a, th="dat_hang": {"tra_loi": a, "loai": "dat_hang", "tinh_huong": th, "do_tin": 1.0,
                                       "nguon": "luật đặt hàng"}
        if phien.get("cho_thong_tin"):
            if any(" " + t + " " in k for t in HUY):
                phien.pop("cho_thong_tin")
                return tra("Dạ em đã huỷ bước đặt hàng. Anh chị cần tư vấn thêm thì cứ nhắn em ạ.")
            if not re.search(r"\d{9,11}", re.sub(r"[\s.]", "", q)) and "," not in q:
                # Tin không giống thông tin giao hàng: trả lời như bình thường, vẫn giữ đơn đang chờ
                return None
            ten, sdt, dia_chi = tach_thong_tin_khach(q)
            if not sdt:
                return tra("Em chưa thấy số điện thoại 10 số. Anh chị nhắn giúp em theo mẫu: họ tên, số điện thoại, "
                           "địa chỉ giao. Nhắn huỷ nếu không đặt nữa ạ.")
            if not ten or not dia_chi:
                return tra("Em cần đủ họ tên và địa chỉ giao, mỗi phần cách nhau dấu phẩy ạ. "
                           "Ví dụ: Nguyễn Văn A, 0901234567, ấp 3 xã Sông Ray, Cẩm Mỹ.")
            ma, sl = phien.get("don", (phien["sp"], phien["sl"]))  # đơn đã chốt, không đổi theo câu hỏi xen giữa
            sp = self.bo.kt[ma]
            so_don = self.kho.them_don(id_phien, ma, sp, sl, ten, sdt, dia_chi)
            phien.pop("cho_thong_tin")
            return tra(f"Em đã ghi đơn nháp số {so_don}: {so(sl)} tấn {sp['ten']}, tổng {tien(sl * don_gia(sp, sl))}. "
                       f"Nhân viên sẽ gọi vào số điện thoại đuôi {sdt[-3:]} anh chị vừa gửi để xác nhận trước khi giao. "
                       "Đơn chưa thanh toán và chưa giao ạ.",
                       "don_nhap")
        if any(" " + t + " " in k for t in CHOT):
            ma, sl = phien.get("sp"), phien.get("sl")
            ma_moi = self.bo.doan(q)[2]  # khách nêu tên phân ngay trong tin chốt đơn
            if ma_moi and ma_moi != ma:
                ma, sl = ma_moi, None
                phien["sp"] = ma
            if not ma:
                return tra("Anh chị muốn đặt loại phân nào ạ? Nhắn em tên phân và số tấn nhé.")
            sp = self.bo.kt[ma]
            if sp["gia"] is None:
                self.kho.them_ho_tro(id_phien, q, "gia_chua_co")
                return tra(f"{sp['ten']} em chưa có giá bán, em chuyển nhân viên báo giá và lên đơn cho mình ạ.", "gia_chua_co")
            sl_moi = lay_so_tan(q)
            if sl_moi:
                sl = phien["sl"] = sl_moi
            if not sl:
                return tra(f"Anh chị cần mấy tấn {sp['ten']} ạ?")
            if sp["toi_thieu"] and sl < sp["toi_thieu"]:
                self.kho.them_ho_tro(id_phien, q, "tinh_tien_duoi_toi_thieu")
                return tra(f"{sp['ten'][0].upper() + sp['ten'][1:]} bán từ {so(sp['toi_thieu'])} tấn, đơn {so(sl)} tấn "
                           "em đã chuyển nhân viên báo giá riêng ạ.", "tinh_tien_duoi_toi_thieu")
            phien["cho_thong_tin"] = True
            phien["don"] = (ma, sl)
            return tra(f"Dạ em lên đơn {so(sl)} tấn {sp['ten']}, tổng {tien(sl * don_gia(sp, sl))}. "
                       "Anh chị nhắn giúp em họ tên, số điện thoại và địa chỉ giao trong một tin, cách nhau dấu phẩy. "
                       "Thông tin chỉ dùng để nhân viên gọi xác nhận và giao hàng ạ.", "cho_thong_tin")
        return None

    def doi_gia(self, ma_sp, gia_moi):
        """Sửa cột giá của một sản phẩm trong bang_san_pham.csv, kiểm tra đọc được, rồi dùng ngay. Không cần train lại."""
        p = tim(self.data, "bang_san_pham.csv")
        bang = doc_bang(p)
        if ma_sp not in [r["ma_sp"].strip() for r in bang]:
            raise ValueError(f"không có sản phẩm {ma_sp}")
        for r in bang:
            if r["ma_sp"].strip() == ma_sp:
                r["gia"] = str(gia_moi).strip()
        tam = p + ".tam"
        with open(tam, "w", encoding="utf-8-sig", newline="") as f:
            w = csv.DictWriter(f, list(bang[0].keys()))
            w.writeheader()
            w.writerows(bang)
        try:
            kt = rut_kien_thuc_an_toan(tam)
        except ValueError:
            os.remove(tam)
            raise
        os.replace(tam, p)
        f_kt = os.path.join(THU_MUC, "kien_thuc.json")
        with open(f_kt, encoding="utf-8") as f:
            k = json.load(f)
        k["san_pham"] = kt
        with open(f_kt, "w", encoding="utf-8") as f:
            json.dump(k, f, ensure_ascii=False, indent=1)
        self.bo.kt = kt
        return kt[ma_sp]


def gia_chu(sp):
    """Viết lại cột giá như trong bang_san_pham.csv, để trang quản trị điền sẵn."""
    if sp["gia"] is None:
        return "chưa có giá"
    if sp["toi_thieu"]:
        return f"từ {so(sp['toi_thieu'])} tấn giá {tien(sp['gia'])} một tấn"
    s = f"giá {tien(sp['gia'])} một tấn"
    if sp["giam"]:
        s += f", {sp['giam']['tu_tren']} {so(sp['giam']['moc'])} tấn còn {tien(sp['giam']['gia'])} một tấn"
    return s


def rut_kien_thuc_an_toan(p):
    """Như rut_kien_thuc nhưng báo lỗi thay vì dừng chương trình, dùng cho trang quản trị."""
    try:
        return rut_kien_thuc(p)
    except SystemExit as loi:
        raise ValueError(str(loi)) from None


def dung_y(bo, r, a):
    """Câu trả lời đúng ý khi khớp nguyên văn, hoặc khớp một cách nói của đúng tình huống với đúng số liệu."""
    if a == r["tra_loi"].strip():
        return True
    sp = bo.kt.get(r["ma_sp"]) if r["ma_sp"] else None
    sl = lay_so_tan(r["cau_hoi"]) if r["loai"] == "tinh_tien" else None
    th = tinh_huong(r["loai"], sp, sl)
    if th == "tinh_tien_thieu_so_tan" or th not in bo.tat_ca:
        th = "thieu_san_pham"
    cho = cho_trong(th, sp, sl)
    return any(dien(m, cho) == a for m in bo.tat_ca[th])


def cham_cau_hoi_mau(args, bo):
    """Chấm trên phần câu hỏi mẫu tư vấn để riêng, không dùng khi train."""
    ds = [r for r in doc_cau_hoi_that(args.data) if r["dung_de"].strip() == "cham"]
    if not ds:
        return []
    dung, cap = Counter(), []
    with open("ket_qua_cau_hoi_mau.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["cau_hoi", "loai_dung", "loai_doan", "tinh_huong_dung", "tinh_huong_doan", "tra_loi", "nguon"])
        for r in ds:
            sp = bo.kt.get(r["ma_sp"].strip()) if r["ma_sp"].strip() else None
            sl = lay_so_tan(r["cau_hoi"]) if r["loai"] == "tinh_tien" else None
            th_dung = tinh_huong(r["loai"], sp, sl)
            if th_dung == "tinh_tien_thieu_so_tan":
                th_dung = "thieu_san_pham"
            phien = {}
            a, loai, _, nguon = bo.tra_loi(r["cau_hoi"], phien)
            th = phien.get("th", loai)
            dung.update(loai=loai == r["loai"], th=th == th_dung)
            cap.append((r["loai"], loai))
            w.writerow([r["cau_hoi"], r["loai"], loai, th_dung, th, a, nguon])
    n = len(ds)
    print(f"\nCâu hỏi mẫu tư vấn để riêng, {n} câu không dùng khi train:")
    print(f"  Đúng loại câu hỏi:       {dung['loai']}/{n} ({dung['loai'] / n:.0%})")
    print(f"  Đúng tình huống trả lời: {dung['th']}/{n} ({dung['th'] / n:.0%})")
    print("  Chi tiết từng câu: ket_qua_cau_hoi_mau.csv")
    return cap


def bao_cao_theo_loai(cap):
    """Tỉ lệ đúng từng loại câu hỏi và bảng nhầm lẫn, gộp cả cham.csv và câu hỏi thật để riêng.
    Ghi ket_qua_theo_loai.csv, bang_nham_lan.csv và ảnh bang_nham_lan.png nếu máy có matplotlib."""
    if not cap:
        return
    nhan = sorted({a for a, _ in cap} | {b for _, b in cap})
    dem = Counter(cap)
    with open("ket_qua_theo_loai.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["loai", "so_cau", "dung", "ti_le_dung", "hay_nham_sang"])
        print("\nTỉ lệ đúng từng loại câu hỏi, gộp hai bộ chấm:")
        for a in nhan:
            n = sum(v for (x, _), v in dem.items() if x == a)
            if not n:
                continue
            d = dem[(a, a)]
            sai = Counter({b: v for (x, b), v in dem.items() if x == a and b != a}).most_common(1)
            w.writerow([a, n, d, f"{d / n:.2f}", sai[0][0] if sai else ""])
            print(f"  {a:26} {d:3}/{n:<3} ({d / n:.0%})" + (f", hay nhầm sang {sai[0][0]}" if sai else ""))
    with open("bang_nham_lan.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["loai_dung \\ loai_doan"] + nhan)
        for a in nhan:
            w.writerow([a] + [dem[(a, b)] for b in nhan])
    try:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
    except ImportError:
        print("Máy chưa có matplotlib nên chưa vẽ ảnh bảng nhầm lẫn, đã ghi bang_nham_lan.csv")
        return
    m = [[dem[(a, b)] for b in nhan] for a in nhan]
    fig, ax = plt.subplots(figsize=(11, 9))
    ax.imshow(m, cmap="Blues")
    ax.set_xticks(range(len(nhan)), nhan, rotation=60, ha="right", fontsize=8)
    ax.set_yticks(range(len(nhan)), nhan, fontsize=8)
    for i in range(len(nhan)):
        for j in range(len(nhan)):
            if m[i][j]:
                ax.text(j, i, m[i][j], ha="center", va="center", fontsize=8,
                        color="white" if m[i][j] > max(map(max, m)) / 2 else "black")
    ax.set_xlabel("Loại model đoán")
    ax.set_ylabel("Loại đúng")
    ax.set_title(f"Bảng nhầm lẫn loại câu hỏi trên {len(cap)} câu chưa dùng khi train")
    fig.tight_layout()
    fig.savefig("bang_nham_lan.png", dpi=130)
    print("Đã vẽ bang_nham_lan.png, ghi ket_qua_theo_loai.csv và bang_nham_lan.csv")


def dong_goi(args):
    """Gói toàn bộ thư mục dữ liệu thành du_lieu_hoabien.zip để tải lên Colab train lại,
    gồm cả câu hỏi nhân viên đã duyệt trên trang quản trị."""
    import zipfile
    ten = "du_lieu_hoabien.zip"
    with zipfile.ZipFile(ten, "w", zipfile.ZIP_DEFLATED) as z:
        for f in sorted(os.listdir(args.data)):
            if f.endswith((".csv", ".txt")):
                z.write(os.path.join(args.data, f), f)
    print(f"Đã gói {ten}. Tải file này lên bảng Tệp của Colab rồi bấm Chạy tất cả.")


def cham(args):
    bo1, bo2 = TuVan("mau"), TuVan("viet")
    ds = doc_bang(tim(args.data, "cham.csv"))
    dung, cap_cham = Counter(), []
    with open("ket_qua_cham.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["cau_hoi", "loai_dung", "loai_doan", "sp_dung", "sp_doan", "tra_loi_dung",
                    "cach_1_mau", "cach_1_dung", "cach_2_tu_viet", "cach_2_nguon", "cach_2_dung"])
        for r in ds:
            q = r["cau_hoi"]
            loai, _, ma = bo1.doan(q)
            a1 = bo1.tra_loi(q)[0]
            a2, _, _, nguon = bo2.tra_loi(q)
            ok1, ok2 = dung_y(bo1, r, a1), dung_y(bo2, r, a2)
            dung.update(loai=loai == r["loai"], sp=(ma or "") == r["ma_sp"], c1=ok1, c2=ok2,
                        viet=nguon == "model tự viết")
            cap_cham.append((r["loai"], loai))
            w.writerow([q, r["loai"], loai, r["ma_sp"], ma or "", r["tra_loi"], a1, int(ok1), a2, nguon, int(ok2)])
    n = len(ds)
    print(f"cham.csv, {n} câu hỏi kiểu mới chưa có khi train:")
    print(f"  Đúng loại câu hỏi:      {dung['loai']}/{n} ({dung['loai'] / n:.0%})")
    print(f"  Đúng sản phẩm:          {dung['sp']}/{n} ({dung['sp'] / n:.0%})")
    print(f"  Cách 1, câu mẫu, trả lời đúng ý:       {dung['c1']}/{n} ({dung['c1'] / n:.0%})")
    print(f"  Cách 2, model tự viết, trả lời đúng ý: {dung['c2']}/{n} ({dung['c2'] / n:.0%}),"
          f" trong đó model tự viết {dung['viet']} câu")
    print("  Đúng ý: câu trả lời đúng tình huống và có đủ mọi số liệu của câu trả lời chuẩn, cách nói có thể khác.")
    print("  Chi tiết từng câu: ket_qua_cham.csv")

    cap_that = cham_cau_hoi_mau(args, bo2)
    bao_cao_theo_loai(cap_cham + cap_that)

    # Tính tiền với số tấn chưa từng gặp khi train
    dem = sai = dem_chua = sai_chua = 0
    for ma, sp in bo2.kt.items():
        for sl in (1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 15, 20):
            a, _, _, _ = bo2.tra_loi(f"cho anh đặt {sl} tấn {sp['ten'].lower()} tính tiền giúp")
            if sp["gia"] is None:  # loại chưa có giá: phải nói chưa có giá, không được tự điền số
                dem_chua += 1
                sai_chua += "chưa có giá" not in a or bool(re.search(r"\d[\d.]*đ", a))
                continue
            dem += 1
            if sp["toi_thieu"] and sl < sp["toi_thieu"]:
                sai += "báo giá riêng" not in a
            else:
                sai += not (tien(sl * don_gia(sp, sl)) in a and tien(don_gia(sp, sl)) in a and f"{so(sl)} tấn" in a)
    print(f"\nTính tiền với 1 đến 20 tấn, cả số tấn chưa gặp khi train: đúng {dem - sai}/{dem}")
    if dem_chua:
        print(f"Loại chưa có giá: nói chưa có giá, không tự điền số ở {dem_chua - sai_chua}/{dem_chua} câu")

    # Tin nhắn thật: chỉ chấm loại câu hỏi, vì phần lớn là sản phẩm không có trong bảng
    nhan = set(bo1.pl["nhan_loai"])
    with open("ket_qua_tin_nhan_that.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["nguon", "cau_hoi", "loai_ghi", "loai_doan", "ai_tra_loi", "nguoi_ban_tra_loi"])
        tong = dung_that = 0
        for ten, cot in (("chat_that_zalo.csv", "cau_hoi_da_gon"), ("chat_that_messenger.csv", "cau_hoi")):
            p = os.path.join(args.data, ten)
            if not os.path.exists(p):
                continue
            for r in doc_bang(p):
                if r["loai"] == "khong_nen_hoc":
                    continue
                a, loai, _, _ = bo2.tra_loi(r[cot])
                if r["loai"] in nhan:
                    tong += 1
                    dung_that += loai == r["loai"]
                w.writerow([ten, r[cot], r["loai"], loai, a, r["tra_loi_nguoi_ban"]])
    if tong:
        print(f"Tin nhắn thật Zalo và Messenger: đúng loại câu hỏi {dung_that}/{tong}. Xem ket_qua_tin_nhan_that.csv")


# ---------- Hỏi thử, MCP, web ----------
def chat(args):
    tl = TroLy(args.cach, kheo=not args.khong_kheo, data=args.data)
    print("Gõ câu hỏi, gõ thoat để dừng. AI nhớ ngữ cảnh trong suốt lần chạy này.")
    while True:
        try:
            q = input("\nKhách: ").strip()
        except (EOFError, KeyboardInterrupt):
            break
        if q.lower() == "thoat":
            break
        if q:
            kq = tl.tra_loi("cua_so_lenh", q)
            print("AI:", kq["tra_loi"], f"\n    [{kq['tinh_huong']}, độ tin: {kq['do_tin']:.2f}, {kq['nguon']}]")


def tao_mcp(args):
    """Máy chủ MCP: các công cụ để trang web, trang quản trị hay ứng dụng khác gọi vào trợ lý."""
    from mcp.server import MCPServer
    tl = TroLy(args.cach, kheo=not args.khong_kheo, data=args.data)
    may_chu = MCPServer("hoabien-tu-van", log_level="WARNING")

    @may_chu.tool()
    def tu_van(cau_hoi: str, phien: str = "mac_dinh") -> dict:
        """Trả lời một tin nhắn của khách trong cuộc trò chuyện phien: giá, tính tiền, hữu cơ, độ ẩm, quy cách,
        vận chuyển, chốt đơn nháp. Tự ghi tin nhắn, đơn nháp và yêu cầu cần nhân viên vào cơ sở dữ liệu."""
        return tl.tra_loi(phien, cau_hoi)

    @may_chu.tool()
    def tinh_bao_gia(ma_sp: str, so_tan: float) -> dict:
        """Tính đơn giá theo mốc giảm giá và tổng tiền của một sản phẩm, lấy từ bảng sản phẩm."""
        sp = tl.bo.kt.get(ma_sp)
        if sp is None:
            return {"loi": f"không có sản phẩm {ma_sp}"}
        if sp["toi_thieu"] and so_tan < sp["toi_thieu"]:
            return {"loi": f"{sp['ten']} chỉ bán từ {so(sp['toi_thieu'])} tấn"}
        g = don_gia(sp, so_tan)
        return {"ma_sp": ma_sp, "ten": sp["ten"], "so_tan": so_tan, "don_gia": g, "tong": round(so_tan * g),
                "van_chuyen": sp["van_chuyen"]}

    @may_chu.tool()
    def tao_don_nhap(ma_sp: str, so_tan: float, ten_khach: str, sdt: str, dia_chi: str, phien: str = "") -> dict:
        """Ghi một đơn nháp chờ nhân viên gọi xác nhận. Không thanh toán, không giao hàng."""
        sp = tl.bo.kt.get(ma_sp)
        if sp is None:
            return {"loi": f"không có sản phẩm {ma_sp}"}
        return {"so_don": tl.kho.them_don(phien, ma_sp, sp, so_tan, ten_khach, sdt, dia_chi)}

    @may_chu.tool()
    def chuyen_nhan_vien(cau_hoi: str, ly_do: str, phien: str = "") -> dict:
        """Đưa một yêu cầu vào danh sách chờ nhân viên xử lý."""
        return {"so_phieu": tl.kho.them_ho_tro(phien, cau_hoi, ly_do)}

    @may_chu.tool()
    def xem_quan_tri() -> dict:
        """Dữ liệu cho trang quản trị: đơn nháp, yêu cầu cần nhân viên, tin nhắn gần đây, bảng sản phẩm."""
        return {"don_nhap": tl.kho.xem("don_nhap"), "ho_tro": tl.kho.xem("ho_tro"),
                "tin_nhan": tl.kho.xem("tin_nhan", 30),
                "san_pham": [{"ma_sp": ma, "ten": sp["ten"], "gia": tien(sp["gia"]), "gia_chu": gia_chu(sp),
                              "giam": f"{sp['giam']['tu_tren']} {so(sp['giam']['moc'])} tấn còn {tien(sp['giam']['gia'])}"
                              if sp["giam"] else "", "toi_thieu": so(sp["toi_thieu"]) if sp["toi_thieu"] else ""}
                             for ma, sp in tl.bo.kt.items()]}

    @may_chu.tool()
    def doi_gia(ma_sp: str, gia: str) -> dict:
        """Sửa giá một sản phẩm, viết như trong bảng, ví dụ: giá 3.800.000đ một tấn, từ 5 tấn còn 3.600.000đ một tấn."""
        try:
            sp = tl.doi_gia(ma_sp, gia)
        except ValueError as loi:
            return {"loi": str(loi)}
        return {"ma_sp": ma_sp, "gia": tien(sp["gia"])}

    @may_chu.tool()
    def danh_sach_cuoc_tro_chuyen() -> dict:
        """Các cuộc trò chuyện gần đây: lần cuối, số tin, nhân viên đang nhận chưa, còn yêu cầu chưa xử lý không."""
        return {"phien": tl.kho.danh_sach_phien()}

    @may_chu.tool()
    def xem_cuoc_tro_chuyen(phien: str) -> dict:
        """Toàn bộ tin nhắn của một cuộc trò chuyện."""
        return {"phien": phien, "nhan_vien_nhan": tl.kho.nhan_vien_dang_nhan(phien), "tin": tl.kho.cuoc_tro_chuyen(phien)}

    @may_chu.tool()
    def nhan_vien_nhan(phien: str, nhan: bool = True) -> dict:
        """Nhân viên nhận cuộc trò chuyện, bot ngừng trả lời. nhan bằng false là trả lại cho bot."""
        tl.kho.dat_nhan_vien(phien, nhan)
        return {"phien": phien, "nhan_vien_nhan": nhan}

    @may_chu.tool()
    def nhan_vien_tra_loi(phien: str, noi_dung: str) -> dict:
        """Nhân viên nhắn một tin cho khách trong cuộc trò chuyện phien."""
        return {"id_tin": tl.nhan_vien_nhan_tin(phien, noi_dung)}

    @may_chu.tool()
    def tin_nhan_vien_moi(phien: str, sau_id: int = 0) -> dict:
        """Tin nhân viên gửi cho khách mới hơn sau_id, để trang chat của khách hiện lên."""
        return {"tin": tl.kho.tin_nhan_vien_moi(phien, sau_id)}

    @may_chu.tool()
    def danh_sach_cau_hoi_moi() -> dict:
        """Câu khách hỏi mà nhân viên đã trả lời thay bot, kèm loại câu hỏi model đoán sẵn, chờ nhân viên duyệt."""
        return {"cau_hoi_moi": tl.kho.xem("cau_hoi_moi"), "cac_loai": list(tl.bo.pl["nhan_loai"]),
                "san_pham": {ma: sp["ten"] for ma, sp in tl.bo.kt.items()}}

    @may_chu.tool()
    def duyet_cau_hoi_moi(id: int, loai: str, ma_sp: str = "", dua_vao_train: bool = True) -> dict:
        """Duyệt một câu hỏi mới: đưa vào dữ liệu train với loại và sản phẩm nhân viên chọn, hoặc bỏ đi."""
        try:
            return tl.duyet_cau_hoi_moi(id, loai, ma_sp, dua_vao_train)
        except ValueError as loi:
            return {"loi": str(loi)}

    @may_chu.tool()
    def thong_ke_du_lieu() -> dict:
        """Số câu hỏi thật đã gắn loại trong từng file, chia theo dùng để train hay để chấm."""
        ra = {}
        for ten in FILE_CAU_HOI_THAT:
            p = os.path.join(tl.data, ten)
            ds = doc_bang(p) if os.path.exists(p) else []
            ra[ten] = dict(Counter(r["dung_de"].strip() for r in ds))
        return {"file": ra, "cho_duyet": sum(r["trang_thai"] == "chờ duyệt" for r in tl.kho.xem("cau_hoi_moi", 1000))}

    # Tài nguyên MCP: dữ liệu chỉ để đọc, ứng dụng khác lấy về mà không phải gọi công cụ
    @may_chu.resource("hoabien://san-pham", name="bang_san_pham", mime_type="application/json",
                      description="Bảng sản phẩm: giá, mốc giảm giá, bán từ bao nhiêu tấn, hữu cơ, độ ẩm, quy cách")
    def tai_nguyen_san_pham() -> str:
        return json.dumps(tl.bo.kt, ensure_ascii=False)

    @may_chu.resource("hoabien://cuoc-van-chuyen", name="bang_cuoc", mime_type="application/json",
                      description="Cước vận chuyển theo khu vực, lấy từ tin nhắn thật của cửa hàng")
    def tai_nguyen_cuoc() -> str:
        p = os.path.join(tl.data, "bang_van_chuyen.csv")
        return json.dumps(doc_bang(p) if os.path.exists(p) else [], ensure_ascii=False)

    @may_chu.resource("hoabien://thanh-phan", name="bang_thanh_phan", mime_type="application/json",
                      description="Thành phần từng sản phẩm, ô trống là chưa có số liệu")
    def tai_nguyen_thanh_phan() -> str:
        p = os.path.join(tl.data, "bang_thanh_phan.csv")
        return json.dumps(doc_bang(p) if os.path.exists(p) else [], ensure_ascii=False)

    @may_chu.resource("hoabien://nhan-san-pham", name="bang_nhan_san_pham", mime_type="application/json",
                      description="Thông tin in trên nhãn: mã số phân bón, quyết định lưu hành, cách dùng, bảo quản")
    def tai_nguyen_nhan() -> str:
        return json.dumps(doc_csv_phu(tl.data, "bang_nhan_san_pham.csv"), ensure_ascii=False)

    @may_chu.resource("hoabien://huong-dan-bon", name="bang_huong_dan_bon", mime_type="application/json",
                      description="Liều bón theo nhóm cây in trên nhãn, kèm bảng xếp cây trồng vào nhóm")
    def tai_nguyen_huong_dan_bon() -> str:
        return json.dumps({"huong_dan": doc_csv_phu(tl.data, "bang_huong_dan_bon.csv"),
                           "nhom_cay": doc_csv_phu(tl.data, "nhom_cay.csv")}, ensure_ascii=False)

    @may_chu.resource("hoabien://loai-cau-hoi", name="loai_cau_hoi", mime_type="application/json",
                      description="Các loại câu hỏi model phân biệt được và câu mẫu của từng tình huống")
    def tai_nguyen_loai() -> str:
        return json.dumps({"loai": list(tl.bo.pl["nhan_loai"]), "tinh_huong": tl.bo.mau}, ensure_ascii=False)

    @may_chu.resource("hoabien://cuoc-tro-chuyen/{phien}", name="cuoc_tro_chuyen", mime_type="application/json",
                      description="Toàn bộ tin nhắn của một cuộc trò chuyện")
    def tai_nguyen_cuoc_tro_chuyen(phien: str) -> str:
        return json.dumps(tl.kho.cuoc_tro_chuyen(phien[:64]), ensure_ascii=False)

    @may_chu.tool()
    def doi_trang_thai(bang: str, id: int, trang_thai: str) -> dict:
        """Đổi trạng thái một đơn nháp hoặc một yêu cầu hỗ trợ. bang là don_nhap hoặc ho_tro."""
        try:
            tl.kho.doi_trang_thai(bang, id, trang_thai[:40])
        except ValueError as loi:
            return {"loi": str(loi)}
        return {"ok": True}

    return may_chu


def chay_mcp(may_chu):
    may_chu.run("streamable-http", host="127.0.0.1", port=CONG_MCP)


async def goi_mcp(cong_cu, tham_so):
    from mcp import Client
    async with Client(f"http://127.0.0.1:{CONG_MCP}/mcp") as khach:
        r = await khach.call_tool(cong_cu, tham_so)
    if r.is_error:
        raise RuntimeError(r.content[0].text)
    return json.loads(r.content[0].text)


async def thong_tin_mcp():
    """Danh sách công cụ và tài nguyên mà máy chủ MCP đang mở, lấy bằng chính giao thức MCP."""
    from mcp import Client
    async with Client(f"http://127.0.0.1:{CONG_MCP}/mcp") as khach:
        cc = await khach.list_tools()
        tn = await khach.list_resources()
        mau = await khach.list_resource_templates()
    return {"dia_chi": f"http://127.0.0.1:{CONG_MCP}/mcp",
            "cong_cu": [{"ten": t.name, "mo_ta": (t.description or "").strip()} for t in cc.tools],
            "tai_nguyen": [{"uri": str(r.uri), "mo_ta": r.description or ""} for r in tn.resources]
            + [{"uri": str(r.uri_template), "mo_ta": r.description or ""} for r in mau.resource_templates]}


def lay_mat_khau():
    """Mật khẩu trang quản trị: lấy từ biến môi trường HOABIEN_MAT_KHAU, hoặc file mat_khau_quan_tri.txt.
    Chưa có thì tạo ngẫu nhiên, ghi ra file và in ra cửa sổ lệnh."""
    mk = os.environ.get("HOABIEN_MAT_KHAU", "").strip()
    if mk:
        return mk
    p = "mat_khau_quan_tri.txt"
    if os.path.exists(p):
        mk = open(p, encoding="utf-8").read().strip()
        if mk:
            return mk
    import secrets
    mk = secrets.token_urlsafe(9)
    with open(p, "w", encoding="utf-8") as f:
        f.write(mk + "\n")
    print(f"Đã tạo mật khẩu quản trị mới, lưu trong {p}")
    return mk


def mcp(args):
    may_chu = tao_mcp(args)
    print(f"Máy chủ MCP chạy ở http://127.0.0.1:{CONG_MCP}/mcp, bấm Ctrl+C để dừng.")
    chay_mcp(may_chu)


TRANG = """<!doctype html><meta charset=utf-8><title>HoaBien tư vấn phân bón hữu cơ</title>
<meta name=viewport content="width=device-width,initial-scale=1"><style>
:root{--nen:#eef6fd;--the:#ffffff;--vien:#cfe3f5;--chinh:#1f6fb5;--dam:#0f3d66;--nhat:#e3f1fc;--chu:#12324d;--mo:#5a7a96;--xanh-la:#1b8a5a;--do:#c0392b}
*{box-sizing:border-box}body{margin:0;background:linear-gradient(180deg,#f5faff 0,var(--nen) 100%);color:var(--chu);
font:500 15px/1.55 "Segoe UI",Roboto,"Helvetica Neue",Arial,sans-serif;min-height:100vh}
a{color:var(--chinh);font-weight:700;text-decoration:none}a:hover{text-decoration:underline}
h1,h2,h3,h4{color:var(--dam);font-weight:800;letter-spacing:.2px;margin:0}
.dau{background:var(--the);border-bottom:1px solid var(--vien);box-shadow:0 2px 10px rgba(31,111,181,.06)}
.dau .trong{max-width:1180px;margin:0 auto;padding:14px 24px;display:flex;align-items:center;gap:14px}
.logo{width:42px;height:42px;border-radius:12px;background:linear-gradient(135deg,#4aa3ea,#1f6fb5);color:#fff;font-weight:900;display:grid;place-items:center;font-size:17px;box-shadow:0 4px 12px rgba(31,111,181,.3)}
.ten h1{font-size:19px}.ten p{margin:0;color:var(--mo);font-size:13px;font-weight:600}
.dau nav{margin-left:auto;display:flex;gap:8px}
.dau nav a{padding:8px 14px;border-radius:10px;background:var(--nhat);font-size:13.5px}
.dau nav a.dang{background:var(--chinh);color:#fff}
.khung{max-width:1180px;margin:0 auto;padding:22px 24px 40px}
.the{background:var(--the);border:1px solid var(--vien);border-radius:16px;padding:18px 20px;margin-bottom:18px;box-shadow:0 6px 22px rgba(18,50,77,.05)}
.the h3{font-size:16px;margin-bottom:12px;display:flex;align-items:center;gap:8px}
.the h3 small{font-weight:600;color:var(--mo);font-size:12.5px}
.so-lieu{display:grid;grid-template-columns:repeat(4,1fr);gap:14px;margin-bottom:18px}
.o-so{background:var(--the);border:1px solid var(--vien);border-radius:14px;padding:14px 16px}
.o-so b{display:block;font-size:26px;color:var(--chinh);font-weight:900}.o-so span{color:var(--mo);font-weight:700;font-size:13px}
table{border-collapse:separate;border-spacing:0;width:100%;font-size:13.5px}
th{background:var(--nhat);color:var(--dam);font-weight:800;text-align:left;padding:9px 10px;border-bottom:1px solid var(--vien)}
th:first-child{border-top-left-radius:10px}th:last-child{border-top-right-radius:10px}
td{padding:8px 10px;border-bottom:1px solid #e6f0f9;vertical-align:top;font-weight:500}
tr:hover td{background:#f7fbff}
button{font:700 13px "Segoe UI",Roboto,Arial,sans-serif;border:0;border-radius:9px;padding:7px 12px;margin:2px 4px 2px 0;cursor:pointer;background:var(--chinh);color:#fff}
button:hover{background:#185d98}button.phu{background:var(--nhat);color:var(--dam)}button.phu:hover{background:#cfe6fa}
input,select{font:600 14px "Segoe UI",Roboto,Arial,sans-serif;color:var(--chu);border:1px solid var(--vien);border-radius:10px;padding:8px 11px;background:#fff;outline:none}
input:focus,select:focus{border-color:#4aa3ea;box-shadow:0 0 0 3px rgba(74,163,234,.18)}
.ghi-chu{color:var(--mo);font-size:13px;font-weight:600}.canh-bao{color:var(--do);font-size:13px;font-weight:700}
.cuon{max-height:360px;overflow:auto}
</style>
<style>
.chat{max-width:780px;margin:24px auto;padding:0 16px}
.hop{background:#fff;border:1px solid var(--vien);border-radius:20px;box-shadow:0 10px 30px rgba(18,50,77,.08);overflow:hidden}
.hop-dau{display:flex;align-items:center;gap:12px;padding:16px 20px;background:linear-gradient(135deg,#e9f4fd,#d6ebfb);border-bottom:1px solid var(--vien)}
.trang-thai{margin-left:auto;font-size:12.5px;font-weight:800;color:var(--xanh-la);display:flex;align-items:center;gap:6px}
.trang-thai:before{content:"";width:8px;height:8px;border-radius:50%;background:var(--xanh-la)}
#k{height:470px;overflow:auto;padding:18px 20px;background:#fbfdff}
.tin{width:fit-content;max-width:82%;padding:10px 14px;border-radius:16px;margin:8px 0;white-space:pre-wrap;font-weight:600;line-height:1.5}
.tin.ai{background:#fff;border:1px solid var(--vien);border-top-left-radius:4px}
.tin.khach{background:var(--chinh);color:#fff;margin-left:auto;border-top-right-radius:4px}
.tin.nv{background:#e8f7ef;border:1px solid #bfe5d0;border-top-left-radius:4px}
.tin.ht{background:var(--nhat);color:var(--dam);margin:8px auto;text-align:center;font-size:13px}
.ai-ten{display:block;font-size:11.5px;font-weight:800;color:var(--chinh);margin-bottom:2px;text-transform:uppercase;letter-spacing:.6px}
.nguon{display:inline-block;margin-top:6px;font-size:11px;font-weight:700;color:var(--mo);background:var(--nhat);border-radius:20px;padding:1px 9px}
.tin img{max-width:300px;display:block;border-radius:12px;margin-top:8px;border:1px solid var(--vien)}
.goi-y{display:flex;flex-wrap:wrap;gap:8px;padding:10px 20px 0;background:#fff}
.goi-y button{background:var(--nhat);color:var(--dam);border-radius:20px;padding:6px 12px}
#f{display:flex;gap:10px;padding:14px 20px 18px;background:#fff}
#q{flex:1;padding:12px 14px;border-radius:14px}#f button{padding:0 22px;border-radius:14px;font-size:14px}
</style>
<body><div class=chat><div class=hop>
<div class=hop-dau><div class=logo>HB</div><div class=ten><h1>HoaBien</h1><p>Trợ lý tư vấn phân bón hữu cơ, mô hình tự huấn luyện</p></div><span class=trang-thai>Đang trực tuyến</span></div>
<div id=k></div>
<div class=goi-y id=gy></div>
<form id=f><input id=q autocomplete=off placeholder="Nhập câu hỏi, ví dụ: giá phân gà bột Nhật bao nhiêu"><button>Gửi</button></form>
</div><p class=ghi-chu style="text-align:center;margin-top:12px">Bản demo đồ án, đơn đặt ở đây chỉ là đơn nháp · <a href="/admin">Trang quản trị</a></p></div>
<script>
const phien=(crypto.randomUUID?crypto.randomUUID():String(Date.now())+Math.random());
const them=(a,t,g)=>{const d=document.createElement('div');const lop={'Khách':'khach','AI':'ai','Nhân viên':'nv','Hệ thống':'ht'}[a]||'ai';d.className='tin '+lop;
 if(lop==='ai'||lop==='nv'){const n=document.createElement('span');n.className='ai-ten';n.textContent=lop==='ai'?'HoaBien':'Nhân viên';d.appendChild(n)}
 d.appendChild(document.createTextNode(t));
 if(g){const s=document.createElement('span');s.className='nguon';s.textContent=g;d.appendChild(document.createElement('br'));d.appendChild(s)}k.appendChild(d);k.scrollTop=k.scrollHeight;return d};
them('AI','Dạ em chào anh chị ạ. Mình đang cần loại phân nào, bón cho cây gì ạ?');
let sau_id=0;
async function hoi(t){them('Khách',t);
 const r=await fetch('/chat',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({cau_hoi:t,phien})});
 const d=await r.json();if(d.id_tin)sau_id=Math.max(sau_id,d.id_tin);
 if(d.nhan_vien_dang_nhan)them('Hệ thống','Nhân viên đang hỗ trợ, anh chị chờ tin trả lời nhé.');else {const b=them('AI',d.tra_loi,d.nguon);(d.media||[]).forEach(m=>{const i=document.createElement('img');i.src=m.url;i.alt=m.mo_ta;b.appendChild(i)})}
 k.scrollTop=k.scrollHeight}
['Giá phân gà bột Nhật bao nhiêu','Độ ẩm bao nhiêu','Có giao tận nơi không','SAMPLE 60 có giấy lưu hành không','Cho em gặp nhân viên'].forEach(x=>{const b=document.createElement('button');b.type='button';b.textContent=x;b.onclick=()=>hoi(x);gy.appendChild(b)});
f.onsubmit=e=>{e.preventDefault();const t=q.value.trim();if(!t)return;q.value='';hoi(t)};
setInterval(async()=>{try{const r=await fetch('/api/tin_moi',{method:'POST',headers:{'Content-Type':'application/json'},
 body:JSON.stringify({phien,sau_id})});const d=await r.json();(d.tin||[]).forEach(x=>{sau_id=Math.max(sau_id,x.id);them('Nhân viên',x.ai)})}catch(e){}},3000);
</script>"""

TRANG_QUAN_TRI = """<!doctype html><meta charset=utf-8><title>HoaBien quản trị</title><style>
:root{--nen:#eef6fd;--the:#ffffff;--vien:#cfe3f5;--chinh:#1f6fb5;--dam:#0f3d66;--nhat:#e3f1fc;--chu:#12324d;--mo:#5a7a96;--xanh-la:#1b8a5a;--do:#c0392b}
*{box-sizing:border-box}body{margin:0;background:linear-gradient(180deg,#f5faff 0,var(--nen) 100%);color:var(--chu);
font:500 15px/1.55 "Segoe UI",Roboto,"Helvetica Neue",Arial,sans-serif;min-height:100vh}
a{color:var(--chinh);font-weight:700;text-decoration:none}a:hover{text-decoration:underline}
h1,h2,h3,h4{color:var(--dam);font-weight:800;letter-spacing:.2px;margin:0}
.dau{background:var(--the);border-bottom:1px solid var(--vien);box-shadow:0 2px 10px rgba(31,111,181,.06)}
.dau .trong{max-width:1180px;margin:0 auto;padding:14px 24px;display:flex;align-items:center;gap:14px}
.logo{width:42px;height:42px;border-radius:12px;background:linear-gradient(135deg,#4aa3ea,#1f6fb5);color:#fff;font-weight:900;display:grid;place-items:center;font-size:17px;box-shadow:0 4px 12px rgba(31,111,181,.3)}
.ten h1{font-size:19px}.ten p{margin:0;color:var(--mo);font-size:13px;font-weight:600}
.dau nav{margin-left:auto;display:flex;gap:8px}
.dau nav a{padding:8px 14px;border-radius:10px;background:var(--nhat);font-size:13.5px}
.dau nav a.dang{background:var(--chinh);color:#fff}
.khung{max-width:1180px;margin:0 auto;padding:22px 24px 40px}
.the{background:var(--the);border:1px solid var(--vien);border-radius:16px;padding:18px 20px;margin-bottom:18px;box-shadow:0 6px 22px rgba(18,50,77,.05)}
.the h3{font-size:16px;margin-bottom:12px;display:flex;align-items:center;gap:8px}
.the h3 small{font-weight:600;color:var(--mo);font-size:12.5px}
.so-lieu{display:grid;grid-template-columns:repeat(4,1fr);gap:14px;margin-bottom:18px}
.o-so{background:var(--the);border:1px solid var(--vien);border-radius:14px;padding:14px 16px}
.o-so b{display:block;font-size:26px;color:var(--chinh);font-weight:900}.o-so span{color:var(--mo);font-weight:700;font-size:13px}
table{border-collapse:separate;border-spacing:0;width:100%;font-size:13.5px}
th{background:var(--nhat);color:var(--dam);font-weight:800;text-align:left;padding:9px 10px;border-bottom:1px solid var(--vien)}
th:first-child{border-top-left-radius:10px}th:last-child{border-top-right-radius:10px}
td{padding:8px 10px;border-bottom:1px solid #e6f0f9;vertical-align:top;font-weight:500}
tr:hover td{background:#f7fbff}
button{font:700 13px "Segoe UI",Roboto,Arial,sans-serif;border:0;border-radius:9px;padding:7px 12px;margin:2px 4px 2px 0;cursor:pointer;background:var(--chinh);color:#fff}
button:hover{background:#185d98}button.phu{background:var(--nhat);color:var(--dam)}button.phu:hover{background:#cfe6fa}
input,select{font:600 14px "Segoe UI",Roboto,Arial,sans-serif;color:var(--chu);border:1px solid var(--vien);border-radius:10px;padding:8px 11px;background:#fff;outline:none}
input:focus,select:focus{border-color:#4aa3ea;box-shadow:0 0 0 3px rgba(74,163,234,.18)}
.ghi-chu{color:var(--mo);font-size:13px;font-weight:600}.canh-bao{color:var(--do);font-size:13px;font-weight:700}
.cuon{max-height:360px;overflow:auto}
</style>
<style>#ct{border:2px solid #4aa3ea}#ct_tin{max-height:320px;overflow:auto;margin:10px 0;background:#f7fbff;border:1px solid var(--vien);border-radius:12px;padding:10px 12px}#ct_tin p{font-weight:600}</style>
<body><div class=dau><div class=trong><div class=logo>HB</div><div class=ten><h1>HoaBien quản trị</h1><p>Theo dõi cuộc trò chuyện, đơn nháp và dữ liệu huấn luyện của mô hình</p></div>
<nav><a href="/">Trang chat</a><a href="/admin" class=dang>Quản trị</a><a href="/mcp">Máy chủ MCP</a></nav></div></div>
<div class=khung>
<p class=canh-bao>Chỉ chạy trên máy mình ở 127.0.0.1, có mật khẩu nhưng chưa có HTTPS. Không đưa lên Internet. <button class=phu onclick="tai()">Tải lại</button></p>
<div class=so-lieu><div class=o-so><b id=so_ph>0</b><span>Cuộc trò chuyện</span></div><div class=o-so><b id=so_ht>0</b><span>Yêu cầu cần nhân viên</span></div>
<div class=o-so><b id=so_don>0</b><span>Đơn nháp</span></div><div class=o-so><b id=so_chm>0</b><span>Câu hỏi mới chờ duyệt</span></div></div>
<div class=the><h3>Cuộc trò chuyện</h3><div class=cuon><table id=ph></table></div></div>
<div id=ct class=the style="display:none"><h3><span id=ct_ten></span> <small id=ct_tt></small></h3>
 <button id=b_nhan>Nhận cuộc này</button> <button id=b_tra class=phu>Trả cho bot</button> <button class=phu onclick="ct.style.display='none';mo=null">Đóng</button>
 <div id=ct_tin></div>
 <div style="display:flex;gap:8px"><input id=ct_q style="flex:1" placeholder="Nhân viên trả lời khách"><button id=b_gui>Gửi cho khách</button></div>
</div>
<div class=the><h3>Đơn nháp</h3><div class=cuon><table id=don></table></div></div>
<div class=the><h3>Cần nhân viên xử lý</h3><div class=cuon><table id=ht></table></div></div>
<div class=the><h3>Câu hỏi mới chờ duyệt <small>nhân viên đã trả lời, duyệt để lần huấn luyện sau mô hình học thêm</small></h3><p class=ghi-chu id=tk></p><div class=cuon><table id=chm></table></div></div>
<div class=the><h3>Bảng giá <small>sửa xong bấm Lưu là dùng ngay, không cần huấn luyện lại</small></h3><table id=sp></table></div>
<div class=the><h3>Tin nhắn gần đây <small>kèm tình huống và độ tin của mô hình</small></h3><div class=cuon><table id=tn></table></div></div>
</div>
<script>
const vnd=v=>Number(v).toLocaleString('vi-VN')+'đ';
const o=(tag,txt)=>{const e=document.createElement(tag);if(txt!==undefined)e.textContent=txt;return e};
function bang(id,cot,ten,dong,nut){const t=document.getElementById(id);t.replaceChildren();const h=o('tr');
 ten.forEach(x=>h.appendChild(o('th',x)));if(nut)h.appendChild(o('th','Việc'));t.appendChild(h);
 dong.forEach(r=>{const tr=o('tr');cot.forEach(c=>tr.appendChild(o('td',r[c]??'')));if(nut){const td=o('td');nut(r,td);tr.appendChild(td)}t.appendChild(tr)})}
async function goi(url,body){const r=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body||{})});return r.json()}
function nutTT(bang_,cac){return (r,td)=>cac.forEach(tt=>{const b=o('button',tt);if(tt==='huỷ')b.className='phu';b.onclick=async()=>{await goi('/api/trang_thai',{bang:bang_,id:r.id,trang_thai:tt});tai()};td.appendChild(b)})}
async function tai(){const d=await goi('/api/quan_tri');
 d.don_nhap.forEach(r=>{r.don_gia=vnd(r.don_gia);r.tong=vnd(r.tong)});
 bang('don',['id','luc','ten_sp','so_tan','don_gia','tong','ten_khach','sdt','dia_chi','trang_thai'],
  ['Số','Lúc','Sản phẩm','Tấn','Đơn giá','Tổng','Khách','Điện thoại','Địa chỉ','Trạng thái'],d.don_nhap,nutTT('don_nhap',['đã xác nhận','huỷ']));
 bang('ht',['id','luc','cau_hoi','ly_do','trang_thai'],['Số','Lúc','Câu khách hỏi','Lý do','Trạng thái'],d.ho_tro,(r,td)=>{nutTT('ho_tro',['đã xử lý'])(r,td);const b=o('button','Mở cuộc trò chuyện');b.onclick=()=>moPhien(r.phien);td.appendChild(b)});
 bang('tn',['luc','khach','ai','tinh_huong','nguon','do_tin'],['Lúc','Khách','AI','Tình huống','Nguồn','Độ tin'],d.tin_nhan);
 bang('sp',['ma_sp','ten','gia','giam','toi_thieu'],['Mã','Tên','Giá','Giảm giá','Bán từ'],d.san_pham,(r,td)=>{
  const i=o('input');i.style.width='360px';i.value=r.gia_chu;
  const b=o('button','Lưu');b.onclick=async()=>{const k=await goi('/api/doi_gia',{ma_sp:r.ma_sp,gia:i.value});alert(k.loi?('Lỗi: '+k.loi):'Đã lưu giá mới');tai()};
  td.append(i,b)})}
let mo=null;
async function moPhien(id){mo=id;ct.style.display='block';await taiPhien()}
async function taiPhien(){if(!mo)return;const d=await goi('/api/xem_phien',{phien:mo});ct_ten.textContent='Cuộc '+mo.slice(0,8);
 ct_tt.textContent=d.nhan_vien_nhan?'(nhân viên đang nhận)':'(bot đang trả lời)';ct_tin.replaceChildren();
 d.tin.forEach(x=>{if(x.khach){const p=o('p','Khách: '+x.khach);p.style.margin='2px 0';ct_tin.appendChild(p)}
  if(x.ai){const p=o('p',(x.nguon==='nhân viên'?'Nhân viên: ':'AI: ')+x.ai);p.style.cssText='margin:2px 0 8px;color:'+(x.nguon==='nhân viên'?'#063':'#333');ct_tin.appendChild(p)}});
 ct_tin.scrollTop=ct_tin.scrollHeight}
b_nhan.onclick=async()=>{await goi('/api/nhan',{phien:mo,nhan:true});taiPhien();tai()};
b_tra.onclick=async()=>{await goi('/api/nhan',{phien:mo,nhan:false});taiPhien();tai()};
b_gui.onclick=async()=>{const t=ct_q.value.trim();if(!t)return;await goi('/api/nhan_vien_gui',{phien:mo,noi_dung:t});ct_q.value='';taiPhien();tai()};
const taiCu=tai;
tai=async function(){await taiCu();const d=await goi('/api/cac_phien');
 d.phien.forEach(r=>{r.ma=r.phien.slice(0,8);r.ai_tra_loi=r.nhan_vien_nhan?'nhân viên':'bot';r.can=r.can_ho_tro?('còn '+r.can_ho_tro+' yêu cầu'):''});
 bang('ph',['ma','lan_cuoi','so_tin','ai_tra_loi','can'],['Cuộc','Lần cuối','Số tin','Đang trả lời','Cần nhân viên'],d.phien,(r,td)=>{const b=o('button','Xem');b.onclick=()=>moPhien(r.phien);td.appendChild(b)})};
async function taiCauHoiMoi(){const d=await goi('/api/cau_hoi_moi');const t=document.getElementById('chm');t.replaceChildren();
 const h=o('tr');['Số','Lúc','Câu khách hỏi','Nhân viên trả lời','Loại câu hỏi','Sản phẩm','Trạng thái','Việc'].forEach(x=>h.appendChild(o('th',x)));t.appendChild(h);
 d.cau_hoi_moi.forEach(r=>{const tr=o('tr');[r.id,r.luc,r.cau_hoi,r.tra_loi_nhan_vien].forEach(x=>tr.appendChild(o('td',x)));
  const sl=o('select');d.cac_loai.forEach(x=>{const op=o('option',x);op.value=x;if(x===r.loai)op.selected=true;sl.appendChild(op)});
  const ss=o('select');const k=o('option','không');k.value='';ss.appendChild(k);Object.entries(d.san_pham).forEach(([m,ten])=>{const op=o('option',m+' '+ten);op.value=m;if(m===r.ma_sp)op.selected=true;ss.appendChild(op)});
  const c1=o('td');c1.appendChild(sl);const c2=o('td');c2.appendChild(ss);tr.append(c1,c2,o('td',r.trang_thai));const td=o('td');
  if(r.trang_thai==='chờ duyệt'){const b=o('button','Đưa vào dữ liệu train');b.onclick=async()=>{const k=await goi('/api/duyet',{id:r.id,loai:sl.value,ma_sp:ss.value,dua_vao:true});if(k.loi)alert('Lỗi: '+k.loi);taiCauHoiMoi()};
   const b2=o('button','Bỏ');b2.className='phu';b2.onclick=async()=>{await goi('/api/duyet',{id:r.id,dua_vao:false});taiCauHoiMoi()};td.append(b,b2)}
  tr.appendChild(td);t.appendChild(tr)});
 const s=await goi('/api/thong_ke');tk.textContent=Object.entries(s.file||{}).map(([f,c])=>f+': '+Object.entries(c).map(([a,b])=>a+' '+b).join(', ')).join(' · ')}
const taiCu2=tai;
tai=async function(){await taiCu2();await taiCauHoiMoi();demSo()};
function demSo(){const n=id=>Math.max(0,document.getElementById(id).rows.length-1);so_ph.textContent=n('ph');so_ht.textContent=n('ht');so_don.textContent=n('don');so_chm.textContent=n('chm')}
tai();
setInterval(()=>{if(mo)taiPhien()},3000);
</script>"""



TRANG_MCP = """<!doctype html><meta charset=utf-8><title>HoaBien MCP</title><style>
:root{--nen:#eef6fd;--the:#ffffff;--vien:#cfe3f5;--chinh:#1f6fb5;--dam:#0f3d66;--nhat:#e3f1fc;--chu:#12324d;--mo:#5a7a96;--xanh-la:#1b8a5a;--do:#c0392b}
*{box-sizing:border-box}body{margin:0;background:linear-gradient(180deg,#f5faff 0,var(--nen) 100%);color:var(--chu);
font:500 15px/1.55 "Segoe UI",Roboto,"Helvetica Neue",Arial,sans-serif;min-height:100vh}
a{color:var(--chinh);font-weight:700;text-decoration:none}a:hover{text-decoration:underline}
h1,h2,h3,h4{color:var(--dam);font-weight:800;letter-spacing:.2px;margin:0}
.dau{background:var(--the);border-bottom:1px solid var(--vien);box-shadow:0 2px 10px rgba(31,111,181,.06)}
.dau .trong{max-width:1180px;margin:0 auto;padding:14px 24px;display:flex;align-items:center;gap:14px}
.logo{width:42px;height:42px;border-radius:12px;background:linear-gradient(135deg,#4aa3ea,#1f6fb5);color:#fff;font-weight:900;display:grid;place-items:center;font-size:17px;box-shadow:0 4px 12px rgba(31,111,181,.3)}
.ten h1{font-size:19px}.ten p{margin:0;color:var(--mo);font-size:13px;font-weight:600}
.dau nav{margin-left:auto;display:flex;gap:8px}
.dau nav a{padding:8px 14px;border-radius:10px;background:var(--nhat);font-size:13.5px}
.dau nav a.dang{background:var(--chinh);color:#fff}
.khung{max-width:1180px;margin:0 auto;padding:22px 24px 40px}
.the{background:var(--the);border:1px solid var(--vien);border-radius:16px;padding:18px 20px;margin-bottom:18px;box-shadow:0 6px 22px rgba(18,50,77,.05)}
.the h3{font-size:16px;margin-bottom:12px;display:flex;align-items:center;gap:8px}
.the h3 small{font-weight:600;color:var(--mo);font-size:12.5px}
.so-lieu{display:grid;grid-template-columns:repeat(4,1fr);gap:14px;margin-bottom:18px}
.o-so{background:var(--the);border:1px solid var(--vien);border-radius:14px;padding:14px 16px}
.o-so b{display:block;font-size:26px;color:var(--chinh);font-weight:900}.o-so span{color:var(--mo);font-weight:700;font-size:13px}
table{border-collapse:separate;border-spacing:0;width:100%;font-size:13.5px}
th{background:var(--nhat);color:var(--dam);font-weight:800;text-align:left;padding:9px 10px;border-bottom:1px solid var(--vien)}
th:first-child{border-top-left-radius:10px}th:last-child{border-top-right-radius:10px}
td{padding:8px 10px;border-bottom:1px solid #e6f0f9;vertical-align:top;font-weight:500}
tr:hover td{background:#f7fbff}
button{font:700 13px "Segoe UI",Roboto,Arial,sans-serif;border:0;border-radius:9px;padding:7px 12px;margin:2px 4px 2px 0;cursor:pointer;background:var(--chinh);color:#fff}
button:hover{background:#185d98}button.phu{background:var(--nhat);color:var(--dam)}button.phu:hover{background:#cfe6fa}
input,select{font:600 14px "Segoe UI",Roboto,Arial,sans-serif;color:var(--chu);border:1px solid var(--vien);border-radius:10px;padding:8px 11px;background:#fff;outline:none}
input:focus,select:focus{border-color:#4aa3ea;box-shadow:0 0 0 3px rgba(74,163,234,.18)}
.ghi-chu{color:var(--mo);font-size:13px;font-weight:600}.canh-bao{color:var(--do);font-size:13px;font-weight:700}
.cuon{max-height:360px;overflow:auto}
</style>
<body><div class=dau><div class=trong><div class=logo>HB</div><div class=ten><h1>Máy chủ MCP của HoaBien</h1><p>Các công cụ và tài nguyên mô hình cung cấp cho backend và trang chat</p></div>
<nav><a href="/">Trang chat</a><a href="/admin">Quản trị</a><a href="/mcp" class=dang>Máy chủ MCP</a></nav></div></div>
<div class=khung>
<div class=the><h3 id=dc>Đang đọc máy chủ MCP</h3><p class=ghi-chu style="margin:0">Danh sách lấy trực tiếp từ máy chủ MCP bằng hai lệnh tools/list và resources/list của giao thức MCP. Trang chat và trang quản trị đều gọi trợ lý qua các công cụ này.</p></div>
<div class=the><h3>Công cụ</h3><table id=cc></table></div>
<div class=the><h3>Tài nguyên</h3><table id=tn></table></div>
</div>
<script>
const o=(tag,txt)=>{const e=document.createElement(tag);if(txt!==undefined)e.textContent=txt;return e};
(async()=>{const r=await fetch('/api/mcp',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});const d=await r.json();
 if(d.loi){dc.textContent='Lỗi: '+d.loi;return}
 dc.textContent='Địa chỉ '+d.dia_chi+' · '+d.cong_cu.length+' công cụ · '+d.tai_nguyen.length+' tài nguyên';
 const ve=(t,ten,rows,k)=>{const h=o('tr');ten.forEach(x=>h.appendChild(o('th',x)));t.appendChild(h);
  rows.forEach((x,i)=>{const tr=o('tr');tr.appendChild(o('td',i+1));k.forEach((c,j)=>{const td=o('td',x[c]);if(j===0)td.style.fontWeight='800';tr.appendChild(td)});t.appendChild(tr)})};
 ve(cc,['Số','Tên công cụ','Việc nó làm'],d.cong_cu,['ten','mo_ta']);ve(tn,['Số','Địa chỉ','Nội dung'],d.tai_nguyen,['uri','mo_ta'])})();
</script>"""


def web(args):
    may_chu = tao_mcp(args)
    threading.Thread(target=chay_mcp, args=(may_chu,), daemon=True).start()
    time.sleep(1.5)
    duong = {"/chat": lambda d: ("tu_van", {"cau_hoi": str(d["cau_hoi"]), "phien": str(d.get("phien", "mac_dinh"))[:64]}),
             "/api/quan_tri": lambda d: ("xem_quan_tri", {}),
             "/api/doi_gia": lambda d: ("doi_gia", {"ma_sp": str(d["ma_sp"]), "gia": str(d["gia"])[:200]}),
             "/api/trang_thai": lambda d: ("doi_trang_thai", {"bang": str(d["bang"]), "id": int(d["id"]),
                                                              "trang_thai": str(d["trang_thai"])}),
             "/api/cac_phien": lambda d: ("danh_sach_cuoc_tro_chuyen", {}),
             "/api/xem_phien": lambda d: ("xem_cuoc_tro_chuyen", {"phien": str(d["phien"])[:64]}),
             "/api/nhan": lambda d: ("nhan_vien_nhan", {"phien": str(d["phien"])[:64], "nhan": bool(d.get("nhan", True))}),
             "/api/nhan_vien_gui": lambda d: ("nhan_vien_tra_loi", {"phien": str(d["phien"])[:64],
                                                                    "noi_dung": str(d["noi_dung"])[:1000]}),
             "/api/tin_moi": lambda d: ("tin_nhan_vien_moi", {"phien": str(d["phien"])[:64], "sau_id": int(d.get("sau_id", 0))}),
             "/api/cau_hoi_moi": lambda d: ("danh_sach_cau_hoi_moi", {}),
             "/api/duyet": lambda d: ("duyet_cau_hoi_moi", {"id": int(d["id"]), "loai": str(d.get("loai", ""))[:40],
                                                            "ma_sp": str(d.get("ma_sp", ""))[:10],
                                                            "dua_vao_train": bool(d.get("dua_vao", True))}),
             "/api/thong_ke": lambda d: ("thong_ke_du_lieu", {})}
    cua_khach = {"/chat", "/api/tin_moi"}  # trang chat của khách không cần mật khẩu, mọi đường còn lại cần
    mat_khau = lay_mat_khau()
    import base64
    import hmac
    print("Trang quản trị cần đăng nhập: tên quantri, mật khẩu trong file mat_khau_quan_tri.txt")

    # Giao diện React đã build nằm ở frontend/dist. Chưa build thì dùng ba trang HTML viết sẵn ở trên.
    thu_muc_dist = os.path.join(os.path.dirname(os.path.abspath(__file__)), "frontend", "dist")
    co_dist = os.path.isfile(os.path.join(thu_muc_dist, "index.html"))
    print("Giao diện:", "React trong frontend/dist" if co_dist else "trang HTML viết sẵn, chưa build frontend")
    # Khi chạy dev bằng Vite ở cổng 5173, đặt HOABIEN_DEV=1 để bật CORS cho nguồn đó.
    nguon_dev = os.environ.get("HOABIEN_DEV_ORIGIN", "http://localhost:5173") if os.environ.get("HOABIEN_DEV") == "1" else ""
    KIEU_TEP = {".js": "text/javascript", ".css": "text/css", ".svg": "image/svg+xml", ".png": "image/png", ".jpg": "image/jpeg",
                ".ico": "image/x-icon", ".woff2": "font/woff2", ".woff": "font/woff", ".json": "application/json", ".html": "text/html"}

    class Xu(BaseHTTPRequestHandler):
        def gui(self, ma, kieu, nd):
            self.send_response(ma)
            self.send_header("Content-Type", kieu if kieu.startswith(("image/", "font/")) else kieu + "; charset=utf-8")
            if nguon_dev:
                self.send_header("Access-Control-Allow-Origin", nguon_dev)
                self.send_header("Access-Control-Allow-Credentials", "true")
                self.send_header("Vary", "Origin")
            self.end_headers()
            self.wfile.write(nd if isinstance(nd, bytes) else nd.encode("utf-8"))

        def log_message(self, *a):
            pass

        def da_dang_nhap(self):
            h = self.headers.get("Authorization", "")
            if not h.startswith("Basic "):
                return False
            try:
                ten, _, mk = base64.b64decode(h[6:]).decode("utf-8").partition(":")
            except ValueError:
                return False
            return hmac.compare_digest(ten.encode(), b"quantri") and hmac.compare_digest(mk.encode(), mat_khau.encode())

        def doi_dang_nhap(self):
            self.send_response(401)
            self.send_header("WWW-Authenticate", 'Basic realm="HoaBien quan tri", charset="UTF-8"')
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.end_headers()
            self.wfile.write("Cần đăng nhập trang quản trị.".encode("utf-8"))

        def do_OPTIONS(self):
            self.send_response(204)
            if nguon_dev:
                self.send_header("Access-Control-Allow-Origin", nguon_dev)
                self.send_header("Access-Control-Allow-Credentials", "true")
                self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
                self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization")
            self.end_headers()

        def gui_dist(self, duong):
            """Gửi một tệp trong frontend/dist, chặn đường dẫn đi ra ngoài thư mục."""
            p = os.path.realpath(os.path.join(thu_muc_dist, duong.lstrip("/")))
            if not p.startswith(os.path.realpath(thu_muc_dist) + os.sep) or not os.path.isfile(p):
                return self.gui(404, "text/plain", "không có")
            with open(p, "rb") as f:
                return self.gui(200, KIEU_TEP.get(os.path.splitext(p)[1].lower(), "application/octet-stream"), f.read())

        def do_GET(self):
            duong_goc = self.path.split("?", 1)[0]
            if co_dist and duong_goc.startswith("/assets/"):
                return self.gui_dist(duong_goc)
            if self.path.startswith("/anh/"):
                ten = os.path.basename(self.path[5:])
                p = os.path.join(args.data, "anh", ten)
                if ten.lower().endswith((".png", ".jpg", ".jpeg")) and os.path.isfile(p):
                    with open(p, "rb") as f:
                        return self.gui(200, "image/png" if ten.lower().endswith(".png") else "image/jpeg", f.read())
                return self.gui(404, "text/plain", "không có")
            if self.path.startswith(("/admin", "/mcp")):
                if not self.da_dang_nhap():
                    return self.doi_dang_nhap()
                if co_dist:
                    return self.gui_dist("index.html")
                return self.gui(200, "text/html", TRANG_MCP if self.path.startswith("/mcp") else TRANG_QUAN_TRI)
            if co_dist:
                if duong_goc != "/" and os.path.isfile(os.path.join(thu_muc_dist, duong_goc.lstrip("/"))):
                    return self.gui_dist(duong_goc)
                return self.gui_dist("index.html")
            self.gui(200, "text/html", TRANG)

        def do_POST(self):
            if self.path not in cua_khach and not self.da_dang_nhap():
                return self.doi_dang_nhap()
            if self.path == "/api/mcp":
                try:
                    kq = asyncio.run(thong_tin_mcp())
                except Exception as loi:
                    kq = {"loi": str(loi)}
                return self.gui(200, "application/json", json.dumps(kq, ensure_ascii=False))
            if self.path not in duong or "application/json" not in self.headers.get("Content-Type", ""):
                return self.gui(404, "text/plain", "không có")
            n = min(int(self.headers.get("Content-Length", 0)), 4000)
            try:
                cong_cu, tham_so = duong[self.path](json.loads(self.rfile.read(n) or b"{}"))
            except (ValueError, KeyError, TypeError):
                return self.gui(400, "text/plain", "dữ liệu sai")
            try:
                kq = asyncio.run(goi_mcp(cong_cu, tham_so))
            except Exception as loi:
                print("Lỗi gọi MCP:", loi)
                kq = {"tra_loi": "Dạ hệ thống đang lỗi, anh chị thử lại sau ạ.", "loi": "MCP"}
            self.gui(200, "application/json", json.dumps(kq, ensure_ascii=False))

    print("Trang chat:      http://127.0.0.1:8000")
    print("Trang quản trị:  http://127.0.0.1:8000/admin")
    print("Trang xem MCP:   http://127.0.0.1:8000/mcp")
    print("Bấm Ctrl+C để dừng.")
    HTTPServer(("127.0.0.1", 8000), Xu).serve_forever()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("lenh", choices=["chuan_hoa", "so_sanh", "toi_uu", "train", "so", "chat", "web", "mcp", "dong_goi", "do_tai"])
    ap.add_argument("--so-tin", type=int, default=1000)
    ap.add_argument("--data", default="du_lieu")
    ap.add_argument("--thuat-toan", choices=["ket_hop", "xgb", "logreg"], default="ket_hop")
    ap.add_argument("--chi-phan-loai", action="store_true", help="chỉ train hai bộ phân loại, giữ Transformer đang có")
    ap.add_argument("--vong", type=int, default=15)
    ap.add_argument("--cach", choices=["viet", "mau"], default="viet")
    ap.add_argument("--khong-kheo", action="store_true", help="tắt lớp làm khéo khi chạy chat, web")
    a = ap.parse_args()
    {"chuan_hoa": chuan_hoa_lenh, "so_sanh": so_sanh, "train": train, "so": cham,
     "chat": chat, "web": web, "mcp": mcp, "dong_goi": dong_goi,
     "toi_uu": toi_uu, "do_tai": do_tai}[a.lenh](a)


if __name__ == "__main__":
    import hoabien_tu_van  # để file .joblib ghi đúng tên module, nạp lại từ notebook hay PyCharm đều được
    hoabien_tu_van.main()
