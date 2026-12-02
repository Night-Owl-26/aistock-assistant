# Self-hosted text-to-speech (owned, no external API)

A tiny HTTP service that turns reply text into speech on **this server's own CPU** — no Google/Gemini/Sarvam
key, nothing leaves the server, no per-call limit. It covers **Tamil and English** with Facebook's MMS-TTS
(VITS) models (Apache-licensed, small enough for a 2-core ARM box).

The Thodar API calls it first for spoken replies and **falls back to Sarvam, then Gemini**, so a cold start,
an overload, or a bad render never leaves a user in silence.

## Run it

```
# in server/.env
LOCAL_TTS_URL=http://tts:9100      # the API speaks with the local voice first

# then
COMPOSE_PROFILES=localtts docker compose up -d --build tts api
```

The first start downloads ~300 MB of models into the `tts_models` volume (once). `GET /health` reports which
languages are loaded; `POST /speak {text, language: "ta-IN"|"en-IN"}` returns `{audio: base64 WAV, rate, took}`.

## Scaling and quality notes

- VITS inference is CPU-bound and **serialised** (one request at a time), like the Whisper service. On 2 cores
  it suits modest concurrency, not thousands of simultaneous requests — for that, give the instance more cores
  (Oracle Always-Free allows up to 4) or a GPU, or run several `tts` replicas behind a load balancer.
- MMS-TTS is clear but plain. For a nicer or branded "Stocky" voice, point `TTS_MODEL_TA` / `TTS_MODEL_EN` at a
  fine-tuned VITS/Piper model without changing code. Sarvam/Gemini remain as the fallback meanwhile.
