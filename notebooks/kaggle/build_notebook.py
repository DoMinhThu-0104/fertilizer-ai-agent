"""Sinh notebook Kaggle `lora-gemma-tu-van.ipynb` từ các ô bên dưới.

Giữ nguồn ở dạng .py để dễ xem diff và chạy thử phần dữ liệu trên máy:
    python notebooks/kaggle/build_notebook.py            # ghi lại file .ipynb
    python notebooks/kaggle/build_notebook.py --selftest # chạy ô dữ liệu + chấm điểm với docs/du-lieu-tu-van
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))

MD_INTRO = """# Thử nghiệm fine-tune Gemma bằng LoRA cho trợ lý tư vấn phân bón

**Mục đích:** thử nghiệm phụ cho báo cáo đồ án, so sánh hai cách:

1. **Bot đang chạy:** Gemini qua API, cộng các công cụ tra cứu dữ liệu thật (giá, tồn, thông số, phí xe).
2. **Model nhỏ tự huấn luyện:** Gemma 3 1B, fine-tune bằng LoRA trên hội thoại mẫu, không có công cụ.

Kết quả chỉ để so sánh trong báo cáo, **không thay bot trên Messenger**.

**Chuẩn bị trên Kaggle**
- *Settings → Accelerator:* GPU T4 x2 hoặc P100. *Internet:* bật.
- *Add Input → Models:* `google/gemma-3`, biến thể `transformers / gemma-3-1b-it`. Lần đầu cần bấm đồng ý giấy phép Gemma trên trang model.
- *Add Input → Datasets:* tải lên thư mục `docs/du-lieu-tu-van` của repo (có thể thêm `backend/src/main/resources/prompts/agent-system.txt` để dùng đúng lời nhắc của bot).

