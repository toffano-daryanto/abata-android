package sa.toffano.abata;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import androidx.browser.customtabs.CustomTabColorSchemeParams;
import androidx.browser.customtabs.CustomTabsIntent;

/** Opens Abata full-screen in a Chrome tab, so claude.ai sign-in, connectors and the mic keep working. */
public class MainActivity extends Activity {
    private static final Uri ABATA = Uri.parse("https://claude.ai/artifact/SRHGdxLw4fh9AGnaiZLsd1");
    private boolean opened = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) opened = b.getBoolean("opened", false);
    }

    @Override protected void onResume() {
        super.onResume();
        if (opened) { finish(); return; }   // user closed the tab: leave the app
        opened = true;
        try {
            CustomTabColorSchemeParams colors = new CustomTabColorSchemeParams.Builder()
                    .setToolbarColor(Color.parseColor("#F3F7FA"))
                    .setNavigationBarColor(Color.parseColor("#F3F7FA"))
                    .build();
            CustomTabsIntent tab = new CustomTabsIntent.Builder()
                    .setDefaultColorSchemeParams(colors)
                    .setColorScheme(CustomTabsIntent.COLOR_SCHEME_LIGHT)
                    .setShowTitle(true)
                    .setUrlBarHidingEnabled(true)
                    .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                    .build();
            tab.launchUrl(this, ABATA);
        } catch (Exception e) {
            startActivity(new Intent(Intent.ACTION_VIEW, ABATA));
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("opened", opened);
    }
}
