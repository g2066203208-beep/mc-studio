"""Black-box client smoke test. RCON observes real server state; X11 drives actual game input."""
import socket
import struct
import subprocess
import sys
import time
from pathlib import Path

def receive(sock):
    def exact(n):
        b = b""
        while len(b) < n:
            chunk = sock.recv(n-len(b))
            if not chunk:
                raise ConnectionError("RCON closed")
            b += chunk
        return b
    n = struct.unpack("<i", exact(4))[0]
    raw = exact(n)
    return struct.unpack("<ii", raw[:8])[0], raw[8:-2].decode(errors="replace")

def send(sock, ident, kind, value):
    data = struct.pack("<ii", ident, kind) + value.encode() + b"\0\0"
    sock.sendall(struct.pack("<i", len(data)) + data)

def command(value):
    with socket.create_connection(("127.0.0.1", 25575), timeout=5) as sock:
        send(sock, 1, 3, "local-ci-only")
        if receive(sock)[0] != 1:
            raise RuntimeError("RCON authentication failed")
        send(sock, 2, 2, value)
        ident, result = receive(sock)
        if ident != 2:
            raise RuntimeError("Unexpected RCON response")
        return result

def wait_for(check, seconds=180):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        try:
            if check():
                return
        except (OSError, ConnectionError, subprocess.CalledProcessError):
            pass
        time.sleep(2)
    raise RuntimeError("Timeout waiting for " + check.__name__)

def x(*args):
    subprocess.run(["xdotool", *map(str,args)], check=True)

def snapshot(name, display=":99.0"):
    subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","x11grab","-video_size","1280x720","-i",display,"-frames:v","1","artifacts/"+name+".png"],check=True)

def player_ready():
    return "ChestTester" in command("list")

def chest():
    return command("data get block 0 81 0 Items")

def prepare():
    for cmd in [
        "fill -4 80 -5 4 80 5 minecraft:stone",
        "setblock 0 81 0 minecraft:chest[facing=north]",
        "item replace block 0 81 0 container.13 with minecraft:diamond 7",
        "item replace block 0 81 0 container.0 with minecraft:apple 16",
        "item replace block 0 81 0 container.26 with minecraft:iron_ingot 32",
        "time set noon",
        "tp ChestTester 0.5 81 -1.5 0 30",
        "tp ChestObserver 2.6 82.0 -1.9 facing 0.5 81.6 0.5",
        "gamemode spectator ChestObserver",
    ]:
        print(cmd, command(cmd))
    assert "minecraft:diamond" in chest(), chest()

def interact():
    time.sleep(4)
    windows = subprocess.check_output(["xdotool","search","--onlyvisible","--name","Minecraft"],text=True).splitlines()
    x("windowfocus","--sync",windows[-1])
    # Do not reposition a captured FPS cursor: it changes camera rotation.
    print(command("tp ChestTester 0.5 81 -1.5 0 30"), flush=True)
    time.sleep(3)
    snapshot("01-before")
    snapshot("observer-01-before",":98.0")
    x("click",3)
    time.sleep(4)
    snapshot("02-open")
    snapshot("observer-02-open",":98.0")
    print("Opened NBT:",command("data get block 0 81 0 mcstudio_handson"),flush=True)
    found = None
    # Try the projected centre and nearby points. State checks, not a screenshot name, establish success.
    for px,py in [(640,360),(640,400),(640,440),(600,400),(680,400),(600,360),(680,360),(560,420),(720,420)]:
        x("mousemove",px,py)
        time.sleep(0.6)
        x("click",1)
        time.sleep(1)
        if "minecraft:diamond" not in chest():
            found=(px,py)
            break
    snapshot("03-picked-up")
    snapshot("observer-03-picked-up",":98.0")
    if found:
        x("mousemove",750,410)
        time.sleep(2)
        x("mousemove",540,330)
        time.sleep(2)
        snapshot("04-carried")
        x("mousemove",*found)
        x("click",1)
        time.sleep(2)
    returned = "minecraft:diamond" in chest()
    snapshot("05-returned")
    snapshot("observer-05-returned",":98.0")
    x("key","Escape")
    time.sleep(4)
    snapshot("06-closed")
    snapshot("observer-06-closed",":98.0")
    print("Closed NBT:",command("data get block 0 81 0 mcstudio_handson"),flush=True)
    print(command("tp ChestTester 0.5 81 -1.5 0 30"),flush=True)
    time.sleep(2)
    x("click",3)
    time.sleep(4)
    snapshot("07-reopened")
    x("key","Escape")
    time.sleep(4)
    print("pickup:",found,"return:",returned,flush=True)
    assert found and returned, "Pickup or return was not confirmed: "+chest()
    print("PASS: server-observed pickup and return; visual review still required.")

if __name__ == "__main__":
    mode=sys.argv[1]
    if mode=="wait-server": wait_for(lambda: "players" in command("list"),300)
    elif mode=="wait-player": wait_for(player_ready,300)
    elif mode=="wait-observer": wait_for(lambda: "ChestObserver" in command("list"),300)
    elif mode=="prepare": prepare()
    elif mode=="interact": interact()
    else: raise ValueError(mode)
