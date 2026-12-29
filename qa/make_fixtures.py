"""Make non-copyrighted local test fixtures. Requires Python 3 and reportlab."""
from zipfile import ZipFile,ZIP_STORED
from reportlab.pdfgen import canvas
from pathlib import Path
import sys
out=Path(sys.argv[1] if len(sys.argv)>1 else '.')
out.mkdir(parents=True,exist_ok=True)
with ZipFile(out/'River.epub','w') as z:
    z.writestr('mimetype','application/epub+zip',compress_type=ZIP_STORED)
    z.writestr('META-INF/container.xml','<container><rootfiles><rootfile full-path="OPS/package.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
    z.writestr('OPS/package.opf','<package version="3.0" xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata><dc:title>River Notes</dc:title><dc:creator>FN Reader</dc:creator></metadata><manifest><item href="one.xhtml" media-type="application/xhtml+xml" id="one"/><item href="two.xhtml" media-type="application/xhtml+xml" id="two"/><item id="nav" properties="nav" href="nav.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="one"/><itemref idref="two"/></spine></package>')
    z.writestr('OPS/nav.xhtml','<html><body><nav><ol><li><a href="one.xhtml">First light</a></li><li><a href="two.xhtml">Evening</a></li></ol></nav></body></html>')
    for name,subject in [('one','First light'),('two','Evening')]:
        text=''.join('<p>Paragraph %d. A little <em>orange</em> boat appeared on the river near the bridge. A flock of herons took flight and disappeared behind the trees.</p>'%i for i in range(1,20))
        z.writestr('OPS/'+name+'.xhtml','<html><body><h1>'+subject+'</h1>'+text+'</body></html>')
c=canvas.Canvas(str(out/'Range.pdf'),pagesize=(420,1180))
for i in range(4):
    if i==0:
        c.setFillColorRGB(.1,.35,.2);c.circle(210,510,120,fill=1)
    else:
        for j in range(60):
            c.drawString(37,1100-j*17,'Line %02d of page %d. Watch the ferry cross the river.'%(j+1,i+1))
    c.showPage()
c.save()

# Drawings between indented paragraphs and below the last one, plus a thin divider.
c=canvas.Canvas(str(out/'Figures.pdf'),pagesize=(420,680))
def paragraph(top,number):
    for j in range(4):
        c.drawString(52 if j==0 else 30,top-j*16,'Paragraph %d line %d. The shepherd watched the flock.'%(number,j+1))
def drawing(y):
    c.saveState();c.setFillColorRGB(.05,.45,.16);c.circle(210,y,55,fill=1,stroke=0);c.restoreState()
paragraph(640,1)
c.saveState();c.setStrokeColorRGB(.78,.78,.78);c.setLineWidth(5);c.line(188,564,232,564);c.restoreState()
paragraph(535,2)
drawing(400)
paragraph(300,3)
drawing(150)
c.showPage()
c.save()

# A numeral drawn as paths above selectable text, plus an otherwise identical control.
c=canvas.Canvas(str(out/'Opening.pdf'),pagesize=(420,680))
for page in range(2):
    if page==0:
        c.saveState()
        c.setStrokeColorRGB(.05,.38,.16)
        c.setLineWidth(10)
        digit=c.beginPath()
        digit.moveTo(190,590)
        digit.curveTo(190,624,256,615,221,577)
        digit.lineTo(190,546)
        digit.lineTo(234,546)
        c.drawPath(digit,stroke=1,fill=0)
        c.restoreState()
    for j in range(27):
        c.drawString(30,470-j*16,'Once by the river, they saw a fishing boat drift past the old jetty.')
    c.showPage()
c.save()
