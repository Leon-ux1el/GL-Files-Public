package com.gl.files;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.zip.*;import javax.xml.parsers.DocumentBuilderFactory;import org.w3c.dom.*;
/** Bounded, offline OOXML parsing shared by the Word and workbook previews. */
final class OfficeXml {
 static final String REL="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
 static final String W="http://schemas.openxmlformats.org/wordprocessingml/2006/main";
 static final String S="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    static String xml(String s) {
        StringBuilder out=new StringBuilder();
        s.codePoints().forEach(c -> {
            switch(c) {
                case '&': out.append("&amp;"); break;
                case '<': out.append("&lt;"); break;
                case '>': out.append("&gt;"); break;
                case '"': out.append("&quot;"); break;
                case '\'': out.append("&#39;"); break;
                default:
                    if(c==9 || c==10 || c==13 || c>=32 && c<=0xd7ff || c>=0xe000 && c<=0xfffd || c>=0x10000) out.appendCodePoint(c);
            }
        });
        return out.toString();
    }
    static byte[] read(InputStream in, int max) throws IOException {
        if(in==null) throw new IOException("Файл недоступен");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];
        for(int n; (n=in.read(buffer))!=-1;) {
            if(out.size()+n>max) throw new IOException("Файл превышает лимит размера");
            out.write(buffer,0,n);
        }
        return out.toByteArray();
    }
    static Map<String,byte[]> unpack(byte[] data) throws IOException {
        Map<String,byte[]> files=new LinkedHashMap<>();
        int remaining=48*1024*1024;
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(data))) {
            int count=0;
            for(ZipEntry entry; (entry=zip.getNextEntry())!=null;) {
                if(++count>3000) throw new IOException("В документе слишком много компонентов");
                byte[] content=read(zip,remaining);
                remaining-=content.length;
                if(!entry.isDirectory()) files.put(entry.getName(),content);
            }
        }
        return files;
    }
    static Document parse(Map<String,byte[]> files,String path) throws Exception {
        byte[] data=files.get(path);
        if(data==null) throw new IOException("Не найден раздел "+path);
        DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        try{f.setFeature("http://xml.org/sax/features/external-general-entities",false);f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);}catch(Exception ignored){}

        String source;
        if(data.length>=2 && ((data[0]&255)==255 && (data[1]&255)==254 ||
                (data[0]&255)==254 && (data[1]&255)==255)) {
            source=new String(data,StandardCharsets.UTF_16);
        } else {
            source=new String(data,StandardCharsets.UTF_8);
            if(source.startsWith("\ufeff")) source=source.substring(1);
        }
        if(source.toUpperCase(Locale.ROOT).contains("<!DOCTYPE") || source.toUpperCase(Locale.ROOT).contains("<!ENTITY") || source.indexOf(0)>=0) throw new IOException("Неподдерживаемая разметка XML");
        return f.newDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(source)));
    }
    static List<Element> all(Node root,String name) {
        NodeList list=root instanceof Document ? ((Document)root).getElementsByTagNameNS("*",name) : ((Element)root).getElementsByTagNameNS("*",name);
        List<Element> result=new ArrayList<>();
        for(int i=0;i<list.getLength();i++) result.add((Element)list.item(i));
        return result;
    }
    static Element child(Node root,String name) {
        if(root==null)return null;
        for(Node n=root.getFirstChild(); n!=null; n=n.getNextSibling())
            if(n instanceof Element && name.equals(n.getLocalName())) return (Element)n;
        return null;
    }
    private static String value(Node root,String name) {
        Element e=child(root,name);
        return e==null ? "" : e.getTextContent();
    }
    static boolean enabled(Element root,String name) {
        Element e=child(root,name);
        if(e==null) return false;
        String value=e.getAttributeNS(W,"val");
        return !Arrays.asList("0","false","off","none").contains(value);
    }
    static String texts(Node root) {
        StringBuilder b=new StringBuilder();
        for(Element t:all(root,"t")) b.append(t.getTextContent());
        return b.toString();
    }

 static boolean linkAllowed(String link){try{java.net.URI uri=new java.net.URI(link);return ("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))&&uri.getHost()!=null&&link.length()<=2000;}catch(Exception e){return false;}}
 static String highlightRgb(String name){String[] keys={"yellow","green","cyan","magenta","red","blue"},values={"FFFF00","00FF00","00FFFF","FF00FF","FF0000","0000FF"};for(int i=0;i<keys.length;i++)if(keys[i].equals(name))return values[i];return "";}
 static Map<String,String> related(Map<String,byte[]> files,String part)throws Exception{
  Map<String,String> out=new HashMap<>();int slash=part.lastIndexOf('/');String path=part.substring(0,slash+1)+"_rels/"+part.substring(slash+1)+".rels";
  if(files.containsKey(path))for(Element e:all(parse(files,path),"Relationship")){
   if("External".equals(e.getAttribute("TargetMode")))continue;
   java.net.URI uri=new java.net.URI("/"+part).resolve(e.getAttribute("Target")).normalize();
   if(uri.getScheme()!=null||uri.getHost()!=null)continue;String target=uri.getPath();if(target!=null&&target.startsWith("/"))out.put(e.getAttribute("Id"),target.substring(1));
  }return out;
 }
 static double number(String value,double fallback){try{double n=Double.parseDouble(value);return Double.isFinite(n)?n:fallback;}catch(Exception e){return fallback;}}
 static String dataImage(String path,byte[] bytes){
  if(path==null||bytes==null||bytes.length>12*1024*1024)return "";String lower=path.toLowerCase(Locale.ROOT),mime;
  if(lower.endsWith(".png"))mime="image/png";else if(lower.matches(".*\\.jpe?g$"))mime="image/jpeg";else if(lower.endsWith(".gif"))mime="image/gif";else if(lower.endsWith(".webp"))mime="image/webp";else if(lower.endsWith(".bmp"))mime="image/bmp";else return "";
  return "data:"+mime+";base64,"+java.util.Base64.getEncoder().encodeToString(bytes);
 }
}
