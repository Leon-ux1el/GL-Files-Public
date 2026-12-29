package com.gl.files;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class NetworkAccessTest {
 public static void main(String[] args) throws Exception {
  File root = Files.createTempDirectory("gl-share-analysis").toFile();
  try {
   File media = new File(root, "Media");
   media.mkdir();
   Files.write(new File(media, "large.mp4").toPath(), new byte[4096]);
   Files.write(new File(root, ".hidden").toPath(), new byte[20]);
   Files.write(new File(root, ".gl-part-draft").toPath(), new byte[10]);
   StorageAnalysis.Result result = StorageAnalysis.scan(root, () -> false, count -> {});
   require(result.files == 3 && result.bytes == 4126, "Analysis file sizes");
   require(result.folders.get(0).bytes == 4096 && result.largest.get(0).file.getName().equals("large.mp4"),
           "Analysis folder and largest file");
   require(result.kinds.get(StorageAnalysis.Kind.VIDEO) == 4096L, "Analysis file types");
   require(StorageAnalysis.scan(root, () -> true, count -> {}).files == 0, "Analysis cancellation");
   AtomicLong sent = new AtomicLong();
   CountDownLatch finished = new CountDownLatch(1);
   LanHttpServer.FileObserver observer = (file, length) -> {
    if (!file.getName().equals("large.mp4")) return null;
    require(length == 4096, "LAN observer receives exact file size");
    return new LanHttpServer.FileSend() {
     @Override public void written(long bytes) { sent.addAndGet(bytes); }
     @Override public void finished() { finished.countDown(); }
    };
   };
   try (LanHttpServer server = new LanHttpServer(root, "127.0.0.1", 0, "private-token", "123456", true, observer)) {
    Thread thread = new Thread(server::run);
    thread.setDaemon(true);
    thread.start();
    String url = "http://127.0.0.1:" + server.port() + "/private-token/";
    HttpURLConnection unauth = request(url, null);
    require(unauth.getResponseCode() == 401 && unauth.getHeaderField("WWW-Authenticate") != null,
            "Browser gets password challenge");
    require(request(url, "wrong0").getResponseCode() == 401, "Wrong password rejected");
    require(request(url.replace("private-token", "wrong-token"), "123456").getResponseCode() == 403,
            "Password does not replace private URL");
    try (InputStream in = request(url, "123456").getInputStream()) {
     String html = new String(TextCodec.read(in, 65536), StandardCharsets.UTF_8);
     require(html.contains(".hidden") && !html.contains(".gl-part-draft"), "Hidden display setting");
    }
    require(request(url + ".hidden", "123456").getResponseCode() == 200, "Hidden download when enabled");
    require(request(url + ".gl-part-draft", "123456").getResponseCode() == 403, "Partial files stay private");
    try (InputStream in = request(url + "Media/large.mp4", "123456").getInputStream()) {
     require(TextCodec.read(in, 8192).length == 4096, "Nested download");
    }
    require(finished.await(2, TimeUnit.SECONDS) && sent.get() == 4096, "LAN progress tracks bytes and completion");
   }
  } finally {
   FileOps.deleteTree(root);
  }
  System.out.println("PASS network access and analysis: 13 checks");
 }

 private static HttpURLConnection request(String url, String password) throws IOException {
  HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
  connection.setConnectTimeout(2000);
  connection.setReadTimeout(2000);
  if (password != null) connection.setRequestProperty("Authorization", "Basic " + Base64.getEncoder()
          .encodeToString(("glfiles:" + password).getBytes(StandardCharsets.UTF_8)));
  return connection;
 }

 private static void require(boolean value, String message) {
  if (!value) throw new AssertionError(message);
 }
}
