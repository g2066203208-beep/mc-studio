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

def panel_for(station_id=None):
    text=Path("artifacts/client.log").read_text(errors="replace")
    records=re.findall(r"MCSTUDIO_PANEL ([a-z0-9_]+:[a-z0-9_./-]+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (\d+)",text)
    if station_id is not None: records=[row for row in records if row[0]==station_id]
    if not records: raise AssertionError("No actual inventory layout reported for "+str(station_id))
    sid,*n=records[-1]
    return sid,*map(int,n)

def drag_inventory_panel():
    # Drag real title bar, never a slot. Confirm native slot coordinates move together.
    sid,hx,hy,ax,ay,bx,by,overlap=panel_for()
    assert overlap==0, "Initial panel intersects protected work area"
    snapshot("inventory-drag-before")
    x("mousemove",hx,hy)
    x("mousedown",1)
    target_x=1060 if hx<850 else 230
    target_y=105
    for step in range(1,17):
        x("mousemove",round(hx+(target_x-hx)*step/16),round(hy+(target_y-hy)*step/16))
        time.sleep(.08)
    x("mouseup",1)
    time.sleep(1.5)
    moved=panel_for(sid)
    assert abs(moved[1]-hx)+abs(moved[2]-hy)>40,"Panel did not move"
    assert moved[-1]==0,"Dragged panel covers protected work area"
    snapshot("inventory-drag-after")
    # Return the panel to default with the documented double click.
    x("mousemove",moved[1],moved[2])
    x("click","--repeat",2,"--delay",110,1)
    time.sleep(1.5)
    reset=panel_for(sid)
    assert reset[-1]==0,"Reset panel covers protected work area"
    snapshot("inventory-drag-reset")
    print("PASS: real native inventory title drag, aligned slot relocation and safe reset",flush=True)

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
    if returned: drag_inventory_panel()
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
    errors=[]
    try: test_jukebox()
    except Exception as exc: errors.append('jukebox: '+str(exc))
    try: test_chest_variants()
    except Exception as exc: errors.append("chest variants: "+str(exc))
    if os.environ.get("CHEST_TEST_SUITE") == "compat":
        try: test_cookery_board_recipe()
        except Exception as exc:
            errors.append("cookery recipe: "+str(exc))
            snapshot("recipe-board-failed")
        try: test_addons()
        except Exception as exc: errors.append("addons: "+str(exc))
    assert not errors, errors


def stage(block, x_pos=0.5):
    command("fill -2 81 -1 3 84 3 minecraft:air")
    command("fill -4 80 -5 4 80 5 minecraft:stone")
    response=command("setblock 0 81 0 "+block)
    assert "Unknown" not in response and "Invalid" not in response, response
    command(f"tp ChestTester {x_pos} 81 -1.5 0 35")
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



def node_at(station,node):
    logs=Path("artifacts/client.log").read_text(errors="replace")
    matches=re.findall(r"MCSTUDIO_NODE "+re.escape(station)+r" "+re.escape(node)+r" (-?\d+) (-?\d+)",logs)
    assert matches, "No projected target: "+station+"/"+node
    px,py=map(int,matches[-1])
    assert 0<=px<1280 and 0<=py<720,(station,node,px,py)
    return px,py

def native_int(field):
    data=command("data get block 0 81 0 "+field)
    match=re.search(r":\s*(-?\d+)[bsl]?\s*$",data)
    assert match,(field,data)
    return int(match.group(1))

def test_cookery_board_recipe():
    logpath=Path("artifacts/client.log")
    ensure_world(logpath)
    command("clear ChestTester")
    command("gamemode survival ChestTester")
    try:
        stage("kaleidoscope_cookery:chopping_board[facing=north]")
        command("item replace entity ChestTester inventory.0 with minecraft:beef")
        command("item replace entity ChestTester inventory.1 with kaleidoscope_cookery:iron_kitchen_knife")
        command("tp ChestTester 0.5 81 -1.5 0 42")
        time.sleep(2)
        snapshot("recipe-board-before")
        sid="handson_chest:cookery_board"
        offset=len(logpath.read_text(errors="replace"))
        x("click",3)
        wait_for(lambda: "MCSTUDIO_FOCUS "+sid+" true" in logpath.read_text(errors="replace")[offset:],15)
        time.sleep(2)
        _,_,_,ax,ay,bx,by,overlap=panel_for(sid)
        assert overlap==0
        click_at(ax,ay)
        click_at(*node_at(sid,"food"))
        time.sleep(1)
        assert "minecraft:beef" in command("data get block 0 81 0 CurrentCutStack")
        total=native_int("MaxCutCount")
        assert 0<total<=32,total
        recipe_nbt=command("data get block 0 81 0 ResultItem")
        Path("artifacts/board-native-recipe.txt").write_text(recipe_nbt+"\n")
        print("Native runtime recipe ResultItem:",recipe_nbt,flush=True)
        expected={}
        for part in re.findall(r"\{[^{}]*\}",recipe_nbt):
            item=re.search(r'id:\s*"([^"]+)"',part)
            count=re.search(r'count:\s*(\d+)',part)
            if item and count:expected[item.group(1)]=expected.get(item.group(1),0)+int(count.group(1))
        assert expected and "kaleidoscope_cookery:raw_cow_offal" in expected,recipe_nbt
        assert total==4,("unexpected native cut count",total)
        snapshot("recipe-board-ingredient")
        click_at(bx,by)
        click_at(*node_at(sid,"knife"))
        time.sleep(1)
        count=native_int("CurrentCutCount")
        for i in range(total+1):
            if count>=total:break
            px,py=node_at(sid,"cut")
            x("mousemove",px-25,py)
            time.sleep(.35)
            x("mousemove",px,py)
            time.sleep(.35)
            x("click",1)
            time.sleep(.10)
            snapshot("recipe-board-strike-"+str(i+1))
            time.sleep(.9)
            new=native_int("CurrentCutCount")
            assert new>count,("Knife did not advance native cut count",count,new)
            count=new
            snapshot("recipe-board-cut-"+str(count))
            snapshot("observer-recipe-board-cut-"+str(count),":98.0")
        assert count>=total
        click_at(*node_at(sid,"cut"))
        time.sleep(2)
        snapshot("recipe-board-result")
        assert native_int("MaxCutCount")==0,"Native output not collected from board"
        x("key","Escape")
        time.sleep(1.5)
        x("keydown","w")
        time.sleep(.65)
        x("keyup","w")
        time.sleep(2)
        # Collect actual dropped entities by movement, not by commands that alter
        # the result. Log remaining stacks to distinguish loss from missed pickup.
        for key in ("d","s","a","w","d","s","a"):
            if all(count_item(player_inventory(),item)==quantity for item,quantity in expected.items()):break
            x("keydown",key)
            time.sleep(.22)
            x("keyup",key)
            time.sleep(.6)
        output=player_inventory()
        print("Board output remaining entities:",command('execute as @e[type=minecraft:item,x=0.5,y=81,z=0.5,distance=..6] run data get entity @s Item'),flush=True)
        actual={item:count_item(output,item) for item in expected}
        print("Native expected output:",expected,"actual collected:",actual,flush=True)
        assert actual==expected,(expected,actual,output)
        assert count_item(output,"minecraft:beef")==0,output
        snapshot("recipe-board-collected")
        print("PASS COOKERY RECIPE: native ingredient -> confirmed strokes -> actual result -> player inventory",flush=True)
    finally:
        ensure_world(logpath)
        command("gamemode creative ChestTester")


def test_jukebox():
    sid="handson_chest:jukebox"
    command("clear ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:music_disc_cat")
    stage("minecraft:jukebox")
    command("tp ChestTester 0.5 81 -1.5 0 30")
    time.sleep(1)
    x("click",3)
    time.sleep(3)
    snapshot("jukebox-open")
    _,_,_,ax,ay,_,_,overlap=panel_for(sid)
    assert overlap==0,"Jukebox interaction overlaps GUI"
    click_at(ax,ay)
    assert count_item(player_inventory(),"minecraft:music_disc_cat")==0,"Disc was not picked up from inventory"
    px,py=node_at(sid,"record")
    x("mousemove",px,py)
    time.sleep(1.4)
    snapshot("jukebox-vertical-preview")
    motion_log=Path("artifacts/client.log")
    motion_offset=len(motion_log.read_text(errors="replace"))
    # Begin recording before the click; process startup must not eat the animation.
    capture=subprocess.Popen(["ffmpeg","-hide_banner","-loglevel","error","-y",
        "-f","x11grab","-video_size","1280x720","-framerate","12","-i",":99.0",
        "-t","5","-c:v","libx264","-preset","ultrafast","-pix_fmt","yuv420p",
        "artifacts/jukebox-insertion-actual.mp4"])
    try:
        time.sleep(.8)
        x("click",1)
        time.sleep(2.4)
        snapshot("jukebox-inserted")
    finally:
        capture.wait(timeout=15)
    assert capture.returncode==0,"Jukebox motion capture failed"
    # Extract consecutive actual framebuffer samples, not separately started grabs.
    subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y",
        "-i","artifacts/jukebox-insertion-actual.mp4","-vf","fps=8",
        "artifacts/jukebox-insertion-frame-%03d.png"],check=True)
    motion=re.findall(r"MCSTUDIO_RECORD_MOTION insert (\d+) ([\d.]+) ([\d.]+)",motion_log.read_text(errors="replace")[motion_offset:])
    assert len({band for band,_,_ in motion})>=4,("No continuous insertion animation",motion)
    heights=[float(height) for _,height,_ in motion]
    assert max(heights)-min(heights)>=8,("Record did not travel into slot",motion)
    assert all(abs(float(yaw)-90)<.01 for _,_,yaw in motion),("Record not vertical",motion)
    assert "minecraft:music_disc_cat" in command("data get block 0 81 0 RecordItem"),"Disc not inserted"
    assert "Test passed" in command("execute if block 0 81 0 minecraft:jukebox[has_record=true]")
    time.sleep(3)
    click_at(*node_at(sid,"record"))
    time.sleep(.3)
    snapshot("jukebox-ejection-motion")
    time.sleep(1.3)
    click_at(ax,ay)
    time.sleep(1)
    snapshot("jukebox-removed")
    assert "Test passed" in command("execute if block 0 81 0 minecraft:jukebox[has_record=false]")
    assert count_item(player_inventory(),"minecraft:music_disc_cat")==1,"Record not returned"
    x("key","Escape")
    time.sleep(3)
    print("PASS: actual jukebox insertion, native record state, removal and return",flush=True)


