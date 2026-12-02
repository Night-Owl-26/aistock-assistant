# Thodar's own voice

Hearing (speech-to-text) and speaking (text-to-speech) for Stocky, in **Tamil and English**, on this server's own
CPU. No Gemini, no Sarvam, no API key, no per-call cost, and no audio leaves the server.

## Turn it on

```
cd /opt/follower/server        # wherever the server folder is
git pull
bash use-own-voice.sh          # builds the service (first time ~1 GB of models), sets .env, restarts the API
bash use-own-voice.sh off      # back to Gemini voice
```

The script sets `SPEECH_MODE=own`, `WHISPER_URL=http://voice:9200`, `LOCAL_TTS_URL=http://voice:9200` and
`COMPOSE_PROFILES=voice`. With `SPEECH_MODE=own` the API uses only this service for speech, even if Gemini or
Sarvam keys are set, and Gemini Live voice is switched off. Stocky's *thinking* (the reply text) still uses the text
model in `.env`. `/healthz` then shows `speechToText: "whisper"` and `textToSpeech: "local"` (the slot names for
this service).

The old `whisper/` and `tts/` (MMS) services are no longer needed.

## Speed (measured on 2 x86 cores; an Ampere ARM core may be up to ~2x slower)

| | Time |
|---|---|
| Hear a 5-second Tamil command | ~0.35 s |
| Hear a 5-second English command | ~0.5 s |
| Speak a short reply sentence | ~0.25–0.5 s |

The app speaks long replies sentence by sentence, so the owner hears the first words while the rest is made.
Settings in `.env`: `VOICE_THREADS` (CPU threads, default all cores), `VOICE_DEFAULT` (`female`/`male`),
`VOICE_SPEED` (default `1.08`). The owner's voice pick in the app maps to the female or male voice.

## Models and credits

| Job | Model | Licence |
|---|---|---|
| Hearing Tamil | [AI4Bharat IndicConformer Tamil](https://huggingface.co/ai4bharat/indicconformer_stt_ta_hybrid_ctc_rnnt_large), CTC int8 build for sherpa-onnx ([csndhanasekar/sherpa-onnx-indicconformer-ta-int8](https://huggingface.co/csndhanasekar/sherpa-onnx-indicconformer-ta-int8)) | MIT |
| Hearing English | [NVIDIA Parakeet TDT 0.6B v2](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v2), int8 build from [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | CC-BY-4.0 |
| Speaking | [indic-tiny-tts Tamil](https://huggingface.co/sulabhkatiyar/indic-tiny-tts-tamil) and [English](https://huggingface.co/sulabhkatiyar/indic-tiny-tts-english), trained on AI4Bharat [Rasa](https://huggingface.co/datasets/ai4bharat/Rasa) | CC-BY-4.0 (weights), MIT (code) |

CC-BY-4.0 allows commercial use **with credit**: keep this section, and add a line to the app's About / licences
screen, e.g. *"Voice: indic-tiny-tts (S. Katiyar) trained on AI4Bharat Rasa; speech recognition: AI4Bharat
IndicConformer, NVIDIA Parakeet."*

Model revisions are pinned in the `Dockerfile`. To make Stocky's voice truly unique later, record ~1–2 hours of one
speaker reading shop sentences and fine-tune the tiny TTS on it (a few hours on a rented GPU); only the model folder
changes.
