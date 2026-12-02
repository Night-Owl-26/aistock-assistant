"""Thodar's own voice: speech-to-text and text-to-speech on this server's CPU. No API key, no per-call cost,
no audio leaves the server.

  POST /transcribe {audio: base64 16 kHz mono 16-bit PCM, language: "ta-IN"|"en-IN"} -> {text, took, model}
  POST /speak      {text, language?, voice?: "female"|"male"}                       -> {audio: base64 WAV, rate, took, model}
  GET  /health                                                                     -> {ok, stt, tts}

Same request/answer shapes as the earlier whisper/ and tts/ services, so the Thodar API needs no change to use it.

Models (all open, fetched once at image build, see Dockerfile):
  hearing Tamil   AI4Bharat IndicConformer (Tamil, CTC, int8) via sherpa-onnx    MIT
  hearing English NVIDIA Parakeet TDT 0.6B v2 (int8) via sherpa-onnx              CC-BY-4.0
  speaking        indic-tiny-tts Tamil + Indian English (Matcha + Vocos, ONNX)    CC-BY-4.0 (credit: model + AI4Bharat Rasa)
"""
import base64, io, json, multiprocessing as mp, os, re, sys, threading, time, wave
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler

import numpy as np

MODELS = os.environ.get("VOICE_MODELS", "/models")
THREADS = int(os.environ.get("VOICE_THREADS", str(max(1, os.cpu_count() or 1))))
MAX_SECONDS = 60
MAX_CHARS = 1500
TAMIL = re.compile(r"[஀-௿]")

# ---------------------------------------------------------------- hearing


def load_stt():
    import sherpa_onnx
    ta = f"{MODELS}/stt-ta"
    en = f"{MODELS}/stt-en"
    t = time.time()
    rec = {
        "ta": sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=f"{ta}/model.int8.onnx", tokens=f"{ta}/tokens.txt", num_threads=THREADS),
        "en": sherpa_onnx.OfflineRecognizer.from_transducer(
            encoder=f"{en}/encoder.int8.onnx", decoder=f"{en}/decoder.int8.onnx", joiner=f"{en}/joiner.int8.onnx",
            tokens=f"{en}/tokens.txt", model_type="nemo_transducer", num_threads=THREADS),
    }
    print(f"speech-to-text ready in {time.time() - t:.1f}s", flush=True)
    return rec


STT = None
STT_LOCKS = {"ta": threading.Lock(), "en": threading.Lock()}


def transcribe(pcm_b64: str, language: str) -> dict:
    pcm = np.frombuffer(base64.b64decode(pcm_b64), dtype=np.int16)
    if pcm.size == 0:
        return {"text": "", "took": 0}
    if pcm.size > 16000 * MAX_SECONDS:
        raise ValueError("audio too long")
    audio = pcm.astype(np.float32) / 32768.0
    lang = "ta" if language == "ta-IN" else "en"
    t = time.time()
    with STT_LOCKS[lang]:  # one at a time per model: on 2 cores parallel runs only slow each other down
        s = STT[lang].create_stream()
        s.accept_waveform(16000, audio)
        STT[lang].decode_stream(s)
        text = s.result.text.strip()
    return {"text": text, "language": lang, "took": round(time.time() - t, 2), "model": "indicconformer-ta" if lang == "ta" else "parakeet-en"}


# ---------------------------------------------------------------- speaking
# The Tamil and English models each ship their own copy of the "indic_tiny_tts" package (different text rules), so
# each runs in its own worker process with its own import path.


def tts_worker(folder: str, threads: int, conn):
    sys.path.insert(0, folder)
    from indic_tiny_tts import TinyTTSOnnx
    tts = TinyTTSOnnx.from_pretrained(folder, threads=threads)
    conn.send({"ready": True, "voices": sorted(tts.voices), "rate": tts.sample_rate})
    while True:
        req = conn.recv()
        try:
            voice = req.get("voice") if req.get("voice") in tts.voices else None
            wav = tts.synthesize(req["text"], voice=voice, speed=req.get("speed", 1.0))
            conn.send({"wav": wav.astype(np.float32).tobytes(), "rate": tts.sample_rate})
        except Exception as e:  # noqa: BLE001 - reported to the caller, the worker keeps running
            conn.send({"error": f"{type(e).__name__}: {e}"[:300]})


