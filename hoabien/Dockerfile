# Máy chủ HoaBien (mô hình tự train) để backend gọi qua mạng, có khóa. Xem may_chu_mang.py
FROM python:3.12-slim
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 && rm -rf /var/lib/apt/lists/*
COPY requirements-mang.txt .
RUN pip install --no-cache-dir -r requirements-mang.txt
COPY hoabien_tu_van.py may_chu_mang.py ./
COPY du_lieu du_lieu
COPY hoabien_model hoabien_model
RUN useradd --system app && chown -R app /app
USER app
# Máy chỉ có 512 MB RAM
ENV PYTHONUTF8=1 OMP_NUM_THREADS=1 MALLOC_ARENA_MAX=2
CMD ["python", "may_chu_mang.py"]
