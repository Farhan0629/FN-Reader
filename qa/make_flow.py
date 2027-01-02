"""Additional synthetic PDF cases for Book mode. Run with reportlab."""
from pathlib import Path
from reportlab.pdfgen.canvas import Canvas
from reportlab.lib.utils import ImageReader
from PIL import Image,ImageDraw
import sys
dst=Path(sys.argv[1])
dst.mkdir(exist_ok=True,parents=True)
c=Canvas(str(dst/'Flow.pdf'),pagesize=(420,650),invariant=1)
for j in range(4):
    c.setFont('Times-Roman',14)
    c.drawString(40,568,'This little story begins in the quiet shade of an oak.')
    c.drawString(40,549,'The birds waited on a branch beside the river.')
    if j==0:
        c.setStrokeColorRGB(.18,.18,.18)
        c.setLineWidth(.8)
        c.line(155,525,265,525)
        c.drawString(40,492,'Below the hill, another path led away from the town.')
        c.circle(185,410,40,stroke=1)
        c.line(150,375,220,445)
        c.drawString(40,322,'Later, the clouds drifted out of view.')
    elif j==1:
        z=Image.new('RGB',(180,120),'white')
        ImageDraw.Draw(z).polygon([(8,110),(65,8),(175,110)],fill=(25,95,65))
        c.drawImage(ImageReader(z),62,244,180,120)
    elif j==2:
        x=40
        for word in ('Careful','hands','turn','the','pages.'):
            c.drawString(x,480,word)
            x+=c.stringWidth(word,'Times-Roman',14)+3.3
    else:
        for n in range(12):
            for x in [34,247]:c.drawString(x,515-18*n,'Column of river stories')
    c.showPage()
c.save()