def player_inventory():
    return command("data get entity ChestTester Inventory")

def click_at(px,py,button=1):
    x("mousemove",px,py)
    time.sleep(0.45)
    x("click",button)
    time.sleep(0.75)

def ensure_world(logpath):
    # Escape closes an active screen but opens the pause menu in the world.
    # Observe the actual screen transition, rather than blindly pressing Escape.
    for _ in range(3):
        screens=re.findall(r"MCSTUDIO_SCREEN ([^\s]+)",logpath.read_text(errors="replace"))
        if not screens or screens[-1]=="NONE": return
        x("key","Escape")
        time.sleep(1.5)
    raise AssertionError("Client could not return to world")

def test_addons():
    # Discover actual registrations from the installed client, not an assumed list of block IDs.
    logpath=Path("artifacts/client.log")
    wait_for(lambda: "MCSTUDIO_STATION_CATALOG_COMPLETE" in logpath.read_text(errors="replace"),30)
    raw=logpath.read_text(errors="replace")
    cases=sorted(set(re.findall(r"MCSTUDIO_STATION ([a-z0-9_]+:[a-z0-9_./-]+) (BLOCK|HELD) ([a-z0-9_]+:[a-z0-9_./-]+)",raw)))
    cases=[c for c in cases if not c[0].startswith("handson_chest:") or c[0].split(":")[1] in {"farmers_basket","fruit_basket","cellar_cabinet","bamboo_tray","cookery_board"}]
    Path("artifacts/station-catalog.tsv").write_text("station\tkind\tobject\n"+"\n".join("\t".join(c) for c in cases)+"\n")
    assert cases,"No addon stations discovered"
    results=[]
    for sid,kind,obj in cases:
        name=sid.replace(":","-").replace("/","-")
        try:
            ensure_world(logpath)
            command("clear ChestTester")
            command("item replace entity ChestTester inventory.0 with minecraft:oak_planks 12")
            command("item replace entity ChestTester inventory.1 with minecraft:apple 3")
            stage((obj+"[facing=up]") if sid=="handson_chest:farmers_basket" else (obj if kind=="BLOCK" else "minecraft:air"))
            if kind=="HELD":
                command("item replace entity ChestTester hotbar.0 with "+obj)
                x("key","1")
            offset=len(logpath.read_text(errors="replace"))
            if kind=="HELD":
                x("keydown","Shift_L")
                try: x("click",3)
                finally: x("keyup","Shift_L")
            else:
                # Aim at the block's real outline (thin boards need a low target).
                command("tp ChestTester 0.5 81 -1.5 0 42" if any(k in obj for k in ("board","tray","basket")) else "tp ChestTester 0.5 81 -1.5 0 30")
                time.sleep(0.8)
                x("click",3)
            time.sleep(3)
            snapshot("compat-"+name+"-open")
            delta=logpath.read_text(errors="replace")[offset:]
            if "MCSTUDIO_FOCUS "+sid+" true" not in delta:
                raise AssertionError("Actual station focus not observed; special opening condition may be required")
            # Native panel, GUI scale 2, 1280x720, width176 and height100:
            # main row centers x=496/532 and y=564. Exchange two stacks
            # via actual clicks and verify authoritative Inventory NBT after restoring.
            before=player_inventory()
            _,_,_,ax,ay,bx,by,obstruction=panel_for(sid)
            assert obstruction==0,"Inventory overlaps protected work area"
            click_at(ax,ay)
            snapshot("compat-"+name+"-carry")
            click_at(bx,by)
            click_at(ax,ay)
            time.sleep(1)
            swapped=player_inventory()
            if swapped==before: raise AssertionError("No server-observed slot exchange")
            click_at(ax,ay)
            click_at(bx,by)
            click_at(ax,ay)
            time.sleep(1)
            snapshot("compat-"+name+"-restored")
            assert player_inventory()==before,"Inventory not restored exactly"
            results.append((sid,kind,obj,"PASS","inventory-only check; NOT a recipe or device-action pass"))
        except Exception as exc:
            results.append((sid,kind,obj,"FAIL",str(exc)))
            snapshot("compat-"+name+"-failure")
        finally:
            ensure_world(logpath)
            time.sleep(1)
            Path("artifacts/station-results.tsv").write_text("station\tkind\tobject\tstatus\tdetail\n"+"\n".join("\t".join(row) for row in results)+"\n")
    passed=sum(row[3]=="PASS" for row in results)
    print(f"Addon inventory-only checks: {passed}/{len(results)} passed",flush=True)
    assert passed==len(results),"Some discovered stations need targeted tests; see station-results.tsv"


def open_verified(sid,block,pitch):
    logpath=Path("artifacts/client.log")
    ensure_world(logpath)
    stage(block)
    command(f"tp ChestTester 0.5 81 -1.5 0 {pitch}")
    time.sleep(2)
    offset=len(logpath.read_text(errors="replace"))
    x("click",3)
    wait_for(lambda: "MCSTUDIO_FOCUS "+sid+" true" in logpath.read_text(errors="replace")[offset:],15)
    time.sleep(2)
    panel=panel_for(sid)
    assert panel[-1]==0,("panel covers work area",panel)
    return panel

def count_item(text,item):
    result=0
    for part in re.findall(r"\{[^{}]*\}",text):
        if re.search(r'id:\s*"'+re.escape(item)+r'"',part):
            m=re.search(r'count:\s*(\d+)',part)
            if m:result+=int(m.group(1))
    return result

def test_native_transfer(name,block,sid,node,field,pitch):
    command("clear ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:apple 3")
    _,_,_,ax,ay,_,_,_=open_verified(sid,block,pitch)
    snapshot(name+"-open")
    before=count_item(player_inventory(),"minecraft:apple")
    assert before==3
    click_at(ax,ay)
    time.sleep(.5)
    click_at(*node_at(sid,node))
    time.sleep(1)
    stored=command("data get block 0 81 0 "+field)
    assert count_item(stored,"minecraft:apple")==3,stored
    snapshot(name+"-stored")
    snapshot("observer-"+name+"-stored",":98.0")
    click_at(*node_at(sid,node))
    click_at(ax,ay)
    time.sleep(1)
    assert count_item(player_inventory(),"minecraft:apple")==3,player_inventory()
    assert count_item(command("data get block 0 81 0 "+field),"minecraft:apple")==0
    snapshot(name+"-returned")
    ensure_world(Path("artifacts/client.log"))
    print("PASS NATIVE TRANSFER: "+name+" player -> real block inventory -> player, exact three apples",flush=True)

def recipe_only():
    logpath=Path("artifacts/client.log")
    time.sleep(4)
    windows=subprocess.check_output(["xdotool","search","--onlyvisible","--name","Minecraft"],text=True).splitlines()
    x("windowfocus","--sync",windows[-1])
    cases=[
        ("cookery-board-recipe",test_cookery_board_recipe),
        ("cookery-bamboo-tray",lambda: test_native_transfer("recipe-tray","kaleidoscope_cookery:bamboo_tray","handson_chest:bamboo_tray","tray_0","Items",40)),
        ("cookery-fruit-basket",lambda: test_native_transfer("recipe-fruit","kaleidoscope_cookery:fruit_basket[facing=north]","handson_chest:fruit_basket","fruit_0","BasketItems",37)),
        ("jukebox-native",test_jukebox),
    ]
    results=[]
    for name,fn in cases:
        started=time.monotonic()
        try:
            ensure_world(logpath)
            fn()
            results.append((name,"PASS","native state verified"))
        except Exception as exc:
            import traceback
            traceback.print_exc()
            results.append((name,"FAIL",repr(exc).replace("\n"," ")))
            snapshot(name+"-failed")
        finally:
            try:ensure_world(logpath)
            except Exception as exc:print("Screen reset failed:",exc,flush=True)
            print(name,results[-1],round(time.monotonic()-started,1),"s",flush=True)
            Path("artifacts/recipe-results.tsv").write_text("case\tstatus\tdetail\n"+"\n".join("\t".join(row) for row in results)+"\n")
    assert all(row[1]=="PASS" for row in results),results



