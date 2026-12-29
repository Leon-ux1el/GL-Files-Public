package com.gl.files;
import java.util.*;import java.text.*;import java.math.*;import java.time.*;import java.time.format.*;import org.w3c.dom.*;import static com.gl.files.OfficeXml.*;
/** Read-only XLSX presentation with sheet tabs, merged cells, styles, drawings and saved chart values. */
final class BookHtml {
 final Map<String,byte[]> files;final List<String> strings=new ArrayList<>();final List<Element> fonts=new ArrayList<>(),fills=new ArrayList<>(),borders=new ArrayList<>(),xfs=new ArrayList<>();final Map<Integer,String> formats=new HashMap<>();
 final Map<String,Map<String,String>> values=new LinkedHashMap<>();boolean date1904;
 BookHtml(byte[] data)throws Exception{
  files=unpack(data);
  if(files.containsKey("xl/sharedStrings.xml"))for(Element item:all(parse(files,"xl/sharedStrings.xml"),"si"))strings.add(texts(item));
  if(files.containsKey("xl/styles.xml")){
   Element root=parse(files,"xl/styles.xml").getDocumentElement();copy(child(root,"fonts"),fonts);copy(child(root,"fills"),fills);copy(child(root,"borders"),borders);copy(child(root,"cellXfs"),xfs);
   for(Element e:all(root,"numFmt"))formats.put(integer(e,"numFmtId",0),e.getAttribute("formatCode"));
  }
 }
 static List<Element> direct(Element node){List<Element> out=new ArrayList<>();if(node!=null)for(Node n=node.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element)out.add((Element)n);return out;}
 static void copy(Element node,List<Element> out){out.addAll(direct(node));}
 static int integer(Element e,String attr,int fallback){return e==null?fallback:(int)number(e.getAttribute(attr),fallback);}
 static String text(Element e,String child){Element v=OfficeXml.child(e,child);return v==null?"":v.getTextContent();}
 static int column(String ref){int value=0;for(int i=0;i<ref.length()&&Character.isLetter(ref.charAt(i));i++){value=value*26+Character.toUpperCase(ref.charAt(i))-'A'+1;if(value>16384)return 16384;}return Math.max(0,value-1);}
 static int row(String ref){return (int)number(ref.replaceFirst("^[A-Za-z]+",""),1)-1;}
 static String cell(int r,int c){StringBuilder s=new StringBuilder();for(int n=c+1;n>0;n=(n-1)/26)s.insert(0,(char)('A'+(n-1)%26));return s.append(r+1).toString();}
 String stored(Element cell){String t=cell.getAttribute("t"),v=text(cell,"v");if(t.equals("inlineStr"))return texts(cell);if(t.equals("s")){int index=(int)number(v,-1);return index>=0&&index<strings.size()?strings.get(index):"";}if(t.equals("b"))return v.equals("1")?"ИСТИНА":"ЛОЖЬ";if(v.isEmpty()&&child(cell,"f")!=null)return "="+text(cell,"f");return v;}
 static String color(Element c,String fallback){if(c==null)return fallback;String rgb=c.getAttribute("rgb");if(rgb.matches("[0-9A-Fa-f]{8}"))return "#"+rgb.substring(2);if(rgb.matches("[0-9A-Fa-f]{6}"))return "#"+rgb;
  int indexed=integer(c,"indexed",-1);String[] palette={"#000000","#FFFFFF","#FF0000","#00FF00","#0000FF","#FFFF00","#FF00FF","#00FFFF"};if(indexed>=0&&indexed<8)return palette[indexed];
  int theme=integer(c,"theme",-1);String[] themes={"#FFFFFF","#000000","#E7E6E6","#44546A","#4472C4","#ED7D31","#A5A5A5","#FFC000","#5B9BD5","#70AD47"};return theme>=0&&theme<themes.length?themes[theme]:fallback;
 }
 Element style(Element cell){int index=integer(cell,"s",0);return index>=0&&index<xfs.size()?xfs.get(index):null;}
 String css(Element cell){
  Element xf=style(cell);if(xf==null)return "";StringBuilder s=new StringBuilder();int fi=integer(xf,"fontId",0),fill=integer(xf,"fillId",0),border=integer(xf,"borderId",0);
  if(fi<fonts.size()){
   Element font=fonts.get(fi);s.append("color:").append(color(child(font,"color"),"#000000")).append(';');
   Element size=child(font,"sz");if(size!=null)s.append("font-size:").append(Math.max(6,Math.min(100,number(size.getAttribute("val"),11)))).append("pt;");
   if(child(font,"b")!=null&&!"0".equals(child(font,"b").getAttribute("val")))s.append("font-weight:bold;");if(child(font,"i")!=null)s.append("font-style:italic;");if(child(font,"u")!=null)s.append("text-decoration:underline;");
  }
  if(fill<fills.size()){
   Element pattern=child(fills.get(fill),"patternFill");if(pattern!=null&&"solid".equals(pattern.getAttribute("patternType")))s.append("background:").append(color(child(pattern,"fgColor"),"#ffffff")).append(';');
  }
  if(border<borders.size())for(String side:new String[]{"top","bottom","left","right"}){
   Element edge=child(borders.get(border),side);if(edge!=null&&!edge.getAttribute("style").isEmpty()){
    String kind=edge.getAttribute("style");s.append("border-").append(side).append(':').append(kind.equals("thick")?3:kind.equals("medium")?2:1).append("px ").append(kind.contains("dash")||kind.contains("Dash")?"dashed":kind.equals("dotted")?"dotted":kind.equals("double")?"double":"solid").append(' ').append(color(child(edge,"color"),"#000000")).append(';');
   }
  }
  Element align=child(xf,"alignment");if(align!=null){String h=align.getAttribute("horizontal"),v=align.getAttribute("vertical");if(Arrays.asList("left","right","center","justify").contains(h))s.append("text-align:").append(h).append(';');if(Arrays.asList("top","center","bottom").contains(v))s.append("vertical-align:").append(v.equals("center")?"middle":v).append(';');if("1".equals(align.getAttribute("wrapText")))s.append("white-space:pre-wrap;overflow-wrap:anywhere;");}
  return s.toString();
 }
 String formatted(Element cell,String value){
  if(!cell.getAttribute("t").isEmpty()&&!cell.getAttribute("t").equals("n"))return value;
  double n=number(value,Double.NaN);if(!Double.isFinite(n))return value;Element xf=style(cell);int id=integer(xf,"numFmtId",0);String fmt=formats.getOrDefault(id,"");
  boolean date=(id>=14&&id<=22)||(!fmt.isEmpty()&&fmt.replaceAll("\"[^\"]*\"|\\\\.","").replaceAll("\\[(?![hmsHMS]+\\])[^\\]]*\\]","").toLowerCase(Locale.ROOT).matches(".*[ydh].*"));
  if(date){try{long days=(long)Math.floor(n);LocalDate day=(date1904?LocalDate.of(1904,1,1):LocalDate.of(1899,12,31)).plusDays(date1904?days:days>=60?days-1:days);long seconds=Math.round((n-Math.floor(n))*86400)%86400;String time=LocalTime.ofSecondOfDay(Math.max(0,seconds)).format(DateTimeFormatter.ofPattern("HH:mm:ss"));if(id>=18&&id<=21||fmt.toLowerCase(Locale.ROOT).matches("^[hms:\\[\\]0 ]+$"))return time;return day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))+(id==22||fmt.toLowerCase(Locale.ROOT).contains("h")?" "+time:"");}catch(Exception e){return value;}}
  if(id==9||id==10||fmt.contains("%"))return String.format(Locale.getDefault(),id==9||fmt.equals("0%")?"%.0f%%":"%.2f%%",n*100);
  int decimals=id==2||id==4?2:-1;
  if(!fmt.isEmpty()){String basic=fmt.split(";",2)[0];int dot=basic.indexOf('.');if(dot>=0){decimals=0;for(int i=dot+1;i<basic.length()&&(basic.charAt(i)=='0'||basic.charAt(i)=='#');i++)decimals++;}}
  if(id==1||id==3)decimals=0;
  if(decimals>=0){DecimalFormat df=new DecimalFormat((id==3||id==4||fmt.contains(",")?"#,##0":"0")+(decimals>0?"."+String.join("",Collections.nCopies(Math.min(12,decimals),"0")):""));return df.format(n)+(fmt.contains("₽")?" ₽":fmt.contains("$")?" $":fmt.contains("€")?" €":"");}
  return value;
 }
 List<String> formulaValues(String formula){
  try{int bang=formula.lastIndexOf('!');if(bang<0)return Collections.emptyList();String sheet=formula.substring(0,bang);if(sheet.startsWith("'")&&sheet.endsWith("'"))sheet=sheet.substring(1,sheet.length()-1).replace("''","'");String[] range=formula.substring(bang+1).replace("$","").split(":");int r0=row(range[0]),c0=column(range[0]),r1=range.length==1?r0:row(range[1]),c1=range.length==1?c0:column(range[1]);if(r1-r0>199||c1-c0>199||r1<r0||c1<c0)return Collections.emptyList();Map<String,String> source=values.get(sheet);if(source==null)return Collections.emptyList();List<String> out=new ArrayList<>();for(int r=r0;r<=r1;r++)for(int c=c0;c<=c1;c++){if(out.size()>=200)return Collections.emptyList();out.add(source.getOrDefault(cell(r,c),""));}return out;}catch(Exception e){return Collections.emptyList();}
 }
 String drawings(String part,Element sheet,double[] widths,double[] heights)throws Exception{
  Map<String,String> rels=related(files,part);StringBuilder out=new StringBuilder();
  for(Element drawing:all(sheet,"drawing")){
   String path=rels.get(drawing.getAttributeNS(REL,"id"));if(path==null||!files.containsKey(path))continue;Element root=parse(files,path).getDocumentElement();Map<String,String> objects=related(files,path);
   for(Element anchor:direct(root)){
    Element from=child(anchor,"from"),to=child(anchor,"to"),extent=child(anchor,"ext");int col=(int)number(text(from,"col"),0),row=(int)number(text(from,"row"),0),endCol=(int)number(text(to,"col"),col+8),endRow=(int)number(text(to,"row"),row+14);
    double left=42+sum(widths,col)+number(text(from,"colOff"),0)/9525,top=28+sum(heights,row)+number(text(from,"rowOff"),0)/9525;
    double width=extent!=null?number(extent.getAttribute("cx"),480*9525)/9525:sum(widths,endCol)-sum(widths,col)+(number(text(to,"colOff"),0)-number(text(from,"colOff"),0))/9525;
    double height=extent!=null?number(extent.getAttribute("cy"),280*9525)/9525:sum(heights,endRow)-sum(heights,row)+(number(text(to,"rowOff"),0)-number(text(from,"rowOff"),0))/9525;
    width=Math.max(80,Math.min(2000,width));height=Math.max(60,Math.min(2000,height));String object="";
    List<Element> charts=all(anchor,"chart"),blips=all(anchor,"blip");
    if(!charts.isEmpty()){String chart=objects.get(charts.get(0).getAttributeNS(REL,"id"));if(chart!=null)object=OfficeChart.render(files,chart,this::formulaValues);}
    else if(!blips.isEmpty()){String image=objects.get(blips.get(0).getAttributeNS(REL,"embed"));String data=dataImage(image,files.get(image));if(!data.isEmpty())object="<img alt='Изображение листа' style='width:100%;height:100%;object-fit:contain' src='"+data+"'>";}
    if(object.isEmpty()&&!all(anchor,"sp").isEmpty())object=OfficeChart.unavailable("Эта фигура требует внешнего офисного приложения");
    if(!object.isEmpty())out.append("<div class='drawing' style='left:").append(OfficeChart.f(left)).append("px;top:").append(OfficeChart.f(top)).append("px;width:").append(OfficeChart.f(width)).append("px;height:").append(OfficeChart.f(height)).append("px'>").append(object).append("</div>");
   }
  }return out.toString();
 }
 static double sum(double[] values,int count){double sum=0;for(int i=0;i<Math.max(0,Math.min(count,values.length));i++)sum+=values[i];return sum;}
 String sheet(String part,Element root)throws Exception{
  Map<String,Element> cells=new HashMap<>();Map<String,int[]> spans=new HashMap<>();Set<String> covered=new HashSet<>();List<String> warnings=new ArrayList<>();int maxRow=20,maxCol=10;
  for(Element cell:all(root,"c")){String ref=cell.getAttribute("r");if(!ref.matches("[A-Za-z]{1,3}[1-9][0-9]{0,6}"))continue;int r=row(ref),c=column(ref);if(r>=5000||c>=256){if(warnings.isEmpty())warnings.add("Показана область до 5000 строк и 256 столбцов. Для полного листа открой внешнее приложение.");continue;}cells.put(ref.toUpperCase(Locale.ROOT),cell);maxRow=Math.max(maxRow,r+1);maxCol=Math.max(maxCol,c+1);}
  for(Element merge:all(root,"mergeCell")){
   String[] range=merge.getAttribute("ref").split(":");if(range.length!=2)continue;int r0=row(range[0]),c0=column(range[0]),r1=row(range[1]),c1=column(range[1]);if(r0<0||c0<0||r1<r0||c1<c0||r1>=5000||c1>=256)continue;if((long)(r1-r0+1)*(c1-c0+1)>150000)throw new java.io.IOException("Слишком большая объединённая область");
   spans.put(cell(r0,c0),new int[]{r1-r0+1,c1-c0+1});for(int r=r0;r<=r1;r++)for(int c=c0;c<=c1;c++)if(r!=r0||c!=c0)covered.add(cell(r,c));maxRow=Math.max(maxRow,r1+1);maxCol=Math.max(maxCol,c1+1);
  }
  if((long)maxRow*maxCol>150000)throw new java.io.IOException("Лист слишком велик для встроенного просмотра. Открой внешнее офисное приложение.");
  double[] widths=new double[Math.max(256,maxCol)],heights=new double[Math.max(5000,maxRow)];Arrays.fill(widths,80);Arrays.fill(heights,24);
  for(Element col:all(root,"col")){int min=integer(col,"min",1)-1,max=integer(col,"max",min+1);double width="1".equals(col.getAttribute("hidden"))?1:Math.max(20,Math.min(1500,number(col.getAttribute("width"),10)*7+5));for(int i=Math.max(0,min);i<Math.min(max,widths.length);i++)widths[i]=width;}
  for(Element row:all(root,"row")){int r=integer(row,"r",1)-1;if(r>=0&&r<heights.length)heights[r]="1".equals(row.getAttribute("hidden"))?1:Math.max(16,Math.min(600,number(row.getAttribute("ht"),18)*4/3));}
  StringBuilder html=new StringBuilder();for(String warning:warnings)html.append(OfficeChart.unavailable(warning));
  if(!all(root,"conditionalFormatting").isEmpty())html.append(OfficeChart.unavailable("Условное форматирование не пересчитывается во встроенном просмотре."));
  html.append("<div class='canvas' style='min-width:").append(sum(widths,maxCol)+42).append("px;min-height:").append(sum(heights,maxRow)+28).append("px'><table class='grid'><colgroup><col style='width:42px'>");
  for(int c=0;c<maxCol;c++)html.append("<col style='width:").append(widths[c]).append("px'>");html.append("</colgroup><thead><tr><th></th>");for(int c=0;c<maxCol;c++)html.append("<th>").append(cell(0,c).replace("1","")).append("</th>");html.append("</tr></thead><tbody>");
  for(int r=0;r<maxRow;r++){
   html.append("<tr style='height:").append(heights[r]).append("px'><th>").append(r+1).append("</th>");
   for(int c=0;c<maxCol;c++){
    String ref=cell(r,c);if(covered.contains(ref))continue;Element cell=cells.get(ref);String value=cell==null?"":stored(cell);String formatted=cell==null?"":formatted(cell,value);int[] span=spans.get(ref);
    html.append("<td");if(span!=null)html.append(" rowspan='").append(span[0]).append("' colspan='").append(span[1]).append("'");
    String cellCss=cell==null?"":css(cell);if(Double.isFinite(number(value,Double.NaN))&&!cellCss.contains("text-align:"))cellCss+="text-align:right;";
    String formula=cell==null?"":text(cell,"f");if(!formula.isEmpty())html.append(" title='").append(xml("Формула: ="+formula+(value.startsWith("=")?" · нет сохранённого результата":""))).append("'");
    html.append(" style=\"").append(xml(cellCss)).append("\">").append(xml(formatted)).append("</td>");
   }html.append("</tr>");
  }
  html.append("</tbody></table>").append(drawings(part,root,widths,heights)).append("</div>");return html.toString();
 }
 static String read(byte[] data)throws Exception{return new BookHtml(data).render();}
 String render()throws Exception{
  Element workbook=parse(files,"xl/workbook.xml").getDocumentElement();Element properties=child(workbook,"workbookPr");date1904=properties!=null&&"1".equals(properties.getAttribute("date1904"));Map<String,String> rels=related(files,"xl/workbook.xml");List<Element> sheets=all(workbook,"sheet");if(sheets.isEmpty()||sheets.size()>64)throw new java.io.IOException("В книге нет листов или больше 64 листов");
  List<String> paths=new ArrayList<>(),names=new ArrayList<>();List<Element> roots=new ArrayList<>();int totalCells=0;
  for(Element item:sheets){String part=rels.get(item.getAttributeNS(REL,"id"));if(part==null||!files.containsKey(part))throw new java.io.IOException("Не найден лист "+item.getAttribute("name"));Element root=parse(files,part).getDocumentElement();paths.add(part);names.add(item.getAttribute("name"));roots.add(root);Map<String,String> cache=new HashMap<>();for(Element cell:all(root,"c")){if(++totalCells>150000)throw new java.io.IOException("Слишком много ячеек в книге");cache.put(cell.getAttribute("r"),stored(cell));}values.put(item.getAttribute("name"),cache);}
  StringBuilder html=new StringBuilder("<!doctype html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none';img-src data:;font-src data:;style-src 'unsafe-inline';script-src 'unsafe-inline'\"><style>body{margin:0;background:#fff;color:#000;font:14px Arial,sans-serif}.tabs{position:sticky;top:0;z-index:9;display:flex;gap:4px;padding:6px;background:#edf1f6;overflow:auto}.tabs button{border:1px solid #aeb8c8;border-radius:4px;background:white;color:#111;padding:8px 14px;white-space:nowrap}.tabs button.active{border-color:#2976c5;background:#dcecff}.sheet{overflow:auto;max-width:100%}.canvas{position:relative}.grid{border-collapse:collapse;table-layout:fixed;font-size:14px;line-height:1.2}.grid td{box-sizing:border-box;overflow:hidden;white-space:pre;border:1px solid #dedede;padding:2px 4px;vertical-align:bottom;color:#000;background:#fff}.grid th{box-sizing:border-box;border:1px solid #bbb;background:#edf1f6;color:#333;font-weight:normal;min-width:42px;height:28px}.grid tbody th{position:sticky;left:0;z-index:2}.drawing{position:absolute;background:white;box-sizing:border-box;border:1px solid #ddd}.office-warning{padding:10px;color:#694000;background:#fff7df;font-size:13px}</style></head><body><nav class='tabs'>");
  for(int i=0;i<names.size();i++)html.append("<button type='button' data-sheet='").append(i).append("' class='").append(i==0?"active":"").append("'>").append(xml(names.get(i))).append("</button>");html.append("</nav>");
  for(int i=0;i<roots.size();i++)html.append("<section class='sheet' id='sheet").append(i).append("' ").append(i==0?"":"hidden").append(">").append(sheet(paths.get(i),roots.get(i))).append("</section>");
  html.append("<script>document.querySelectorAll('[data-sheet]').forEach(b=>b.addEventListener('click',()=>{document.querySelectorAll('.sheet').forEach(s=>s.hidden=s.id!=='sheet'+b.dataset.sheet);document.querySelectorAll('[data-sheet]').forEach(x=>x.classList.toggle('active',x===b));}));window.glReady=true;</script></body></html>");if(html.length()>64*1024*1024)throw new java.io.IOException("Книга слишком велика для просмотра");return html.toString();
 }
}
