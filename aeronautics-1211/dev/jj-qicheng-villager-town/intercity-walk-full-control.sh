set -u
proof=evidence/intercity-timing-walk-result.txt
ready=.intercity-timing-walk-ready
raw=evidence/intercity-walk-full-recording.ts
movie=evidence/两城商路-生存步行-全程.mp4
touch .intercity-walk-stage
for i in {1..200};do [ -s "$ready" ]&&break;sleep 1;done
if [ -s "$ready" ];then
 ffmpeg -nostdin -y -loglevel warning -f x11grab -framerate 15 -video_size 1280x720 -i "$DISPLAY" -vf scale=960:540 -pix_fmt yuv420p -c:v libx264 -profile:v baseline -preset ultrafast -maxrate 750k -bufsize 1500k -threads 2 -f mpegts "$raw" >evidence/intercity-walk-recorder.log 2>&1 &
 cap=$!
 for i in {1..15};do [ -s "$raw" ]&&break;kill -0 "$cap" 2>/dev/null||break;sleep 1;done
 if [ -s "$raw" ];then
  touch .intercity-timing-walk
  for i in {1..2800};do [ -s "$proof" ] && { sleep 3;break; };kill -0 "$cap" 2>/dev/null||break;sleep 1;done
 fi
 kill -INT "$cap" 2>/dev/null||:
 wait "$cap"||:
 if grep -q '^VERIFIED mode=walk' "$proof" 2>/dev/null;then
   ffmpeg -nostdin -y -v error -fflags +discardcorrupt -i "$raw" -c copy -movflags +faststart "$movie"
   ffmpeg -nostdin -xerror -v error -i "$movie" -f null -
 fi
fi
touch .intercity-walk-recording-finished
