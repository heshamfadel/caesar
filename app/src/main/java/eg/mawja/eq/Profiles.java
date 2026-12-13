package eg.mawja.eq;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

final class Profiles {
    static final int[] HZ = {31,62,125,250,500,1000,2000,4000,8000,16000};
    static final String[] LABEL = {"31 Hz","62 Hz","125 Hz","250 Hz","500 Hz","1 kHz","2 kHz","4 kHz","8 kHz","16 kHz"};
    static final int N = HZ.length, PREAMP = N;
    static final String ANC_ON="Liberty 4 NC · ANC on", ANC_OFF="Liberty 4 NC · ANC off";
    static final Map<String,int[]> BUILT_IN = new LinkedHashMap<>();
    static {
        add("Flat",          0,0,0,0,0,0,0,0,0,0,0);
        add("Rock",          4,3,2,0,-1,-1,1,3,3,2,-4);
        add("Pop",           0,1,2,1,0,1,3,2,1,0,-3);
        add("Jazz",          3,2,1,0,-1,0,1,2,3,2,-3);
        add("Classical",     2,1,0,0,0,0,0,1,2,3,-3);
        add("Hip-Hop",       5,4,2,0,-2,-1,1,2,1,1,-5);
        add("Electronic",    5,4,1,-1,-2,-1,0,2,4,3,-5);
        add("Vocal",        -3,-2,-1,0,1,2,4,3,0,-1,-4);
        add("Bass Boost",    6,5,3,1,0,0,0,0,0,0,-6);
        add("Treble Boost",  0,0,0,0,0,0,1,3,5,5,-5);
        add(ANC_ON,         -4,-4,-3,-1,0,0,2,2,0,0,-2);
        add(ANC_OFF,        -2,-2,-1,0,0,0,2,2,0,0,-2);
    }
    private static void add(String name,int... values) { BUILT_IN.put(name, values); }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("mawja_eq",Context.MODE_PRIVATE); }
    static int[] load(Context c,String route) { return decode(prefs(c).getString("route:"+route,"")); }
    static void save(Context c,String route,int[] values) { prefs(c).edit().putString("route:"+route,encode(values)).apply(); }
    static String selected(Context c,String route) {return prefs(c).getString("selected:"+route,"manual");}
    static String builtin(String name) {return "builtin:"+name;}
    static String personal(String name) {return "personal:"+name;}
    private static String intensityKey(String route,String preset) {return "intensity:"+route.length()+":"+route+":"+preset;}
    static int intensity(Context c,String route,String preset) {return Math.max(0,Math.min(100,prefs(c).getInt(intensityKey(route,preset),100)));}
    static void intensity(Context c,String route,String preset,int percent){prefs(c).edit().putInt(intensityKey(route,preset),percent).apply();}
    static void select(Context c,String route,String preset,int[] bands){
        prefs(c).edit().putString("selected:"+route,preset).putString("route:"+route,encode(bands)).apply();
    }
    static int[] modeCurve(Context c,String mode,int[] fallback){
        String raw=prefs(c).getString("modeCurve:"+mode,null);return raw==null?fallback.clone():decode(raw);
    }
    static void saveMode(Context c,String mode,int[] curve,int amount){prefs(c).edit().putString("modeCurve:"+mode,encode(curve)).putInt("modeAmount:"+mode,amount).apply();}
    static boolean auto(Context c) {return prefs(c).getBoolean("auto",true);}
    static void auto(Context c,boolean enabled){prefs(c).edit().putBoolean("auto",enabled).apply();}
    static Map<String,int[]> custom(Context c,String route) {
        String prefix=prefix(route);
        Map<String,int[]> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String,?> e : prefs(c).getAll().entrySet())
            if (e.getKey().startsWith(prefix) && e.getValue() instanceof String)
                out.put(e.getKey().substring(prefix.length()),decode((String)e.getValue()));
        return out;
    }
    private static String prefix(String route) { return "preset:"+route.length()+":"+route+":"; }
    static void savePreset(Context c,String route,String name,int[] values) { prefs(c).edit().putString(prefix(route)+name,encode(values)).apply(); }
    static void deletePreset(Context c,String route,String name) { prefs(c).edit().remove(prefix(route)+name).remove(intensityKey(route,personal(name))).apply(); }
    private static String encode(int[] values) {
        StringBuilder sb = new StringBuilder();
        for(int value:values) { if(sb.length()>0) sb.append(','); sb.append(value); }
        return sb.toString();
    }
    private static int[] decode(String text) {
        String[] parts=text.split(",",-1);
        int[] out=new int[N+1];
        if(parts.length==out.length) try {
            for(int i=0;i<out.length;i++) out[i]=Math.max(-12,Math.min(i==PREAMP?6:12,Integer.parseInt(parts[i])));
        } catch(NumberFormatException ignored) { return new int[N+1]; }
        return out;
    }
}
