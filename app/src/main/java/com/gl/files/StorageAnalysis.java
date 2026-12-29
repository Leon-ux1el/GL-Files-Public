package com.gl.files;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

/** Measures readable files without following symlinks. Largest-file memory use is bounded. */
final class StorageAnalysis {
 enum Kind {
  IMAGE("Фото", "jpg jpeg png webp gif bmp heic heif avif svg tif tiff dng"),
  VIDEO("Видео", "mp4 mkv avi mov m4v webm 3gp mpg mpeg ts wmv"),
  AUDIO("Аудио", "mp3 flac wav ogg opus m4a aac amr wma"),
  DOCUMENT("Документы", "pdf txt md doc docx xls xlsx csv ppt pptx rtf odt epub json xml html log"),
  ARCHIVE("Архивы", "zip 7z rar tar gz bz2 xz tgz"),
  APK("APK-файлы", "apk apkm xapk apks"),
  OTHER("Прочее", "");

  final String label;
  final Set<String> extensions;
  Kind(String label, String extensions) {
   this.label = label;
   this.extensions = new HashSet<>(Arrays.asList(extensions.split(" ")));
  }

  static Kind of(String name) {
   int dot = name.lastIndexOf('.');
   if (dot < 0) return OTHER;
   String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
   for (Kind kind : values()) if (kind.extensions.contains(extension)) return kind;
   return OTHER;
  }
 }

 static final class Item {
  final File file;
  final long bytes;
  Item(File file, long bytes) { this.file = file; this.bytes = bytes; }
 }

 static final class Result {
  final EnumMap<Kind, Long> kinds = new EnumMap<>(Kind.class);
  final List<Item> folders = new ArrayList<>();
  final List<Item> largest = new ArrayList<>();
  long bytes, files, skipped;
 }

 static Result scan(File directory, BooleanSupplier cancelled, LongConsumer progress) throws IOException {
  Path root = directory.getCanonicalFile().toPath();
  if (!Files.isDirectory(root)) throw new IOException("Недоступная папка");
  Result result = new Result();
  Map<Path, Long> folderSizes = new HashMap<>();
  Comparator<Item> bySize = Comparator.comparingLong(item -> item.bytes);
  PriorityQueue<Item> largest = new PriorityQueue<>(21, bySize);
  Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
   @Override public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attrs) {
    if (cancelled.getAsBoolean()) return FileVisitResult.TERMINATE;
    if (root.equals(path.getParent())) folderSizes.put(path, 0L);
    return FileVisitResult.CONTINUE;
   }

   @Override public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) {
    if (cancelled.getAsBoolean()) return FileVisitResult.TERMINATE;
    if (!attrs.isRegularFile() || !Files.isReadable(path)) {
     result.skipped++;
     return FileVisitResult.CONTINUE;
    }
    long size = attrs.size();
    result.bytes += size;
    result.files++;
    result.kinds.merge(Kind.of(path.getFileName().toString()), size, Long::sum);
    Path relative = root.relativize(path);
    if (relative.getNameCount() > 1) folderSizes.merge(root.resolve(relative.getName(0)), size, Long::sum);
    if (largest.size() < 20 || size > largest.peek().bytes) {
     largest.add(new Item(path.toFile(), size));
     if (largest.size() > 20) largest.poll();
    }
    if (result.files % 2048 == 0) progress.accept(result.files);
    return FileVisitResult.CONTINUE;
   }

   @Override public FileVisitResult visitFileFailed(Path path, IOException error) {
    result.skipped++;
    return cancelled.getAsBoolean() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
   }

   @Override public FileVisitResult postVisitDirectory(Path path, IOException error) {
    if (error != null) result.skipped++;
    return cancelled.getAsBoolean() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
   }
  });
  for (Map.Entry<Path, Long> folder : folderSizes.entrySet()) {
   result.folders.add(new Item(folder.getKey().toFile(), folder.getValue()));
  }
  result.folders.sort(bySize.reversed().thenComparing(item -> item.file.getName(), String.CASE_INSENSITIVE_ORDER));
  result.largest.addAll(largest);
  result.largest.sort(bySize.reversed());
  return result;
 }
}