def ref_count(item):
    return count_item(player_inventory(),item)

def ref_open(sid,block,pitch,heat=False):
    command("clear ChestTester")
    if heat:
        # Stage actual stove/campfire below the cooking block after the reset.
        stage(block)
        command("setblock 0 80 0 minecraft:campfire[lit=true]")
        command(f"tp ChestTester 0.5 81 -1.5 0 {pitch}")
        time.sleep(2)
        offset=len(Path("artifacts/client.log").read_text(errors="replace"))
        x("click",3)
        wait_for(lambda:"MCSTUDIO_FOCUS "+sid+" true" in Path("artifacts/client.log").read_text(errors="replace")[offset:],15)
        time.sleep(2)
        return panel_for(sid)
    return open_verified(sid,block,pitch)

def shift_click_at(px,py):
    x("mousemove",px,py)
    x("keydown","Shift_L")
    try:x("click",1)
    finally:x("keyup","Shift_L")
    time.sleep(1)

def ref_board():
    sid="handson_delight:cutting_board"
    _,_,_,ax,ay,bx,by,_=ref_open(sid,"farmersdelight:cutting_board[facing=north]",42)
    command("item replace entity ChestTester inventory.0 with minecraft:beef")
    command("item replace entity ChestTester inventory.1 with farmersdelight:iron_knife")
    time.sleep(1)
    shift_click_at(ax,ay)
    assert ref_count("minecraft:beef")==0,"Ingredient not placed"
    snapshot("reference-delight-board-loaded")
    # Real board behavior offers the knife from inventory. Try the actual surface
    # around the food and cutting marks; never send station actions directly.
    px,py=node_at(sid,"surface")
    for dx,dy in [(0,0),(-12,0),(12,0),(-24,0),(24,0),(0,-12),(0,12)]:
        click_at(px+dx,py+dy)
        time.sleep(.45)
        if ref_count("farmersdelight:minced_beef")>0:break
    snapshot("reference-delight-board-cut")
    assert ref_count("farmersdelight:minced_beef")>0,"No actual minced beef in inventory"

def ref_skillet():
    sid="handson_delight:skillet"
    _,_,_,ax,ay,_,_,_=ref_open(sid,"farmersdelight:skillet[facing=north]",40,True)
    command("item replace entity ChestTester inventory.0 with minecraft:beef")
    time.sleep(1)
    shift_click_at(ax,ay)
    assert ref_count("minecraft:beef")==0,"Food not placed in native pan"
    snapshot("reference-delight-skillet-loaded")
    for n in range(12):
        px,py=node_at(sid,"handle")
        x("mousemove",px,py)
        x("mousedown",1)
        x("mousemove",px,py-25)
        x("mouseup",1)
        time.sleep(2)
        if n in (0,3,7):snapshot("reference-delight-skillet-toss-"+str(n))
        click_at(*node_at(sid,"food"))
        if ref_count("minecraft:cooked_beef")>0:break
    assert ref_count("minecraft:cooked_beef")>0,"Native skillet recipe not completed"
    snapshot("reference-delight-skillet-served")

def ref_pot():
    import math
    sid="handson_delight:cooking_pot"
    _,_,_,ax,ay,bx,by,_=ref_open(sid,"farmersdelight:cooking_pot[facing=north]",35,True)
    for i,item in enumerate(("minecraft:carrot","minecraft:potato","minecraft:beetroot","farmersdelight:cabbage","minecraft:bowl")):
        command(f"item replace entity ChestTester inventory.{i} with {item}")
    time.sleep(1)
    for i in range(4):shift_click_at(ax+i*(bx-ax),ay)
    for item in ("minecraft:carrot","minecraft:potato","minecraft:beetroot","farmersdelight:cabbage"):
        assert ref_count(item)==0,"Ingredient not transferred: "+item
    snapshot("reference-delight-pot-loaded")
    hx,hy=node_at(sid,"ladle")
    px,py=node_at(sid,"mouth")
    logpath=Path("artifacts/client.log")
    offset=len(logpath.read_text(errors="replace"))
    x("mousemove",hx,hy)
    time.sleep(.5)
    x("mousedown",1)
    try:
        for n in range(320):
            ang=n*.21
            x("mousemove",round(px+31*math.cos(ang)),round(py+17*math.sin(ang)))
            time.sleep(.10)
            if n in (15,65,130,195,260):
                snapshot("reference-delight-pot-stir-"+str(n))
                snapshot("observer-reference-delight-pot-stir-"+str(n),":98.0")
    finally:
        x("mouseup",1)
    samples=re.findall(r"MCSTUDIO_STIR ([\d.eE+-]+) ([\d.eE+-]+) ([\d.eE+-]+) ([\d.eE+-]+)",logpath.read_text(errors="replace")[offset:])
    active=[tuple(map(float,row)) for row in samples if float(row[0])>.5]
    print("Original Delight accepted stirring samples:",len(active),flush=True)
    assert len(active)>=5,"No confirmed continuous stirring"
    assert len({(round(row[1],1),round(row[2],1)) for row in active})>=4,"Spoon did not move across soup"
    assert max(row[3] for row in active)>0,"No actual cooking progress"
    snapshot("reference-delight-pot-stir-finished")
    _,_,_,ax,ay,bx,by,_=panel_for(sid)
    click_at(ax+4*(bx-ax),ay)
    click_at(*node_at(sid,"soup"))
    time.sleep(2)
    snapshot("reference-delight-pot-served")
    # The native scoop replaces the carried empty bowl with the meal, not a
    # player inventory slot. Put it away through the normal panel interaction.
    _,_,_,ax,ay,bx,by,_=panel_for(sid)
    if ref_count("farmersdelight:vegetable_soup")==0:
        click_at(ax+4*(bx-ax),ay)
        time.sleep(1)
    snapshot("reference-delight-pot-meal-in-inventory")
    assert ref_count("farmersdelight:vegetable_soup")>0,"No native vegetable soup returned to inventory"


def delight_reference():
    time.sleep(4)
    windows=subprocess.check_output(["xdotool","search","--onlyvisible","--name","Minecraft"],text=True).splitlines()
    x("windowfocus","--sync",windows[-1])
    logpath=Path("artifacts/client.log")
    results=[]
    for name,fn in [("cutting_board",ref_board),("skillet",ref_skillet),("cooking_pot",ref_pot)]:
        try:
            ensure_world(logpath)
            fn()
            results.append((name,"PASS","actual completed native food recipe"))
        except Exception as exc:
            results.append((name,"FAIL",str(exc).replace("\n"," ")))
            snapshot("reference-"+name+"-failed")
        finally:
            try:ensure_world(logpath)
            except Exception as exc:print("reset:",exc,flush=True)
            Path("artifacts/delight-reference-results.tsv").write_text("station\tstatus\tdetail\n"+"\n".join("\t".join(row) for row in results)+"\n")
            print(results[-1],flush=True)
    assert all(row[1]=="PASS" for row in results),results



# Native cooking appliances: genuine client mouse input, normal game ticks,
# RCON used only to arrange initial equipment and inspect authoritative NBT.
def appliance_open(name,block,pitch,items):
    sid="handson_chest:cookery_"+name
    panel=ref_open(sid,block,pitch,True)
    command("gamemode survival ChestTester")
    for i,stack in enumerate(items):
        assert "Unknown" not in command(f"item replace entity ChestTester inventory.{i} with {stack}")
    time.sleep(1)
    snapshot(name+"-open")
    return sid,panel

def appliance_slot(sid,i):
    _,_,_,ax,ay,bx,by,_=panel_for(sid)
    return ax+i*(bx-ax),ay

def appliance_put(sid,i,node="mouth",n=1):
    click_at(*appliance_slot(sid,i))
    for _ in range(n):click_at(*node_at(sid,node))

def block_nbt(field=""):
    return command("data get block 0 81 0"+(" "+field if field else ""))

def block_number(field):
    m=re.search(r"data: (-?\d+)",block_nbt(field))
    if not m:raise AssertionError("Missing native field: "+field+" "+block_nbt())
    return int(m.group(1))

def verify_vessel_motion(log_offset,block):
    log=Path("artifacts/client.log").read_text(errors="replace")[log_offset:]
    matches=re.findall(r"MCSTUDIO_VESSEL_LID "+re.escape(block)+r" ([\d.Ee+-]+) ([\d.Ee+-]+) ([\d.Ee+-]+)",log)
    assert len(matches)>=3,("Missing continuous vessel lid motion",block,matches)
    xs=[float(x) for _,x,_ in matches]
    ys=[float(y) for _,_,y in matches]
    assert max(xs)-min(xs)>8,("Lid did not travel laterally",block,matches)
    assert max(ys)>1,("Lid did not lift off vessel",block,matches)