class Speaker:
    def __init__(self, lang: str):
        self.lang = lang
        self.lock = threading.Lock()
        parent, child = mp.Pipe()
        self.conn = parent
        self.proc = mp.get_context("spawn").Process(target=tts_worker, args=(f"{MODELS}/tts-{lang}", THREADS, child), daemon=True)
        self.proc.start()
        info = self.conn.recv()
        self.voices, self.rate = info["voices"], info["rate"]
        print(f"voice '{lang}' ready: {self.voices}", flush=True)

    def say(self, text: str, voice: str | None, speed: float) -> np.ndarray:
        with self.lock:
            self.conn.send({"text": text, "voice": voice, "speed": speed})
            out = self.conn.recv()
        if "error" in out:
            raise RuntimeError(out["error"])
        return np.frombuffer(out["wav"], dtype=np.float32)


SPEAKERS = {}
DEFAULT_VOICE = os.environ.get("VOICE_DEFAULT", "female")
SPEED = float(os.environ.get("VOICE_SPEED", "1.08"))  # a touch quicker than the calm studio reading sounds more natural


def clean(text: str) -> str:
    """Shop text the voice reads badly: markdown, emojis, 'A4' (letter + number, the letter was dropped)."""
    t = re.sub(r"[*_#`>|~]+", " ", text)
    t = re.sub(r"[\U0001F000-\U0001FAFF☀-➿]", " ", t)
    t = re.sub(r"(?<=[A-Za-z])(?=\d)|(?<=\d)(?=[A-Za-z])", " ", t)
    t = re.sub(r"\bRs\.?\s*(?=\d)", "₹", t)
    return re.sub(r"\s+", " ", t).strip()[:MAX_CHARS]


def speak(text: str, language: str, voice: str | None) -> dict:
    text = clean(text or "")
    if not text:
        return {"error": "empty text", "status": 400}
    # The words decide the voice: Tamil script goes to the Tamil model (it also reads English words in it).
    lang = "ta" if TAMIL.search(text) or (language == "ta-IN" and not re.search(r"[A-Za-z]{3}", text)) else "en"
    sp = SPEAKERS[lang]
    v = voice if voice in sp.voices else (DEFAULT_VOICE if DEFAULT_VOICE in sp.voices else None)
    t = time.time()
    wav = sp.say(text, v, SPEED)
    pcm = (np.clip(wav, -1.0, 1.0) * 32767.0).astype("<i2").tobytes()
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sp.rate); w.writeframes(pcm)
    return {"audio": base64.b64encode(buf.getvalue()).decode(), "rate": sp.rate, "took": round(time.time() - t, 2), "model": f"indic-tiny-tts-{lang}"}


# ---------------------------------------------------------------- HTTP


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, obj):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("content-type", "application/json; charset=utf-8")
        self.send_header("content-length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *a):
        pass

    def do_GET(self):
        if self.path == "/health":
            return self._send(200, {"ok": True, "stt": sorted(STT or {}), "tts": {k: s.voices for k, s in SPEAKERS.items()}, "threads": THREADS})
        self._send(404, {"error": "not found"})

    def do_POST(self):
        try:
            n = int(self.headers.get("content-length") or 0)
            if n <= 0 or n > 4 * 1024 * 1024:
                return self._send(413, {"error": "bad size"})
            req = json.loads(self.rfile.read(n))
            if self.path == "/transcribe":
                return self._send(200, transcribe(str(req.get("audio", "")), str(req.get("language", ""))))
            if self.path == "/speak":
                out = speak(str(req.get("text", "")), str(req.get("language", "")), req.get("voice"))
                return self._send(out.pop("status", 200) if "error" in out else 200, out)
            self._send(404, {"error": "not found"})
        except ValueError as e:
            self._send(400, {"error": str(e)[:300]})
        except Exception as e:  # noqa: BLE001 - the Thodar API falls back on any non-200
            self._send(500, {"error": f"{type(e).__name__}: {e}"[:300]})


def main():
    global STT
    STT = load_stt()
    for lang in ("ta", "en"):
        SPEAKERS[lang] = Speaker(lang)
    # Warm up so the first real request is as fast as the rest.
    speak("சரி.", "ta-IN", None); speak("Ready.", "en-IN", None)
    port = int(os.environ.get("PORT", "9200"))
    print(f"Thodar voice listening on :{port} ({THREADS} threads)", flush=True)
    ThreadingHTTPServer(("0.0.0.0", port), Handler).serve_forever()


if __name__ == "__main__":
    main()
