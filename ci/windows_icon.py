import sys
from PIL import Image
source, output = sys.argv[1:]
with Image.open(source) as image:
    image.convert("RGBA").save(output, format="ICO", sizes=[(16,16),(24,24),(32,32),(48,48),(64,64),(128,128),(256,256)])
with Image.open(output) as icon:
    assert {(16,16),(32,32),(48,48),(256,256)} <= icon.ico.sizes()
