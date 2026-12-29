package com.gl.files;
import java.io.*;import java.net.*;import java.util.*;import java.util.concurrent.TimeUnit;import java.util.function.LongConsumer;
import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.common.SecurityUtils;
import net.schmizz.sshj.sftp.OpenMode;
import net.schmizz.sshj.sftp.RemoteFile;
import net.schmizz.sshj.sftp.RemoteResourceInfo;
import net.schmizz.sshj.sftp.SFTPClient;
import org.apache.commons.net.ftp.*;import jcifs.*;import jcifs.config.PropertyConfiguration;import jcifs.context.BaseContext;import jcifs.smb.*;import okhttp3.*;import javax.xml.parsers.*;import org.w3c.dom.*;

/** Each operation owns its connection; credentials never enter URLs or logs. */
public final class RemoteClient implements AutoCloseable {
 public static class Profile {public String type="SMB",host="",base="/",user="",pass="",domain="",hostKey="";public int port=445;}
 public static class Entry {public String name,path;public boolean directory;public long size;public Entry(String n,String p,boolean d,long s){name=n;path=p;directory=d;size=s;}}
 final Profile p;FTPClient ftp;CIFSContext context;OkHttpClient http;
 private SSHClient ssh;
 private SFTPClient sftp;
 public RemoteClient(Profile profile)throws Exception {p=profile;if(!p.host.matches("[a-zA-Z0-9._:-]+")||p.host.contains("..")||p.host.isEmpty())throw new IOException("Неверное имя сервера");if(p.port<1||p.port>65535)throw new IOException("Неверный порт");
  if(p.type.equals("FTP")||p.type.equals("FTPS")){ftp=p.type.equals("FTPS")?new FTPSClient(false):new FTPClient();ftp.setConnectTimeout(6000);ftp.setDefaultTimeout(15000);ftp.setDataTimeout(15000);ftp.setControlEncoding("UTF-8");if(ftp instanceof FTPSClient){((FTPSClient)ftp).setEndpointCheckingEnabled(true);javax.net.ssl.TrustManagerFactory tmf=javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());tmf.init((java.security.KeyStore)null);for(javax.net.ssl.TrustManager tm:tmf.getTrustManagers())if(tm instanceof javax.net.ssl.X509TrustManager)((FTPSClient)ftp).setTrustManager(tm);}try{ftp.connect(p.host,p.port);if(!FTPReply.isPositiveCompletion(ftp.getReplyCode())||!ftp.login(p.user.isEmpty()?"anonymous":p.user,p.pass))throw new IOException("FTP: вход отклонён");if(ftp instanceof FTPSClient){((FTPSClient)ftp).execPBSZ(0);((FTPSClient)ftp).execPROT("P");}ftp.setIpAddressFromPasvResponse(false);ftp.setRemoteVerificationEnabled(true);ftp.enterLocalPassiveMode();ftp.setFileType(FTP.BINARY_FILE_TYPE);}catch(Exception e){close();throw e;}}
  else if(p.type.equals("SFTP")){connectSftp();}
  else if(p.type.equals("SMB")){Properties props=new Properties();props.setProperty("jcifs.smb.client.minVersion","SMB202");props.setProperty("jcifs.smb.client.maxVersion","SMB311");props.setProperty("jcifs.smb.client.connTimeout","6000");props.setProperty("jcifs.smb.client.soTimeout","15000");props.setProperty("jcifs.smb.client.responseTimeout","15000");props.setProperty("jcifs.smb.client.signingPreferred","true");props.setProperty("jcifs.resolveOrder","DNS");props.setProperty("jcifs.smb.client.disallowCompound","Smb2CreateRequest,Smb2CloseRequest,Smb2QueryInfoRequest");CIFSContext base=new BaseContext(new PropertyConfiguration(props));context=p.user.isEmpty()?base.withGuestCrendentials():base.withCredentials(new NtlmPasswordAuthenticator(p.domain,p.user,p.pass));}
  else http=new OkHttpClient.Builder().connectTimeout(8,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS).callTimeout(120,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
 }
 private void connectSftp() throws Exception {
  if (!p.hostKey.matches("SHA256:[A-Za-z0-9+/]{43}=?")) {
   throw new IOException("Укажи отпечаток ключа сервера SHA256");
  }
  if (p.user.isEmpty()) throw new IOException("Укажи пользователя SSH");
  SecurityUtils.setRegisterBouncyCastle(false);
  ssh = new SSHClient();
  try {
   ssh.setConnectTimeout(6000);
   ssh.setTimeout(15000);
   ssh.addHostKeyVerifier(p.hostKey);
   ssh.connect(p.host, p.port);
   ssh.authPassword(p.user, p.pass);
   sftp = ssh.newSFTPClient();
  } catch (Exception e) {
   close();
   throw e;
  }
 }

