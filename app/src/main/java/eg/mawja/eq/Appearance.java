package eg.mawja.eq;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.Switch;

final class Appearance {
    static final String[] NAMES={"Mint","Blue","Violet","Amber"};
    static final int[] DARK={0xff78e4bf,0xff8dc3ff,0xffd9b6ff,0xffffcd7f};
    static final int[] LIGHT={0xff08644c,0xff135cac,0xff7044a0,0xff855000};
    static boolean light(Context c){return Profiles.prefs(c).getBoolean("light",false);}
    static int accent(Context c){return Math.max(0,Math.min(3,Profiles.prefs(c).getInt("accent",0)));}
    static int selectedColor(Context c){return (light(c)?LIGHT:DARK)[accent(c)];}
    static void apply(Activity a){
        boolean light=light(a);
        int[] styles=light?new int[]{R.style.LightMint,R.style.LightBlue,R.style.LightViolet,R.style.LightAmber}:new int[]{R.style.DarkMint,R.style.DarkBlue,R.style.DarkViolet,R.style.DarkAmber};
        a.setTheme(styles[accent(a)]);
        MainActivity.BG=light?0xfff3f6f8:0xff101318;
        MainActivity.SURFACE=light?0xffe4ebef:0xff1a2028;
        MainActivity.TEXT=light?0xff15232e:0xfff2f7f7;
        MainActivity.SUB=light?0xff415767:0xffb3c3cc;
        MainActivity.MINT=selectedColor(a);
        MainActivity.AMBER=light?0xff804600:0xffffcd7f;
    }
    static void tint(Switch s,Activity c){
        int[][] states={{android.R.attr.state_checked},{}};
        s.setThumbTintList(new ColorStateList(states,new int[]{selectedColor(c),light(c)?0xff677784:0xffa3b0ba}));
    }
}
