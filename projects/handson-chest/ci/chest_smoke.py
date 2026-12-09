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

def snapshot(name):
    subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","x11grab","-video_size","1280x720","-i",":99.0","-frames:v","1","artifacts/"+name+".png"],check=True)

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
        "tp ChestTester 0.5 81 -1.5 facing 0.5 81.55 0.5",
    ]:
        print(cmd, command(cmd))
    assert "minecraft:diamond" in chest(), chest()

def interact():
    time.sleep(3)
    windows = subprocess.check_output(["xdotool","search","--onlyvisible","--name","Minecraft"],text=True).splitlines()
    x("windowfocus","--sync",windows[-1])
    x("mousemove",640,360)
    snapshot("01-before")
    x("click",3)
    time.sleep(2)
    snapshot("02-open")
    # Slot 13 is at the camera target. Try its centre; prove pickup by reading the server's inventory.
    x("mousemove",640,360)
    x("click",1)
    time.sleep(1)
    snapshot("03-picked-up")
    assert "minecraft:diamond" not in chest(), "No server-observed pickup: "+chest()
    x("click",1)
    time.sleep(1)
    assert "minecraft:diamond" in chest(), "No server-observed return: "+chest()
    snapshot("04-returned")
    x("key","Escape")
    time.sleep(2)
    snapshot("05-closed")
    print("PASS: actual server observed diamond pickup and return; captured five screenshots.")
    print("Visual quality and all other slots still require review.")

if __name__ == "__main__":
    mode=sys.argv[1]
    if mode=="wait-server": wait_for(lambda: "players" in command("list"),300)
    elif mode=="wait-player": wait_for(player_ready,300)
    elif mode=="prepare": prepare()
    elif mode=="interact": interact()
    else: raise ValueError(mode)