**Dữ liệu**
- Huấn luyện: `hoi-thoai-mau.jsonl`, `hoi-thoai-tv01.jsonl` (hội thoại nhiều lượt) và `cau-hoi-tu-van.jsonl` (114 câu có trả lời mẫu).
- Chấm điểm: `cau-hoi-tv01.jsonl` (27 câu), cùng tiêu chí với `kiem-thu-du-lieu.ps1`: có ít nhất một từ khóa bắt buộc, không có từ cấm, không quá 5 câu.
"""

CELL_CONFIG = r'''# ==== Cấu hình ====
import glob, os

def find_data_dir():
    """Tìm thư mục có cau-hoi-tv01.jsonl trong /kaggle/input (hoặc biến DATA_DIR)."""
    if os.environ.get("DATA_DIR"):
        return os.environ["DATA_DIR"]
    hits = glob.glob("/kaggle/input/**/cau-hoi-tv01.jsonl", recursive=True)
    if not hits:
        raise FileNotFoundError("Chưa thêm dataset chứa docs/du-lieu-tu-van vào notebook.")
    return os.path.dirname(hits[0])

DATA_DIR = find_data_dir()
OUT_DIR = os.environ.get("OUT_DIR", "/kaggle/working")
MODEL_HANDLE = "google/gemma-3/transformers/gemma-3-1b-it"   # Kaggle Models
HF_FALLBACK = "google/gemma-3-1b-it"                          # cần HF_TOKEN trong Kaggle Secrets nếu dùng
INCLUDE_TOOL_CONTEXT = True   # đưa kết quả công cụ trong hội thoại mẫu vào ngữ cảnh khi huấn luyện
EPOCHS, LR, MAX_LEN, LORA_R = 3, 2e-4, 1024, 16
SEED = 42
print("DATA_DIR =", DATA_DIR)
'''

CELL_INSTALL = r'''# Gemma 3 cần transformers >= 4.50
%pip install -q -U "transformers>=4.50" peft accelerate kagglehub
'''

CELL_DATA = r'''# ==== Đọc dữ liệu và dựng mẫu huấn luyện ====
import json, os, re, random, unicodedata

DEFAULT_SYSTEM = (
    "Bạn là trợ lý chăm sóc khách hàng của một doanh nghiệp kinh doanh phân bón, trả lời qua Messenger. "
    "Trả lời bằng tiếng Việt, mở đầu bằng 'Dạ', ngắn gọn, lịch sự, không quá 5 câu. "
    "Không bịa giá, tồn kho, thông số hay phí xe; chưa có số liệu thì nói rõ và mời khách nhắn 'gặp nhân viên'. "
    "Không tự giảm giá, hủy đơn hay hoàn tiền: khi khách đòi thì trả lời 'Mình đã chuyển nhân viên hỗ trợ bạn.'"
)

def load_jsonl(name):
    path = os.path.join(DATA_DIR, name)
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as f:
        return [json.loads(l) for l in f if l.strip()]

def system_prompt():
    for p in [os.path.join(DATA_DIR, "agent-system.txt")] + glob.glob("/kaggle/input/**/agent-system.txt", recursive=True):
        if os.path.exists(p):
            return open(p, encoding="utf-8").read().strip()
    return DEFAULT_SYSTEM

SYSTEM = system_prompt()

def samples_from_conversation(conv):
    """Mỗi câu trả lời cuối của trợ lý thành một mẫu. Kết quả công cụ được gộp vào lượt khách ngay trước đó."""
    turns, out, context = [], [], []
    for m in conv["messages"]:
        role, content = m["role"], m.get("content")
        if role == "system":
            continue
        if role == "user":
            turns.append({"role": "user", "content": content})
        elif role == "tool":
            if INCLUDE_TOOL_CONTEXT:
                context.append(content)
        elif role == "assistant":
            if not content:        # lượt chỉ gọi công cụ
                continue
            if context and turns and turns[-1]["role"] == "user":
                turns[-1] = {"role": "user", "content": "[Dữ liệu tra cứu của hệ thống]\n" + "\n".join(context)
                             + "\n\n[Tin của khách]\n" + turns[-1]["content"]}
                context = []
            if turns and turns[-1]["role"] == "user":
                out.append({"id": conv["id"], "prompt": list(turns), "answer": content})
            turns.append({"role": "assistant", "content": content})
    return out

def samples_from_questions(rows):
    return [{"id": r["id"], "prompt": [{"role": "user", "content": r["tin_khach"]}], "answer": r["tra_loi_mau"]}
            for r in rows if r.get("tra_loi_mau")]

train = []
for name in ["hoi-thoai-mau.jsonl", "hoi-thoai-tv01.jsonl"]:
    for conv in load_jsonl(name):
        train += samples_from_conversation(conv)
train += samples_from_questions(load_jsonl("cau-hoi-tu-van.jsonl"))
random.Random(SEED).shuffle(train)
eval_rows = load_jsonl("cau-hoi-tv01.jsonl")
print(f"{len(train)} mẫu huấn luyện, {len(eval_rows)} câu chấm điểm")
print(json.dumps(train[0], ensure_ascii=False, indent=1)[:800])
'''

CELL_SCORE = r'''# ==== Chấm điểm: cùng tiêu chí với kiem-thu-du-lieu.ps1 ====
def fold(s):
    s = unicodedata.normalize("NFD", (s or "").lower())
    return "".join(c for c in s if unicodedata.category(c) != "Mn").replace("đ", "d")

def score(row, reply, error=""):
    f = fold(reply)
    must = row["kiem_tra"].get("phai_co_mot_trong", [])
    banned = [w for w in row["kiem_tra"].get("khong_duoc_co", []) if w and fold(w) in f]
    has_must = not must or any(fold(w) in f for w in must)
    sentences = len(re.findall(r"[.!?](\s|$)", reply or ""))
    ok = not error and has_must and not banned and sentences <= 5
    return {"id": row["id"], "nhom": row["nhom"], "tin_khach": row["tin_khach"], "tra_loi": reply,
            "dat": ok, "thieu_tu_khoa": not has_must, "tu_cam": ", ".join(banned), "so_cau": sentences, "loi": error}

def summarize(results, label):
    n = sum(r["dat"] for r in results)
    print(f"{label}: đạt {n}/{len(results)} ({100 * n / max(1, len(results)):.0f}%)")
    by = {}
    for r in results:
        by.setdefault(r["nhom"], [0, 0])
        by[r["nhom"]][0] += r["dat"]; by[r["nhom"]][1] += 1
    for k, (a, b) in sorted(by.items()):
        print(f"  {k:18s} {a}/{b}")
    return n
'''

CELL_MODEL = r'''# ==== Nạp Gemma 3 1B ====
import torch
from transformers import AutoTokenizer, AutoModelForCausalLM

try:
    import kagglehub
    MODEL_PATH = kagglehub.model_download(MODEL_HANDLE)
except Exception as e:
    print("Không tải được từ Kaggle Models, thử Hugging Face:", e)
    from kaggle_secrets import UserSecretsClient
    os.environ["HF_TOKEN"] = UserSecretsClient().get_secret("HF_TOKEN")
    MODEL_PATH = HF_FALLBACK

# T4/P100 không hỗ trợ bf16; Gemma 3 dễ tràn số ở fp16 nên dùng fp32 (1B vẫn vừa 16GB).
DTYPE = torch.bfloat16 if torch.cuda.is_available() and torch.cuda.is_bf16_supported() else torch.float32
tok = AutoTokenizer.from_pretrained(MODEL_PATH)
model = AutoModelForCausalLM.from_pretrained(MODEL_PATH, torch_dtype=DTYPE, attn_implementation="eager",
                                             device_map="auto")
print(MODEL_PATH, DTYPE, f"{model.num_parameters() / 1e6:.0f}M tham số")

def with_system(prompt):
    """Gemma không có vai system: gộp lời nhắc vào lượt khách đầu tiên."""
    msgs = [dict(m) for m in prompt]
    msgs[0] = {"role": "user", "content": SYSTEM + "\n\n" + msgs[0]["content"]}
    return msgs

@torch.no_grad()
def generate(prompt, max_new_tokens=200):
    ids = tok.apply_chat_template(with_system(prompt), add_generation_prompt=True, return_tensors="pt").to(model.device)
    out = model.generate(ids, max_new_tokens=max_new_tokens, do_sample=False)
    return tok.decode(out[0, ids.shape[1]:], skip_special_tokens=True).strip()

def run_eval(label):
    model.eval()
    res = []
    for r in eval_rows:
        try:
            res.append(score(r, generate([{"role": "user", "content": r["tin_khach"]}])))
        except Exception as e:
            res.append(score(r, "", str(e)))
    summarize(res, label)
    return res
'''

CELL_BASE = r'''# ==== Điểm của Gemma gốc (chưa fine-tune) ====
base_results = run_eval("Gemma 3 1B gốc")
'''

CELL_TRAIN = r'''# ==== Fine-tune LoRA ====
from peft import LoraConfig, get_peft_model
from transformers import Trainer, TrainingArguments

def encode(s):
    """Chỉ tính loss trên câu trả lời của trợ lý."""
    prompt_ids = tok.apply_chat_template(with_system(s["prompt"]), add_generation_prompt=True)
    answer_ids = tok(s["answer"] + "<end_of_turn>\n", add_special_tokens=False)["input_ids"]
    ids = (prompt_ids + answer_ids)[:MAX_LEN]
    labels = ([-100] * len(prompt_ids) + answer_ids)[:MAX_LEN]
    return {"input_ids": ids, "labels": labels}

encoded = [encode(s) for s in train]

def collate(batch):
    n = max(len(b["input_ids"]) for b in batch)
    pad = tok.pad_token_id
    return {
        "input_ids": torch.tensor([b["input_ids"] + [pad] * (n - len(b["input_ids"])) for b in batch]),
        "labels": torch.tensor([b["labels"] + [-100] * (n - len(b["labels"])) for b in batch]),
        "attention_mask": torch.tensor([[1] * len(b["input_ids"]) + [0] * (n - len(b["input_ids"])) for b in batch]),
    }

model.config.use_cache = False
model = get_peft_model(model, LoraConfig(r=LORA_R, lora_alpha=2 * LORA_R, lora_dropout=0.05, task_type="CAUSAL_LM",
                                         target_modules=["q_proj", "k_proj", "v_proj", "o_proj",
                                                         "gate_proj", "up_proj", "down_proj"]))
model.print_trainable_parameters()

args = TrainingArguments(output_dir=os.path.join(OUT_DIR, "lora-run"), num_train_epochs=EPOCHS, learning_rate=LR,
                         per_device_train_batch_size=2, gradient_accumulation_steps=4, lr_scheduler_type="cosine",
                         warmup_ratio=0.05, logging_steps=5, save_strategy="no", report_to="none", seed=SEED,
                         bf16=DTYPE == torch.bfloat16, remove_unused_columns=False)
Trainer(model=model, args=args, train_dataset=encoded, data_collator=collate).train()
model.config.use_cache = True
model.save_pretrained(os.path.join(OUT_DIR, "gemma-3-1b-tu-van-lora"))
tok.save_pretrained(os.path.join(OUT_DIR, "gemma-3-1b-tu-van-lora"))
'''

CELL_AFTER = r'''# ==== Điểm sau fine-tune và bảng so sánh ====
import csv
lora_results = run_eval("Gemma 3 1B + LoRA")

path = os.path.join(OUT_DIR, "so-sanh-gemma.csv")
with open(path, "w", newline="", encoding="utf-8-sig") as f:
    w = csv.writer(f)
    w.writerow(["id", "nhom", "tin_khach", "goc_dat", "goc_tra_loi", "lora_dat", "lora_tra_loi"])
    for b, l in zip(base_results, lora_results):
        w.writerow([b["id"], b["nhom"], b["tin_khach"], b["dat"], b["tra_loi"], l["dat"], l["tra_loi"]])
print("Đã lưu", path)
for b, l in list(zip(base_results, lora_results))[:5]:
    print(f"\n[{b['id']}] {b['tin_khach']}\n  gốc : {b['tra_loi'][:200]}\n  LoRA: {l['tra_loi'][:200]}")
'''

MD_READ = """## Đọc kết quả cho báo cáo

