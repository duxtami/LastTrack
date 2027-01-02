package org.osmlocal.plans;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.InputStream;

public final class ExplorerIncoming {
    private ExplorerIncoming() {}

    public static Intent prepareFile(Context context, Uri file, String name) {
        Context application = context.getApplicationContext();
        IncomingFilePlugin.hold(name, () -> {
            try (InputStream input = application.getContentResolver().openInputStream(file)) {
                return input == null ? null : IncomingFilePlugin.text(input, IncomingFilePlugin.MAX_FILE_BYTES);
            }
        });
        return new Intent(Intent.ACTION_VIEW, Uri.parse("myosm-file:?name=" + Uri.encode(name)));
    }
}
