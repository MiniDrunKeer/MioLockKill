package mio.lock.kill;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;


public class MyFileProvider extends ContentProvider {

    private static final String TAG = "MyFileProvider";

    /** authority 固定后缀 */
    public static final String AUTHORITY_SUFFIX = ".fileprovider";

    /** authority -> 根目录映射，可支持多个根 */
    private final Map<String, File> mRoots = new HashMap<>();

    @Override
    public boolean onCreate() {
        Context ctx = getContext();
        if (ctx == null) return false;

        // 默认根目录：context.getFilesDir()
        File filesDir = ctx.getFilesDir();
        if (filesDir != null) {
            mRoots.put("files", filesDir);
        }

        // 缓存目录根
        File cacheDir = ctx.getCacheDir();
        if (cacheDir != null) {
            mRoots.put("cache", cacheDir);
        }

        // 外部缓存目录根
        File extCache = ctx.getExternalCacheDir();
        if (extCache != null) {
            mRoots.put("external_cache", extCache);
        }

        // ★ 外部文件目录根（用于存放下载的 APK）
        File extFiles = ctx.getExternalFilesDir(null);
        if (extFiles != null) {
            mRoots.put("external_files", extFiles);
        }

        // ★ 公共存储根：NCM 解密产物、导出的文件都在 /storage/emulated/0 下，
        //   不注册这个根的话 getUriForFile 会抛异常，导致「分享/打包」按钮点了没反应。
        File publicRoot = new File("/storage/emulated/0");
        if (publicRoot.exists()) {
            mRoots.put("public", publicRoot);
        }

        return true;
    }

    /**
     * 根据 Uri 找到真实文件
     */
    private File getFileForUri(Uri uri) {
        String path = uri.getPath();
        if (path == null) return null;

        // path 形如 /cache/modified/xxx.apk
        if (path.startsWith("/")) path = path.substring(1);

        int slash = path.indexOf('/');
        if (slash < 0) return null;

        String rootName = path.substring(0, slash);
        String relPath = path.substring(slash + 1);

        File root = mRoots.get(rootName);
        if (root == null) return null;

        File file = new File(root, relPath);

        // 防目录穿越
        try {
            String canonicalRoot = root.getCanonicalPath();
            String canonicalFile = file.getCanonicalPath();
            if (!canonicalFile.startsWith(canonicalRoot)) {
                return null;
            }
        } catch (IOException e) {
            return null;
        }

        return file;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = getFileForUri(uri);
        if (file == null || !file.exists()) {
            throw new FileNotFoundException("File not found: " + uri);
        }
        int flags = ParcelFileDescriptor.MODE_READ_ONLY;
        if (mode != null && mode.contains("w")) {
            flags = ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE;
        }
        return ParcelFileDescriptor.open(file, flags);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File file = getFileForUri(uri);
        if (file == null || !file.exists()) return null;

        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};

        MatrixCursor cursor = new MatrixCursor(cols, 1);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String col : cols) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) {
                row.add(file.getName());
            } else if (OpenableColumns.SIZE.equals(col)) {
                row.add(file.length());
            }
        }
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        File file = getFileForUri(uri);
        if (file == null) return null;
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot < 0) return "application/octet-stream";
        String ext = name.substring(dot + 1).toLowerCase();
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime != null ? mime : "application/octet-stream";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Not supported");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Not supported");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Not supported");
    }

    //把 File 转成 content:// Uri
    public static Uri getUriForFile(Context context, File file) {
        String authority = context.getPackageName() + AUTHORITY_SUFFIX;
        return getUriForFile(context, authority, file);
    }

    public static Uri getUriForFile(Context context, String authority, File file) {
        try {
            File filesDir = context.getFilesDir();
            File cacheDir = context.getCacheDir();
            File extCache = context.getExternalCacheDir();
            File extFiles = context.getExternalFilesDir(null);

            String rootName = null;
            String relPath = null;

            if (filesDir != null && file.getCanonicalPath().startsWith(filesDir.getCanonicalPath())) {
                rootName = "files";
                relPath = file.getCanonicalPath().substring(filesDir.getCanonicalPath().length());
            } else if (cacheDir != null && file.getCanonicalPath().startsWith(cacheDir.getCanonicalPath())) {
                rootName = "cache";
                relPath = file.getCanonicalPath().substring(cacheDir.getCanonicalPath().length());
            } else if (extCache != null && file.getCanonicalPath().startsWith(extCache.getCanonicalPath())) {
                rootName = "external_cache";
                relPath = file.getCanonicalPath().substring(extCache.getCanonicalPath().length());
            } else if (extFiles != null && file.getCanonicalPath().startsWith(extFiles.getCanonicalPath())) {
                rootName = "external_files";
                relPath = file.getCanonicalPath().substring(extFiles.getCanonicalPath().length());
            } else {
                // ★ 公共存储：放在最后判断，避免误匹配
                File publicRoot = new File("/storage/emulated/0");
                if (publicRoot.exists()
                        && file.getCanonicalPath().startsWith(publicRoot.getCanonicalPath())) {
                    rootName = "public";
                    relPath = file.getCanonicalPath().substring(publicRoot.getCanonicalPath().length());
                }
            }

            if (rootName == null) {
                throw new IllegalArgumentException("File is not under any configured root: " + file);
            }

            if (relPath.startsWith("/")) relPath = relPath.substring(1);

            return new Uri.Builder()
                    .scheme("content")
                    .authority(authority)
                    .path(rootName + "/" + relPath)
                    .build();

        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to get Uri for file: " + file, e);
        }
    }
}