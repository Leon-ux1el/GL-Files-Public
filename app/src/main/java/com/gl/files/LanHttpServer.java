package com.gl.files;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Read-only capability URL with optional browser authentication, bound to one LAN address. */
public final class LanHttpServer implements AutoCloseable {
 public static final String USER = "glfiles";
 private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
 private final File root;
 private final String token;
 private final byte[] credentials;
 private final boolean showHidden;
 interface FileSend {
  void written(long bytes);
  void finished();
 }
 interface FileObserver { FileSend start(File file, long length); }

 private final ServerSocket listener;
 private final FileObserver observer;
 private volatile boolean closed;
 private final ThreadPoolExecutor pool =
         new ThreadPoolExecutor(2, 4, 20, TimeUnit.SECONDS, new ArrayBlockingQueue<>(24));

 public LanHttpServer(File folder, String host, int port, String secret) throws IOException {
  this(folder, host, port, secret, "", false);
 }

 public LanHttpServer(File folder, String host, int port, String secret, String password,
                      boolean showHidden) throws IOException {
  this(folder, host, port, secret, password, showHidden, null);
 }

 LanHttpServer(File folder, String host, int port, String secret, String password,
               boolean showHidden, FileObserver observer) throws IOException {
  this.observer = observer;
  root = folder.getCanonicalFile();
  if (!root.isDirectory()) throw new IOException("Папка недоступна");
  token = secret;
  credentials = password.isEmpty() ? null : (USER + ":" + password).getBytes(StandardCharsets.UTF_8);
  this.showHidden = showHidden;
  listener = new ServerSocket();
  try {
   listener.bind(new InetSocketAddress(InetAddress.getByName(host), port));
  } catch (IOException e) {
   listener.close();
   throw e;
  }
 }

 public int port() { return listener.getLocalPort(); }

 public void run() {
  while (!closed) {
   try {
    Socket socket = listener.accept();
    clients.add(socket);
    try {
     pool.execute(() -> handle(socket));
    } catch (RejectedExecutionException e) {
     clients.remove(socket);
     socket.close();
    }
   } catch (IOException e) {
    if (!closed) close();
   }
  }
 }

 private boolean allowedName(String name) {
  if (name.equals(".") || name.equals("..") || name.equals(".GLFilesTrash")
          || name.startsWith(".gl-part-")) return false;
  return showHidden || !name.startsWith(".");
 }

 private boolean authorized(String header) {
  if (credentials == null) return true;
  if (!header.regionMatches(true, 0, "Basic ", 0, 6)) return false;
  try {
   byte[] supplied = Base64.getDecoder().decode(header.substring(6).trim());
   return MessageDigest.isEqual(credentials, supplied);
  } catch (IllegalArgumentException e) {
   return false;
  }
 }

 private void handle(Socket socket) {
  try (Socket s = socket) {
   s.setSoTimeout(8000);
   BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
   String first = line(in);
   if (first == null) return;
   String[] request = first.split(" ");
   if (request.length != 3) { send(s, 400, "Bad request"); return; }
   int total = first.length();
   String header, authorization = "";
   while ((header = line(in)) != null && !header.isEmpty()) {
    total += header.length();
    if (total > 16384) { send(s, 431, "Headers too large"); return; }
    if (header.regionMatches(true, 0, "Authorization:", 0, 14)) {
     authorization = header.substring(14).trim();
    }
   }

   boolean get = request[0].equals("GET");
   if (!get && !request[0].equals("HEAD")) { send(s, 405, "Read only"); return; }
   String target = request[1].split("\\?", 2)[0];
   if (!target.startsWith("/")) { send(s, 400, "Bad target"); return; }
   int slash = target.indexOf('/', 1);
   String supplied = slash < 0 ? target.substring(1) : target.substring(1, slash);
   if (!MessageDigest.isEqual(token.getBytes(StandardCharsets.US_ASCII), supplied.getBytes(StandardCharsets.US_ASCII))) {
    send(s, 403, "Access denied");
    return;
   }
   if (!authorized(authorization)) {
    headers(s, 401, "text/plain", 0, "WWW-Authenticate: Basic realm=\"GL Files\", charset=\"UTF-8\"\r\n");
    return;
   }

   String tail = slash < 0 ? "" : URLDecoder.decode(target.substring(slash + 1), "UTF-8");
   if (tail.indexOf('\0') >= 0 || tail.indexOf('\\') >= 0 || tail.startsWith("/")) {
    send(s, 403, "Access denied");
    return;
   }
   for (String part : tail.split("/")) {
    if (!allowedName(part)) { send(s, 403, "Access denied"); return; }
   }
   File requested = new File(root, tail);
   File file = requested.getCanonicalFile();
   if (!FileOps.inside(file, root) || !file.equals(requested)) {
    send(s, 403, "Access denied");
    return;
   }
   if (!file.exists()) { send(s, 404, "Not found"); return; }

   if (file.isDirectory()) {
    byte[] page = listing(file, tail).getBytes(StandardCharsets.UTF_8);
    headers(s, 200, "text/html; charset=utf-8", page.length, "");
    if (get) s.getOutputStream().write(page);
   } else {
    long length = file.length();
    headers(s, 200, "application/octet-stream", length,
            "Content-Disposition: attachment; filename*=UTF-8''" + encode(file.getName()) + "\r\n");
    if (get) {
     FileSend send = observer == null ? null : observer.start(file, length);
     try (InputStream data = new FileInputStream(file)) {
      FileOps.transfer(data, TransferIO.countWrites(s.getOutputStream(), send == null ? null : send::written),
              Long.MAX_VALUE);
     } finally {
      if (send != null) send.finished();
     }
    }
   }
  } catch (Exception ignored) {
  } finally {
   clients.remove(socket);
  }
 }

