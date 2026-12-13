package eg.mawja.eq;

import android.app.Activity;
import android.content.Context;

/** Applies the saved app locale before resources, views, and platform dialogs are created. */
public abstract class LocalizedActivity extends Activity {
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Language.context(base));}
    protected final String t(String text){return Language.text(this,text);}
}
