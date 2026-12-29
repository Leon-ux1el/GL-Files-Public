package com.gl.files;
import java.util.*;import java.nio.charset.StandardCharsets;import org.w3c.dom.*;
import static com.gl.files.OfficeXml.*;
/** Static SVG from saved OOXML chart data. No document code or network content runs. */
final class OfficeChart {
 interface Values {List<String> read(String formula);}
 static final String[] COLORS={"#4472C4","#ED7D31","#70AD47","#FFC000","#5B9BD5","#A855A0","#264478"};
 static String value(Element parent,String name){Element e=child(parent,name);return e==null?"":e.getTextContent();}
 static List<String> points(Element root,Values fallback){
  if(root==null)return Collections.emptyList();TreeMap<Integer,String> values=new TreeMap<>();
  for(Element point:all(root,"pt")){int index=(int)number(point.getAttribute("idx"),-1);if(index>=0&&index<200)values.put(index,value(point,"v"));}
  if(values.isEmpty()&&fallback!=null){List<Element> formulas=all(root,"f");if(!formulas.isEmpty())return fallback.read(formulas.get(0).getTextContent());}
  if(values.isEmpty())return Collections.emptyList();List<String> out=new ArrayList<>();for(int i=0;i<=values.lastKey();i++)out.add(values.getOrDefault(i,""));return out;
 }
 static String unavailable(String text){return "<div class='office-warning'>"+xml(text)+"</div>";}
 static String render(Map<String,byte[]> files,String part,Values fallback)throws Exception{
  if(!files.containsKey(part))return unavailable("Диаграмма отсутствует в файле");
  Element root=parse(files,part).getDocumentElement();List<Element> plots=all(root,"plotArea");if(plots.isEmpty())return unavailable("Неподдерживаемая диаграмма");Element plot=plots.get(0),chart=null;String type="";
  for(Node n=plot.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element&&n.getLocalName().endsWith("Chart")){
   if(chart!=null)return unavailable("Комбинированная диаграмма: открой в офисном приложении для точного отображения");chart=(Element)n;type=n.getLocalName();
  }
  if(chart==null)return unavailable("Диаграмма не содержит данных");
  if(!Arrays.asList("barChart","lineChart","areaChart","pieChart","doughnutChart","scatterChart").contains(type))return unavailable("Этот вид диаграммы требует внешнего офисного приложения: "+type);
  Element group=child(chart,"grouping");if(group!=null&&Arrays.asList("stacked","percentStacked").contains(group.getAttribute("val")))return unavailable("Диаграмма с накоплением требует внешнего офисного приложения");
  if(type.equals("barChart")&&child(chart,"barDir")!=null&&"bar".equals(child(chart,"barDir").getAttribute("val")))return unavailable("Горизонтальная диаграмма: открой в офисном приложении для точного отображения");
  for(Element pt:all(chart,"pt"))if(number(pt.getAttribute("idx"),0)>=200)return unavailable("Диаграмма содержит больше 200 точек");
  List<Element> series=all(chart,"ser");if(series.isEmpty()||series.size()>24)return unavailable("Слишком много рядов или нет данных диаграммы");
  List<List<Double>> data=new ArrayList<>();List<List<String>> xValues=new ArrayList<>();List<String> names=new ArrayList<>(),colors=new ArrayList<>();List<String> cats=new ArrayList<>();double min=0,max=0,xMin=Double.POSITIVE_INFINITY,xMax=Double.NEGATIVE_INFINITY;int count=0;
  for(Element ser:series){
   List<String> raw=points(child(ser,type.equals("scatterChart")?"yVal":"val"),fallback),labels=points(child(ser,"cat"),fallback);
   if(raw.size()>200)return unavailable("Диаграмма содержит больше 200 точек");
   List<Double> values=new ArrayList<>();for(String s:raw){double n=number(s,Double.NaN);values.add(n);if(Double.isFinite(n)){min=Math.min(min,n);max=Math.max(max,n);}}
   data.add(values);count=Math.max(count,values.size());if(labels.size()>cats.size())cats=labels;
   List<String> xs=points(child(ser,"xVal"),fallback);xValues.add(xs);for(String x:xs){double n=number(x,Double.NaN);if(Double.isFinite(n)){xMin=Math.min(xMin,n);xMax=Math.max(xMax,n);}}
   List<String> title=points(child(ser,"tx"),fallback);String direct=value(child(ser,"tx"),"v");names.add(!title.isEmpty()?title.get(0):direct.isEmpty()?"Ряд "+data.size():direct);
   List<Element> rgb=all(ser,"srgbClr");String color=rgb.isEmpty()?"":rgb.get(0).getAttribute("val");colors.add(color.matches("[0-9a-fA-F]{6}")?"#"+color:COLORS[(data.size()-1)%COLORS.length]);
  }
  if(count==0)return unavailable("Нет сохранённых значений диаграммы. Открой и сохрани документ в офисном приложении.");
  if(max==min)max=min+1;if(!Double.isFinite(xMin)||xMax==xMin){xMin=0;xMax=Math.max(1,count-1);}
  String title="Диаграмма";List<Element> titles=all(root,"title");if(!titles.isEmpty()){StringBuilder t=new StringBuilder();for(Element e:all(titles.get(0),"t"))t.append(e.getTextContent());if(t.length()>0)title=t.toString();}
  StringBuilder svg=new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 640 380'><rect width='640' height='380' fill='white'/><g font-family='Arial,sans-serif' font-size='11' fill='#222'>");
  svg.append("<text x='320' y='22' text-anchor='middle' font-size='16'>").append(xml(title)).append("</text>");
  boolean pie=type.equals("pieChart")||type.equals("doughnutChart");
  if(pie){
   double sum=0;for(double v:data.get(0)){if(Double.isFinite(v)&&v>0)sum+=v;}if(sum<=0)return unavailable("Нет положительных значений для круговой диаграммы");
   double angle=-Math.PI/2;int k=0;for(double v:data.get(0)){
    if(!Double.isFinite(v)||v<=0){k++;continue;}double fraction=v/sum,next=angle+fraction*2*Math.PI;String color=COLORS[k%COLORS.length];
    if(fraction>.999999)svg.append("<circle cx='240' cy='180' r='120' fill='").append(color).append("'/>");
    else svg.append("<path d='M240 180 L").append(f(240+120*Math.cos(angle))).append(' ').append(f(180+120*Math.sin(angle))).append(" A120 120 0 ").append(fraction>.5?1:0).append(" 1 ").append(f(240+120*Math.cos(next))).append(' ').append(f(180+120*Math.sin(next))).append(" Z' fill='").append(color).append("'/>");
    if(k<12)svg.append("<rect x='390' y='").append(55+k*20).append("' width='10' height='10' fill='").append(color).append("'/><text x='408' y='").append(65+k*20).append("'>").append(xml(k<cats.size()?cats.get(k):String.valueOf(k+1))).append("</text>");angle=next;k++;
   }
   if(type.equals("doughnutChart"))svg.append("<circle cx='240' cy='180' r='60' fill='white'/>");
  }else{
   for(int i=0;i<=5;i++){double v=min+(max-min)*i/5,y=300-250.0*i/5;svg.append("<path d='M60 ").append(f(y)).append(" H610' stroke='#ddd'/><text x='54' y='").append(f(y+4)).append("' text-anchor='end'>").append(xml(String.format(Locale.ROOT,"%.3g",v))).append("</text>");}
   double baseline=300-(0-min)/(max-min)*250;
   for(int k=0;k<data.size();k++){
    List<Double> values=data.get(k);StringBuilder line=new StringBuilder();String color=colors.get(k);
    for(int i=0;i<values.size();i++){
     double v=values.get(i);if(!Double.isFinite(v))continue;double x=60+(i+.5)*550/Math.max(1,count),y=300-(v-min)/(max-min)*250;
     if(type.equals("scatterChart")){List<String> xs=xValues.get(k);double xv=i<xs.size()?number(xs.get(i),i):i;x=60+(xv-xMin)/(xMax-xMin)*550;}
     if(type.equals("barChart")){double bw=550.0/Math.max(1,count)*.8/data.size();svg.append("<rect x='").append(f(x-550.0/count*.4+k*bw)).append("' y='").append(f(Math.min(y,baseline))).append("' width='").append(f(bw)).append("' height='").append(f(Math.abs(y-baseline))).append("' fill='").append(color).append("'/>");}
     else{if(line.length()>0)line.append(' ');line.append(f(x)).append(',').append(f(y));svg.append("<circle cx='").append(f(x)).append("' cy='").append(f(y)).append("' r='3' fill='").append(color).append("'/>");}
    }
    if(!type.equals("barChart")&&!type.equals("scatterChart")){
     if(type.equals("areaChart")&&line.length()>0)svg.append("<polygon points='60,").append(f(baseline)).append(' ').append(line).append(" 610,").append(f(baseline)).append("' fill='").append(color).append("' fill-opacity='.25'/>");
     svg.append("<polyline points='").append(line).append("' fill='none' stroke='").append(color).append("' stroke-width='2'/>");
    }
    if(k<8)svg.append("<rect x='").append(65+k%4*145).append("' y='").append(342+k/4*18).append("' width='10' height='10' fill='").append(color).append("'/><text x='").append(80+k%4*145).append("' y='").append(351+k/4*18).append("'>").append(xml(names.get(k))).append("</text>");
   }
   if(type.equals("scatterChart")){for(int i=0;i<=5;i++)svg.append("<text x='").append(f(60+i*110)).append("' y='320' text-anchor='middle'>").append(xml(String.format(Locale.ROOT,"%.3g",xMin+(xMax-xMin)*i/5))).append("</text>");}
   else for(int i=0;i<count;i+=Math.max(1,(int)Math.ceil(count/10.0)))svg.append("<text x='").append(f(60+(i+.5)*550/Math.max(1,count))).append("' y='320' text-anchor='middle'>").append(xml(i<cats.size()?cats.get(i):String.valueOf(i+1))).append("</text>");
  }
  svg.append("</g></svg>");
  return "<img class='office-chart' alt='"+xml(title)+"' style='width:100%;height:100%;object-fit:contain' src='data:image/svg+xml;base64,"+Base64.getEncoder().encodeToString(svg.toString().getBytes(StandardCharsets.UTF_8))+"'>";
 }
 static String f(double n){return String.format(Locale.ROOT,"%.2f",n);}
}
