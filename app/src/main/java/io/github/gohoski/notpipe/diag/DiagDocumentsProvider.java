package io.github.gohoski.notpipe.diag;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsProvider;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.List;

import io.github.gohoski.notpipe.R;

/**
 * 把应用自己的数据目录注册成系统「打开文件」里的一个位置。
 *
 * <p>原生鸿蒙（卓易通）开不了 ADB，文件管理器也未必能进 {@code Android/data}，
 * 但系统文件选择器会列出所有声明了 DOCUMENTS_PROVIDER 的应用。注册之后，
 * 「打开文件 → 其他位置」里就会出现「notPipeWatch 数据目录」，
 * {@code files/last_crash.txt} 点开即可，不需要电脑、不需要 root。
 *
 * <p>只读、只暴露本应用自己的 {@code /data/data/<包名>/} 与
 * {@code Android/data/<包名>/}，不碰任何其它路径。
 */
public class DiagDocumentsProvider extends DocumentsProvider {

    /** 系统列表里显示的根。 */
    private static final String ROOT_INTERNAL = "internal";
    private static final String ROOT_EXTERNAL = "external";

    private static final int DOC_DIRECTORY = 1;
    private static final int DOC_FILE = 2;

    /** 空的投影给系统时，用它自己那一列；给了就按给的返回。 */
    private static final String[] DEFAULT_ROOT_PROJECTION = new String[]{
            DocumentsContract.Root.COLUMN_ROOT_ID,
            DocumentsContract.Root.COLUMN_DOCUMENT_ID,
            DocumentsContract.Root.COLUMN_TITLE,
            DocumentsContract.Root.COLUMN_SUMMARY,
            DocumentsContract.Root.COLUMN_FLAGS,
            DocumentsContract.Root.COLUMN_AVAILABLE_BYTES
    };

    private static final String[] DEFAULT_DOCUMENT_PROJECTION = new String[]{
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
    };

    @Override
    public boolean onCreate() {
        return true;
    }

    // ------------------------------------------------------------------ 根

    @Override
    public Cursor queryRoots(String[] projection) {
        String[] cols = projection == null ? DEFAULT_ROOT_PROJECTION : projection;
        MatrixCursor result = new MatrixCursor(cols);

        // 私有目录：/data/data/<包名>/ ，崩溃日志就在 files/ 下
        File privateRoot = privateRoot();
        if (privateRoot != null && privateRoot.isDirectory()) {
            addRoot(result, cols, ROOT_INTERNAL,
                    getString(R.string.docroot_private), privateRoot);
        }

        // 外部私有目录：Android/data/<包名>/ ，不需要任何权限
        File externalRoot = externalRoot();
        if (externalRoot != null && externalRoot.isDirectory()) {
            addRoot(result, cols, ROOT_EXTERNAL,
                    getString(R.string.docroot_external), externalRoot);
        }
        return result;
    }

