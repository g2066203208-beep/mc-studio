import ctypes as C,sys,time
x=C.CDLL('libX11.so.6');t=C.CDLL('libXtst.so.6')
x.XOpenDisplay.argtypes=[C.c_char_p];x.XOpenDisplay.restype=C.c_void_p
x.XFlush.argtypes=[C.c_void_p];x.XStringToKeysym.argtypes=[C.c_char_p];x.XStringToKeysym.restype=C.c_ulong
x.XKeysymToKeycode.argtypes=[C.c_void_p,C.c_ulong];x.XKeysymToKeycode.restype=C.c_ubyte
t.XTestFakeKeyEvent.argtypes=[C.c_void_p,C.c_uint,C.c_int,C.c_ulong]
t.XTestFakeMotionEvent.argtypes=[C.c_void_p,C.c_int,C.c_int,C.c_int,C.c_ulong]
t.XTestFakeButtonEvent.argtypes=[C.c_void_p,C.c_uint,C.c_int,C.c_ulong]
d=x.XOpenDisplay(None);assert d
def code(s):return x.XKeysymToKeycode(d,x.XStringToKeysym(s.encode()))
def send(n,v):t.XTestFakeKeyEvent(d,n,v,0);x.XFlush(d)
def tap(s,shift=False):
 n=code(s);assert n,s
 if shift:send(code('Shift_L'),1)
 send(n,1);time.sleep(.037);send(n,0)
 if shift:send(code('Shift_L'),0)
 time.sleep(.034)
def m(n,state):t.XTestFakeButtonEvent(d,n,state,0);x.XFlush(d)
M={' ':('space',False),'_':('minus',True),':':('semicolon',True),'.':('period',False),'@':('2',True),'~':('grave',True),'-':('minus',False)}
M[":"]=("semicolon",True)
M.update({chr(34):("apostrophe",True),"{":("bracketleft",True),"}":("bracketright",True),"[":("bracketleft",False),"]":("bracketright",False),",":("comma",False),"=":("equal",False),"/":("slash",False)})
t.XTestFakeRelativeMotionEvent.argtypes=[C.c_void_p,C.c_int,C.c_int,C.c_ulong]
for s in sys.argv[1:]:
 if s.startswith('key:'):tap(s[4:])
 elif s.startswith('down:'):send(code(s[5:]),1)
 elif s.startswith('up:'):send(code(s[3:]),0)
 elif s.startswith('md:'):m(int(s[3:]),1)
 elif s.startswith('mu:'):m(int(s[3:]),0)
 elif s.startswith('rel:'):
  a,b=map(int,s[4:].split(",")); t.XTestFakeRelativeMotionEvent(d,a,b,0); x.XFlush(d)
 elif s.startswith('wait:'):time.sleep(float(s[5:]))
 elif s.startswith('text:'):
  for c in s[5:]:tap(*M.get(c,(c.lower(),c.isupper())))
 elif s.startswith('click:'):
  a,b=map(int,s[6:].split(','));t.XTestFakeMotionEvent(d,0,a,b,0);x.XFlush(d);time.sleep(.2);m(1,1);time.sleep(.12);m(1,0);time.sleep(.30)
 elif s.startswith('mouse:'):
  n,z=s[6:].split(',');m(int(n),1);time.sleep(float(z));m(int(n),0);time.sleep(.32)
