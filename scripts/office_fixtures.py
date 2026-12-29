from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
from lxml import etree
from docx import Document
from docx.shared import Inches, RGBColor
from PIL import Image, ImageDraw
from openpyxl import Workbook
from openpyxl.styles import PatternFill, Font, Alignment, Border, Side
from openpyxl.chart import BarChart, LineChart, PieChart, Reference
from openpyxl.drawing.image import Image as XLImage
from datetime import datetime
root=Path(__file__).resolve().parents[1]/'tests/office';root.mkdir(exist_ok=True)
im=Image.new('RGB',(450,90),'#133565');draw=ImageDraw.Draw(im);draw.rectangle((4,4,445,85),outline='#70adff',width=3);draw.text((25,35),'GL FILES / OFFICE PREVIEW',fill='white');im.save(root/'banner.png')
w=Workbook();s=w.active;s.title='Продажи';s.append(['Месяц','План','Факт','Выполнение'])
for row in [('Январь',120,110,.9167),('Февраль',140,155,1.107),('Март',160,172,1.075),('Апрель',180,191,1.061)]:s.append(row)
for c in s[1]:c.fill=PatternFill('solid',fgColor='DCEBFA');c.font=Font(bold=True,color='000000');c.alignment=Alignment(horizontal='center')
for row in s.iter_rows(min_row=2,max_row=5):
 for c in row:c.border=Border(bottom=Side(style='thin',color='D0D8E4'))
for r in range(2,6):s.cell(r,4).number_format='0.0%'
s['A7']='Отчёт за период';s.merge_cells('A7:D7');s['A7'].fill=PatternFill('solid',fgColor='E9F3E7');s['A7'].alignment=Alignment(horizontal='center')
s['A9']='Дата';s['B9']=datetime(2026,12,2);s['B9'].number_format='dd.mm.yyyy';s['B9'].alignment=Alignment(horizontal='center')
s['A10']='Формула';s['B10']='=SUM(B2:B5)'
s['A11']='Отрицательное число';s['B11']=-12.5;s['B11'].number_format='[Red]0.00'
s.column_dimensions['A'].width=22
for col in 'BCD':s.column_dimensions[col].width=16
chart=BarChart();chart.title='План и факт';chart.add_data(Reference(s,min_col=2,max_col=3,min_row=1,max_row=5),titles_from_data=True);chart.set_categories(Reference(s,min_col=1,min_row=2,max_row=5));s.add_chart(chart,'F2')
second=w.create_sheet('Динамика');second.append(['День','Значение']);[second.append(r) for r in [(1,12),(2,22),(3,18),(4,35)]]
line=LineChart();line.title='Динамика';line.add_data(Reference(second,min_col=2,min_row=1,max_row=5),titles_from_data=True);line.set_categories(Reference(second,min_col=1,min_row=2,max_row=5));second.add_chart(line,'D2')
third=w.create_sheet('Доли');third.append(['Категория','Доля']);[third.append(r) for r in [('А',25),('Б',35),('В',40)]]
pie=PieChart();pie.title='Доли';pie.add_data(Reference(third,min_col=2,min_row=1,max_row=4),titles_from_data=True);pie.set_categories(Reference(third,min_col=1,min_row=2,max_row=4));third.add_chart(pie,'D2')
third.add_image(XLImage(root/'banner.png'),'A20');w.save(root/'book.xlsx')
d=Document();d.sections[0].header.paragraphs[0].text='GL Files — документ с оформлением';d.add_heading('Рабочий отчёт',0);p=d.add_paragraph('Текст на белой странице. ');r=p.add_run('Выделение и оформление сохраняются.');r.bold=True;r.font.color.rgb=RGBColor.from_string('24558C')
t=d.add_table(rows=4,cols=3);t.style='Table Grid';t.cell(0,0).merge(t.cell(0,2)).text='Объединённый заголовок'
for i in range(1,4):
 for j in range(3):t.cell(i,j).text=f'Строка {i} / {j+1}'
d.add_picture(str(root/'banner.png'),width=Inches(4.8));d.add_heading('График в документе',1);d.add_paragraph('После него — явный переход на следующую страницу.');d.add_page_break();d.add_heading('Вторая страница',1);d.add_paragraph('Проверяем страницы, таблицы, изображения и читаемость. '*50);d.save(root/'word.docx')
# A standard cached OOXML chart inside a DOCX relationship, like files saved by Word.
with ZipFile(root/'book.xlsx') as z:chartxml=etree.fromstring(z.read('xl/charts/chart1.xml'))
ns={'c':'http://schemas.openxmlformats.org/drawingml/2006/chart'}
for k,ser in enumerate(chartxml.findall('.//c:ser',ns)):
 for node_name,values in [('cat',['Январь','Февраль','Март','Апрель']),('val',[120,140,160,180] if k==0 else [110,155,172,191])]:
  node=ser.find('c:'+node_name,ns);ref=node[0];kind='strCache' if node_name=='cat' else 'numCache';cache=etree.SubElement(ref,'{'+ns['c']+'}'+kind);etree.SubElement(cache,'{'+ns['c']+'}ptCount',val='4')
  for i,v in enumerate(values):pt=etree.SubElement(cache,'{'+ns['c']+'}pt',idx=str(i));etree.SubElement(pt,'{'+ns['c']+'}v').text=str(v)
with ZipFile(root/'word.docx') as z:parts={n:z.read(n) for n in z.namelist()}
wn='http://schemas.openxmlformats.org/wordprocessingml/2006/main';rn='http://schemas.openxmlformats.org/officeDocument/2006/relationships';doc=etree.fromstring(parts['word/document.xml']);body=doc.find('{'+wn+'}body');p=etree.Element('{'+wn+'}p');r=etree.SubElement(p,'{'+wn+'}r');drawing=etree.SubElement(r,'{'+wn+'}drawing');inline=etree.SubElement(drawing,'{http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing}inline');etree.SubElement(inline,'{http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing}extent',cx='5486400',cy='3257550');etree.SubElement(inline,'{http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing}docPr',id='91',name='Chart');graphic=etree.SubElement(inline,'{http://schemas.openxmlformats.org/drawingml/2006/main}graphic');data=etree.SubElement(graphic,'{http://schemas.openxmlformats.org/drawingml/2006/main}graphicData',uri=ns['c']);etree.SubElement(data,'{'+ns['c']+'}chart',{'{'+rn+'}id':'rIdGLChart'});body.insert(5,p)
rels=etree.fromstring(parts['word/_rels/document.xml.rels']);etree.SubElement(rels,'{http://schemas.openxmlformats.org/package/2006/relationships}Relationship',Id='rIdGLChart',Type=rn+'/chart',Target='charts/chart1.xml');parts['word/_rels/document.xml.rels']=etree.tostring(rels);parts['word/document.xml']=etree.tostring(doc);parts['word/charts/chart1.xml']=etree.tostring(chartxml)
types=etree.fromstring(parts['[Content_Types].xml']);etree.SubElement(types,'{http://schemas.openxmlformats.org/package/2006/content-types}Override',PartName='/word/charts/chart1.xml',ContentType='application/vnd.openxmlformats-officedocument.drawingml.chart+xml');parts['[Content_Types].xml']=etree.tostring(types)
with ZipFile(root/'word.docx','w',ZIP_DEFLATED) as z:
 for n,b in parts.items():z.writestr(n,b)
escape=Document();escape.add_paragraph("<script>window.BAD=true</script> ' onload='alert(1) & < >");escape.save(root/'escaping.docx')
print(root)