 private String listing(File folder, String tail) throws IOException {
  StringBuilder base = new StringBuilder("/").append(token).append("/");
  for (String part : tail.split("/")) if (!part.isEmpty()) base.append(encode(part)).append("/");
  StringBuilder html = new StringBuilder("<!doctype html><meta charset=utf-8>"
          + "<meta name=viewport content='width=device-width'><title>GL Files</title>"
          + "<style>body{font:17px system-ui;background:#0b1016;color:#d3e6ff;max-width:900px;margin:40px auto;padding:20px}"
          + "a{color:#63a6ff;text-decoration:none}li{padding:14px;border-bottom:1px solid #28415e}"
          + "small{color:#91a2b4}</style><h1>GL Files</h1><p>")
          .append(escape(folder.getName())).append("</p><small>Read only</small><ul>");
  if (!folder.equals(root)) {
   int parentEnd = base.lastIndexOf("/", base.length() - 2) + 1;
   html.append("<li><a href=\"").append(base, 0, parentEnd).append("\">↑ ..</a></li>");
  }
  File[] children = folder.listFiles();
  if (children == null) throw new IOException("Folder access denied");
  Arrays.sort(children, Comparator.comparing(File::isDirectory).reversed()
          .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
  for (File child : children) {
   if (!allowedName(child.getName()) || !child.equals(child.getCanonicalFile())) continue;
   boolean directory = child.isDirectory();
   html.append("<li><a href=\"").append(base).append(encode(child.getName()))
           .append(directory ? "/" : "").append("\">").append(directory ? "▣ " : "↓ ")
           .append(escape(child.getName())).append("</a></li>");
  }
  return html.append("</ul>").toString();
 }

 static String escape(String s) {
  return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
          .replace("\"", "&quot;").replace("'", "&#39;");
 }

 static String encode(String s) throws UnsupportedEncodingException {
  return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
 }

 private static String line(BufferedReader in) throws IOException {
  StringBuilder result = new StringBuilder();
  int c;
  while ((c = in.read()) != -1 && c != '\n') {
   if (c != '\r') result.append((char) c);
   if (result.length() > 8192) throw new IOException("Line too long");
  }
  return c == -1 && result.length() == 0 ? null : result.toString();
 }

 private void headers(Socket s, int code, String type, long length, String extra) throws IOException {
  String header = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : code == 401 ? "Unauthorized" : "Error")
          + "\r\nContent-Type: " + type + "\r\nContent-Length: " + length
          + "\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff"
          + "\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'\r\n"
          + extra + "\r\n";
  s.getOutputStream().write(header.getBytes(StandardCharsets.US_ASCII));
 }

 private void send(Socket s, int code, String message) throws IOException {
  byte[] data = message.getBytes(StandardCharsets.UTF_8);
  headers(s, code, "text/plain", data.length, "");
  s.getOutputStream().write(data);
 }

 @Override public void close() {
  closed = true;
  try { listener.close(); } catch (IOException ignored) {}
  for (Socket s : clients) try { s.close(); } catch (IOException ignored) {}
  clients.clear();
  pool.shutdownNow();
 }
}
