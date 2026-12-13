package eg.mawja.eq;

import android.content.Context;

final class ContentModes {
    static final String[] NAMES={"Video","Podcast","Song"};
    static final int[][] DEFAULT_CURVES={{-1,-1,0,0,0,1,2,2,0,0,-2},{-3,-3,-2,-1,0,2,3,2,0,-1,-3},{0,0,0,0,0,0,0,0,0,0,0}};
    static final int[] DEFAULT_AMOUNT={80,85,100};
    private static String manual;
    private ContentModes(){}
    static int index(String mode){for(int i=0;i<NAMES.length;i++)if(NAMES[i].equals(mode))return i;return -1;}
    static void override(String mode){if(mode==null||index(mode)>=0)manual=mode;}
    static String manual(){return manual;}
    static String active(Context c){return manual!=null?manual:Profiles.auto(c)&&LocalAudio.active()?LocalAudio.suggestedMode:null;}
    static int[] curve(Context c,String mode){return Profiles.modeCurve(c,mode,DEFAULT_CURVES[index(mode)]);}
    static int intensity(Context c,String mode){return Math.max(0,Math.min(100,Profiles.prefs(c).getInt("modeAmount:"+mode,DEFAULT_AMOUNT[index(mode)])));}
    static void save(Context c,String mode,int[] curve,int intensity){Profiles.saveMode(c,mode,curve,intensity);}
    static void reset(Context c,String mode){Profiles.prefs(c).edit().remove("modeCurve:"+mode).remove("modeAmount:"+mode).apply();}
}
