#!/usr/bin/env bash
# Helper commands for the server. Run from the server/ folder.
set -euo pipefail
case "${1:-}" in
  backup)   # nightly database dump: add to crontab ->  0 2 * * * cd /opt/aistock/server && ./scripts.sh backup
    mkdir -p backups
    docker compose exec -T db pg_dump -U aistock -Fc aistock > "backups/aistock-$(date +%F).dump"
    find backups -name 'aistock-*.dump' -mtime +14 -delete
    echo "saved backups/aistock-$(date +%F).dump" ;;
  restore)  # ./scripts.sh restore backups/aistock-2026-10-17.dump
    docker compose exec -T db pg_restore -U aistock -d aistock --clean --if-exists < "$2" ;;
  activate) # ./scripts.sh activate <businessId> basic 30 "UPI ref 123"
    docker compose exec -T api wget -qO- --header "Authorization: Bearer $(grep ^ADMIN_TOKEN .env | cut -d= -f2-)" \
      --header 'Content-Type: application/json' \
      --post-data "{\"businessId\":\"$2\",\"planId\":\"$3\",\"days\":${4:-30},\"reference\":\"${5:-}\"}" http://127.0.0.1:8080/admin/subscriptions; echo ;;
  find)     # ./scripts.sh find owner@email.com   -> shows the business id
    docker compose exec -T db psql -U aistock -d aistock -c "SELECT b.id, b.name, s.plan_id, s.status, s.current_period_end FROM users u JOIN memberships m ON m.user_id=u.id JOIN businesses b ON b.id=m.business_id LEFT JOIN subscriptions s ON s.business_id=b.id WHERE u.email=lower('$2')" ;;
  usage)    # cost check: AI requests, tokens and voice minutes per business this month
    docker compose exec -T db psql -U aistock -d aistock -c "SELECT b.name, SUM(CASE WHEN kind='ai_request' THEN quantity END) AS ai_requests, SUM(input_tokens) AS in_tokens, SUM(output_tokens) AS out_tokens FROM usage_events e JOIN businesses b ON b.id=e.business_id WHERE e.created_at >= date_trunc('month', now()) GROUP BY b.name" \
      -c "SELECT b.name, ROUND(SUM(GREATEST(reported_seconds,0))/60.0,1) AS voice_minutes, COUNT(*) AS sessions FROM live_sessions l JOIN businesses b ON b.id=l.business_id WHERE l.started_at >= date_trunc('month', now()) GROUP BY b.name" ;;
  payments) # ./scripts.sh payments  -> UPI payments waiting for you to check (ID, shop, email, plan, amount, UTR)
    docker compose exec -T api wget -qO- --header "Authorization: Bearer $(grep ^ADMIN_TOKEN .env | cut -d= -f2-)" \
      "http://127.0.0.1:8080/admin/payments?status=${2:-pending}" | docker compose exec -T api node -e '
        let s=""; process.stdin.on("data",d=>s+=d).on("end",()=>{ const p=JSON.parse(s).payments||[];
          if(!p.length) return console.log("No payments waiting.");
          for(const x of p) console.log(`#${x.id}  ${x.createdAt.slice(0,16).replace("T"," ")}  ${x.business} <${x.email}>  ${x.planId}  Rs ${x.amountMinor/100}  UTR ${x.utr}`);
          console.log("\nCheck each UTR in your UPI/bank app, then: ./scripts.sh approve <#>   or   ./scripts.sh reject <#>") })' ;;
  approve|reject) # ./scripts.sh approve 12   (the plan starts or is extended)   ./scripts.sh reject 12 "not received"
    docker compose exec -T api wget -qO- --header "Authorization: Bearer $(grep ^ADMIN_TOKEN .env | cut -d= -f2-)" \
      --header 'Content-Type: application/json' --post-data "{\"note\":\"${3:-}\"}" "http://127.0.0.1:8080/admin/payments/$2/$1"; echo ;;
  reset-code) # ./scripts.sh reset-code owner@email.com  -> a 6-digit code (15 minutes) to read out to an owner who forgot the password
    docker compose exec -T api wget -qO- --header "Authorization: Bearer $(grep ^ADMIN_TOKEN .env | cut -d= -f2-)" \
      --header 'Content-Type: application/json' --post-data "{\"email\":\"$2\"}" http://127.0.0.1:8080/admin/password-code; echo ;;
  reel-voice) # ./scripts.sh reel-voice <lines.txt> [Charon]  -> one WAV per line (reel-voice/01.wav ...) in a zip
    [ -f "$2" ] || { echo "Give a text file with one line per sentence."; exit 1; }
    mkdir -p reel-voice; rm -f reel-voice/*.wav; n=0; TOKEN=$(grep ^ADMIN_TOKEN .env | cut -d= -f2-)
    while IFS= read -r line || [ -n "$line" ]; do
      [ -z "$line" ] && continue; n=$((n+1)); f=$(printf 'reel-voice/%02d.wav' "$n")
      body=$(python3 -c 'import json,sys; print(json.dumps({"text": sys.argv[1], "voice": sys.argv[2]}))' "$line" "${3:-Charon}")
      docker compose exec -T api wget -qO- --header "Authorization: Bearer $TOKEN" --header "Content-Type: application/json" \
        --post-data "$body" "http://127.0.0.1:8080/admin/say" > "$f" && [ -s "$f" ] && echo "$f ok" || echo "$f FAILED (voice limit? try again later)"
      sleep 4
    done < "$2"
    rm -f reel-voice.zip; python3 -c 'import zipfile,glob; z=zipfile.ZipFile("reel-voice.zip","w"); [z.write(f) for f in sorted(glob.glob("reel-voice/*.wav"))]; z.close()'
    echo "Made $(pwd)/reel-voice.zip" ;;
  timings) # ./scripts.sh timings [3h]  -> how long hearing (stt), Stocky's thinking (generate) and speaking (tts) took
    sudo docker compose logs api --since "${2:-3h}" --no-log-prefix 2>/dev/null | python3 -c '
import sys,json,re,collections
url={};st=collections.defaultdict(list);seq=[]
for l in sys.stdin:
    i=l.find("{")
    if i<0: continue
    try: o=json.loads(l[i:])
    except: continue
    r=o.get("reqId")
    if o.get("msg")=="incoming request": url[r]=o.get("req",{}).get("url","")
    elif o.get("msg")=="request completed" and r in url:
        m=re.search(r"/(ai/\w+|sync/\w+)",url[r])
        if m: st[m.group(1)].append(o.get("responseTime",0)/1000); seq.append((m.group(1),o.get("responseTime",0)/1000,o.get("res",{}).get("statusCode")))
for k,v in sorted(st.items()): print(f"{k:16} n={len(v):3} avg={sum(v)/len(v):5.1f}s max={max(v):5.1f}s")
print("last 15:", " | ".join(f"{a} {b:.1f}s {c}" for a,b,c in seq[-15:]))
'
    ;;
  voice-test) # ./scripts.sh voice-test [Kore]  -> speaks a test sentence with Gemini; shows the model or the exact error
    docker compose exec -T api wget -qO- --header "Authorization: Bearer $(grep ^ADMIN_TOKEN .env | cut -d= -f2-)" \
      "http://127.0.0.1:8080/admin/voice-test?voice=${2:-Kore}"; echo ;;
  *) echo "usage: ./scripts.sh backup|restore <file>|activate <businessId> <plan> [days] [ref]|find <email>|usage|payments|approve <#>|reject <#> [note]|reset-code <email>|voice-test [voice]|timings [3h]|reel-voice <lines.txt> [voice]" ;;
esac
