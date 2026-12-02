#!/usr/bin/env bash
# Thodar's own voice: Tamil + English hearing and speaking on THIS server's CPU (server/voice). No Gemini or Sarvam
# for speech, no API cost, no audio leaves the server. Replaces the older whisper/ and tts/ services.
#   cd /opt/follower/server && bash use-own-voice.sh        (turn on; first build downloads ~1 GB of models)
#   bash use-own-voice.sh off                                (back to Gemini voice)
set -euo pipefail
cd "$(dirname "$0")"
setenv() {
  local name="$1" value="$2" tmp; tmp="$(mktemp)"
  NAME="$name" VALUE="$value" awk 'BEGIN { n = ENVIRON["NAME"]; v = ENVIRON["VALUE"]; d = 0 }
    index($0, n "=") == 1 { if (!d) print n "=" v; d = 1; next } { print } END { if (!d) print n "=" v }' .env > "$tmp"
  cat "$tmp" > .env; rm -f "$tmp"
}
files="-f docker-compose.yml"
sudo docker compose ps --services 2>/dev/null | grep -qx caddy || files="$files -f docker-compose.nginx.yml"
domain="$(grep -E '^DOMAIN=' .env | cut -d= -f2)"

if [ "${1:-}" = off ]; then
  setenv SPEECH_MODE ""; setenv WHISPER_URL ""; setenv LOCAL_TTS_URL ""; setenv STT_PROVIDER gemini; setenv COMPOSE_PROFILES ""
  sudo docker compose $files --profile voice stop voice >/dev/null 2>&1 || true
  sudo docker compose $files up -d --build --force-recreate api >/dev/null
  echo "Own voice turned off (Gemini voice again)."; exit 0
fi

cores="$(nproc)"; mem_gb="$(awk '/MemTotal/ {printf "%d", $2/1024/1024}' /proc/meminfo)"
echo "This server: $cores CPU cores, ${mem_gb} GB memory."
[ "$mem_gb" -lt 3 ] && { echo "!! Needs at least 3 GB of memory (models use about 1.5 GB)."; exit 1; }

# The old self-hosted services are replaced by this one.
sudo docker compose $files --profile whisper --profile localtts stop whisper tts >/dev/null 2>&1 || true

setenv SPEECH_MODE own
setenv WHISPER_URL "http://voice:9200"
setenv LOCAL_TTS_URL "http://voice:9200"
setenv STT_PROVIDER whisper
setenv VOICE_THREADS "$cores"
setenv COMPOSE_PROFILES voice
echo "Building the voice service (first time: downloads ~1 GB of models, several minutes)..."
sudo docker compose $files --profile voice up -d --build voice
for i in $(seq 1 60); do
  if out="$(sudo docker compose $files exec -T voice python -c "import urllib.request; print(urllib.request.urlopen('http://127.0.0.1:9200/health', timeout=4).read().decode())" 2>/dev/null)"; then echo "$out"; ready=1; break; fi
  sleep 5
done
[ -n "${ready:-}" ] || { echo "!! The voice service did not start. Logs: sudo docker compose logs voice --tail 50"; exit 1; }

echo "Speed test:"
sudo docker compose $files exec -T voice python -c "
import json, time, urllib.request
def post(p, b):
    r = urllib.request.Request('http://127.0.0.1:9200' + p, data=json.dumps(b).encode(), headers={'content-type': 'application/json'})
    t = time.time(); o = json.loads(urllib.request.urlopen(r).read()); return o, time.time() - t
for text, lang in [('இன்னைக்கு மொத்த விற்பனை ஆயிரத்து இருநூறு ரூபாய்.', 'ta-IN'), (\"You've got twelve Shirt XL left.\", 'en-IN')]:
    o, dt = post('/speak', {'text': text, 'language': lang})
    print(f'  speaking {lang}: {dt*1000:.0f} ms')
"
sudo docker compose $files up -d --build --force-recreate api >/dev/null
sleep 4
echo "API restarted. Health:"
curl -s "https://$domain/healthz"; echo
echo "Done: speechToText should say \"whisper\" (own voice) and textToSpeech \"local\" (own voice)."
