import sys,pathlib,threading,http.server,base64,urllib.parse,socketserver,json,time,os
sys.path.insert(0,str((pathlib.Path(__file__).resolve().parent.parent/'.testdeps')))
from pyftpdlib.authorizers import DummyAuthorizer
from pyftpdlib.handlers import FTPHandler
from pyftpdlib.servers import FTPServer
from impacket import smbserver,ntlm
# Impacket fixture-only correction: final SMB2 packet has no compound padding.
# Without this correction its signed response conflicts with strict clients.
import inspect,textwrap
method=textwrap.dedent(inspect.getsource(smbserver.SMBSERVER.processRequest))
import re
method=re.sub(r"padLen = -len\(packet\) % 8[^\n]*", "padLen = -len(packet) % 8 if idx + 1 < totalPackets else 0",method)
method=re.sub(r"self\.__([A-Za-z][A-Za-z0-9_]*)(?!_)",r"self._SMBSERVER__\1",method)
exec(method,smbserver.__dict__)
smbserver.SMBSERVER.processRequest=smbserver.processRequest
import tempfile
root=pathlib.Path(tempfile.mkdtemp(prefix='gl-network-test-'));(root/'hello.txt').write_text('hello network',encoding='utf-8')
a=DummyAuthorizer();a.add_user('leon','test-pass',str(root),perm='elradfmwMT');FTPHandler.authorizer=a;FTPHandler.log_prefix='test';FTPHandler.banner='GL test server';ftp=FTPServer(('127.0.0.1',2121),FTPHandler)
threading.Thread(target=lambda:ftp.serve_forever(timeout=.1,blocking=True,handle_exit=False),daemon=True).start()
smb=smbserver.SimpleSMBServer(listenAddress='127.0.0.1',listenPort=1445);smb.addShare('TEST',str(root),'Fixture');smb.setSMB2Support(True);smb.setLogFile(str(root/'smb-fixture.log'));smb.addCredential('leon',0,ntlm.compute_lmhash('test-pass'),ntlm.compute_nthash('test-pass'));threading.Thread(target=smb.start,daemon=True).start()
class Dav(http.server.BaseHTTPRequestHandler):
 def log_message(self,*a):pass
 def auth(self):
  if self.headers.get('Authorization')!='Basic '+base64.b64encode(b'leon:test-pass').decode():self.send_response(401);self.end_headers();return False
  return True
 def pathfile(self):
  p=(root/urllib.parse.unquote(urllib.parse.urlsplit(self.path).path).lstrip('/')).resolve()
  if not p.is_relative_to(root):raise ValueError()
  return p
 def do_PROPFIND(self):
  if not self.auth():return
  p=self.pathfile();parts=[p]+list(p.iterdir()) if p.is_dir() else [p]
  from xml.sax.saxutils import escape
  xml='<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">'
  for f in parts:
   path='/'+str(f.relative_to(root)) if f!=root else '/'
   xml+='<d:response><d:href>'+urllib.parse.quote(path)+('/' if f.is_dir() and path!='/' else '')+'</d:href><d:propstat><d:prop><d:resourcetype>'+('<d:collection/>' if f.is_dir() else '')+'</d:resourcetype><d:getcontentlength>'+str(f.stat().st_size)+'</d:getcontentlength></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>'
  xml+='</d:multistatus>';b=xml.encode();self.send_response(207);self.send_header('Content-Length',str(len(b)));self.end_headers();self.wfile.write(b)
 def do_GET(self):
  if not self.auth():return
  b=self.pathfile().read_bytes();self.send_response(200);self.send_header('Content-Length',str(len(b)));self.end_headers();self.wfile.write(b)
 def do_PUT(self):
  if not self.auth():return
  p=self.pathfile()
  if p.exists() and self.headers.get('If-None-Match')=='*':self.send_response(412);self.end_headers();return
  p.write_bytes(self.rfile.read(int(self.headers['Content-Length'])));self.send_response(201);self.end_headers()
 def do_MKCOL(self):
  if not self.auth():return
  self.pathfile().mkdir();self.send_response(201);self.end_headers()
http=http.server.ThreadingHTTPServer(('127.0.0.1',18080),Dav);threading.Thread(target=http.serve_forever,daemon=True).start();print('READY FTP2121 SMB1445 DAV18080',flush=True)
try:
 for line in sys.stdin:
  if line.strip()=='stop':break
finally:ftp.close_all();http.shutdown();os._exit(0)