    private void addRoot(MatrixCursor cursor, String[] cols, String rootId, String title, File dir) {
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String col : cols) {
            switch (col) {
                case DocumentsContract.Root.COLUMN_ROOT_ID:
                    row.add(rootId);
                    break;
                case DocumentsContract.Root.COLUMN_DOCUMENT_ID:
                    row.add(documentId(rootId, dir));
                    break;
                case DocumentsContract.Root.COLUMN_TITLE:
                    row.add(title);
                    break;
                case DocumentsContract.Root.COLUMN_SUMMARY:
                    row.add(dir.getAbsolutePath());
                    break;
                case DocumentsContract.Root.COLUMN_FLAGS:
                    // 本机存储，允许创建/删除由系统去问；这里只承诺可浏览
                    row.add(DocumentsContract.Root.FLAG_LOCAL_ONLY);
                    break;
                case DocumentsContract.Root.COLUMN_AVAILABLE_BYTES:
                    row.add(dir.getUsableSpace());
                    break;
                default:
                    row.add(null);
                    break;
            }
        }
    }

    // ------------------------------------------------------------------ 文档

    @Override
    public Cursor queryDocument(String documentId, String[] projection) throws FileNotFoundException {
        String[] cols = projection == null ? DEFAULT_DOCUMENT_PROJECTION : projection;
        MatrixCursor result = new MatrixCursor(cols);
        File file = resolve(documentId);
        includeFile(result, cols, documentId, file);
        return result;
    }

    @Override
    public Cursor queryChildDocuments(String parentDocumentId, String[] projection, String sortOrder)
            throws FileNotFoundException {
        String[] cols = projection == null ? DEFAULT_DOCUMENT_PROJECTION : projection;
        MatrixCursor result = new MatrixCursor(cols);

        File parent = resolve(parentDocumentId);
        if (!parent.isDirectory()) {
            throw new FileNotFoundException(parentDocumentId);
        }
        String rootId = rootOf(parentDocumentId);
        File[] children = parent.listFiles();
        if (children == null) return result;

        List<File> dirs = new ArrayList<File>();
        List<File> files = new ArrayList<File>();
        for (File child : children) {
            if (child.isDirectory()) dirs.add(child);
            else files.add(child);
        }
        // 目录在前，和系统文件选择器一致
        for (File child : dirs) {
            includeFile(result, cols, documentId(rootId, child), child);
        }
        for (File child : files) {
            includeFile(result, cols, documentId(rootId, child), child);
        }
        return result;
    }

    @Override
    public ParcelFileDescriptor openDocument(String documentId, String mode, CancellationSignal signal)
            throws FileNotFoundException {
        File file = resolve(documentId);
        if (file.isDirectory()) throw new FileNotFoundException("is a directory");
        // 只读：这个 provider 是给人看日志的，不允许外部改写应用数据
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getDocumentType(String documentId) throws FileNotFoundException {
        File file = resolve(documentId);
        if (file.isDirectory()) return DocumentsContract.Document.MIME_TYPE_DIR;
        String name = file.getName().toLowerCase();
        if (name.endsWith(".txt") || name.endsWith(".log")) return "text/plain";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    @Override
    public boolean isChildDocument(String parentDocumentId, String documentId) {
        try {
            File parent = resolve(parentDocumentId);
            File child = resolve(documentId);
            return child.getAbsolutePath().startsWith(parent.getAbsolutePath() + File.separator);
        } catch (FileNotFoundException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 内部

    private void includeFile(MatrixCursor cursor, String[] cols, String documentId, File file) {
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String col : cols) {
            switch (col) {
                case DocumentsContract.Document.COLUMN_DOCUMENT_ID:
                    row.add(documentId);
                    break;
                case DocumentsContract.Document.COLUMN_DISPLAY_NAME:
                    row.add(file.getName());
                    break;
                case DocumentsContract.Document.COLUMN_MIME_TYPE:
                    row.add(file.isDirectory()
                            ? DocumentsContract.Document.MIME_TYPE_DIR : mimeOf(file));
                    break;
                case DocumentsContract.Document.COLUMN_SIZE:
                    row.add(file.isDirectory() ? null : file.length());
                    break;
                case DocumentsContract.Document.COLUMN_LAST_MODIFIED:
                    row.add(file.lastModified());
                    break;
                case DocumentsContract.Document.COLUMN_FLAGS:
                    row.add(file.isDirectory() ? 0 : DocumentsContract.Document.FLAG_SUPPORTS_THUMBNAIL);
                    break;
                default:
                    row.add(null);
                    break;
            }
        }
    }

    private static String mimeOf(File file) {
        String name = file.getName().toLowerCase();
        if (name.endsWith(".txt") || name.endsWith(".log")) return "text/plain";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private File privateRoot() {
        if (getContext() == null) return null;
        return getContext().getFilesDir() == null ? null : getContext().getFilesDir().getParentFile();
    }

    private File externalRoot() {
        if (getContext() == null) return null;
        File ext = getContext().getExternalFilesDir(null);
        return ext == null ? null : ext.getParentFile();
    }

    /**
     * documentId 的格式是 {@code 根:相对路径}，根只会是上面两个常量之一，
     * 因此永远解析不到应用目录之外。
     */
    private String documentId(String rootId, File file) {
        File base = ROOT_EXTERNAL.equals(rootId) ? externalRoot() : privateRoot();
        if (base == null) return rootId + ":";
        String basePath = base.getAbsolutePath();
        String path = file.getAbsolutePath();
        String relative = path.equals(basePath) ? "" : path.substring(basePath.length() + 1);
        return rootId + ":" + relative;
    }

    private String rootOf(String documentId) {
        int index = documentId.indexOf(':');
        return index < 0 ? ROOT_INTERNAL : documentId.substring(0, index);
    }

    private File resolve(String documentId) throws FileNotFoundException {
        int index = documentId.indexOf(':');
        String rootId = index < 0 ? ROOT_INTERNAL : documentId.substring(0, index);
        String relative = index < 0 ? documentId : documentId.substring(index + 1);

        File base = ROOT_EXTERNAL.equals(rootId) ? externalRoot() : privateRoot();
        if (base == null) throw new FileNotFoundException(documentId);

        File file = relative.length() == 0 ? base : new File(base, relative);
        // 挡住 ../ 之类的穿越
        try {
            String basePath = base.getCanonicalPath();
            String filePath = file.getCanonicalPath();
            if (!filePath.equals(basePath) && !filePath.startsWith(basePath + File.separator)) {
                throw new FileNotFoundException(documentId);
            }
        } catch (java.io.IOException e) {
            throw new FileNotFoundException(documentId);
        }
        if (!file.exists()) throw new FileNotFoundException(documentId);
        return file;
    }

    private String getString(int resId) {
        return getContext() == null ? "" : getContext().getString(resId);
    }

    static {
        // 低版本系统（API 19 以下）不会实例化这个 provider，
        // 这里只是让 Build.VERSION 的引用不被 lint 判成无用。
        if (Build.VERSION.SDK_INT < 19) {
            // no-op
        }
    }
}
