package eg.mawja.eq;

import android.content.Context;
import android.media.AudioManager;

final class PlaybackVolume {
    private PlaybackVolume(){}
    static int steps(Context c){return 15;}
    private static String key(Context c){return "local_player_level:"+Route.current(c.getSystemService(AudioManager.class)).key;}
    static int get(Context c){return Math.max(0,Math.min(steps(c),Profiles.prefs(c).getInt(key(c),steps(c))));}
    static int set(Context c,int amount){int step=Math.max(0,Math.min(steps(c),amount));Profiles.prefs(c).edit().putInt(key(c),step).apply();return step;}
    static float gain(Context c){return get(c)/(float)steps(c);}
}
