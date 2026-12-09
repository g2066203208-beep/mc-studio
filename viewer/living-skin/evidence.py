from PIL import Image
from pathlib import Path
import sys,shutil
src=Path(sys.argv[1]);out=Path(sys.argv[2]);out.mkdir(parents=True,exist_ok=True)
p=next(src.rglob('05-front-1.png')).parent
frames=[Image.open(p/f'05-front-{i}.png').convert('RGB') for i in range(1,13)]
# Full actual player, crop only background and HUD; no interpolation or invented frames.
frames=[im.crop((500,260,780,610)).resize((560,700),Image.Resampling.NEAREST) for im in frames]
frames[0].save(out/'real-client.gif',save_all=True,append_images=frames[1:],duration=250,loop=0,disposal=2)
shutil.copyfile(p/'06-editor.png',out/'editor.png')
