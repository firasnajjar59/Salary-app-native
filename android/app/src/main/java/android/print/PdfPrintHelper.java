package android.print;

import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;

import java.io.File;

/**
 * Helper in package android.print so it can subclass package-private
 * PrintDocumentAdapter.LayoutResultCallback and WriteResultCallback on Android SDK.
 */
public final class PdfPrintHelper {
    public interface Callback {
        void onSuccess(File pdfFile);
        void onError(String message);
    }

    private PdfPrintHelper() {}

    public static void printToPdfFile(
        final PrintDocumentAdapter adapter,
        final PrintAttributes attributes,
        final File outFile,
        final Callback callback
    ) {
        if (adapter == null || attributes == null || outFile == null) {
            if (callback != null) callback.onError("Invalid PDF print parameters");
            return;
        }
        try {
            File parent = outFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            if (outFile.exists()) outFile.delete();

            adapter.onStart();
            adapter.onLayout(
                null,
                attributes,
                new CancellationSignal(),
                new PrintDocumentAdapter.LayoutResultCallback() {
                    @Override
                    public void onLayoutFinished(PrintDocumentInfo info, boolean changed) {
                        ParcelFileDescriptor pfd = null;
                        try {
                            pfd = ParcelFileDescriptor.open(
                                outFile,
                                ParcelFileDescriptor.MODE_CREATE
                                    | ParcelFileDescriptor.MODE_TRUNCATE
                                    | ParcelFileDescriptor.MODE_READ_WRITE
                            );
                            final ParcelFileDescriptor openedPfd = pfd;
                            adapter.onWrite(
                                new PageRange[]{ PageRange.ALL_PAGES },
                                openedPfd,
                                new CancellationSignal(),
                                new PrintDocumentAdapter.WriteResultCallback() {
                                    @Override
                                    public void onWriteFinished(PageRange[] pages) {
                                        closeQuietly(openedPfd);
                                        try { adapter.onFinish(); } catch (Exception ignored) {}
                                        if (outFile.exists() && outFile.length() > 100L) {
                                            if (callback != null) callback.onSuccess(outFile);
                                        } else {
                                            if (callback != null) callback.onError("Generated PDF file is empty");
                                        }
                                    }

                                    @Override
                                    public void onWriteFailed(CharSequence error) {
                                        closeQuietly(openedPfd);
                                        try { adapter.onFinish(); } catch (Exception ignored) {}
                                        if (callback != null) {
                                            callback.onError(error != null ? error.toString() : "PDF write failed");
                                        }
                                    }

                                    @Override
                                    public void onWriteCancelled() {
                                        closeQuietly(openedPfd);
                                        try { adapter.onFinish(); } catch (Exception ignored) {}
                                        if (callback != null) callback.onError("PDF write cancelled");
                                    }
                                }
                            );
                        } catch (Exception e) {
                            closeQuietly(pfd);
                            try { adapter.onFinish(); } catch (Exception ignored) {}
                            if (callback != null) {
                                callback.onError(e.getMessage() != null ? e.getMessage() : "Failed opening PDF file");
                            }
                        }
                    }

                    @Override
                    public void onLayoutFailed(CharSequence error) {
                        try { adapter.onFinish(); } catch (Exception ignored) {}
                        if (callback != null) {
                            callback.onError(error != null ? error.toString() : "PDF layout failed");
                        }
                    }

                    @Override
                    public void onLayoutCancelled() {
                        try { adapter.onFinish(); } catch (Exception ignored) {}
                        if (callback != null) callback.onError("PDF layout cancelled");
                    }
                },
                null
            );
        } catch (Exception e) {
            if (callback != null) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "PDF print exception");
            }
        }
    }

    private static void closeQuietly(ParcelFileDescriptor pfd) {
        if (pfd != null) {
            try { pfd.close(); } catch (Exception ignored) {}
        }
    }
}
