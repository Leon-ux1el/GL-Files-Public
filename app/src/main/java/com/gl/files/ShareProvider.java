package com.gl.files;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;

public class ShareProvider extends ContentProvider {
    static final String APK_MIME = "application/vnd.android.package-archive";

    static boolean isApk(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk");
    }

    static Uri uriFor(Context context, File file) {
        return new Uri.Builder().scheme("content").authority(context.getPackageName() + ".share")
                .path(file.getAbsolutePath()).build();
    }

    public boolean onCreate(){return true;}
    private File resolve(Uri uri)throws FileNotFoundException {
        try {
            File f=new File(uri.getPath()).getCanonicalFile();
            if(FileOps.inside(f,getContext().getCacheDir())&&f.isFile())return f;
            for(File root:MainActivity.storageRoots(getContext()))
                if(FileOps.inside(f,root)&&f.isFile())return f;
        }catch(Exception ignored){}
        throw new FileNotFoundException("Недоступный файл");
    }
    public static String mime(File f){String n=ArchiveFormat.cleanName(f.getName());if(isApk(n))return APK_MIME;String lower=n.toLowerCase(java.util.Locale.ROOT);if(lower.endsWith(".zip"))return "application/zip";if(lower.endsWith(".7z"))return "application/x-7z-compressed";if(lower.endsWith(".rar"))return "application/vnd.rar";if(lower.endsWith(".tar"))return "application/x-tar";if(lower.endsWith(".gz")||lower.endsWith(".tgz"))return "application/gzip";if(lower.endsWith(".bz2"))return "application/x-bzip2";if(lower.endsWith(".xz"))return "application/x-xz";int i=n.lastIndexOf('.');String m=i<0?null:MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.substring(i+1).toLowerCase(java.util.Locale.ROOT));return m==null?"application/octet-stream":m;}
    public String getType(Uri uri){try{return mime(resolve(uri));}catch(Exception e){return "application/octet-stream";}}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException {
        if(!"r".equals(mode))throw new FileNotFoundException("Только чтение");
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        try {File f=resolve(uri);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
            MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++)row[i]=cols[i].equals(OpenableColumns.DISPLAY_NAME)?f.getName():cols[i].equals(OpenableColumns.SIZE)?f.length():null;c.addRow(row);return c;
        }catch(Exception e){return null;}
    }
    public Uri insert(Uri uri,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri uri,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
}
