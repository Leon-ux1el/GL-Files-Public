package com.gl.files;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.LongConsumer;
import java.util.zip.*;

/** Local operations check for conflicts and clean up incomplete copies. */
public final class FileOps {
    public interface Tick { void update(String name); }
    interface TransferProgress {
        void current(File file);
        default void written(long bytes) {}
        default void removing(File source) {}
    }
    private FileOps() {}
    public static void validName(String name) throws IOException {
        if (name == null || name.trim().isEmpty() || name.equals(".") || name.equals("..") || name.indexOf('/')>=0 || name.indexOf('\\')>=0 || name.indexOf('\0')>=0)
            throw new IOException("Недопустимое имя");
    }
    public static boolean inside(File file, File root) throws IOException {
        return file.getCanonicalFile().toPath().startsWith(root.getCanonicalFile().toPath());
    }
    static void plain(File f) throws IOException {
        if (Files.isSymbolicLink(f.toPath())) throw new IOException("Символическая ссылка пропущена: " + f.getName());
    }
    public static void copy(File source, File destination, Tick tick) throws IOException {
        copyWithProgress(source, destination, file -> tick.update(file.getName()));
    }

    static void copyWithProgress(File source, File destination, TransferProgress progress) throws IOException {
        checkTransfer(source, destination, "Нельзя копировать папку внутрь неё самой");
        if (source.isDirectory()) {
            copyDirectory(source, destination, progress);
            return;
        }
        Path stage = Files.createTempFile(destination.getAbsoluteFile().getParentFile().toPath(), ".gl-part-", "");
        try {
            progress.current(source);
            try (InputStream in = new FileInputStream(source); OutputStream out = Files.newOutputStream(stage)) {
                transfer(in, out, Long.MAX_VALUE, progress::written);
            }
            stage.toFile().setLastModified(source.lastModified());
            Files.move(stage, destination.toPath());
        } finally {
            Files.deleteIfExists(stage);
        }
    }

    private static void checkTransfer(File source, File destination, String selfError) throws IOException {
        plain(source);
        if (!source.exists()) throw new IOException("Источник отсутствует");
        if (Files.exists(destination.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Уже существует: " + destination.getName());
        }
        if (inside(destination, source)) throw new IOException(selfError);
        File parent = destination.getAbsoluteFile().getParentFile();
        if (parent == null || !parent.isDirectory()) {
            throw new IOException("Папка назначения недоступна: " + parent);
        }
    }

    private static void copyDirectory(File source, File destination, TransferProgress progress) throws IOException {
        // Some storage providers reject temporary dot directories or directory renames.
        // Create the actual destination exclusively, and roll back only entries we created.
        List<Path> created = new ArrayList<>();
        try {
            copyTree(source, destination.toPath(), progress, created);
        } catch (IOException | RuntimeException failure) {
            boolean cleanupFailed = false;
            for (int i = created.size() - 1; i >= 0; i--) {
                try {
                    Files.deleteIfExists(created.get(i));
                } catch (IOException | SecurityException cleanup) {
                    if (!cleanupFailed) failure.addSuppressed(cleanup);
                    cleanupFailed = true;
                }
            }
            if (cleanupFailed) {
                throw new IOException("Не удалось убрать неполную копию: " + destination + "\n" + failure.getMessage(), failure);
            }
            throw failure;
        }
    }

    private static void copyTree(File source, Path target, TransferProgress progress, List<Path> created) throws IOException {
        plain(source);
        progress.current(source);
        if (source.isDirectory()) {
            try {
                Files.createDirectory(target);
            } catch (IOException e) {
                throw new IOException("Не удалось создать папку: " + e.getMessage(), e);
            }
            created.add(target);
            File[] children = source.listFiles();
            if (children == null) throw new IOException("Нет доступа: " + source.getPath());
            for (File child : children) copyTree(child, target.resolve(child.getName()), progress, created);
        } else {
            if (!source.isFile()) throw new IOException("Не удалось прочитать файл: " + source.getPath());
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                created.add(target);
                transfer(in, out, Long.MAX_VALUE, progress::written);
            }
        }
        target.toFile().setLastModified(source.lastModified());
    }

    public static void move(File source, File destination, Tick tick) throws IOException {
        move(source, destination, file -> tick.update(file.getName()), true);
    }

    static void moveWithProgress(File source, File destination, TransferProgress progress) throws IOException {
        move(source, destination, progress, false);
    }

