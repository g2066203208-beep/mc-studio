import sys,zipfile,io
from PIL import Image
with zipfile.ZipFile(sys.argv[1],"w",zipfile.ZIP_DEFLATED) as z:
    a=Image.new("RGBA",(64,64),(0,0,0,0))
    for y in range(8,16):
        for x in range(8,16):a.putpixel((x,y),(174,120,90,255))
    for x,c in [(9,(245,242,233,255)),(10,(40,88,145,255)),(13,(32,91,57,255)),(14,(245,242,233,255))]:a.putpixel((x,12),c)
    b=io.BytesIO();a.save(b,format="PNG");z.writestr("Steve_0.png",b.getvalue())
    a=Image.new("RGBA",(64,64),(0,0,0,0));b=io.BytesIO();a.save(b,format="PNG");z.writestr("Alex_1.png",b.getvalue())
