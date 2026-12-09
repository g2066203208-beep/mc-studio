"""Black-box client smoke test. RCON observes real server state; X11 drives actual game input."""
import os
import re
from collections import Counter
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

def contents():
    """Read quantities from vanilla Items NBT, independent of which slots the objects occupy."""
    data = chest()
    result = Counter()
    for part in re.findall(r"\{[^{}]*\}", data):
        item = re.search(r'id:\s*"([^"]+)"', part)
        count = re.search(r'count:\s*(\d+)', part)
        if item and count:
            result[item.group(1)] += int(count.group(1))
    return result

def prepare():
    for cmd in [
        "fill -4 80 -5 4 80 5 minecraft:stone",
        "setblock 0 81 0 minecraft:chest[facing=north]",
        "item replace block 0 81 0 container.13 with minecraft:diamond 7",
        "item replace block 0 81 0 container.0 with minecraft:apple 16",
        "item replace block 0 81 0 container.26 with minecraft:iron_ingot 32",
        "item replace entity ChestTester hotbar.0 with minecraft:torch 16",
        "item replace entity ChestTester inventory.0 with minecraft:oak_planks 32",
        "item replace entity ChestTester inventory.13 with minecraft:bread 8",
        "time set noon",
        "tp ChestTester 0.5 81 -1.5 0 30",
        "tp ChestObserver 2.2 84.0 -2.3 facing 0.5 81.7 0.5",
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
    snapshot("02b-full-inventory-always-visible")
    snapshot("observer-02-open",":98.0")
    print("Opened NBT:",command("data get block 0 81 0 mcstudio_handson"),flush=True)
    original = contents()
    assert original == {"minecraft:diamond":7,"minecraft:apple":16,"minecraft:iron_ingot":32}, original
    found = None
    # Try the projected centre and nearby points. State checks, not a screenshot name, establish success.
    for px,py in [(640,360),(640,400),(640,440),(600,400),(680,400),(600,360),(680,360),(560,420),(720,420)]:
        x("mousemove",px,py)
        time.sleep(0.6)
        x("click",1)
        time.sleep(1)
        if contents() != original:
            print("Inventory after actual click:", contents(), flush=True)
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
        snapshot("observer-04-carried",":98.0")
        # Try a new location first; stop on the first verified complete return.
        for px,py in [(640,420),(620,390),(680,410),found]:
            x("mousemove",px,py)
            time.sleep(0.6)
            x("click",1)
            time.sleep(1.5)
            if contents() == original:
                break
    returned = contents() == original
    snapshot("05-returned")
    snapshot("observer-05-returned",":98.0")
    # Drag empty world space, never the inventory or a physical item.
    x("mousemove",1030,260)
    x("mousedown",1)
    for px,py in [(1000,265),(970,270),(940,275),(910,280),(880,285),(850,290)]:
        x("mousemove",px,py)
        time.sleep(0.12)
    x("mouseup",1)
    time.sleep(1.5)
    snapshot("05b-orbit")
    x("mousemove",1050,245)
    x("click",5)
    time.sleep(1.5)
    snapshot("05c-zoom")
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
    for log in ("client.log","observer.log"):
        data = (Path("artifacts") / log).read_text(errors="replace")
        assert not re.search(r"Scene model handson_chest:.*not loaded", data), "Missing model in "+log
    print("PASS: server-observed pickup and exact quantity return; both clients have loaded models. Observer rendering still requires visual review.")
    test_chest_variants()
    if os.environ.get("CHEST_TEST_SUITE") == "compat": test_addons()


def stage(block, x_pos=0.5):
    command("setblock 0 81 0 minecraft:air")
    command("setblock 1 81 0 minecraft:air")
    response=command("setblock 0 81 0 "+block)
    assert "Unknown" not in response and "Invalid" not in response, response
    command(f"tp ChestTester {x_pos} 81 -1.5 0 30")
    command("tp ChestObserver 2.7 84 -2.8 facing 0.8 81.7 0.5")
    time.sleep(2)

def test_chest_variants():
    for kind in ("chest","trapped_chest"):
        block="minecraft:"+kind
        for double in (False,True):
            name=kind+("-double" if double else "-single")
            stage(block+"[facing=north]")
            if double:
                command("setblock 0 81 0 "+block+"[facing=north,type=left]")
                command("setblock 1 81 0 "+block+"[facing=north,type=right]")
                command("setblock 0 81 0 "+block+"[facing=north,type=left]")
                assert "Test passed" in command("execute if block 0 81 0 "+block+"[type=left]")
                assert "Test passed" in command("execute if block 1 81 0 "+block+"[type=right]")
                command("item replace block 1 81 0 container.13 with minecraft:emerald 5")
            command("item replace block 0 81 0 container.13 with minecraft:diamond 7")
            # Click both halves independently; each must initialize the canonical station's state.
            for x_pos in ([0.5,1.5] if double else [0.5]):
                command(f"tp ChestTester {x_pos} 81 -1.5 0 30")
                time.sleep(2)
                x("click",3)
                time.sleep(3)
                snapshot(name+"-open-"+str(x_pos))
                snapshot("observer-"+name+"-"+str(x_pos),":98.0")
                data=command("data get block 0 81 0 mcstudio_handson")
                assert ("capacity: 54" if double else "capacity: 27") in data, data
                x("key","Escape")
                time.sleep(3)
            assert "minecraft:diamond" in command("data get block 0 81 0 Items")
            if double: assert "minecraft:emerald" in command("data get block 1 81 0 Items")
            print("PASS: "+name+" opened canonical storage; unchanged contents. Visual verification required.",flush=True)

def test_addons():
    # Actual gameplay scenes, not a synthetic GUI. These are representative initial
    # probes; the full station coverage must be expanded and verified independently.
    cases=[
        ("vanilla-crafting","minecraft:crafting_table","handson_vanilla"),
        ("vanilla-furnace","minecraft:furnace[facing=north]","handson_vanilla"),
        ("delight-cutting-board","farmersdelight:cutting_board","handson_delight"),
        ("delight-cooking-pot","farmersdelight:cooking_pot","handson_delight"),
        ("furniture-cooler","refurbished_furniture:white_cooler","handson_furniture"),
        ("furniture-fridge","refurbished_furniture:light_fridge","handson_furniture"),
        ("letsdo-mincer","farm_and_charm:mincer","handson_letsdo"),
    ]
    failures=[]
    for name,block,namespace in cases:
        try:
            stage(block)
            x("click",3)
            time.sleep(3)
            snapshot("compat-"+name)
            log=(Path("artifacts")/"client.log").read_text(errors="replace")
            if "Vanilla 36-slot panel applied to "+namespace+":" not in log:
                raise AssertionError("No normalized scene observed for "+namespace)
        except Exception as exc:
            failures.append(name+": "+str(exc))
        finally:
            x("key","Escape")
            time.sleep(2)
    # Fishing's held-station trigger is different; record actual use of the rod.
    try:
        stage("minecraft:water")
        command("item replace entity ChestTester hotbar.0 with minecraft:fishing_rod")
        x("key","1")
        x("click",3)
        time.sleep(3)
        snapshot("compat-fishing-rod")
        log=(Path("artifacts")/"client.log").read_text(errors="replace")
        assert "Vanilla 36-slot panel applied to handson_fishing:" in log, "Fishing station not observed"
    except Exception as exc:
        failures.append("fishing: "+str(exc))
    finally:
        x("key","Escape")
    print("Compatibility probe failures:",failures,flush=True)
    assert not failures, failures

if __name__ == "__main__":
    mode=sys.argv[1]
    if mode=="wait-server": wait_for(lambda: "players" in command("list"),300)
    elif mode=="wait-player": wait_for(player_ready,300)
    elif mode=="wait-observer": wait_for(lambda: "ChestObserver" in command("list"),300)
    elif mode=="prepare": prepare()
    elif mode=="interact": interact()
    else: raise ValueError(mode)
