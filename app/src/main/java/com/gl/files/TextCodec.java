package com.gl.files;
import java.io.*;import java.nio.*;import java.nio.charset.*;
public final class TextCodec {
 public static final int LIMIT=8*1024*1024;
 public static String decode(byte[] b,String encoding)throws IOException {
  int offset=0;String e=encoding;
  if(e.equals("Авто")) {
   if(b.length>=3&&(b[0]&255)==239&&(b[1]&255)==187&&(b[2]&255)==191){e="UTF-8";offset=3;}
   else if(b.length>=2&&(b[0]&255)==255&&(b[1]&255)==254){e="UTF-16LE";offset=2;}
   else if(b.length>=2&&(b[0]&255)==254&&(b[1]&255)==255){e="UTF-16BE";offset=2;}
   else try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();}catch(CharacterCodingException ex){e="windows-1251";}
  }
  return new String(b,offset,b.length-offset,Charset.forName(e));
 }
 public static byte[] read(InputStream in,int limit)throws IOException {ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("Файл больше лимита просмотра: "+limit/1024/1024+" МБ");out.write(b,0,n);}return out.toByteArray();}
}
