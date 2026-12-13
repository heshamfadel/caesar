package eg.mawja.eq;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

@UnstableApi
public final class PlaybackService extends MediaSessionService {
    static final String BIND="eg.mawja.eq.BIND_LOCAL_PLAYER";
    final class LocalBinder extends Binder { ExoPlayer player(){return playback;} }
    private final LocalBinder localBinder=new LocalBinder();
    private ExoPlayer playback;
    private android.media.AudioManager audioManager;
    private final android.media.AudioDeviceCallback deviceChanges=new android.media.AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] devices){applyPlaybackVolume();}
        @Override public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] devices){applyPlaybackVolume();}
    };
    private void applyPlaybackVolume(){if(playback!=null)playback.setVolume(PlaybackVolume.gain(this));}
    private MediaSession session;
    private final android.os.Handler historyHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable remember=new Runnable(){@Override public void run(){if(playback!=null&&playback.isPlaying()){saveRecent();QueueStore.save(PlaybackService.this,playback);historyHandler.postDelayed(this,3000);}}};
    private void saveRecent(){
        if(playback==null)return;androidx.media3.common.MediaItem item=playback.getCurrentMediaItem();
        if(item==null||item.localConfiguration==null)return;
        CharSequence title=item.mediaMetadata.title;if(title==null)return;
        LocalLibrary.recent(this,new LocalLibrary.Recent(item.localConfiguration.uri,title.toString(),playback.getCurrentTracks().containsType(C.TRACK_TYPE_VIDEO),playback.getCurrentPosition(),playback.getDuration()),false);
    }
    private final Player.Listener listener=new Player.Listener(){
        @Override public void onEvents(Player player,Player.Events events){
            if(playback!=null&&playback.getPlaybackState()==Player.STATE_ENDED){playback.pause();stopSelf();}
            if(events.containsAny(Player.EVENT_TIMELINE_CHANGED,Player.EVENT_MEDIA_ITEM_TRANSITION,Player.EVENT_POSITION_DISCONTINUITY,Player.EVENT_PLAY_WHEN_READY_CHANGED))QueueStore.save(PlaybackService.this,player);
            updateEffectSession();
        }
        @Override public void onIsPlayingChanged(boolean playing){if(playing||(playback!=null&&playback.getCurrentPosition()>0))saveRecent();historyHandler.removeCallbacks(remember);if(playing)historyHandler.postDelayed(remember,3000);}
        @Override public void onAudioSessionIdChanged(int id){updateEffectSession();}
        @Override public void onPlayerError(PlaybackException error){if(playback!=null)playback.pause();LocalAudio.set(0,null);stopSelf();}
    };
    @Override public void onCreate(){
        super.onCreate();
        playback=new ExoPlayer.Builder(this).build();
        applyPlaybackVolume();
        audioManager=getSystemService(android.media.AudioManager.class);
        if(audioManager!=null)try{audioManager.registerAudioDeviceCallback(deviceChanges,historyHandler);}catch(RuntimeException ignored){}
        playback.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
        playback.setHandleAudioBecomingNoisy(true);
        playback.setWakeMode(C.WAKE_MODE_LOCAL);
        QueueStore.Saved saved=QueueStore.load(this);
        if(!saved.items.isEmpty())playback.setMediaItems(saved.items,saved.index,saved.time);
        playback.addListener(listener);
        PendingIntent launch=PendingIntent.getActivity(this,12,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
        session=new MediaSession.Builder(this,playback).setSessionActivity(launch).build();
        addSession(session);
    }
    @Override public IBinder onBind(Intent i){return i!=null&&BIND.equals(i.getAction())?localBinder:super.onBind(i);}
    @Override public MediaSession onGetSession(MediaSession.ControllerInfo info){return session;}
    private void updateEffectSession(){
        if(playback==null||!playback.getPlayWhenReady()||playback.getPlaybackState()==Player.STATE_IDLE||playback.getPlaybackState()==Player.STATE_ENDED){LocalAudio.set(0,null);return;}
        int id=playback.getAudioSessionId();String mode=playback.getCurrentTracks().containsType(C.TRACK_TYPE_VIDEO)?"Video":"Song";
        LocalAudio.set(id>0?id:0,mode);
    }
    @Override public void onTaskRemoved(Intent root){
        if(playback==null||!playback.getPlayWhenReady()||playback.getMediaItemCount()==0){stopSelf();}
    }
    @Override public void onDestroy(){
        if(audioManager!=null)try{audioManager.unregisterAudioDeviceCallback(deviceChanges);}catch(RuntimeException ignored){}
        historyHandler.removeCallbacksAndMessages(null);
        LocalAudio.set(0,null);
        if(session!=null){session.release();session=null;}
        if(playback!=null){playback.removeListener(listener);playback.release();playback=null;}
        super.onDestroy();
    }
}