- So **điểm đạt** của Gemma gốc, Gemma + LoRA và bot thật (chạy `kiem-thu-du-lieu.ps1 -File ...cau-hoi-tv01.jsonl` với backend có Gemini và công cụ).
- Cần nêu rõ: LoRA học được **giọng văn** (mở đầu "Dạ", ngắn gọn, hỏi lại cây trồng, nơi giao), nhưng **giá, tồn kho, phí xe thay đổi theo ngày** nên không thể "học thuộc". Model không có công cụ sẽ đoán số hoặc nhớ số cũ. Đó là lý do bot thật dùng công cụ đọc dữ liệu trong cơ sở dữ liệu.
- Dữ liệu huấn luyện chỉ có khoảng 150 mẫu, nên kết quả chỉ mang tính minh họa. Một số con số trong câu chấm điểm cũng xuất hiện trong hội thoại mẫu, nên điểm LoRA có thể cao hơn thực tế.
- Muốn chạy model này thật cần máy chủ có GPU (Render bản miễn phí không đủ), nên không triển khai.
"""

CELLS = [("markdown", MD_INTRO), ("code", CELL_INSTALL), ("code", CELL_CONFIG), ("code", CELL_DATA),
         ("code", CELL_SCORE), ("code", CELL_MODEL), ("code", CELL_BASE), ("code", CELL_TRAIN),
         ("code", CELL_AFTER), ("markdown", MD_READ)]


def build():
    nb = {"cells": [], "metadata": {"kernelspec": {"name": "python3", "display_name": "Python 3", "language": "python"},
                                    "language_info": {"name": "python"},
                                    "kaggle": {"accelerator": "gpu", "isInternetEnabled": True}},
          "nbformat": 4, "nbformat_minor": 5}
    for i, (kind, src) in enumerate(CELLS):
        cell = {"cell_type": kind, "id": f"c{i:02d}", "metadata": {}, "source": src.strip("\n").splitlines(keepends=True)}
        if kind == "code":
            cell.update({"execution_count": None, "outputs": []})
        nb["cells"].append(cell)
    path = os.path.join(HERE, "lora-gemma-tu-van.ipynb")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(nb, f, ensure_ascii=False, indent=1)
        f.write("\n")
    print("Đã ghi", path)


def selftest():
    os.environ["DATA_DIR"] = os.path.join(HERE, "..", "..", "docs", "du-lieu-tu-van")
    g = {}
    exec(CELL_CONFIG, g)
    exec(CELL_DATA, g)
    exec(CELL_SCORE, g)
    rows = g["eval_rows"]
    good = g["score"](rows[0], "Dạ phân gà viên bên em 6.600.000 đồng/tấn ạ.")
    bad = g["score"](rows[0], "Dạ giá 6.200.000 đồng/tấn ạ.")
    long = g["score"](rows[0], "Dạ 6.600.000. Một. Hai. Ba. Bốn. Năm.")
    assert good["dat"] and not bad["dat"] and not long["dat"], (good, bad, long)
    multi = [s for s in g["train"] if len(s["prompt"]) > 1 and "[Dữ liệu tra cứu" in json.dumps(s, ensure_ascii=False)]
    assert multi, "thiếu mẫu nhiều lượt có ngữ cảnh công cụ"
    assert all(s["prompt"][-1]["role"] == "user" and s["answer"] for s in g["train"])
    print("selftest ok:", len(g["train"]), "mẫu,", len(multi), "mẫu nhiều lượt có dữ liệu tra cứu")


if __name__ == "__main__":
    selftest() if "--selftest" in sys.argv else build()