def test_steamer_recipe():
    sid,_=appliance_open("steamer","kaleidoscope_cookery:steamer[half=true,has_lid=false]",36,["minecraft:slime_ball 2"])
    appliance_put(sid,0)
    assert count_item(block_nbt("Items"),"minecraft:slime_ball")==2,block_nbt()
    assert ref_count("minecraft:slime_ball")==0
    snapshot("steamer-loaded")
    click_at(*node_at(sid,"lid"))
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:steamer[has_lid=true]"),"Steamer lid did not close"
    snapshot("steamer-lid-closed")
    # Native recipe is normally 1200 ticks; no time or NBT overrides.
    wait_for(lambda:count_item(block_nbt("Items"),"kaleidoscope_cookery:qingtuan")==2,150)
    snapshot("steamer-cooked")
    motion_start=len(Path("artifacts/client.log").read_text(errors="replace"))
    x("mousemove",*node_at(sid,"lid_handle"))
    time.sleep(.4)
    snapshot("steamer-lid-outline")
    click_at(*node_at(sid,"lid_handle"))
    time.sleep(.9)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:steamer[has_lid=false]"),"Steamer lid did not open"
    verify_vessel_motion(motion_start,"kaleidoscope_cookery:steamer")
    snapshot("steamer-lid-removed")
    click_at(*node_at(sid,"mouth"))
    wait_for(lambda:ref_count("kaleidoscope_cookery:qingtuan")==2,10)
    assert count_item(block_nbt("Items"),"kaleidoscope_cookery:qingtuan")==0
    snapshot("steamer-served")
    print("PASS native steamer: 2 slime balls -> 2 qingtuan",flush=True)

def test_teapot_recipe():
    sid,_=appliance_open("teapot","kaleidoscope_cookery:teapot[facing=north]",39,
        ["minecraft:water_bucket","kaleidoscope_cookery:barley_tea_bag"])
    x("mousemove",*node_at(sid,"teapot_lid"))
    time.sleep(.5)
    snapshot("teapot-lid-hover")
    lid_log=Path("artifacts/client.log")
    lid_offset=len(lid_log.read_text(errors="replace"))
    cap=subprocess.Popen(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","x11grab","-video_size","1280x720","-framerate","15","-i",":99.0","-t","4","-c:v","libx264","-preset","ultrafast","-pix_fmt","yuv420p","artifacts/teapot-lid-actual.mp4"])
    try:
        time.sleep(.65)
        click_at(*node_at(sid,"teapot_lid"))
        time.sleep(1.2)
        snapshot("teapot-open-empty")
    finally:
        cap.wait(timeout=12)
    assert cap.returncode==0,"Teapot lid capture failed"
    motion=re.findall(r"MCSTUDIO_TEAPOT_LID (\d+) ([\d.Ee+-]+) ([\d.Ee+-]+) ([\d.Ee+-]+)",lid_log.read_text(errors="replace")[lid_offset:])
    assert len(set(k for k,_,_,_ in motion))>=4,("Missing continuous lid movement",motion)
    assert max(float(y) for _,y,_,_ in motion)>2,("Lid never cleared opening",motion)
    assert min(float(z) for _,_,z,_ in motion)<-10,("Lid never left opening",motion)
    assert max(float(a) for _,_,_,a in motion)>70,("Handle did not fold clear",motion)
    offset=len(Path("artifacts/client.log").read_text(errors="replace"))
    appliance_put(sid,0)
    assert ref_count("minecraft:water_bucket")==0,"Water not transferred"
    assert ref_count("minecraft:bucket")==1,"Empty bucket not returned"
    time.sleep(1.3)
    samples=re.findall(r"MCSTUDIO_TEA_TRANSFER 1 (\d+) ([\d.Ee+-]+)",Path("artifacts/client.log").read_text(errors="replace")[offset:])
    assert len(set(b for b,_ in samples))>=3 and max(float(a) for _,a in samples)>.5,("No rendered bucket motion",samples)
    snapshot("teapot-filled")
    click_at(*node_at(sid,"teapot_lid"))
    time.sleep(1.2)
    # A real empty bucket drains the native water before brewing; refill normally.
    command("item replace entity ChestTester inventory.2 with minecraft:bucket")
    time.sleep(.8)
    offset=len(Path("artifacts/client.log").read_text(errors="replace"))
    appliance_put(sid,2)
    time.sleep(1.3)
    assert ref_count("minecraft:water_bucket")==1,player_inventory()
    samples=re.findall(r"MCSTUDIO_TEA_TRANSFER 2 (\d+) ([\d.Ee+-]+)",Path("artifacts/client.log").read_text(errors="replace")[offset:])
    assert len(set(b for b,_ in samples))>=3 and max(float(a) for _,a in samples)>.5,("No rendered drain motion",samples)
    snapshot("teapot-drained")
    # Locate the actual returned bucket, which upstream places in a free hotbar slot.
    # Use an explicit inventory transfer for the next test setup, never alter block NBT.
    click_at(*node_at(sid,"teapot_lid"))
    time.sleep(1.2)
    command("clear ChestTester minecraft:water_bucket 1")
    command("item replace entity ChestTester inventory.0 with minecraft:water_bucket")
    time.sleep(.8)
    appliance_put(sid,0)
    time.sleep(1.3)
    assert ref_count("minecraft:water_bucket")==0,player_inventory()
    appliance_put(sid,1)
    assert "barley_tea_bag" in block_nbt("Input"),block_nbt()
    assert ref_count("kaleidoscope_cookery:barley_tea_bag")==0
    snapshot("teapot-loaded")
    click_at(*node_at(sid,"teapot_lid"))
    time.sleep(1.2)
    snapshot("teapot-lid-closed")
    wait_for(lambda:block_number("Status")==2,100)
    brewed=block_nbt("Result")
    assert "barley_tea" in brewed and "barley_tea_bag" not in brewed,brewed
    snapshot("teapot-brewed")
    click_at(*node_at(sid,"take"))
    wait_for(lambda:"kaleidoscope_cookery:teapot" in player_inventory(),10)
    assert "barley_tea" in player_inventory(),player_inventory()
    assert "Test passed" in command("execute if block 0 81 0 minecraft:air")
    snapshot("teapot-collected")
    # Use the exact brewed teapot from this test, not fabricated item NBT.
    pot_slot=next((i for i in range(9) if "Test passed" in command(f"execute if items entity ChestTester hotbar.{i} kaleidoscope_cookery:teapot")),None)
    assert pot_slot is not None,player_inventory()
    x("key","9" if pot_slot!=8 else "8")
    cup_sid="handson_chest:cookery_teacup"
    open_verified(cup_sid,"kaleidoscope_cookery:empty_cup[facing=north,cup_count=2]",42)
    snapshot("tea-empty-cups")
    click_at(*appliance_slot(cup_sid,pot_slot))
    click_at(*node_at(cup_sid,"slot_0"))
    wait_for(lambda:"Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:barley_tea[cup_count=2,tea_count=1]"),10)
    time.sleep(1.3)
    snapshot("tea-first-pour")
    click_at(*node_at(cup_sid,"slot_0"))
    wait_for(lambda:"Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:barley_tea[cup_count=2,tea_count=2]"),10)
    time.sleep(1.3)
    snapshot("tea-two-cups-filled")
    click_at(*appliance_slot(cup_sid,pot_slot))
    click_at(*node_at(cup_sid,"slot_0"))
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:barley_tea[cup_count=1,tea_count=1]")
    snapshot("tea-served")
    print("PASS native teapot: brew, collect original pot, pour two real tea cups and serve",flush=True)

