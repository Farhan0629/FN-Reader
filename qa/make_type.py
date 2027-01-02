"""Regenerate test-only typography fixtures using ReportLab."""
from pathlib import Path
import sys
from reportlab.pdfgen.canvas import Canvas
dst=Path(sys.argv[1])
dst.mkdir(exist_ok=True,parents=True)
c=Canvas(str(dst/'Type.pdf'), pagesize=(420,650),invariant=1)
for y,face,size,line in [(510,'Times-Roman',18,'PART ONE'),(458,'Times-Bold',24,'Harbour Lights'),
                          (409,'Times-Roman',16,'EARLY SPRING'),(348,'Times-Italic',13,'A single light across the water.'),
                          (330,'Times-Italic',13,'A silent bell upon the shore.')]:
    c.setFont(face,size)
    c.drawCentredString(210,y,line)
c.showPage()
c.setFont('Times-Bold',20)
c.drawCentredString(210,555,'The crossing')
t=c.beginText(45,505)
for font,line in [('Times-Roman','The sailor read the '),('Times-Italic','old'),('Times-Roman',' charts and '),
                  ('Times-BoldItalic','waited'),('Times-Roman',' for daylight.')]:
    t.setFont(font,14)
    t.textOut(line)
c.drawText(t)
c.setFont('Times-Roman',14)
c.drawString(45,488,'A gull traced a silver line above the quiet harbour.')
c.drawString(59,471,'At dawn the lighthouse keeper raised the flag.')
c.setFont('Courier',13)
c.drawString(45,412,'LOG 0400')
c.setFont('Times-Italic',14)
c.drawRightString(345,360,'A. Finch')
c.showPage()
c.save()