    private static void move(File source, File destination, TransferProgress progress, boolean allowImplicitCopy)
            throws IOException {
        checkTransfer(source, destination, "Нельзя переместить папку внутрь неё самой");
        IOException renameFailure = null;
        if (allowImplicitCopy || sameStore(source, destination)) {
            try {
                Files.move(source.toPath(), destination.toPath());
                return;
            } catch (IOException failure) {
                renameFailure = failure;
            }
        }
        try {
            copyWithProgress(source, destination, progress);
        } catch (IOException copyFailure) {
            if (renameFailure != null) copyFailure.addSuppressed(renameFailure);
            throw copyFailure;
        }

        // The completed copy remains available even if the source cannot be fully removed.
        progress.removing(source);
        try {
            deleteTree(source);
        } catch (IOException | SecurityException e) {
            throw new IOException("Копия сохранена, исходник не удалось удалить полностью: " + source, e);
        }
    }

    private static boolean sameStore(File source, File destination) {
        Path parent = destination.getAbsoluteFile().getParentFile().toPath();
        try {
            // A cross-device Files.move may copy a regular file internally without reporting bytes.
            return Files.getFileStore(source.toPath()).equals(Files.getFileStore(parent));
        } catch (IOException | UnsupportedOperationException | SecurityException ignored) {
            return false;
        }
    }
    public static void deleteTree(File f) throws IOException {
        if(!Files.isSymbolicLink(f.toPath()) && f.isDirectory()) {
            File[] children=f.listFiles(); if(children==null) throw new IOException("Нет доступа: "+f.getName());
            for(File c:children) deleteTree(c);
        }
        Files.delete(f.toPath());
    }
    public static long transfer(InputStream in,OutputStream out,long limit) throws IOException {
        return transfer(in, out, limit, null);
    }
    private static long transfer(InputStream in, OutputStream out, long limit, LongConsumer written)
            throws IOException {
        byte[] b=new byte[65536];long n=0;int k;
        while ((k = in.read(b)) != -1) {
            n += k;
            if (n > limit) throw new IOException("Превышен лимит распаковки (2 ГБ)");
            out.write(b, 0, k);
            if (written != null) written.accept(k);
        }
        return n;
    }
    public static void zip(List<File> sources,File dest,Tick tick) throws IOException {
        if(dest.exists())throw new IOException("Архив с таким именем уже есть");
        for(File f:sources)if(inside(dest,f))throw new IOException("Сохраните архив вне выбранной папки");
        File tmp=new File(dest.getParentFile(),".gl-part-"+UUID.randomUUID());
        try {
            try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))) {
                for(File f:sources)zipTree(f,f.getName(),out,tick);
            }
            Files.move(tmp.toPath(),dest.toPath());
        } finally {if(tmp.exists())Files.delete(tmp.toPath());}
    }
    private static void zipTree(File f,String path,ZipOutputStream out,Tick tick)throws IOException {
        plain(f);tick.update(f.getName());
        ZipEntry e=new ZipEntry(path+(f.isDirectory()?"/":""));e.setTime(f.lastModified());out.putNextEntry(e);
        if(f.isFile())try(InputStream in=new FileInputStream(f)){transfer(in,out,Long.MAX_VALUE);}
        out.closeEntry();
        if(f.isDirectory()) {
            File[] items=f.listFiles();if(items==null)throw new IOException("Нет доступа: "+f.getName());
            for(File c:items)zipTree(c,path+"/"+c.getName(),out,tick);
        }
    }
    public static void unzip(File archive,File dest,Tick tick)throws IOException {
        if(dest.exists())throw new IOException("Папка назначения уже существует");
        File tmp=new File(dest.getParentFile(),".gl-part-"+UUID.randomUUID());
        if(!tmp.mkdir())throw new IOException("Нет доступа к папке назначения");
        try {
            long total=0;int count=0;
            try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
                ZipEntry e;
                while((e=in.getNextEntry())!=null) {
                    if(++count>100000)throw new IOException("В архиве слишком много файлов");
                    String name=e.getName();
                    if(name.startsWith("/")||name.contains("\\"))throw new IOException("Небезопасный путь в архиве");
                    File f=new File(tmp,name);
                    if(!inside(f,tmp)||f.getCanonicalFile().equals(tmp.getCanonicalFile()))throw new IOException("Небезопасный путь в архиве");
                    tick.update(name);
                    if(e.isDirectory()) {if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Не удалось создать папку");}
                    else {
                        File parent=f.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Не удалось создать папку");
                        if(!f.createNewFile())throw new IOException("Повторяющееся имя в ZIP");
                        try(OutputStream out=new FileOutputStream(f)){total+=transfer(in,out,2147483648L-total);}
                    }
                    in.closeEntry();
                }
            }
            if(count==0) { // An empty valid ZIP has an end-of-central-directory signature.
                try(ZipFile check=new ZipFile(archive)) { }
            }
            Files.move(tmp.toPath(),dest.toPath());
        } finally {if(tmp.exists())deleteTree(tmp);}
    }
}
