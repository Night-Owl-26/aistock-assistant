"""Self-hosted text-to-speech for Thodar, on the server's own CPU (no GPU, no API key, nothing leaves the server).

POST /speak {text, language: "ta-IN"|"en-IN"} -> {audio: base64 WAV (16-bit PCM mono), rate, took, model}.
GET  /health -> {ok, models, ready}.

Uses Facebook MMS-TTS (VITS) — a small model per language that covers Tamil and English and runs on a CPU.
Only reachable inside the Docker network (the Thodar API calls it, and falls back to Sarvam/Gemini if this is
unavailable or slow), so one owned voice serves the whole app without per-call limits.
"""
import base64, io, json, os, threading, time, wave

import numpy as np
import torch
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
from transformers import AutoTokenizer, VitsModel

CPUS = max(1, os.cpu_count() or 1)
torch.set_num_threads(CPUS)

# One small VITS model per language. Override with env (e.g. a fine-tuned "Stocky" voice) without touching the code.
MODELS = {
    "ta": os.environ.get("TTS_MODEL_TA", "facebook/mms-tts-tam").strip() or "facebook/mms-tts-tam",
    "en": os.environ.get("TTS_MODEL_EN", "facebook/mms-tts-eng").strip() or "facebook/mms-tts-eng",
}
MAX_CHARS = 1200

_cache = {}
_load_lock = threading.Lock()
# VITS inference is CPU-bound; serialise so parallel requests do not thrash the two cores (they only slow each other).
_infer_lock = threading.Lock()


def load(lang: str):
    if lang not in _cache:
        with _load_lock:
            if lang not in _cache:
                name = MODELS[lang]
                print(f"loading {name} for '{lang}' on {CPUS} CPU cores (first start downloads the model)...", flush=True)
                t0 = time.time()
                model = VitsModel.from_pretrained(name)
                model.eval()
                tok = AutoTokenizer.from_pretrained(name)
                _cache[lang] = (model, tok)
                print(f"ready '{lang}' in {time.time() - t0:.0f}s", flush=True)
    return _cache[lang]


def synth(text: str, language: str) -> dict:
    text = (text or "").strip()
    if not text:
        return {"error": "empty text", "status": 400}
    if len(text) > MAX_CHARS:
        text = text[:MAX_CHARS]
    lang = "ta" if language == "ta-IN" else "en"
    model, tok = load(lang)
    t = time.time()
    with _infer_lock:
        inputs = tok(text, return_tensors="pt")
        with torch.no_grad():
            wave_out = model(**inputs).waveform[0].cpu().numpy()
    rate = int(model.config.sampling_rate)
    pcm = (np.clip(wave_out, -1.0, 1.0) * 32767.0).astype("<i2").tobytes()
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(pcm)
    return {"audio": base64.b64encode(buf.getvalue()).decode(), "rate": rate, "took": round(time.time() - t, 2), "model": MODELS[lang]}


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, obj):
        body = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("content-type", "application/json")
        self.send_header("content-length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *a):  # quiet
        pass

    def do_GET(self):
        if self.path == "/health":
            self._send(200, {"ok": True, "models": MODELS, "ready": sorted(_cache.keys())})
        else:
            self._send(404, {"error": "not found"})

    def do_POST(self):
        if self.path != "/speak":
            return self._send(404, {"error": "not found"})
        try:
            n = int(self.headers.get("content-length") or 0)
            req = json.loads(self.rfile.read(n) or b"{}")
            out = synth(str(req.get("text", "")), str(req.get("language", "en-IN")))
            self._send(out.pop("status", 200) if "error" in out else 200, out)
        except Exception as e:  # the Thodar API falls back to another voice on any non-200
            self._send(500, {"error": str(e)[:300]})


if __name__ == "__main__":
    # Warm the voices at startup so the first real request is fast (optional; load() also loads on demand).
    if os.environ.get("TTS_PRELOAD", "1") != "0":
        for lg in ("en", "ta"):
            try:
                synth("Ready.", "ta-IN" if lg == "ta" else "en-IN")
            except Exception as e:
                print(f"preload '{lg}' failed: {e}", flush=True)
    port = int(os.environ.get("PORT", "9100"))
    print(f"TTS listening on :{port}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", port), Handler).serve_forever()
