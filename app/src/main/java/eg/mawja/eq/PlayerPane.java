package eg.mawja.eq;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.view.TextureView;
import android.view.View;
import android.widget.*;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.List;

@UnstableApi
final class PlayerPane {
    private final MainActivity host;
    private ImageButton previous, play, next, back, forward;
    private Button back30, forward30;
    private Runnable repeater;
    private long lastTapTime;
    private int lastTapSide;
    private static final int OPEN=52, OPEN_CAPTIONS=53, OPEN_FOLDER=54, QUEUE_FILES=55, QUEUE_FOLDER=56;
    private final java.util.Map<Uri,java.util.List<SubtitleText.Caption>> subtitleTracks=new java.util.HashMap<>();
    private final java.util.Map<Uri,Uri> pickedSidecars=new java.util.HashMap<>();
    private final java.util.Set<Uri> searchedSidecars=new java.util.HashSet<>();
    private final java.util.Set<Uri> disabledCaptions=new java.util.HashSet<>();
    private Uri subtitleTarget;
    private androidx.media3.ui.SubtitleView subtitles;
    private String lastCaption;
    private LinearLayout normalPlayer,fullscreenControls;
    private FrameLayout fullscreenStage;
    private boolean full;
    private ImageButton fullPlay;
    private final Runnable hideFullscreenControls=()->{if(full&&this.player!=null&&this.player.getPlayWhenReady())fullscreenControls.setVisibility(View.GONE);};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private boolean bound;
    private ArrayList<MediaItem> pending;
    private long libraryResume;
    private boolean libraryAutoplay;
    private final ArrayList<MediaItem> waitingAppend=new ArrayList<>();
    private LinearLayout queueRows;
    private String queueSignature;
    private SeekBar fullSeek;
    private boolean fullScrub;
    private ImageView audioAlbum;
    private Uri lastArt;
    private boolean requestedArt;
    private final java.util.concurrent.ExecutorService queueWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Player.Listener uiListener=new Player.Listener(){
        @Override public void onEvents(Player p,Player.Events events){refresh();}
        @Override public void onRenderedFirstFrame(){renderedFrame=true;refresh();}
        @Override public void onMediaItemTransition(MediaItem item,int reason){renderedFrame=false;lastCaption=null;loadSidecar();}
        @Override public void onPlayerError(PlaybackException e){
            int code=e.errorCode;
            error=code>=4000&&code<5000?t("This device cannot decode a track in this file. Try a different codec.")
                :code>=2000&&code<3000?t("Can't read this file. Reopen it or try another file."):t("The file could not be played. Its format might not be supported.");
            refresh();
        }
    };
    private ServiceConnection connection;
    private ServiceConnection newConnection(){return new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            if(!bound||connection!=this||!foreground)return;
            if(!(binder instanceof PlaybackService.LocalBinder)){unavailable();return;}
            ExoPlayer candidate=((PlaybackService.LocalBinder)binder).player();
            if(candidate==null){unavailable();return;}
            try {
                disconnectPlayer();
                if(!bound||connection!=this)return;
                player=candidate;error=null;
                player.addListener(uiListener);
                if(surface!=null)player.setVideoTextureView(surface);
                if(pending!=null){ArrayList<MediaItem> items=pending;pending=null;load(items);}else {loadSidecar();refresh();}
                if(!waitingAppend.isEmpty()){ArrayList<MediaItem> items=new ArrayList<>(waitingAppend);waitingAppend.clear();append(items);}
            }catch(RuntimeException failure){disconnectPlayer();unavailable();SafeUi.report(host,failure);}
        }
        @Override public void onServiceDisconnected(ComponentName name){if(connection==this){disconnectPlayer();unavailable();}}
        @Override public void onNullBinding(ComponentName name){if(connection==this){disconnect();unavailable();}}
        @Override public void onBindingDied(ComponentName name){if(connection==this){disconnect();unavailable();}}
    };}
    private void unavailable(){
        error=Language.english(host)?"Player connection unavailable. Return to the app and try again.":"مش قادر أتصل بالمشغّل. ارجع للتطبيق وجرّب تاني.";
        refresh();
    }
    private TextureView surface;
    private boolean renderedFrame;
    private Button rotation;
    private FrameLayout videoBox;
    private View audioArt;
    private LinearLayout gestureBadge;
    private ImageView gestureIcon;
    private TextView gestureText, volumeText, brightnessText;
    private SeekBar volumeSlider, brightnessSlider;
    private float downX,downY;
    private int startLevel;
    private boolean gestureLeft,gestureActive,gestureRejected;
    private final Runnable hideGesture=()->gesturesFade();
    private TextView filename,state,position,eqState;
    private SeekBar seek;
    private Button eq,speed,stopPlayback;
    private static final float[] SPEEDS={.5f,.75f,1f,1.25f,1.5f,2f};
    private static final String[] SPEED_LABELS={"0.5×","0.75×","1×","1.25×","1.5×","2×"};
    private boolean dragging,starting,foreground;
    private String error;
    private final Runnable tick=new Runnable(){@Override public void run(){
        refresh();handler.postDelayed(this,400);
    }};
    PlayerPane(MainActivity host){this.host=host;}
    View create(){
        if(player!=null&&surface!=null)player.clearVideoTextureView(surface);
        renderedFrame=false;
        View view=build();if(player!=null)player.setVideoTextureView(surface);
        refresh();return view;
    }
    void stopTick(){handler.removeCallbacks(tick);handler.removeCallbacks(hideGesture);cancelRepeat();}
    void resumeTick(){if(foreground){handler.removeCallbacks(tick);handler.post(tick);}}
    void start(){
        foreground=true;handler.removeCallbacks(tick);handler.post(tick);
        Intent intent=new Intent(host,PlaybackService.class).setAction(PlaybackService.BIND);
        connection=newConnection();bound=true;
        try{bound=host.bindService(intent,connection,Context.BIND_AUTO_CREATE);}catch(RuntimeException e){bound=false;SafeUi.report(host,e);}
        if(!bound){error=t("The player couldn't open these files.");refresh();}
    }
    void stop(){
        foreground=false;exitFullscreen();gesturesHide();cancelRepeat();disconnect();handler.removeCallbacksAndMessages(null);starting=false;
    }
    void destroy(){disconnect();queueWorker.shutdownNow();}
    private void disconnectPlayer(){
        ExoPlayer old=player;player=null;renderedFrame=false;
        if(old!=null)try{old.removeListener(uiListener);if(surface!=null)old.clearVideoTextureView(surface);}catch(RuntimeException ignored){}
    }
    private void disconnect(){
        ServiceConnection old=connection;connection=null;boolean registered=bound;bound=false;
        disconnectPlayer();
        if(registered&&old!=null)try{host.unbindService(old);}catch(RuntimeException ignored){}
    }
    private void openFiles(){openFiles(OPEN);}
    private void openFiles(int request){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{host.startActivityForResult(picker,request);}catch(RuntimeException e){error=t("Android's file picker is not available.");refresh();}
    }
    void onActivityResult(int request,int result,Intent data){
        if(result!=Activity.RESULT_OK||data==null)return;
        if(request==OPEN_CAPTIONS){Uri uri=data.getData();Uri movie=subtitleTarget;subtitleTarget=null;if(uri!=null&&movie!=null)readSubtitle(movie,uri,true);return;}
        if(request==OPEN_FOLDER){
            Uri folder=data.getData();if(folder!=null)try {host.getContentResolver().takePersistableUriPermission(folder,Intent.FLAG_GRANT_READ_URI_PERMISSION);searchedSidecars.clear();loadSidecar();}catch(RuntimeException e){toast("Folder access not available","الوصول للمجلد مش متاح");}
            return;
        }
        if(request==QUEUE_FOLDER){Uri uri=data.getData();if(uri!=null)appendFolder(uri);return;}
        if(request!=OPEN&&request!=QUEUE_FILES)return;
        if(request==OPEN){libraryAutoplay=false;libraryResume=0;}
        LinkedHashSet<Uri> selected=new LinkedHashSet<>();
        if(data.getData()!=null)selected.add(data.getData());
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount()&&selected.size()<100;i++){Uri u=clip.getItemAt(i).getUri();if(u!=null)selected.add(u);}
        ArrayList<MediaItem> files=new ArrayList<>();java.util.Map<String,Uri> sameSelection=new java.util.HashMap<>();
        for(Uri uri:selected){String name=SubtitleSources.name(host,uri);if(SubtitleSources.subtitle(name))sameSelection.putIfAbsent(SubtitleSources.stem(name),uri);}
        for(Uri uri:selected){
            if(!"content".equals(uri.getScheme()))continue;
            String name=displayName(uri);if(SubtitleSources.subtitle(name))continue;String mime=null;
            try{host.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}
            try{mime=host.getContentResolver().getType(uri);}catch(RuntimeException ignored){}
            if(mime!=null&&!mime.startsWith("audio/")&&!mime.startsWith("video/")&&!mime.equals("application/octet-stream")&&!mime.equals("application/ogg"))continue;
            Uri sidecar=sameSelection.get(SubtitleSources.stem(name));if(sidecar!=null)pickedSidecars.put(uri,sidecar);
            files.add(new MediaItem.Builder().setUri(uri).setMediaMetadata(new MediaMetadata.Builder().setTitle(name).build()).build());
        }
        if(files.isEmpty()){error=t("No readable audio or video files were selected.");refresh();return;}
        if(request==QUEUE_FILES){append(files);return;}
        if(player==null){pending=files;if(foreground&&!bound)start();return;}
        load(files);
    }
    void openFromLibrary(Uri uri,String name,long position){
        ArrayList<MediaItem> files=new ArrayList<>();files.add(new MediaItem.Builder().setUri(uri).setMediaMetadata(new MediaMetadata.Builder().setTitle(name).build()).build());
        libraryAutoplay=true;libraryResume=Math.max(0,position);if(player==null){pending=files;return;}load(files);
    }
    void openFilePicker(){openFiles();}
    private void load(ArrayList<MediaItem> files){
        error=null;renderedFrame=false;
        try{
            player.pause();player.setPlaybackParameters(new PlaybackParameters(SPEEDS[speedIndex()]));
            player.setMediaItems(files);if(libraryResume>0)player.seekTo(libraryResume);libraryResume=0;player.prepare();loadSidecar();
            if(libraryAutoplay){libraryAutoplay=false;player.play();}
        }catch(RuntimeException e){error=t("The player couldn't open these files.");}
        refresh();
    }
    private String displayName(Uri uri){
        try(Cursor c=host.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()){String s=c.getString(0);if(s!=null&&!s.isEmpty())return s;}
        }catch(RuntimeException ignored){}
        return t("Selected file");
    }
    private void go(boolean forward){
        if(player==null)return;error=null;
        if(forward)player.seekToNextMediaItem();else player.seekToPreviousMediaItem();
        if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();refresh();
    }
    private void switchEq(){
        if(starting)return;
        Intent i=new Intent(host,EqService.class);
        if(EqService.live!=null){host.stopService(i);return;}
        try{host.startForegroundService(i);starting=true;handler.postDelayed(()->{starting=false;refresh();},1200);}
        catch(RuntimeException e){EqService.startError=t("Android could not start the EQ.");}
        refresh();
    }
    private void refresh(){if(filename==null||stopPlayback==null)return;SafeUi.run(host,this::draw);}
    private void draw(){
        boolean loaded=player!=null&&player.getCurrentMediaItem()!=null;
        updateCaptions();
        filename.setText(loaded?player.getCurrentMediaItem().mediaMetadata.title:t("مافيش ملف مفتوح"));
        long curr=loaded?player.getCurrentPosition():0,dur=loaded?player.getDuration():C.TIME_UNSET;
        position.setText(format(curr)+" / "+format(dur));
        if(!dragging)seek.setProgress(dur>0?(int)Math.min(1000,1000.0*curr/dur):0);
        seek.setEnabled(loaded&&dur>0&&player.isCurrentMediaItemSeekable());
        stopPlayback.setEnabled(loaded);play.setEnabled(loaded);boolean playing=loaded&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED;
        if(full&&fullPlay!=null){IconButtons.update(fullPlay,playing?R.drawable.ic_pause:R.drawable.ic_play,playing?t("إيقاف مؤقت"):t("تشغيل"));if(!playing)fullscreenControls.setVisibility(View.VISIBLE);}
        IconButtons.update(play,playing?R.drawable.ic_pause:R.drawable.ic_play,playing?t("إيقاف مؤقت"):t("تشغيل"));
        boolean canSeek=loaded&&dur>0&&player.isCurrentMediaItemSeekable();
        if(fullSeek!=null){fullSeek.setEnabled(canSeek);if(!fullScrub)fullSeek.setProgress(dur>0?(int)Math.min(1000,1000.0*curr/dur):0);}

        back.setEnabled(canSeek);forward.setEnabled(canSeek);back30.setEnabled(canSeek);forward30.setEnabled(canSeek);
        previous.setEnabled(loaded&&player.hasPreviousMediaItem());next.setEnabled(loaded&&player.hasNextMediaItem());
        state.setText(error!=null?error:loaded?(player.getCurrentMediaItemIndex()+1)+" / "+player.getMediaItemCount()+t(" ملفات"):t("افتح ملف صوت أو فيديو من زر المجلد."));
        VideoSize size=loaded?player.getVideoSize():VideoSize.UNKNOWN;
        boolean hasVideo=loaded&&player.getCurrentTracks().containsType(C.TRACK_TYPE_VIDEO);
        boolean loading=loaded&&player.getCurrentTracks().isEmpty()&&player.getPlaybackState()==Player.STATE_BUFFERING;
        boolean video=hasVideo||size.width>0||renderedFrame;
        audioArt.setVisibility(video||loading?View.GONE:View.VISIBLE);
        int height=dp(video||loading?225:140);
        if(video&&size.width>0&&size.height>0&&videoBox.getWidth()>0){
            double ratio=size.width*(double)size.pixelWidthHeightRatio/size.height;
            if(size.unappliedRotationDegrees==90||size.unappliedRotationDegrees==270)ratio=1/ratio;
            int available=videoBox.getWidth();
            height=full?Math.min(videoBox.getHeight(),(int)(available/ratio)):Math.max(dp(108),Math.min(dp(320),(int)(available/ratio)));
            int canvasWidth=Math.min(available,(int)(height*ratio));
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)surface.getLayoutParams();
            int canvasHeight=full?height:-1;
            if(canvasWidth>0&&height>0&&(lp.width!=canvasWidth||lp.height!=canvasHeight)){lp.width=canvasWidth;lp.height=canvasHeight;surface.setLayoutParams(lp);}
        } else if(surface.getLayoutParams().width!=-1){surface.getLayoutParams().width=-1;surface.requestLayout();}
        if(!full&&videoBox.getLayoutParams().height!=height){videoBox.getLayoutParams().height=height;videoBox.requestLayout();}
        if(hasVideo&&!renderedFrame&&!player.getCurrentTracks().isTypeSupported(C.TRACK_TYPE_VIDEO))state.setText(t("Video track is not supported on this device."));
        refreshLevels();updateArtwork(video);updateQueue();
        boolean on=EqService.live!=null;eq.setText(on?t("إيقاف المعادل"):t("تشغيل المعادل"));
        String mode=ContentModes.active(host);
        eqState.setText((on?t(EqService.live.status()):starting?t("Starting EQ…"):EqService.startError!=null?t(EqService.startError):t("EQ off"))
            +(mode!=null?t("\nMode: ")+mode+" · "+(ContentModes.manual()!=null?t("Manual override"):t("Built-in file type")):""));
    }
    private View build(){
        ScrollView root=new ScrollView(host);root.setFillViewport(true);root.setBackgroundColor(MainActivity.BG);
        LinearLayout wrap=new LinearLayout(host);wrap.setPadding(dp(16),dp(16),dp(16),dp(24));wrap.setOrientation(LinearLayout.VERTICAL);root.addView(wrap);normalPlayer=wrap;
        TextView header=label(t("المشغّل"),27,MainActivity.TEXT);wrap.addView(header);
        filename=label(t("مافيش ملف مفتوح"),19,MainActivity.TEXT);wrap.addView(filename);
        state=label("",13,MainActivity.SUB);wrap.addView(state);
        videoBox=new FrameLayout(host);videoBox.setBackgroundColor(0xff000000);surface=new TextureView(host);videoBox.addView(surface,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        wrap.addView(videoBox,new LinearLayout.LayoutParams(-1,dp(140)));
        FrameLayout graphic=new FrameLayout(host);audioArt=graphic;graphic.setBackgroundColor(MainActivity.SURFACE);
        ImageView album=new ImageView(host);audioAlbum=album;requestedArt=false;album.setImageResource(R.drawable.ic_wave);album.setColorFilter(MainActivity.MINT);
        graphic.addView(album,new FrameLayout.LayoutParams(dp(88),dp(88),Gravity.CENTER));
        TextView help=label(t("اسحب لفوق أو لتحت: السطوع شمال، والصوت يمين"),11,MainActivity.SUB);help.setGravity(Gravity.CENTER);
        graphic.addView(help,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));videoBox.addView(graphic,new FrameLayout.LayoutParams(-1,-1));
        subtitles=new androidx.media3.ui.SubtitleView(host);
        videoBox.addView(subtitles,new FrameLayout.LayoutParams(-1,-1));subtitleStyle();
        gestureBadge=new LinearLayout(host);gestureBadge.setGravity(Gravity.CENTER);gestureBadge.setPadding(dp(13),dp(6),dp(13),dp(6));
        GradientDrawable pill=new GradientDrawable();pill.setColor(0xdf101318);pill.setCornerRadius(dp(15));gestureBadge.setBackground(pill);
        gestureIcon=new ImageView(host);gestureIcon.setColorFilter(0xffffffff);gestureBadge.addView(gestureIcon,new LinearLayout.LayoutParams(dp(24),dp(24)));
        gestureText=label("",15,0xffffffff);gestureText.setPadding(dp(7),0,0,0);gestureBadge.addView(gestureText);
        videoBox.addView(gestureBadge,new FrameLayout.LayoutParams(-2,dp(46),Gravity.CENTER));gesturesHide();
        View touch=new View(host);videoBox.addView(touch,new FrameLayout.LayoutParams(-1,-1));touch.setOnTouchListener(SafeUi.touch(this::gesture));
        seek=new SeekBar(host);seek.setMax(1000);seek.setContentDescription(t("وقت التشغيل"));wrap.addView(seek);
        position=label("0:00 / --:--",13,MainActivity.SUB);wrap.addView(position);
        seek.setOnSeekBarChangeListener(SafeUi.seek(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int p,boolean user){if(user&&player!=null&&player.getDuration()>0){long to=(long)(p/1000.0*player.getDuration());if(!dragging)player.seekTo(to);position.setText(format(to)+" / "+format(player.getDuration()));}}
            @Override public void onStartTrackingTouch(SeekBar b){dragging=true;}
            @Override public void onStopTrackingTouch(SeekBar b){dragging=false;if(player!=null&&player.getDuration()>0)player.seekTo((long)(b.getProgress()/1000.0*player.getDuration()));}
        }));
        LinearLayout transport=new LinearLayout(host);transport.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);transport.setGravity(Gravity.CENTER);wrap.addView(transport);
        previous=IconButtons.add(host,transport,R.drawable.ic_prev,t("الملف السابق"));
        back=IconButtons.add(host,transport,R.drawable.ic_rewind,t("رجوع 10 ثواني"));
        play=IconButtons.add(host,transport,R.drawable.ic_play,t("تشغيل"));
        forward=IconButtons.add(host,transport,R.drawable.ic_forward,t("تقديم 10 ثواني"));
        next=IconButtons.add(host,transport,R.drawable.ic_next,t("الملف التالي"));
        repeatSeek(back,-10000);repeatSeek(forward,10000);
        LinearLayout jumps=new LinearLayout(host);jumps.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);wrap.addView(jumps);
        back30=button(jumps,"−30s");forward30=button(jumps,"+30s");
        back30.setContentDescription(Language.english(host)?"Rewind 30 seconds":"رجوع ٣٠ ثانية");
        forward30.setContentDescription(Language.english(host)?"Forward 30 seconds":"تقديم ٣٠ ثانية");
        repeatSeek(back30,-30000);repeatSeek(forward30,30000);
        previous.setOnClickListener(SafeUi.click(v->go(false)));next.setOnClickListener(SafeUi.click(v->go(true)));play.setOnClickListener(SafeUi.click(v->{
            if(player==null)return;
            if(player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED){player.pause();return;}
            error=null;if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();
            if(player.getPlaybackState()==Player.STATE_ENDED)player.seekToDefaultPosition();player.play();refresh();
        }));
        LinearLayout subtitleRow=new LinearLayout(host);wrap.addView(subtitleRow);
        ImageButton captionButton=IconButtons.add(host,subtitleRow,R.drawable.ic_subtitles,bilingual("Subtitles","الترجمة"));captionButton.setOnClickListener(SafeUi.click(v->subtitleMenu()));
        ImageButton fullscreenButton=IconButtons.add(host,subtitleRow,R.drawable.ic_fullscreen,bilingual("Fullscreen","ملء الشاشة"));fullscreenButton.setOnClickListener(SafeUi.click(v->toggleFullscreen()));
        LinearLayout speedRow=new LinearLayout(host);wrap.addView(speedRow);speed=button(speedRow,t("سرعة التشغيل  ·  ")+SPEED_LABELS[speedIndex()]);speed.setOnClickListener(SafeUi.click(v->pickSpeed()));
        LinearLayout rotateRow=new LinearLayout(host);wrap.addView(rotateRow);rotation=button(rotateRow,rotationCaption());rotation.setOnClickListener(SafeUi.click(v->pickRotation()));
        addLevels(wrap);
        LinearLayout modes=new LinearLayout(host);wrap.addView(modes);
        for(String mode:ContentModes.NAMES){Button choice=button(modes,host.modeAr(mode));choice.setOnClickListener(SafeUi.click(v->chooseMode(mode)));}
        LinearLayout modeEntry=new LinearLayout(host);wrap.addView(modeEntry);Button clear=button(modeEntry,t("إلغاء اختيار الوضع"));clear.setOnClickListener(SafeUi.click(v->chooseMode(null)));
        eqState=label("",12,MainActivity.SUB);wrap.addView(eqState);
        LinearLayout bottom=new LinearLayout(host);wrap.addView(bottom);
        ImageButton open=IconButtons.add(host,bottom,R.drawable.ic_folder,t("فتح ملفات"));
        ImageButton volume=IconButtons.add(host,bottom,R.drawable.ic_volume,t("مستوى الصوت"));
        ImageButton equalizer=IconButtons.add(host,bottom,R.drawable.ic_wave,t("فتح المعادل"));
        volume.setOnClickListener(SafeUi.click(v->host.showVolume()));equalizer.setOnClickListener(SafeUi.click(v->host.showTab(R.id.tab_eq)));open.setOnClickListener(SafeUi.click(v->openFiles()));
        LinearLayout toggle=new LinearLayout(host);wrap.addView(toggle);eq=button(toggle,t("تشغيل المعادل"));eq.setOnClickListener(SafeUi.click(v->switchEq()));
        stopPlayback=button(toggle,t("Stop playback"));
        stopPlayback.setOnClickListener(SafeUi.click(v->{if(player==null)return;player.stop();player.clearMediaItems();host.stopService(new Intent(host,PlaybackService.class));error=null;renderedFrame=false;refresh();}));
        addQueue(wrap);
        return root;
    }
    private String bilingual(String en,String ar){return Language.english(host)?en:ar;}
    private void toast(String en,String ar){Toast.makeText(host,bilingual(en,ar),Toast.LENGTH_SHORT).show();}
    private Uri mediaUri(){MediaItem item=player==null?null:player.getCurrentMediaItem();return item==null||item.localConfiguration==null?null:item.localConfiguration.uri;}
    private void subtitleMenu(){
        String[] options={bilingual("Open subtitle file","افتح ملف ترجمة"),bilingual("Allow a folder for matching subtitles","اسمح بمجلد للترجمة المطابقة"),bilingual("Subtitle size","حجم الترجمة"),bilingual("Subtitle position","مكان الترجمة"),bilingual("Turn subtitles off","إيقاف الترجمة")};
        new android.app.AlertDialog.Builder(host).setTitle(bilingual("Subtitles","الترجمة")).setItems(options,(d,i)->SafeUi.run(host,()->{
            Uri current=mediaUri();
            if(i==0){if(current==null){toast("Open a video first","افتح فيديو الأول");return;}subtitleTarget=current;
                host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),OPEN_CAPTIONS);
            }else if(i==1){host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),OPEN_FOLDER);}
            else if(i==2){String[] names={bilingual("Small","صغير"),bilingual("Medium","متوسط"),bilingual("Large","كبير")};
                new android.app.AlertDialog.Builder(host).setTitle(options[2]).setSingleChoiceItems(names,Math.max(0,Math.min(2,Profiles.prefs(host).getInt("caption_size",1))),(dd,j)->{Profiles.prefs(host).edit().putInt("caption_size",j).apply();subtitleStyle();dd.dismiss();}).show();}
            else if(i==3){String[] names={bilingual("Bottom","تحت"),bilingual("Top","فوق")};
                new android.app.AlertDialog.Builder(host).setTitle(options[3]).setSingleChoiceItems(names,Profiles.prefs(host).getBoolean("caption_top",false)?1:0,(dd,j)->{Profiles.prefs(host).edit().putBoolean("caption_top",j==1).apply();lastCaption=null;updateCaptions();dd.dismiss();}).show();}
            else if(current!=null){disabledCaptions.add(current);lastCaption=null;updateCaptions();}
        })).setNegativeButton(t("Cancel"),null).show();
    }
    private void loadSidecar(){
        Uri uri=mediaUri();if(uri==null||disabledCaptions.contains(uri)||subtitleTracks.containsKey(uri)||!searchedSidecars.add(uri))return;
        Uri direct=pickedSidecars.get(uri);if(direct!=null){readSubtitle(uri,direct,false);return;}
        new Thread(()->{Uri side=SubtitleSources.sameFolder(host,uri,displayName(uri));if(side!=null)parseSubtitle(uri,side,false);},"Caesar subtitle lookup").start();
    }
    private void readSubtitle(Uri target,Uri uri,boolean manual){new Thread(()->parseSubtitle(target,uri,manual),"Caesar subtitle read").start();}
    private void parseSubtitle(Uri target,Uri uri,boolean manual){
        try{String name=SubtitleSources.name(host,uri);if(name!=null&&!SubtitleSources.subtitle(name))throw new java.io.IOException();
            java.util.List<SubtitleText.Caption> parsed=SubtitleSources.read(host,uri);
            handler.post(()->{if(host.isDestroyed())return;subtitleTracks.put(target,parsed);disabledCaptions.remove(target);lastCaption=null;updateCaptions();if(manual)toast("Subtitles loaded","الترجمة اتحمّلت");});
        }catch(java.io.IOException|RuntimeException e){if(manual)handler.post(()->{if(!host.isDestroyed())toast("Could not read this SRT, VTT or ASS file","ما قدرناش نقرأ ملف SRT أو VTT أو ASS ده");});}
    }
    private void subtitleStyle(){if(subtitles!=null){float[] size={.043f,.060f,.077f};subtitles.setFractionalTextSize(size[Math.max(0,Math.min(2,Profiles.prefs(host).getInt("caption_size",1)))]);}}
    private void updateCaptions(){
        if(subtitles==null)return;Uri uri=mediaUri();java.util.List<SubtitleText.Caption> list=disabledCaptions.contains(uri)?null:subtitleTracks.get(uri);
        String text=list==null?"":SubtitleText.at(list,player.getCurrentPosition());if(text.equals(lastCaption))return;lastCaption=text;
        if(text.isEmpty()){subtitles.setCues(java.util.Collections.emptyList());return;}
        boolean top=Profiles.prefs(host).getBoolean("caption_top",false);
        androidx.media3.common.text.Cue cue=new androidx.media3.common.text.Cue.Builder().setText(text).setTextAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
            .setLine(top?.08f:.93f,androidx.media3.common.text.Cue.LINE_TYPE_FRACTION)
            .setLineAnchor(top?androidx.media3.common.text.Cue.ANCHOR_TYPE_START:androidx.media3.common.text.Cue.ANCHOR_TYPE_END).build();
        subtitles.setCues(java.util.Collections.singletonList(cue));
    }
    private void toggleFullscreen(){if(full)exitFullscreen();else enterFullscreen();}
    private void enterFullscreen(){
        if(full||!foreground||videoBox==null)return;
        FrameLayout target=host.fullscreenHost();if(target==null)return;full=true;
        if(player!=null)player.clearVideoTextureView(surface);normalPlayer.removeView(videoBox);
        fullscreenStage=new FrameLayout(host);target.addView(fullscreenStage,new FrameLayout.LayoutParams(-1,-1));
        fullscreenStage.addView(videoBox,new FrameLayout.LayoutParams(-1,-1));
        fullscreenControls=new LinearLayout(host);fullscreenControls.setOrientation(LinearLayout.VERTICAL);fullscreenControls.setBackgroundColor(0xb0101318);
        fullSeek=new SeekBar(host);fullSeek.setMax(1000);fullSeek.setContentDescription(t("وقت التشغيل"));fullscreenControls.addView(fullSeek,new LinearLayout.LayoutParams(-1,dp(48)));
        fullSeek.setOnSeekBarChangeListener(SafeUi.seek(new Change(){
            @Override public void onProgressChanged(SeekBar bar,int p,boolean user){if(user&&!fullScrub)seekFraction(p);}
            @Override public void onStartTrackingTouch(SeekBar bar){fullScrub=true;handler.removeCallbacks(hideFullscreenControls);}
            @Override public void onStopTrackingTouch(SeekBar bar){fullScrub=false;seekFraction(bar.getProgress());showFullscreenControls();}
        }));
        LinearLayout actions=new LinearLayout(host);actions.setGravity(Gravity.CENTER);fullscreenControls.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        fullPlay=IconButtons.add(host,actions,R.drawable.ic_play,t("تشغيل"));fullPlay.setOnClickListener(SafeUi.click(v->{play.performClick();showFullscreenControls();}));
        ImageButton cap=IconButtons.add(host,actions,R.drawable.ic_subtitles,bilingual("Subtitles","الترجمة"));cap.setOnClickListener(SafeUi.click(v->subtitleMenu()));
        ImageButton close=IconButtons.add(host,actions,R.drawable.ic_fullscreen,bilingual("Exit fullscreen","اخرج من ملء الشاشة"));close.setOnClickListener(SafeUi.click(v->exitFullscreen()));
        fullscreenStage.addView(fullscreenControls,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        host.immersive(true);if(player!=null)player.setVideoTextureView(surface);showFullscreenControls();refresh();
    }
    boolean exitFullscreen(){
        if(!full)return false;full=false;handler.removeCallbacks(hideFullscreenControls);
        if(player!=null)player.clearVideoTextureView(surface);fullscreenStage.removeView(videoBox);host.fullscreenHost().removeView(fullscreenStage);
        normalPlayer.addView(videoBox,3,new LinearLayout.LayoutParams(-1,dp(225)));host.immersive(false);
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)surface.getLayoutParams();lp.width=-1;lp.height=-1;surface.setLayoutParams(lp);
        if(player!=null)player.setVideoTextureView(surface);fullscreenControls=null;fullscreenStage=null;fullPlay=null;fullSeek=null;fullScrub=false;refresh();return true;
    }
    private void showFullscreenControls(){if(!full||fullscreenControls==null)return;fullscreenControls.setVisibility(View.VISIBLE);handler.removeCallbacks(hideFullscreenControls);handler.postDelayed(hideFullscreenControls,3000);}
    private void seekFraction(int p){if(player!=null&&player.getDuration()>0&&player.isCurrentMediaItemSeekable())player.seekTo((long)(p/1000.0*player.getDuration()));}
    private void append(List<MediaItem> newItems){
        if(player==null){for(MediaItem item:newItems)if(waitingAppend.size()<QueueStore.LIMIT)waitingAppend.add(item);return;}
        int room=QueueStore.LIMIT-player.getMediaItemCount();if(room<=0){toast("Queue is full","قائمة التشغيل ممتلئة");return;}
        player.addMediaItems(new ArrayList<>(newItems.subList(0,Math.min(room,newItems.size()))));queueSignature=null;refresh();
    }
    private void appendFolder(Uri tree){
        try{host.getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException denied){toast("Folder access not available","الوصول للمجلد مش متاح");return;}
        queueWorker.execute(()->{
            try{
                ArrayList<MediaItem> result=new ArrayList<>();
                List<LocalLibrary.Entry> files=LocalLibrary.scan(host,tree,android.provider.DocumentsContract.getTreeDocumentId(tree));
                for(LocalLibrary.Entry e:files)if(!e.folder()&&result.size()<QueueStore.LIMIT)result.add(new MediaItem.Builder().setUri(e.uri).setMediaMetadata(new MediaMetadata.Builder().setTitle(e.name).build()).build());
                handler.post(()->{if(host.isDestroyed())return;if(result.isEmpty())toast("No media files in this folder","مفيش ملفات وسائط في المجلد ده");else SafeUi.run(host,()->append(result));});
            }catch(RuntimeException failure){handler.post(()->{if(!host.isDestroyed())toast("Can't read this folder","مش قادر أقرأ المجلد ده");});}
        });
    }
    private void addQueue(LinearLayout wrap){
        TextView title=label(bilingual("Play queue","قائمة التشغيل"),19,MainActivity.TEXT);title.setPadding(0,dp(24),0,dp(8));wrap.addView(title);
        LinearLayout buttons=new LinearLayout(host);wrap.addView(buttons);
        button(buttons,bilingual("Add files","أضف ملفات")).setOnClickListener(SafeUi.click(v->openFiles(QUEUE_FILES)));
        button(buttons,bilingual("Add folder","أضف مجلد")).setOnClickListener(SafeUi.click(v->host.startActivityForResult(
            new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),QUEUE_FOLDER)));
        queueRows=new LinearLayout(host);queueRows.setOrientation(LinearLayout.VERTICAL);wrap.addView(queueRows);queueSignature=null;
    }
    private void updateQueue(){
        if(queueRows==null)return;StringBuilder fingerprint=new StringBuilder();int count=player==null?0:Math.min(QueueStore.LIMIT,player.getMediaItemCount());
        int current=count==0?-1:player.getCurrentMediaItemIndex();fingerprint.append(current).append('|');
        for(int i=0;i<count;i++){
            MediaItem m=player.getMediaItemAt(i);if(m==null)return;fingerprint.append(m.localConfiguration==null?"":m.localConfiguration.uri).append('|').append(m.mediaMetadata.title).append('|');
        }
        if(fingerprint.toString().equals(queueSignature))return;queueSignature=fingerprint.toString();queueRows.removeAllViews();
        if(count==0){queueRows.addView(label(bilingual("No files in the queue","مفيش ملفات في القائمة"),13,MainActivity.SUB));return;}
        for(int i=0;i<count;i++){
            MediaItem m=player.getMediaItemAt(i);final int index=i;
            LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);queueRows.addView(row);
            TextView title=label((current==i?"▶  ":"")+(m.mediaMetadata.title==null?t("Selected file"):m.mediaMetadata.title),13,current==i?MainActivity.MINT:MainActivity.TEXT);
            title.setMaxLines(2);row.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
            title.setOnClickListener(SafeUi.click(v->{if(player!=null&&index<player.getMediaItemCount()){player.seekToDefaultPosition(index);if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();player.play();}}));
            ImageButton menu=IconButtons.add(host,row,R.drawable.ic_more,bilingual("Queue item options","اختيارات عنصر القائمة"));
            menu.setOnClickListener(SafeUi.click(v->queueOptions(index)));
        }
    }
    private void queueOptions(int index){
        if(player==null||index>=player.getMediaItemCount())return;int count=player.getMediaItemCount();MediaItem selected=player.getMediaItemAt(index);
        ArrayList<String> names=new ArrayList<>();ArrayList<Integer> effects=new ArrayList<>();
        if(index>0){names.add(bilingual("Move up","حرّك لفوق"));effects.add(-1);}
        if(index+1<count){names.add(bilingual("Move down","حرّك لتحت"));effects.add(1);}
        names.add(bilingual("Remove from queue","شيل من القائمة"));effects.add(0);
        new android.app.AlertDialog.Builder(host).setItems(names.toArray(new String[0]),(d,i)->SafeUi.run(host,()->{
            if(player==null||index>=player.getMediaItemCount()||!selected.equals(player.getMediaItemAt(index)))return;
            int delta=effects.get(i);if(delta==0)player.removeMediaItem(index);else player.moveMediaItem(index,index+delta);queueSignature=null;refresh();
        })).setNegativeButton(t("Cancel"),null).show();
    }
    private void updateArtwork(boolean video){
        Uri current=video?null:mediaUri();if(requestedArt&&java.util.Objects.equals(current,lastArt))return;requestedArt=true;lastArt=current;
        audioAlbum.setImageResource(R.drawable.ic_wave);audioAlbum.setColorFilter(MainActivity.MINT);if(current==null)return;
        queueWorker.execute(()->{
            android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();android.graphics.Bitmap art=null;
            try{r.setDataSource(host,current);byte[] bytes=r.getEmbeddedPicture();if(bytes!=null&&bytes.length<8_000_000)art=LibraryPane.decodeArtwork(bytes);}catch(Exception ignored){}finally{try{r.release();}catch(Exception ignored){}}
            android.graphics.Bitmap done=art;if(done!=null)handler.post(()->{if(!host.isDestroyed()&&current.equals(lastArt)){audioAlbum.clearColorFilter();audioAlbum.setImageBitmap(done);}});
        });
    }
    private String[] rotations(){return new String[]{t("Auto"),t("Portrait"),t("Landscape")};}
    private String rotationCaption(){return t("Orientation")+" · "+rotations()[host.playerOrientation()];}
    private void pickRotation(){
        new android.app.AlertDialog.Builder(host).setTitle(t("Orientation")).setSingleChoiceItems(rotations(),host.playerOrientation(),(d,i)->{
            Profiles.prefs(host).edit().putInt("video_rotation",i).apply();rotation.setText(rotationCaption());host.applyPlayerOrientation();d.dismiss();
        }).setNegativeButton(t("Cancel"),null).show();
    }
    private String t(String text){return Language.text(host,text);}
    private int speedIndex(){return Math.max(0,Math.min(SPEEDS.length-1,Profiles.prefs(host).getInt("player_speed",2)));}
    private void pickSpeed(){
        new android.app.AlertDialog.Builder(host).setTitle(t("سرعة التشغيل")).setSingleChoiceItems(SPEED_LABELS,speedIndex(),(dialog,index)->{
            Profiles.prefs(host).edit().putInt("player_speed",index).apply();
            if(player!=null)player.setPlaybackParameters(new PlaybackParameters(SPEEDS[index]));
            speed.setText(t("سرعة التشغيل  ·  ")+SPEED_LABELS[index]);dialog.dismiss();
        }).setNegativeButton(t("إلغاء"),null).show();
    }
    int playbackVolumeMax(){return PlaybackVolume.steps(host);}
    int playbackVolume(){return PlaybackVolume.get(host);}
    int setPlaybackVolume(int level){
        int value=PlaybackVolume.set(host,level);
        if(player!=null)player.setVolume(value/(float)playbackVolumeMax());
        refreshLevels();return value;
    }
    private int shownBrightness(){int n=host.brightness();return n<0?50:n;}
    private void addLevels(LinearLayout wrap){
        brightnessText=label("",13,MainActivity.TEXT);wrap.addView(brightnessText);
        brightnessSlider=new SeekBar(host);brightnessSlider.setMax(96);brightnessSlider.setContentDescription(t("سطوع الشاشة داخل التطبيق"));wrap.addView(brightnessSlider,new LinearLayout.LayoutParams(-1,dp(48)));
        volumeText=label("",13,MainActivity.TEXT);wrap.addView(volumeText);
        volumeSlider=new SeekBar(host);volumeSlider.setContentDescription(t("مستوى صوت الوسائط"));wrap.addView(volumeSlider,new LinearLayout.LayoutParams(-1,dp(48)));
        brightnessSlider.setOnSeekBarChangeListener(SafeUi.seek(new Change(){@Override public void onProgressChanged(SeekBar b,int p,boolean user){if(user){host.setBrightness(p+4);refreshLevels();}}}));
        volumeSlider.setOnSeekBarChangeListener(SafeUi.seek(new Change(){@Override public void onProgressChanged(SeekBar b,int p,boolean user){if(user)setPlaybackVolume(p);}}));
    }
    private abstract static class Change implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar bar){}
        @Override public void onStopTrackingTouch(SeekBar bar){}
    }
    private void refreshLevels(){
        if(brightnessText==null)return;
        int b=shownBrightness(), max=playbackVolumeMax(), v=playbackVolume();
        brightnessText.setText(host.brightness()<0?t("السطوع · إعداد الموبايل"):t("السطوع  ")+b+"%");
        brightnessSlider.setProgress(b-4);volumeText.setText(t("صوت الوسائط  ")+v+" / "+max);
        volumeSlider.setMax(max);volumeSlider.setProgress(v);
    }
    private boolean gesture(View area,MotionEvent ev){
        switch(ev.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                area.getParent().requestDisallowInterceptTouchEvent(true);
                downX=ev.getX();downY=ev.getY();gestureLeft=downX<area.getWidth()/2f;
                startLevel=gestureLeft?shownBrightness():playbackVolume();gestureActive=false;gestureRejected=false;return true;
            case MotionEvent.ACTION_MOVE:
                float dx=ev.getX()-downX,dy=downY-ev.getY();int slop=ViewConfiguration.get(host).getScaledTouchSlop();
                if(!gestureActive&&!gestureRejected&&Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy))gestureRejected=true;
                if(gestureRejected){area.getParent().requestDisallowInterceptTouchEvent(false);return true;}
                if(!gestureActive){if(Math.abs(dy)<slop||Math.abs(dy)<Math.abs(dx))return true;gestureActive=true;area.getParent().requestDisallowInterceptTouchEvent(true);}
                float gain=dy/Math.max(dp(96),area.getHeight()*.72f);
                if(gestureLeft){int pct=Math.max(4,Math.min(100,Math.round(startLevel+gain*96)));host.setBrightness(pct);badge(true,pct);}
                else {int max=playbackVolumeMax();int step=setPlaybackVolume(Math.round(startLevel+gain*max));badge(false,max>0?Math.round(step*100f/max):0);}
                refreshLevels();return true;
            case MotionEvent.ACTION_UP:
                if(!gestureActive&&!gestureRejected&&ev.getEventTime()-ev.getDownTime()<ViewConfiguration.getTapTimeout()+80){
                    int side=downX<area.getWidth()/3f?-1:downX>area.getWidth()*2f/3f?1:0;
                    if(lastTapTime>0&&side==lastTapSide&&ev.getEventTime()-lastTapTime<=ViewConfiguration.getDoubleTapTimeout()){
                        if(side==0)toggleFullscreen();
                        else if(skipTime(side*10000L))showBadge(side<0?R.drawable.ic_rewind:R.drawable.ic_forward,side<0?"−10s":"+10s");
                        lastTapTime=0;lastTapSide=0;
                    } else {lastTapTime=ev.getEventTime();lastTapSide=side;if(full)showFullscreenControls();}
                } else {lastTapTime=0;lastTapSide=0;}
                // fall through
            case MotionEvent.ACTION_CANCEL:
                area.getParent().requestDisallowInterceptTouchEvent(false);gestureActive=false;return true;
            default:return true;
        }
    }
    private void badge(boolean left,int percent){showBadge(left?R.drawable.ic_brightness:R.drawable.ic_volume,percent+"%");}
    private void showBadge(int icon,String label){
        gestureBadge.animate().setDuration(0).cancel();gestureBadge.setAlpha(1);gestureBadge.setVisibility(View.VISIBLE);
        gestureIcon.setImageResource(icon);gestureText.setText(label);
        handler.removeCallbacks(hideGesture);handler.postDelayed(hideGesture,720);
    }
    private void gesturesFade(){gestureBadge.animate().alpha(0).setDuration(230).withEndAction(this::gesturesHide).start();}
    private void gesturesHide(){if(gestureBadge!=null){gestureBadge.animate().cancel();gestureBadge.setVisibility(View.GONE);}}
    private boolean skipTime(long delta){
        if(player==null||player.getDuration()<=0||!player.isCurrentMediaItemSeekable())return false;
        player.seekTo(Math.max(0,Math.min(player.getDuration(),player.getCurrentPosition()+delta)));return true;
    }
    private void cancelRepeat(){if(repeater!=null){handler.removeCallbacks(repeater);repeater=null;}}
    private void repeatSeek(View view,long delta){
        view.setOnClickListener(SafeUi.click(v->skipTime(delta)));
        view.setOnTouchListener(SafeUi.touch(new View.OnTouchListener(){
            private boolean repeating;
            @Override public boolean onTouch(View target,MotionEvent event){
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        cancelRepeat();repeating=false;target.setPressed(true);target.getParent().requestDisallowInterceptTouchEvent(true);
                        repeater=new Runnable(){@Override public void run(){if(repeater!=this)return;repeating=true;if(skipTime(delta))handler.postDelayed(this,380);}};
                        handler.postDelayed(repeater,430);return true;
                    case MotionEvent.ACTION_MOVE: if(event.getX()<0||event.getY()<0||event.getX()>target.getWidth()||event.getY()>target.getHeight()){cancelRepeat();target.setPressed(false);}return true;
                    case MotionEvent.ACTION_UP:
                        if(target.isPressed()&&!repeating)target.performClick();
                        // fall through
                    case MotionEvent.ACTION_CANCEL:
                        cancelRepeat();target.setPressed(false);target.getParent().requestDisallowInterceptTouchEvent(false);return true;
                    default:return true;
                }
            }
        }));
    }
    private void chooseMode(String mode){ContentModes.override(mode);if(EqService.live!=null)EqService.live.apply();refresh();}
    private TextView label(String s,int size,int color){TextView t=new TextView(host);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(4),0,dp(5));return t;}
    private Button button(LinearLayout row,String text){Button b=new com.google.android.material.button.MaterialButton(host);b.setText(text);b.setAllCaps(false);b.setTextColor(MainActivity.BG);b.setBackgroundTintList(ColorStateList.valueOf(MainActivity.MINT));row.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));return b;}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private static String format(long ms){if(ms<0)return "--:--";long s=ms/1000;return s>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60):String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
}
