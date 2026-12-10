from pathlib import Path
import hashlib,zipfile,struct
parts=sorted(Path("assets/living-skin-corpus").glob("part-*.bin"))
assert [p.name for p in parts]==[f"part-{i:03}.bin" for i in range(50)]
data=b"".join(p.read_bytes() for p in parts)
expected="cb6e196cbf224b15a27f7de004ad82bcbe1e820fdae66e56ebf3a488c509d424"
assert hashlib.sha256(data).hexdigest()==expected,"archive digest mismatch"
out=Path("viewer/living-skin/data/corpus-alpha10.zip")
out.parent.mkdir(parents=True,exist_ok=True);out.write_bytes(data)
with zipfile.ZipFile(out) as z:
    assert z.testzip() is None
    names=set(z.namelist())
    lines=z.read("manifest.tsv").decode().splitlines()
    assert lines.pop(0)=="LS-CORPUS-1\t60\t240\t15\t4" and len(lines)==2985
    expected_names={"manifest.tsv"};animated=patches=0
    def check_png(name,w,h):
        b=z.read(name);assert b[:8]==b"\x89PNG\r\n\x1a\n" and struct.unpack(">II",b[16:24])==(w,h),name
        expected_names.add(name)
    for i,line in enumerate(lines):
        idx,model,status,regions=line.split("\t")
        assert int(idx)==i and model in ("slim","wide")
        check_png(f"skin/{i}.png",64,64)
        if regions:
            animated+=1
            for j,region in enumerate(regions.split(";")):
                x,y,w,h=map(int,region.split(","))
                assert 0<=x<64 and 0<=y<64 and 0<w<=16 and 0<h<=16 and x+w<=64 and y+h<=64
                check_png(f"patch/{i}/{j}.png",w*4*15,h*4*16);patches+=1
    assert names==expected_names and len(z.namelist())==len(expected_names)
    assert (animated,patches)==(178,367)
    # Publish individually verified files so mobile browsers never download the whole ZIP.
    folder=out.parent/"corpus-v1"
    for name in sorted(expected_names):
        target=folder/name
        target.parent.mkdir(parents=True,exist_ok=True)
        target.write_bytes(z.read(name))
print("PUBLIC_CORPUS_ARCHIVE_PASS",len(lines),animated,patches,expected)
