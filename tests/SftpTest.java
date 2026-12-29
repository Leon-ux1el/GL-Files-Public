package com.gl.files;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class SftpTest {
 public static void main(String[] args) throws Exception {
  RemoteClient.Profile profile = new RemoteClient.Profile();
  profile.type = "SFTP";
  profile.host = "127.0.0.1";
  profile.port = Integer.parseInt(args[0]);
  profile.hostKey = args[1];
  profile.user = "gltest";
  profile.pass = "test-password";

  File sample = File.createTempFile("gl-sftp", ".txt");
  try {
   byte[] data = "SFTP upload with exclusive create".getBytes(StandardCharsets.UTF_8);
   Files.write(sample.toPath(), data);
   try (RemoteClient client = new RemoteClient(profile)) {
    if (client.list("/").stream().noneMatch(item -> item.name.equals("hello.txt")))
     throw new AssertionError("Listing failed");
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    client.download("/hello.txt", output);
    if (!output.toString("UTF-8").equals("sftp fixture")) throw new AssertionError("Download failed");
    client.mkdir("/test-dir");
    long[] uploaded = {0};
    client.upload("/test-dir/upload.txt", sample, bytes -> uploaded[0] += bytes);
    if (uploaded[0] != data.length) throw new AssertionError("SFTP upload byte count");
    output.reset();
    client.download("/test-dir/upload.txt", output);
    if (!java.util.Arrays.equals(data, output.toByteArray())) throw new AssertionError("Upload failed");
    try {
     client.upload("/test-dir/upload.txt", sample);
     throw new AssertionError("Existing file was overwritten");
    } catch (IOException expected) {}
   }

   profile.hostKey = "SHA256:" + "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
   try (RemoteClient ignored = new RemoteClient(profile)) {
    throw new AssertionError("Untrusted host key accepted");
   } catch (IOException expected) {}
  } finally {
   sample.delete();
  }
  System.out.println("PASS SFTP: listing, download, mkdir, upload, no overwrite, host-key pin");
 }
}
