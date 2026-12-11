"""Play the existing F3 Ogg through the same OpenAL native used by LWJGL, without Minecraft."""
import argparse
import ctypes as c
from pathlib import Path
import subprocess
import time

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("libopenal",type=Path)
    p.add_argument("midi53_ogg",type=Path)
    a=p.parse_args()
    decoded=subprocess.run(["ffmpeg","-v","error","-nostdin","-i",str(a.midi53_ogg),
        "-ac","1","-ar","48000","-f","s16le","-"],check=True,capture_output=True).stdout
    assert len(decoded)>48000
    al=c.CDLL(str(a.libopenal.resolve()))
    al.alcOpenDevice.argtypes=[c.c_char_p]; al.alcOpenDevice.restype=c.c_void_p
    al.alcCreateContext.argtypes=[c.c_void_p,c.c_void_p]; al.alcCreateContext.restype=c.c_void_p
    al.alcMakeContextCurrent.argtypes=[c.c_void_p];al.alcMakeContextCurrent.restype=c.c_ubyte
    al.alcDestroyContext.argtypes=[c.c_void_p]
    al.alcCloseDevice.argtypes=[c.c_void_p];al.alcCloseDevice.restype=c.c_ubyte
    al.alBufferData.argtypes=[c.c_uint,c.c_int,c.c_void_p,c.c_int,c.c_int]
    device=al.alcOpenDevice(None)
    if not device:raise RuntimeError("OpenAL wave device unavailable")
    context=al.alcCreateContext(device,None)
    if not context:
        al.alcCloseDevice(device)
        raise RuntimeError("OpenAL wave context unavailable")
    try:
        assert al.alcMakeContextCurrent(context)
        buffer=c.c_uint(); source=c.c_uint()
        al.alGenBuffers(1,c.byref(buffer))
        al.alBufferData(buffer,0x1101,c.create_string_buffer(decoded),len(decoded),48000)
        al.alGenSources(1,c.byref(source))
        al.alSourcei(source,0x1009,buffer)
        assert al.alGetError()==0
        time.sleep(.5)
        al.alSourcePlay(source)
        time.sleep(len(decoded)/96000+.4)
        assert al.alGetError()==0
        al.alDeleteSources(1,c.byref(source));al.alDeleteBuffers(1,c.byref(buffer))
    finally:
        al.alcMakeContextCurrent(None)
        al.alcDestroyContext(context)
        assert al.alcCloseDevice(device)

if __name__=="__main__":
    main()