 private void uploadSftp(String path, File file, LongConsumer progress) throws IOException {
  RemoteFile target = sftp.open(path, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.EXCL));
  boolean complete = false;
  try {
   try (RemoteFile remote = target;
        OutputStream out = TransferIO.countWrites(remote.new RemoteFileOutputStream(0, 16), progress);
        InputStream in = new FileInputStream(file)) {
    FileOps.transfer(in, out, Long.MAX_VALUE);
   }
   complete = true;
  } finally {
   if (!complete) try { sftp.rm(path); } catch (IOException ignored) {}
  }
 }
 public static String path(String value)throws IOException {String s=value.replace('\\','/');if(!s.startsWith("/"))s="/"+s;for(String part:s.split("/"))if(part.equals("..")||part.indexOf('\0')>=0||part.indexOf('\r')>=0||part.indexOf('\n')>=0)throw new IOException("Недопустимый путь");return s;}
 public static String child(String parent,String name)throws IOException {FileOps.validName(name);return path(parent)+(parent.endsWith("/")?"":"/")+name;}
 SmbFile smb(String path)throws Exception {StringBuilder s=new StringBuilder("smb://").append(p.host).append(":").append(p.port);for(String part:path(path).split("/"))if(!part.isEmpty()){if(part.contains("#")||part.contains("?"))throw new IOException("SMB: имена с # и ? пока не поддерживаются");s.append('/').append(part);};if(path.endsWith("/")||path.equals("/"))s.append('/');return new SmbFile(s.toString(),context);}
 HttpUrl dav(String path)throws IOException {HttpUrl.Builder b=new HttpUrl.Builder().scheme(p.type.equals("WebDAV HTTP")?"http":"https").host(p.host).port(p.port);try{for(String part:path(path).split("/"))if(!part.isEmpty())b.addPathSegment(part);if(path.endsWith("/"))b.addPathSegment("");}catch(Exception e){throw new IOException("Неверный путь");}return b.build();}
 Request.Builder request(String path)throws IOException {Request.Builder b=new Request.Builder().url(dav(path));if(!p.user.isEmpty())b.header("Authorization",okhttp3.Credentials.basic(p.user,p.pass,java.nio.charset.StandardCharsets.UTF_8));return b;}
 void status(Response r)throws IOException {if(!r.isSuccessful())throw new IOException(r.code()==401||r.code()==403?"Доступ отклонён: проверь логин, пароль и права":"Сервер ответил HTTP "+r.code()+((r.code()/100==3)?". Укажи конечный адрес без перенаправления":""));}
 static String tag(Element el,String name){NodeList l=el.getElementsByTagNameNS("*",name);return l.getLength()==0?"":l.item(0).getTextContent();}
 public List<Entry> list(String path)throws Exception {path=path(path);ArrayList<Entry> out=new ArrayList<>();
  if(ftp!=null){FTPFile[] items=ftp.listFiles(path);if(!FTPReply.isPositiveCompletion(ftp.getReplyCode()))throw new IOException("FTP: папка недоступна");for(FTPFile f:items)if(!f.getName().equals(".")&&!f.getName().equals("..")&&!f.isSymbolicLink())out.add(new Entry(f.getName(),child(path,f.getName())+(f.isDirectory()?"/":""),f.isDirectory(),f.getSize()));}
  else if(sftp!=null) {
   for (RemoteResourceInfo entry : sftp.ls(path)) {
    if (entry.getName().equals(".") || entry.getName().equals("..")) continue;
    if (!entry.isDirectory() && !entry.isRegularFile()) continue;
    boolean directory = entry.isDirectory();
    out.add(new Entry(entry.getName(), child(path, entry.getName()) + (directory ? "/" : ""),
            directory, entry.getAttributes().getSize()));
   }
  }
  else if(context!=null){try(SmbFile dir=smb(path.endsWith("/")?path:path+"/")){for(SmbFile f:dir.listFiles()){try{String name=f.getName();if(name.endsWith("/"))name=name.substring(0,name.length()-1);if(name.equals(".")||name.equals(".."))continue;boolean d=f.isDirectory();out.add(new Entry(name,child(path,name)+(d?"/":""),d,f.length()));}finally{f.close();}}}}
  else {RequestBody body=RequestBody.create("<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/><d:getcontentlength/></d:prop></d:propfind>",MediaType.parse("application/xml; charset=utf-8"));try(Response r=http.newCall(request(path).header("Depth","1").method("PROPFIND",body).build()).execute()){status(r);byte[] b=TextCodec.read(r.body().byteStream(),4*1024*1024);String xml=new String(b,java.nio.charset.StandardCharsets.UTF_8).toUpperCase(Locale.ROOT);if(xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY")||xml.indexOf(0)>=0)throw new IOException("Небезопасный XML ответ");DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);try{f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);f.setFeature("http://xml.org/sax/features/external-general-entities",false);f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);}catch(javax.xml.parsers.ParserConfigurationException ignored){}f.setExpandEntityReferences(false);Document doc=f.newDocumentBuilder().parse(new ByteArrayInputStream(b));NodeList items=doc.getElementsByTagNameNS("*","response");String here=path.endsWith("/")?path.substring(0,path.length()-1):path;
    for(int i=0;i<items.getLength();i++){Element el=(Element)items.item(i);String href=tag(el,"href");URI resolved=dav(path).uri().resolve(href);if(!Objects.equals(resolved.getHost(),p.host)&&resolved.getHost()!=null&&!resolved.getHost().equalsIgnoreCase(p.host))continue;String remote=resolved.getPath();if(remote==null)continue;String trim=remote.endsWith("/")?remote.substring(0,remote.length()-1):remote;if(trim.equals(here)||trim.isEmpty())continue;String parent=trim.substring(0,trim.lastIndexOf('/'));if(!parent.equals(here))continue;String name=trim.substring(trim.lastIndexOf('/')+1);boolean dir=el.getElementsByTagNameNS("*","collection").getLength()>0;long size=0;try{size=Long.parseLong(tag(el,"getcontentlength"));}catch(Exception ignored){}out.add(new Entry(name,path(remote),dir,size));}
   }}
  out.sort((a,b)->a.directory!=b.directory?(a.directory?-1:1):a.name.compareToIgnoreCase(b.name));return out;
 }
 public void download(String path,OutputStream out)throws Exception {if(ftp!=null){if(!ftp.retrieveFile(path(path),out))throw new IOException("FTP: загрузка не завершена");}else if(sftp!=null) {
   try (RemoteFile file = sftp.open(path(path));
        InputStream in = file.new ReadAheadRemoteFileInputStream(16)) {
    FileOps.transfer(in, out, Long.MAX_VALUE);
   }
  }else if(context!=null){try(SmbFile f=smb(path);InputStream in=f.getInputStream()){long remaining=f.length();byte[] b=new byte[65536];while(remaining>0){int n=in.read(b,0,(int)Math.min(b.length,remaining));if(n<0)throw new EOFException("SMB: передача оборвалась");out.write(b,0,n);remaining-=n;}}}else try(Response r=http.newCall(request(path).get().build()).execute()){status(r);FileOps.transfer(r.body().byteStream(),out,Long.MAX_VALUE);}}
 public void upload(String path, File file) throws Exception { upload(path, file, null); }

 void upload(String path, File file, LongConsumer progress) throws Exception {
  path=path(path);
  if(ftp!=null){String parent=path.substring(0,path.lastIndexOf('/')+1),name=path.substring(path.lastIndexOf('/')+1);for(Entry e:list(parent))if(e.name.equals(name))throw new IOException("Файл с таким именем уже существует");String tmp=parent+".gl-upload-"+UUID.randomUUID();try{try(InputStream in=TransferIO.countReads(new FileInputStream(file),progress)){if(!ftp.storeFile(tmp,in))throw new IOException("FTP: передача не завершена");}for(Entry e:list(parent))if(e.name.equals(name))throw new IOException("Имя уже занято");if(!ftp.rename(tmp,path))throw new IOException("FTP: не удалось переименовать временный файл");}finally{ftp.deleteFile(tmp);}}
  else if(sftp!=null){uploadSftp(path,file,progress);}
  else if(context!=null){try(SmbFile f=smb(path)){boolean created=false;try{try(OutputStream out=TransferIO.countWrites(f.openOutputStream(false,SmbConstants.O_CREAT|SmbConstants.O_EXCL|SmbConstants.O_WRONLY,0,SmbConstants.FILE_SHARE_READ),progress);InputStream in=new FileInputStream(file)){created=true;FileOps.transfer(in,out,Long.MAX_VALUE);}}catch(Exception e){if(created)try{f.delete();}catch(Exception ignored){}throw e;}}}
  else {try(Response r=http.newCall(request(path).header("If-None-Match","*").put(uploadBody(file, progress)).build()).execute()){status(r);}}
 }
 private RequestBody uploadBody(File file, LongConsumer progress) {
  MediaType type = MediaType.parse("application/octet-stream");
  if (progress == null) return RequestBody.create(file, type);
  return new RequestBody() {
   @Override public MediaType contentType() { return type; }
   @Override public long contentLength() { return file.length(); }
   private long reportedBytes;

   @Override public void writeTo(okio.BufferedSink sink) throws IOException {
    long[] attempt = {0};
    try (InputStream input = new FileInputStream(file)) {
     FileOps.transfer(input, TransferIO.countWrites(sink.outputStream(), count -> {
      attempt[0] += count;
      if (attempt[0] > reportedBytes) {
       progress.accept(attempt[0] - reportedBytes);
       reportedBytes = attempt[0];
      }
     }), Long.MAX_VALUE);
    }
   }
  };
 }
 public void mkdir(String path)throws Exception {if(ftp!=null){if(!ftp.makeDirectory(path(path)))throw new IOException("FTP: папка не создана");}else if(sftp!=null){sftp.mkdir(path(path));}else if(context!=null){try(SmbFile f=smb(path.endsWith("/")?path:path+"/")){f.mkdir();}}else try(Response r=http.newCall(request(path).method("MKCOL",RequestBody.create(new byte[0],null)).build()).execute()){status(r);}}
 public void close(){if(sftp!=null)try{sftp.close();}catch(IOException ignored){}if(ssh!=null)try{ssh.close();}catch(IOException ignored){}if(ftp!=null)try{ftp.disconnect();}catch(Exception ignored){}if(context!=null)try{context.close();}catch(Exception ignored){}if(http!=null){http.dispatcher().cancelAll();http.connectionPool().evictAll();http.dispatcher().executorService().shutdown();}}
}