def test_wok_recipe():
    import math
    sid,_=appliance_open("wok","kaleidoscope_cookery:pot[facing=north]",43,
        ["kaleidoscope_cookery:kitchen_shovel","kaleidoscope_cookery:oil","minecraft:porkchop 3","minecraft:sugar 3","minecraft:bowl 8"])
    appliance_put(sid,0,"shovel")
    assert ref_count("kaleidoscope_cookery:kitchen_shovel")==0,"Shovel not transferred from player inventory"
    snapshot("wok-shovel-equipped")
    appliance_put(sid,1,"stir_area")
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:pot[has_oil=true]"),"Oil not accepted at wok work surface"
    snapshot("wok-oil")
    appliance_put(sid,2,"stir_area",3)
    assert count_item(block_nbt("Inputs"),"minecraft:porkchop")==3,"Pork input not accepted: "+block_nbt()
    snapshot("wok-pork-loaded")
    appliance_put(sid,3,"stir_area",3)
    assert count_item(block_nbt("Inputs"),"minecraft:porkchop")==3,block_nbt()
    assert count_item(block_nbt("Inputs"),"minecraft:sugar")==3,block_nbt()
    snapshot("wok-loaded")
    px,py=node_at(sid,"stir_area")
    x("mousemove",px,py)
    time.sleep(.45)
    idle_before=(block_number("Status"),block_number("StirFryCount"))
    x("mousedown",1)
    try:
        time.sleep(.85)
        snapshot("wok-stationary-hold")
    finally:
        x("mouseup",1)
    time.sleep(.55)
    idle_after=(block_number("Status"),block_number("StirFryCount"))
    assert idle_before==idle_after,("Stationary mouse incorrectly advanced native wok",idle_before,idle_after)
    snapshot("wok-stationary-release")
    print("PASS wok stationary hold/release did not advance native stir state",flush=True)
    # Separate physical handle gesture: the pan itself must move, not just its food.
    server_log=Path("artifacts/server.log")
    client_log=Path("artifacts/client.log")
    server_offset=len(server_log.read_text(errors="replace"))
    client_offset=len(client_log.read_text(errors="replace"))
    hx,hy=node_at(sid,"pan_handle")
    capture=subprocess.Popen(["ffmpeg","-hide_banner","-loglevel","error","-y",
        "-f","x11grab","-video_size","1280x720","-framerate","12","-i",":99.0",
        "-t","4","-c:v","libx264","-preset","ultrafast","-pix_fmt","yuv420p",
        "artifacts/wok-toss-actual.mp4"])
    try:
        x("mousemove",hx,hy)
        time.sleep(.65)
        x("mousedown",1)
        try:
            for step in range(1,13):
                x("mousemove",hx,hy-step*4)
                time.sleep(.035)
        finally:x("mouseup",1)
        wait_for(lambda:"MCSTUDIO_WOK_TOSS " in server_log.read_text(errors="replace")[server_offset:],5)
        time.sleep(.95)
    finally:
        capture.wait(timeout=15)
    assert capture.returncode==0,"Pan toss capture failed"
    samples=re.findall(r"MCSTUDIO_WOK_RENDER (\d+) ([\d.Ee+-]+) ([\d.Ee+-]+)",client_log.read_text(errors="replace")[client_offset:])
    assert len(samples)>=3,("No continuous native pan render motion",samples)
    assert max(float(lift) for _,lift,_ in samples)>.16,("Pan body did not leave stove",samples)
    assert max(abs(float(tilt)) for _,_,tilt in samples)>.15,("Pan body did not tilt",samples)
    assert block_number("Status")==1,("Toss did not start real cooking",block_nbt())
    subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y","-i","artifacts/wok-toss-actual.mp4",
        "-vf","fps=8","artifacts/wok-toss-frame-%03d.png"],check=True)
    print("PASS wok handle toss: native recipe started and actual pan render lifted/tilted",flush=True)
    px,py=node_at(sid,"stir_area")
    x("mousemove",px,py)
    time.sleep(.35)
    x("mousedown",1)
    accepted=[]
    started=time.monotonic()
    try:
        for n in range(600):
            a=n*.29
            x("mousemove",round(px+34*math.cos(a)),round(py+19*math.sin(a)))
            time.sleep(.09)
            if n%8==0:
                state=block_number("Status")
                if state==1:
                    accepted.append(block_number("StirFryCount"))
                if state==2:break
                if state==3:raise AssertionError("Wok burnt")
            if n in (12,45,90,150,230):snapshot("wok-stir-"+str(n))
            if time.monotonic()-started>85:break
    finally:x("mouseup",1)
    assert block_number("Status")==2,block_nbt()
    assert accepted and min(accepted)==0,"Required native stir-fry count not completed"
    assert "sweet_and_sour_pork" in block_nbt("Result"),block_nbt()
    snapshot("wok-finished")
    appliance_put(sid,4,"stir_area")
    wait_for(lambda:ref_count("kaleidoscope_cookery:sweet_and_sour_pork")>0,10)
    snapshot("wok-served")
    print("PASS native wok: real oil, six ingredients, stir count, finished recipe and serving",flush=True)


