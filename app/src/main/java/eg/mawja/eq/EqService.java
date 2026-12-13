package eg.mawja.eq;

import android.app.*;
import android.content.*;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.audiofx.AudioEffect;
import android.os.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.TreeMap;

public final class EqService extends Service {
    private String t(String text){return Language.text(this,text);}

    private static final String STOP="eg.mawja.eq.STOP";
    static EqService live;
    static Runnable refreshUi;
    static String startError;
    private static final String CHANNEL="sound_control";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Map<Integer,Effect> effects=new TreeMap<>();
    private final LinkedHashSet<Integer> sessions=new LinkedHashSet<>();
    private AudioManager audio;
    private Route route;
    private int lastIntensity, lastLocalSession;
    private String status="Starting audio effect…";
    private boolean stopped,ready;
    String status(){return status;}
    static boolean localApplied(int session){return live!=null&&session>0&&live.effects.containsKey(session);}
    private final Runnable tick=new Runnable(){ @Override public void run(){
        if(stopped)return;
        Route now=Route.current(audio);
        if(route==null || !route.key.equals(now.key) || route.inferred!=now.inferred)apply();
        else if(lastIntensity!=0&&(effects.isEmpty()||!anyActive()))apply();
        handler.postDelayed(this,1800);
    }};
    private final AudioDeviceCallback devices=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] list){recheckSoon();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] list){recheckSoon();}
    };
    private final AudioManager.AudioPlaybackCallback playback=new AudioManager.AudioPlaybackCallback(){
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> list){recheckSoon();}
    };
    private final Runnable routeUpdate=()->apply();
    private void recheckSoon(){handler.removeCallbacks(routeUpdate);handler.postDelayed(routeUpdate,250);}
    private final BroadcastReceiver playerEvents=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            int id=i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION,-1);
            if(id<=0)return;
            if(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) {
                if(!sessions.contains(id)&&sessions.size()>=12)return;
                sessions.add(id);
            } else if(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) {
                sessions.remove(id);
                if(effects.containsKey(id))drop(id);
            }
            if(!effects.containsKey(0))apply();
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,getString(R.string.app_name),NotificationManager.IMPORTANCE_LOW));
        try { startForeground(5,notification()); } catch(RuntimeException e){
            startError="Android could not start the background effect."; stopSelf(); ping(); return;
        }
        ready=true; live=this; startError=null;
        audio=getSystemService(AudioManager.class);
        if(audio!=null){
            try{audio.registerAudioDeviceCallback(devices,handler);}catch(RuntimeException ignored){}
            try{audio.registerAudioPlaybackCallback(playback,handler);}catch(RuntimeException ignored){}
        }
        IntentFilter filters=new IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        filters.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        try {
            if(Build.VERSION.SDK_INT>=33)registerReceiver(playerEvents,filters,Context.RECEIVER_EXPORTED);
            else registerReceiver(playerEvents,filters);
        } catch(RuntimeException ignored){}
        apply(); handler.postDelayed(tick,3500);
    }
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i!=null && STOP.equals(i.getAction())){stopped=true; clear(); stopSelf();}
        return START_NOT_STICKY;
    }
    void apply(){
        if(!ready||stopped)return;
        Route now=Route.current(audio);
        boolean routeChanged=route!=null&&!route.key.equals(now.key);
        route=now;
        if(routeChanged||lastLocalSession!=LocalAudio.session)clear();
        lastLocalSession=LocalAudio.session;
        String mode=ContentModes.active(this);
        int intensity=mode!=null?ContentModes.intensity(this,mode):Profiles.intensity(this,now.key,Profiles.selected(this,now.key));
        lastIntensity=intensity;
        String next;
        if("unknown".equals(now.key)||"multi".equals(now.key)) {
            clear(); next="EQ paused: Android did not identify one output.";
        } else if(intensity==0){
            clear(); next="EQ bypassed · Intensity is 0%.";
        } else {
            int[] values=mode!=null?ContentModes.curve(this,mode):Profiles.load(this,now.key);
            if(LocalAudio.active()){
                for(int key:new ArrayList<>(effects.keySet()))if(key!=LocalAudio.session)drop(key);
                next=applyTo(LocalAudio.session,values,intensity)?"Effect attached to the built-in player session.":"EQ not applied: Android rejected the player session effect.";
            } else {
            if(effects.containsKey(0)||effects.isEmpty()||routeChanged){
                if(applyTo(0,values,intensity))for(int key:new ArrayList<>(effects.keySet()))if(key!=0)drop(key);
            }
            if(effects.containsKey(0)) next="Effect attached to global mix. Playback may bypass it.";
            else {
                for(int session:sessions)applyTo(session,values,intensity);
                next=effects.isEmpty()?"EQ not applied. This output may block it, or no supported player is open.":"Effect attached to compatible player sessions only. Other players are not covered.";
            }
            }
        }
        boolean changed=!next.equals(status)||routeChanged;
        status=next;
        if(changed)ping();
    }
    private boolean applyTo(int id,int[] values,int intensity){
        try {
            Effect effect=effects.get(id);
            if(effect==null){effect=new Effect(id);effects.put(id,effect);}
            effect.write(values,intensity);
            return true;
        }catch(RuntimeException|LinkageError unavailable){drop(id);return false;}
    }
    private boolean anyActive(){for(Effect f:effects.values())try{if(f.active())return true;}catch(RuntimeException ignored){}return false;}
    private void drop(int id){Effect effect=effects.remove(id);if(effect!=null)try{effect.release();}catch(RuntimeException ignored){}}
    private void clear(){for(int key:new ArrayList<>(effects.keySet()))drop(key);}
    static void ping(){if(refreshUi!=null)refreshUi.run();}
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,EqService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_wave).setContentTitle(getString(R.string.app_name))
            .setContentText(t("Equalizer service is running")).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null,t("Turn off"),stop).build()).build();
    }
    @Override public void onDestroy(){
        stopped=true; handler.removeCallbacksAndMessages(null); clear();
        if(audio!=null){try{audio.unregisterAudioDeviceCallback(devices);}catch(RuntimeException ignored){}
            try{audio.unregisterAudioPlaybackCallback(playback);}catch(RuntimeException ignored){}}
        try{unregisterReceiver(playerEvents);}catch(RuntimeException ignored){}
        if(live==this)live=null;
        stopForeground(STOP_FOREGROUND_REMOVE); ping(); super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}
