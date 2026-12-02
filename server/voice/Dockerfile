# syntax=docker/dockerfile:1
# Thodar's own voice: hearing (IndicConformer Tamil + Parakeet English) and speaking (indic-tiny-tts Tamil + English)
# on this server's CPU. No API key, no per-call cost, nothing leaves the server. ~1 GB of models, baked into the image.
FROM python:3.11-slim
ENV PYTHONUNBUFFERED=1 VOICE_MODELS=/models
RUN pip install --no-cache-dir "onnxruntime==1.32.0" "sherpa-onnx==2.0.3" "numpy<2.3" "huggingface_hub==0.36.0" \
 && apt-get update && apt-get install -y --no-install-recommends curl bzip2 ca-certificates && rm -rf /var/lib/apt/lists/*
# Models pinned to exact revisions, so a rebuild never changes the voice by surprise.
RUN python - <<'PY'
from huggingface_hub import snapshot_download as d
d("sulabhkatiyar/indic-tiny-tts-tamil", revision="a78efe12310c05fdf5639be7b6896fce89fd96c8", local_dir="/models/tts-ta", ignore_patterns=["*.safetensors", "assets/*", "samples/*"])
d("sulabhkatiyar/indic-tiny-tts-english", revision="eea5d4a578c0f18173825a037487cf9c47ed4247", local_dir="/models/tts-en", ignore_patterns=["*.safetensors", "assets/*", "samples/*"])
d("csndhanasekar/sherpa-onnx-indicconformer-ta-int8", revision="a41ba03ed8e489eda5e108cb49099b7c9cf83e8b", local_dir="/models/stt-ta")
PY
RUN curl -fsSL https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8.tar.bz2 | tar xj -C /models \
 && mv /models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8 /models/stt-en && rm -rf /models/stt-en/test_wavs
WORKDIR /app
COPY app.py .
EXPOSE 9200
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:9200/health', timeout=4)"
CMD ["python", "app.py"]