def test_stockpot_recipe():
    sid,_=appliance_open("stockpot","kaleidoscope_cookery:stockpot[facing=north]",39,
        ["minecraft:water_bucket","minecraft:bone 7","kaleidoscope_cookery:stockpot_lid","minecraft:bowl 8"])
    appliance_put(sid,0)
    assert block_number("Status")==1,block_nbt()
    assert ref_count("minecraft:water_bucket")==0
    snapshot("stockpot-water")
    appliance_put(sid,1,"mouth",7)
    assert count_item(block_nbt("Inputs"),"minecraft:bone")==7,block_nbt()
    snapshot("stockpot-loaded")
    import math
    sx,sy=node_at(sid,"ladle")
    x("mousemove",sx,sy)
    time.sleep(.45)
    snapshot("stockpot-ladle-outline")
    log=Path("artifacts/client.log")
    off=len(log.read_text(errors="replace"))
    cap=subprocess.Popen(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","x11grab","-video_size","1280x720","-framerate","15","-i",":99.0","-t","5","-c:v","libx264","-preset","ultrafast","-pix_fmt","yuv420p","artifacts/stockpot-stir-actual.mp4"])
    try:
        time.sleep(.6)
        x("mousedown",1)
        try:
            cx,cy=node_at(sid,"mouth")
            for i in range(60):
                a=i*math.tau/20
                x("mousemove",int(cx+22*math.cos(a)),int(cy+12*math.sin(a)))
                time.sleep(.045)
        finally:x("mouseup",1)
        time.sleep(.45)
    finally:cap.wait(timeout=15)
    assert cap.returncode==0,"Stockpot stir capture failed"
    samples=re.findall(r"MCSTUDIO_STOCKPOT_STIR ([\d.Ee+-]+) ([\d.Ee+-]+) ([\d.Ee+-]+)",log.read_text(errors="replace")[off:])
    assert len(samples)>=4,("No actual stir motion",samples)
    assert max(float(a) for a,_,_ in samples)-min(float(a) for a,_,_ in samples)>.5,("No spoon travel",samples)
    assert max(abs(float(v)) for _,_,v in samples)>.05,("No liquid current",samples)
    assert count_item(block_nbt("Inputs"),"minecraft:bone")==7,"Stirring changed real ingredients"
    snapshot("stockpot-stir-release")
    appliance_put(sid,2,"lid")
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:stockpot[has_lid=true]")
    snapshot("stockpot-covered")
    wait_for(lambda:block_number("Status")==3,150)
    assert "pork_bone_soup" in block_nbt("Result"),block_nbt()
    motion_start=len(Path("artifacts/client.log").read_text(errors="replace"))
    x("mousemove",*node_at(sid,"lid_handle"))
    time.sleep(.4)
    snapshot("stockpot-lid-outline")
    click_at(*node_at(sid,"lid_handle"))
    time.sleep(.9)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:stockpot[has_lid=false]"),"Stockpot lid did not reopen"
    verify_vessel_motion(motion_start,"kaleidoscope_cookery:stockpot")
    snapshot("stockpot-cooked")
    appliance_put(sid,3)
    wait_for(lambda:ref_count("kaleidoscope_cookery:pork_bone_soup")>0,12)
    snapshot("stockpot-served")
    print("PASS native stockpot: soup base, seven bones, lid, real cooking and serving",flush=True)


def test_tavern_barrel():
    sid="handson_chest:tavern_barrel"
    command("clear ChestTester")
    stage("minecraft:air")
    command("item replace entity ChestTester hotbar.0 with kaleidoscope_tavern:barrel")
    x("key","1")
    command("tp ChestTester 0.5 81 -2.5 facing 0.5 80.95 0.5")
    time.sleep(1)
    x("click",3)
    wait_for(lambda:"Test passed" in command("execute if block 0 81 0 kaleidoscope_tavern:barrel[layer=floor,index=4]"),8)
    for y,layer in enumerate(("floor","wall","ceiling"),81):
        for z in range(-1,2):
            for px in range(-1,2):
                index=(z+1)*3+px+1
                assert "Test passed" in command(f"execute if block {px} {y} {z} kaleidoscope_tavern:barrel[layer={layer},index={index}]"),(px,y,z,index)
    command("clear ChestTester")
    x("key","9")
    command("tp ChestTester 0.5 84.2 0.5 0 90")
    time.sleep(1.3)
    log=Path("artifacts/client.log")
    off=len(log.read_text(errors="replace"))
    x("click",3)
    wait_for(lambda:"MCSTUDIO_FOCUS "+sid+" true" in log.read_text(errors="replace")[off:],15)
    time.sleep(1)
    snapshot("barrel-open-initial")
    def is_open():
        return bool(re.search(r"data: 1b",block_nbt("open")))
    assert is_open(),block_nbt()
    click_at(*node_at(sid,"lid"))
    time.sleep(1)
    assert not is_open(),block_nbt()
    snapshot("barrel-closed-empty")
    click_at(*node_at(sid,"lid"))
    time.sleep(1)
    assert is_open(),block_nbt()
    command("gamemode survival ChestTester")
    for i in range(4):command(f"item replace entity ChestTester inventory.{i} with minecraft:water_bucket")
    command("item replace entity ChestTester inventory.4 with minecraft:wheat")
    time.sleep(1)
    for i in range(4):
        appliance_put(sid,i)
    fluid=block_nbt("fluid")
    assert "minecraft:water" in fluid and "4000" in fluid,fluid
    appliance_put(sid,4)
    assert "minecraft:wheat" in block_nbt("ingredient"),block_nbt()
    snapshot("barrel-loaded")
    x("mousemove",*node_at(sid,"lid"))
    time.sleep(.5)
    snapshot("barrel-lid-outline")
    click_at(*node_at(sid,"lid"))
    time.sleep(1)
    assert not is_open(),block_nbt()
    wait_for(lambda:block_number("brew_level")>=1,20)
    assert "kaleidoscope_tavern:whiskey" in block_nbt("output"),block_nbt()
    snapshot("barrel-fermenting")
    click_at(*node_at(sid,"lid"))
    assert not is_open(),"Native fermentation lock was bypassed"
    snapshot("barrel-locked")
    print("PASS native barrel: placed 27 parts, open/close, four buckets, ingredient, fermentation start and locked lid; maturation separate",flush=True)

def test_kitchenware_racks():
    sid="handson_chest:cookery_kitchenware_racks"
    command("clear ChestTester")
    x("key","9")
    open_verified(sid,"kaleidoscope_cookery:kitchenware_racks[facing=north]",22)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:iron_shovel")
    command("item replace entity ChestTester inventory.1 with minecraft:iron_pickaxe")
    time.sleep(.8)
    appliance_put(sid,0,"left")
    appliance_put(sid,1,"right")
    assert "minecraft:iron_shovel" in block_nbt("LeftItem"),block_nbt()
    assert "minecraft:iron_pickaxe" in block_nbt("RightItem"),block_nbt()
    x("mousemove",*node_at(sid,"left"))
    time.sleep(.5)
    snapshot("rack-tool-outline")
    click_at(*node_at(sid,"left"))
    click_at(*node_at(sid,"right"))
    assert ref_count("minecraft:iron_shovel")==1 and ref_count("minecraft:iron_pickaxe")==1,player_inventory()
    assert "minecraft:iron_" not in block_nbt(),block_nbt()
    snapshot("rack-tools-returned")
    print("PASS native independent rack tool positions and return",flush=True)

def test_kitchen_shelf():
    sid="handson_chest:cookery_kitchen_shelf"
    command("clear ChestTester")
    x("key","9")
    open_verified(sid,"kaleidoscope_cookery:kitchen_shelf[facing=north,part=single]",25)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:apple 4")
    time.sleep(.8)
    appliance_put(sid,0,"shelf_top",4)
    assert count_item(block_nbt("Inventory"),"minecraft:apple")==4,block_nbt()
    snapshot("shelf-loaded")
    click_at(*node_at(sid,"shelf_bottom"))
    assert count_item(block_nbt("Inventory"),"minecraft:apple")==3,block_nbt()
    command("setblock 1 81 0 minecraft:redstone_block")
    wait_for(lambda:count_item(block_nbt("Inventory"),"minecraft:apple")==2,8)
    snapshot("shelf-redstone-dispense")
    command("setblock 1 81 0 minecraft:air")
    print("PASS native shelf deposits, single retrieval and redstone dispense",flush=True)

def test_shawarma_spit():
    sid="handson_chest:cookery_shawarma_spit"
    command("clear ChestTester")
    x("key","9")
    stage("minecraft:air")
    command("setblock 0 81 0 kaleidoscope_cookery:shawarma_spit[facing=north,half=lower]")
    command("setblock 0 82 0 kaleidoscope_cookery:shawarma_spit[facing=north,half=upper]")
    command("tp ChestTester 0.5 81 -2.5 facing 0.5 81.5 0.5")
    time.sleep(1)
    off=len(Path("artifacts/client.log").read_text(errors="replace"))
    x("click",3)
    wait_for(lambda:"MCSTUDIO_FOCUS "+sid+" true" in Path("artifacts/client.log").read_text(errors="replace")[off:],15)
    time.sleep(1)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:beef 3")
    command("item replace entity ChestTester inventory.1 with minecraft:porkchop 2")
    time.sleep(.8)
    appliance_put(sid,0,"lower")
    appliance_put(sid,1,"upper")
    assert count_item(block_nbt("CookingItem"),"minecraft:beef")==3,block_nbt()
    assert count_item(command("data get block 0 82 0 CookingItem"),"minecraft:porkchop")==2
    before=block_number("CookTime")
    time.sleep(1.5)
    assert block_number("CookTime")==before,"Unpowered spit cooked"
    snapshot("shawarma-unpowered")
    command("setblock 1 81 0 minecraft:redstone_block")
    wait_for(lambda:block_number("CookTime")<before,8)
    snapshot("shawarma-rotating")
    wait_for(lambda:block_number("CookTime")==0,90)
    wait_for(lambda:count_item(command("data get block 0 82 0 CookingItem"),"minecraft:porkchop")==0,90)
    click_at(*node_at(sid,"lower"))
    click_at(*node_at(sid,"upper"))
    assert ref_count("minecraft:cooked_beef")==3 and ref_count("minecraft:cooked_porkchop")==2,player_inventory()
    snapshot("shawarma-served")
    command("setblock 1 81 0 minecraft:air")
    command("setblock 0 82 0 minecraft:air")
    print("PASS native two-tier spit, power gate, cooking and retrieval",flush=True)

def test_trash_can():
    sid="handson_chest:cookery_trash_can"
    command("clear ChestTester")
    x("key","9")
    open_verified(sid,"kaleidoscope_cookery:trash_can[facing=north]",32)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:cobblestone 3")
    time.sleep(.8)
    appliance_put(sid,0,"discard")
    assert count_item(block_nbt("Storage"),"minecraft:cobblestone")==3,block_nbt()
    snapshot("trash-deposited")
    click_at(*node_at(sid,"recover"))
    assert ref_count("minecraft:cobblestone")==3,player_inventory()
    assert count_item(block_nbt("Storage"),"minecraft:cobblestone")==0,block_nbt()
    snapshot("trash-recovered")
    print("PASS native trash deposit and recovery",flush=True)

def test_serving_storage(name,item,slots,field="items"):
    sid="handson_chest:tavern_"+name
    command("clear ChestTester")
    x("key","9")
    pitch=12 if name=="glassware_holder" else 39
    open_verified(sid,"kaleidoscope_tavern:"+name+"[facing=north]",pitch)
    command("gamemode survival ChestTester")
    # Each slot receives its own stack, so the cursor is empty after each insert.
    for i in range(slots):
        command(f"item replace entity ChestTester inventory.{i} with {item}")
    time.sleep(.8)
    for i in range(slots):
        appliance_put(sid,i,"slot_"+str(i))
    assert count_item(block_nbt(field) if field else block_nbt(),item)==slots,block_nbt()
    snapshot(name+"-loaded")
    x("mousemove",*node_at(sid,"slot_0"))
    time.sleep(.5)
    snapshot(name+"-outline")
    for i in range(slots):
        click_at(*node_at(sid,"slot_"+str(i)))
        click_at(*appliance_slot(sid,i))
    assert ref_count(item)==slots,player_inventory()
    assert count_item(block_nbt(field) if field else block_nbt(),item)==0,block_nbt()
    snapshot(name+"-empty")
    print("PASS native "+name+" independent slots and exact inventory conservation",flush=True)

def test_glassware_holder():
    test_serving_storage("glassware_holder","kaleidoscope_tavern:empty_glassware",4)
def test_tilted_rack():
    test_serving_storage("tilted_rack","kaleidoscope_tavern:wine",3)
def test_circular_rack():
    test_serving_storage("circular_rack","kaleidoscope_tavern:wine",6)
def test_bottle_holder():
    test_serving_storage("holder","kaleidoscope_tavern:wine",1)
def test_bar_cabinet():
    test_serving_storage("bar_cabinet","kaleidoscope_tavern:wine",2,"")

def test_stove():
    sid="handson_chest:cookery_stove"
    command("clear ChestTester")
    x("key","9")
    open_verified(sid,"kaleidoscope_cookery:stove[facing=north,lit=false]",35)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:fire_charge 2")
    command("item replace entity ChestTester inventory.1 with minecraft:iron_shovel")
    time.sleep(1)
    appliance_put(sid,0)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:stove[lit=true]")
    click_at(*appliance_slot(sid,0))
    assert ref_count("minecraft:fire_charge")==1,player_inventory()
    snapshot("stove-lit")
    appliance_put(sid,1)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:stove[lit=false]")
    click_at(*appliance_slot(sid,1))
    assert "damage: 1" in player_inventory() or '"minecraft:damage": 1' in player_inventory(),player_inventory()
    snapshot("stove-extinguished")
    print("PASS native stove ignition, charge consumption, shovel extinguish and durability",flush=True)

def test_oil_pot():
    sid="handson_chest:cookery_oil_pot"
    command("clear ChestTester")
    open_verified(sid,"kaleidoscope_cookery:oil_pot[facing=north,has_oil=false]",35)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with kaleidoscope_cookery:oil 16")
    time.sleep(.8)
    appliance_put(sid,0)
    assert block_number("OilCount")==16,block_nbt()
    snapshot("oil-pot-filled")
    click_at(*node_at(sid,"mouth"))
    click_at(*appliance_slot(sid,0))
    assert block_number("OilCount")==0,block_nbt()
    assert ref_count("kaleidoscope_cookery:oil")==16,player_inventory()
    snapshot("oil-pot-returned")
    print("PASS oil pot native capability: sixteen oil in and sixteen out",flush=True)

def test_enamel_basin():
    sid="handson_chest:cookery_enamel_basin"
    command("clear ChestTester")
    open_verified(sid,"kaleidoscope_cookery:enamel_basin[has_lid=true,oil_count=0]",39)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with kaleidoscope_cookery:oil 8")
    command("item replace entity ChestTester inventory.1 with kaleidoscope_cookery:iron_kitchen_shovel")
    time.sleep(.8)
    x("mousemove",*node_at(sid,"lid_handle"))
    time.sleep(.5)
    snapshot("basin-lid-outline")
    offset=len(Path("artifacts/client.log").read_text(errors="replace"))
    click_at(*node_at(sid,"lid_handle"))
    time.sleep(1)
    verify_vessel_motion(offset,"kaleidoscope_cookery:enamel_basin")
    appliance_put(sid,0)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:enamel_basin[has_lid=false,oil_count=8]")
    snapshot("basin-oil-filled")
    appliance_put(sid,1)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:enamel_basin[oil_count=7]")
    snapshot("basin-shovel-scoop")
    click_at(*node_at(sid,"mouth"))
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:enamel_basin[oil_count=8]")
    click_at(*appliance_slot(sid,1))
    click_at(*node_at(sid,"lid_handle"))
    time.sleep(1)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:enamel_basin[has_lid=true,oil_count=8]")
    snapshot("basin-closed")
    print("PASS enamel basin: actual lid, oil loading, scoop, return and close",flush=True)

def test_millstone_recipe():
    sid="handson_chest:cookery_millstone"
    command("clear ChestTester")
    stage("minecraft:air")
    command("give ChestTester kaleidoscope_cookery:millstone 1")
    x("key","1")
    command("tp ChestTester 0.5 81 -2.5 facing 0.5 81 0.5")
    time.sleep(1)
    x("click",3)
    wait_for(lambda:"Test passed" in command("execute if block 0 81 0 kaleidoscope_cookery:millstone[part=center]"),8)
    parts=[["left_up","up","right_up"],["left_center","center","right_center"],["left_down","down","right_down"]]
    for z,row in enumerate(parts,-1):
        for px,part in enumerate(row,-1):
            assert "Test passed" in command(f"execute if block {px} 81 {z} kaleidoscope_cookery:millstone[part={part}]"),part
    snapshot("millstone-built")
    command("clear ChestTester")
    command("summon minecraft:cow 1.25 82.5 0.5 {Tags:[\"mcstudio_millstone_test\"],NoAI:1b}")
    try:
        # Bind only through the real entity standing on the native millstone.
        wait_for(lambda:"[I; 0, 0, 0, 0]" not in block_nbt("EntityId") and "[I;" in block_nbt("EntityId"),12)
        snapshot("millstone-bound")
        command("gamemode survival ChestTester")
        command("item replace entity ChestTester inventory.0 with minecraft:wheat 8")
        command("tp ChestTester 0.5 81 -2.5 facing 0.5 81.8 0.5")
        time.sleep(1)
        # Look at the centre, not an outer invisible multiblock part.
        log=Path("artifacts/client.log")
        offset=len(log.read_text(errors="replace"))
        x("key","9")
        x("click",3)
        wait_for(lambda:"MCSTUDIO_FOCUS "+sid+" true" in log.read_text(errors="replace")[offset:],15)
        time.sleep(1)
        appliance_put(sid,0)
        assert count_item(block_nbt("InputItem"),"minecraft:wheat")==8,block_nbt()
        snapshot("millstone-grinding")
        snapshot("observer-millstone-grinding",":98.0")
        output='execute positioned 0.5 81 0.5 if entity @e[type=minecraft:item,distance=..3,nbt={Item:{id:"kaleidoscope_cookery:flour",count:8}}]'
        wait_for(lambda:"Test passed" in command(output),90)
        snapshot("millstone-output")
        assert count_item(block_nbt("InputItem"),"minecraft:wheat")==0,block_nbt()
        print("PASS native millstone: placed nine parts, animal binding, wheat input and eight flour output",flush=True)
    finally:
        command("kill @e[tag=mcstudio_millstone_test]")
        command("fill -1 81 -1 1 81 1 minecraft:air")


def test_tavern_tap():
    sid="handson_chest:tavern_tap"
    command("clear ChestTester")
    stage("minecraft:air")
    command("setblock 0 81 1 minecraft:stone")
    command("setblock 0 81 0 kaleidoscope_tavern:tap[facing=north,open=false]")
    command("tp ChestTester 0.5 81 -1.5 0 30")
    time.sleep(2)
    log=Path("artifacts/client.log")
    offset=len(log.read_text(errors="replace"))
    x("click",3)
    wait_for(lambda:"MCSTUDIO_FOCUS "+sid+" true" in log.read_text(errors="replace")[offset:],15)
    time.sleep(2)
    snapshot("tavern-tap-closed")
    px,py=node_at(sid,"lid")
    server_log=Path("artifacts/server.log")
    offset=len(server_log.read_text(errors="replace"))
    x("mousemove",px,py)
    time.sleep(.35)
    x("mousedown",1)
    try:
        for step in range(1,16):
            x("mousemove",px+step*2,py)
            time.sleep(.045)
            if step==8:snapshot("tavern-tap-half-turn")
    finally:x("mouseup",1)
    # The real empty tap opens for only six ticks. The native action trace
    # records both authoritative block states synchronously, before auto-close.
    wait_for(lambda:"MCSTUDIO_TAP_NATIVE false true" in server_log.read_text(errors="replace")[offset:],5)
    wait_for(lambda:"Test passed" in command("execute if block 0 81 0 kaleidoscope_tavern:tap[open=false]"),5)
    snapshot("tavern-tap-reclosed")
    offset=len(server_log.read_text(errors="replace"))
    click_at(*node_at(sid,"lid"))
    wait_for(lambda:"MCSTUDIO_TAP_NATIVE false true" in server_log.read_text(errors="replace")[offset:],5)
    wait_for(lambda:"Test passed" in command("execute if block 0 81 0 kaleidoscope_tavern:tap[open=false]"),5)
    assert server_log.read_text(errors="replace")[offset:].count("MCSTUDIO_TAP_NATIVE")==1,"Duplicate tap action"
    snapshot("tavern-tap-click-reclosed")
    print("PASS native tap: drag and click, actual open transition and upstream automatic closure; connected dispensing still separate",flush=True)

def test_tavern_shaker():
    sid="handson_chest:tavern_shaker"
    command("clear ChestTester")
    x("key","9") # Keep selected main-hand slot empty for native pickup.
    open_verified(sid,"kaleidoscope_tavern:shaker",31)
    command("gamemode survival ChestTester")
    for i in range(3):
        command(f'item replace entity ChestTester inventory.{i} with minecraft:potion[minecraft:potion_contents={{potion:"minecraft:water"}}]')
    time.sleep(1)
    # Closed cap is a real separately targeted part, not a decorative hotspot.
    hx,hy=node_at(sid,"shaker_lid")
    x("mousemove",hx,hy)
    time.sleep(.5)
    snapshot("tavern-shaker-lid-hover")
    cap=subprocess.Popen(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","x11grab","-video_size","1280x720","-framerate","15","-i",":99.0","-t","3","-c:v","libx264","-preset","ultrafast","-pix_fmt","yuv420p","artifacts/shaker-open-actual.mp4"])
    try:
        time.sleep(.65)
        x("click",1)
        time.sleep(1.1)
        snapshot("tavern-shaker-lid-open")
    finally:
        cap.wait(timeout=12)
    assert cap.returncode==0,"Shaker lid capture failed"
    for i in range(3):
        appliance_put(sid,i)
        snapshot("tavern-shaker-input-"+str(i+1))
    state=block_nbt()
    assert len(re.findall(r'id:\s*"minecraft:potion"',state))==3,state
    assert len(re.findall(r'id:\s*"minecraft:potion"',player_inventory()))==0,"Potion still in player inventory"
    assert ref_count("minecraft:glass_bottle")==3,"Three empty bottles must be returned"
    # The lid now lies beside the cup; use its moved collider to close it.
    click_at(*node_at(sid,"shaker_lid"))
    time.sleep(1.1)
    snapshot("tavern-shaker-lid-closed")
    click_at(*node_at(sid,"take"))
    wait_for(lambda:"kaleidoscope_tavern:shaker" in player_inventory(),10)
    assert "Test passed" in command("execute if block 0 81 0 minecraft:air"),"Shaker did not become a held item"
    assert len(re.findall(r'id:\s*"minecraft:potion"',player_inventory()))==3,"Stored ingredients were lost"
    snapshot("tavern-shaker-picked-up")
    # The collected native item now owns the three ingredients. Exit focus,
    # select the actual inventory slot and use the original timed shaking action.
    ensure_world(Path("artifacts/client.log"))
    response=command('data get entity ChestTester Inventory[{id:"kaleidoscope_tavern:shaker"}].Slot')
    m=re.search(r"data: (\d+)b",response)
    assert m and 0<=int(m.group(1))<=8,"Collected shaker is not in hotbar: "+response
    x("key",str(int(m.group(1))+1))
    command("tp ChestTester 0.5 81 -1.5 0 -30")
    time.sleep(1)
    shake_log=Path("artifacts/client.log")
    offset=len(shake_log.read_text(errors="replace"))
    x("mousedown",3)
    try:
        deadline=time.monotonic()+15
        ticks=-1
        # Upstream accepts 69..88 ticks for a signature cocktail. Target its
        # centre, not wall-clock seconds or blocking screenshot subprocesses.
        while time.monotonic()<deadline:
            samples=re.findall(r"MCSTUDIO_SHAKER_TICKS (\d+)",shake_log.read_text(errors="replace")[offset:])
            if samples:
                ticks=int(samples[-1])
                if ticks>=77:break
            time.sleep(.025)
        assert 77<=ticks<89,("Missed observed shaker tick window",ticks)
        print("Shaker release at observed client use tick",ticks,flush=True)
    finally:x("mouseup",3)
    time.sleep(.8)
    result=command('data get entity ChestTester SelectedItem')
    assert "kaleidoscope_tavern:shaker_result" in result,"Original timed shaking produced no result: "+result
    assert "signature_cocktail" in result,"Expected native signature cocktail in valid timing window: "+result
    snapshot("tavern-shaker-mixed")
    shaker_slot=int(m.group(1))
    x("key","9" if shaker_slot!=8 else "8")
    glass="handson_chest:tavern_cocktail_glass"
    open_verified(glass,"kaleidoscope_tavern:empty_glassware[facing=north]",35)
    click_at(*appliance_slot(glass,shaker_slot))
    gx,gy=node_at(glass,"slot_0")
    x("mousemove",gx,gy)
    cocktail_log=Path("artifacts/client.log")
    cocktail_offset=len(cocktail_log.read_text(errors="replace"))
    cap=subprocess.Popen(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","x11grab","-video_size","1280x720","-framerate","15","-i",":99.0","-t","4","-c:v","libx264","-preset","ultrafast","-pix_fmt","yuv420p","artifacts/cocktail-pour-actual.mp4"])
    try:
        time.sleep(.65)
        x("click",1)
        time.sleep(1.8)
        snapshot("tavern-shaker-served")
    finally:cap.wait(timeout=12)
    assert cap.returncode==0
    fill=re.findall(r"MCSTUDIO_COCKTAIL_FILL (\d+) ([\d.Ee+-]+) (-?\d+)",cocktail_log.read_text(errors="replace")[cocktail_offset:])
    assert len(fill)>=4,("Missing actual liquid fill animation",fill)
    assert max(float(f) for _,f,_ in fill)-min(float(f) for _,f,_ in fill)>.65,("Liquid did not rise",fill)
    assert "Test passed" in command("execute if block 0 81 0 kaleidoscope_tavern:signature_cocktail"),"Native pour did not produce signature cocktail"
    click_at(*appliance_slot(glass,shaker_slot))
    assert "kaleidoscope_tavern:shaker_result" not in player_inventory(),"Result not consumed by native serving"
    click_at(*node_at(glass,"slot_0"))
    assert ref_count("kaleidoscope_tavern:signature_cocktail")==1,player_inventory()
    snapshot("tavern-cocktail-collected")
    print("PASS native shaker: ingredient storage, pickup, held shaking and glass serving",flush=True)


def test_tavern_pressing_tub():
    sid="handson_chest:tavern_pressing_tub"
    command("clear ChestTester")
    open_verified(sid,"kaleidoscope_tavern:pressing_tub[facing=north,tilt=false]",37)
    command("gamemode survival ChestTester")
    command("item replace entity ChestTester inventory.0 with minecraft:sweet_berries 8")
    command("item replace entity ChestTester inventory.1 with minecraft:bucket")
    time.sleep(1)
    appliance_put(sid,0)
    assert count_item(block_nbt("items"),"minecraft:sweet_berries")==8,block_nbt()
    snapshot("tavern-tub-loaded")
    ensure_world(Path("artifacts/client.log"))
    # Put the player on the existing tub at rest. Real keyboard jumps cause
    # native fallOn processing; never invoke press with invented fall distance.
    command("tp ChestTester 0.5 81.5 0.5 0 75")
    time.sleep(2)
    press_log=Path("artifacts/client.log")
    press_offset=len(press_log.read_text(errors="replace"))
    for n in range(12):
        if count_item(block_nbt("items"),"minecraft:sweet_berries")==0:break
        x("keydown","space")
        time.sleep(.22)
        x("keyup","space")
        time.sleep(.9)
        if n in (0,3,7):snapshot("tavern-tub-jump-"+str(n+1))
    assert count_item(block_nbt("items"),"minecraft:sweet_berries")==0,"Native pressing did not consume all eight berries: "+block_nbt()
    fluid=block_nbt("fluid")
    assert "sweet_berries" in fluid and re.search(r"(?i)amount:\s*1000",fluid),"Expected a full native juice tank: "+fluid
    snapshot("tavern-tub-full")
    snapshot("observer-tub-full",":98.0")
    press_samples=re.findall(r"MCSTUDIO_TUB_PRESS .*? (\d+) (\d+)",press_log.read_text(errors="replace")[press_offset:])
    assert len(press_samples)>=3,("No real press-driven visual changes",press_samples)
    assert max(int(amount) for _,amount in press_samples)==1000,("Visual tank did not reach native full amount",press_samples)
    command("tp ChestTester 0.5 81 -1.5 0 35")
    time.sleep(2)
    log=Path("artifacts/client.log")
    offset=len(log.read_text(errors="replace"))
    x("click",3)
    wait_for(lambda:"MCSTUDIO_FOCUS "+sid+" true" in log.read_text(errors="replace")[offset:],15)
    time.sleep(2)
    appliance_put(sid,1)
    wait_for(lambda:ref_count("kaleidoscope_tavern:sweet_berries_bucket")==1,12)
    assert ref_count("minecraft:bucket")==0
    snapshot("tavern-tub-served")
    print("PASS native pressing tub: eight real jumps, full juice tank, collected bucket",flush=True)

def appliance_reference():
    logpath=Path("artifacts/client.log")
    time.sleep(4)
    windows=subprocess.check_output(["xdotool","search","--onlyvisible","--name","Minecraft"],text=True).splitlines()
    x("windowfocus","--sync",windows[-1])
    results=[]
    timeline=[]
    recording_epoch=float(os.environ.get("MCSTUDIO_CAPTURE_EPOCH",time.time()))
    for name,fn in [("steamer",test_steamer_recipe),("teapot",test_teapot_recipe),("wok",test_wok_recipe),("stockpot",test_stockpot_recipe),("tavern-tap-valve",test_tavern_tap),("tavern-shaker-full",test_tavern_shaker),("tavern-pressing-tub",test_tavern_pressing_tub),("millstone",test_millstone_recipe),("oil-pot",test_oil_pot),("enamel-basin",test_enamel_basin),("stove",test_stove),("tavern-barrel",test_tavern_barrel),("kitchenware-racks",test_kitchenware_racks),("kitchen-shelf",test_kitchen_shelf),("shawarma-spit",test_shawarma_spit),("trash-can",test_trash_can),("glassware-holder",test_glassware_holder),("tilted-rack",test_tilted_rack),("circular-rack",test_circular_rack),("bottle-holder",test_bottle_holder),("bar-cabinet",test_bar_cabinet)]:
        station_start=max(0,time.time()-recording_epoch)
        try:
            ensure_world(logpath)
            command("gamemode creative ChestTester")
            fn()
            results.append((name,"PASS","native completed processing verified"))
        except Exception as exc:
            import traceback
            traceback.print_exc()
            results.append((name,"FAIL",repr(exc).replace("\n"," ")))
            snapshot(name+"-failed")
        finally:
            try:ensure_world(logpath)
            except Exception as exc:print("reset:",exc,flush=True)
            command("gamemode creative ChestTester")
            timeline.append((name,station_start,max(station_start,time.time()-recording_epoch),results[-1][1]))
            Path("artifacts/appliance-timeline.tsv").write_text("station\tstart\tend\tstatus\n"+"\n".join(f"{name}\t{start:.3f}\t{end:.3f}\t{status}" for name,start,end,status in timeline)+"\n")
            print(results[-1],flush=True)
            Path("artifacts/appliance-results.tsv").write_text("station\tstatus\tdetail\n"+"\n".join("\t".join(row) for row in results)+"\n")
    assert all(row[1]=="PASS" for row in results),results


if __name__ == "__main__":
    mode=sys.argv[1]
    if mode=="wait-server": wait_for(lambda: "players" in command("list"),300)
    elif mode=="wait-player": wait_for(player_ready,300)
    elif mode=="wait-observer": wait_for(lambda: "ChestObserver" in command("list"),300)
    elif mode=="prepare": prepare()
    elif mode=="interact":
        if os.environ.get("MCSTUDIO_APPLIANCE_PROOF")=="1": appliance_reference()
        elif os.environ.get("MCSTUDIO_DELIGHT_REFERENCE")=="1": delight_reference()
        elif os.environ.get("MCSTUDIO_RECIPE_ONLY")=="1": recipe_only()
        else: interact()
    else: raise ValueError(mode)
