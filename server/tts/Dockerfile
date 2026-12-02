# Self-hosted text-to-speech for Thodar, on the server's own CPU (no GPU, no API key, nothing leaves the server).
# Facebook MMS-TTS (VITS) covers Tamil and English; small enough to run on a 2-core ARM instance.
FROM python:3.11-slim
ENV PYTHONUNBUFFERED=1 HF_HOME=/models TRANSFORMERS_NO_ADVISORY_WARNINGS=1
# CPU-only Torch (no CUDA) keeps the image small; transformers provides the VITS model.
RUN pip install --no-cache-dir \
      --extra-index-url https://download.pytorch.org/whl/cpu \
      "torch==2.4.1" "transformers==4.44.2" "numpy<2.3"
WORKDIR /app
COPY app.py .
EXPOSE 9100
# First start downloads ~300 MB of models, so allow a long warm-up before health checks fail.
HEALTHCHECK --interval=30s --timeout=5s --start-period=1200s --retries=3 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:9100/health', timeout=4)"
CMD ["python", "app.py"]
