package study.tingdu.reader;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** Read-only grant for exactly one verified APK, never any user files. */
public final class UpdateProvider extends ContentProvider {
    static final Uri APK = Uri.parse("content://study.tingdu.reader.updates/TingDu-Android.apk");
    static File file(android.content.Context context) {
        return new File(context.getCacheDir(), "TingDu-release.apk");
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        return APK.equals(uri) ? "application/vnd.android.package-archive" : null;
    }
    @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String sort) {
        if (!APK.equals(uri)) return null;
        if (columns == null) columns = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(columns);
        Object[] row = new Object[columns.length];
        for (int i=0;i<columns.length;i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = "TingDu-Android.apk";
            if (OpenableColumns.SIZE.equals(columns[i])) row[i] = file(getContext()).length();
        }
        c.addRow(row);
        return c;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!APK.equals(uri) || !"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
}
