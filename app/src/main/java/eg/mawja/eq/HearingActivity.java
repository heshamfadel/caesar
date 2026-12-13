package eg.mawja.eq;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.*;
import java.util.Arrays;

public final class HearingActivity extends LocalizedActivity {

    private static final int RATE=48000;
    private static final AudioAttributes ATTR=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final int[] thresholds=new int[HearingFit.HZ.length];
    private AudioManager audio;
    private AudioFocusRequest focus;
    private AudioTrack track;
    private Route route;
    private int fixedVolume, band, db;
    private boolean running, waiting, answered;
    private LinearLayout layout;
    private TextView heading, instruction, feedback;
    private Button primary, heard, skip, cancel;
    private final Runnable guard=new Runnable(){@Override public void run(){
        if(running&&check())handler.postDelayed(this,100);
    }};
    private final Runnable toneEnd=()->{closeTrack();if(running&&check()) {waiting=false;answered=true;controls();}};
    private final AudioDeviceCallback devices=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d){if(running)check();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d){if(running)check();}
    };
    @Override protected void onCreate(Bundle state) {
        Appearance.apply(this);
        super.onCreate(state); setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio=getSystemService(AudioManager.class); build(); welcome("");
    }
    @Override protected void onStart(){super.onStart();if(audio!=null)try{audio.registerAudioDeviceCallback(devices,handler);}catch(RuntimeException ignored){}}
    @Override protected void onStop(){if(running)abort(t("The test stopped because you left this screen."));if(audio!=null)try{audio.unregisterAudioDeviceCallback(devices);}catch(RuntimeException ignored){}super.onStop();}
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if(running && event.getKeyCode()==KeyEvent.KEYCODE_VOLUME_UP) return true;
        return super.dispatchKeyEvent(event);
    }
    private void build() {
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(MainActivity.BG);
        layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setLayoutDirection(Language.english(this)?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL);layout.setPadding(dp(22),dp(22),dp(22),dp(22));scroll.addView(layout);setContentView(scroll);
        text(getString(R.string.app_name)+t("  /  OPTIONAL"),11,MainActivity.MINT,true);
        heading=text(t("Test my hearing"),28,MainActivity.TEXT,true);
        instruction=text("",16,MainActivity.TEXT,false);
        feedback=text("",14,MainActivity.SUB,false);feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        primary=button(t("Start test"),true);heard=button(t("I hear it"),true);skip=button(t("Skip this band"),false);cancel=button(t("Back to EQ"),false);
        cancel.setOnClickListener(SafeUi.click(v->finish()));
    }
    private void welcome(String note) {
        heading.setText(t("Test my hearing"));
        instruction.setText(t("Use headphones in a quiet place. Pause music and set media volume to a low, comfortable level before starting. Keep the volume, headphones and ANC mode the same during the test. Stop if anything feels uncomfortable.\n\nThis compares which pitches you notice with these headphones. It is not a medical hearing test and cannot measure hearing loss. The EQ will turn off for the test; you can turn it back on afterward."));
        feedback.setText(note);primary.setText(t("Start test"));primary.setOnClickListener(SafeUi.click(v->begin()));primary.setEnabled(true);
        heard.setVisibility(View.GONE);skip.setVisibility(View.GONE);cancel.setText(t("Back to EQ"));
    }
    private static boolean headphones(Route route) {
        return route.key.startsWith("wired:")||route.key.startsWith("bluetooth:")||route.key.startsWith("usb:");
    }
    private void begin() {
        if(audio==null){welcome(t("Audio is not available on this device."));return;}
        route=Route.current(audio);
        if(!headphones(route)){welcome(t("Connect one pair of headphones and select it as the media output first."));return;}
        fixedVolume=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if(fixedVolume<=0||fixedVolume>Math.max(1,max*35/100)) { welcome(t("Use a low, nonzero media volume, around one-third or less. Don't raise it to chase a tone."));return; }
        if(EqService.live!=null)stopService(new Intent(this,EqService.class));
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE).setAudioAttributes(ATTR)
            .setOnAudioFocusChangeListener(change->{ if(change<0 && running)abort(t("Another app took over audio. Pause other audio and start again.")); },handler).build();
        try {
            if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {abort(t("Could not reserve audio. Pause other audio and start again."));return;}
        } catch(RuntimeException e){abort(t("Could not start test audio on this device."));return;}
        running=true;band=0;Arrays.fill(thresholds,HearingFit.MISSING);newBand();handler.post(guard);
    }
    private boolean check() {
        try {
            if(audio.getStreamVolume(AudioManager.STREAM_MUSIC)!=fixedVolume) {abort(t("Media volume changed; start again at a steady low volume."));return false;}
            if(!route.key.equals(Route.current(audio).key)){abort(t("The audio output changed. Reconnect the headphones and start again."));return false;}
            if(track!=null){
                AudioDeviceInfo actual=track.getRoutedDevice();
                if(actual!=null && !route.key.equals(Route.from(actual,false).key)){
                    abort(t("The test tone was routed to a different output. Select your headphones and try again."));return false;
                }
            }
        }catch(RuntimeException e){abort(t("Could not verify the current audio output."));return false;}
        return true;
    }
    private void newBand() {
        waiting=false;answered=false;db=HearingFit.FLOOR;
        heading.setText(String.format(java.util.Locale.ROOT,t("Band %d of %d"),band+1,HearingFit.HZ.length));
        instruction.setText(String.format(java.util.Locale.ROOT,t("%d Hz\nTap to play a short tone, then choose whether you heard it."),HearingFit.HZ[band]));
        heard.setVisibility(View.VISIBLE);skip.setVisibility(View.VISIBLE);cancel.setText(t("Cancel test"));
        primary.setOnClickListener(SafeUi.click(v-> {
            if(!running||waiting)return;
            if(answered&&db==HearingFit.CAP){advance(HearingFit.MISSING);return;}
            if(answered)db+=HearingFit.STEP;
            play();
        }));
        heard.setOnClickListener(SafeUi.click(v->{if(running&&answered&&!waiting&&check())advance(db);}));
        skip.setOnClickListener(SafeUi.click(v->{if(running&&check())advance(HearingFit.MISSING);}));
        controls();
    }
    private void controls() {
        primary.setEnabled(!waiting);heard.setEnabled(answered&&!waiting);skip.setEnabled(!waiting);
        primary.setText(waiting?t("Playing tone…"): !answered?t("Play quiet tone"):db==HearingFit.CAP?t("Didn't hear it · next band"):t("Didn't hear it · next level"));
        feedback.setText(waiting?t("Listen without changing the volume."):!answered?t("Starts at the quietest step for every band."):db==HearingFit.CAP?t("This is the loudest step. If you missed it, move on without turning up the volume."):t("If you heard the tone, tap I hear it."));
    }
    private void play() {
        if(!check())return;
        waiting=true;answered=false;controls();
        short[] data=HearingFit.pcm(HearingFit.HZ[band],db,RATE);
        try {
            track=new AudioTrack.Builder().setAudioAttributes(ATTR).setAudioFormat(new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.length*2).build();
            if(track.getState()==AudioTrack.STATE_UNINITIALIZED || track.write(data,0,data.length)!=data.length)
                throw new IllegalStateException("Could not load tone");
            track.addOnRoutingChangedListener((android.media.AudioRouting.OnRoutingChangedListener)router->{if(running)check();},handler);
            track.play();
            handler.postDelayed(toneEnd,1050);
        }catch(RuntimeException e){abort(t("This phone could not play the test tone. No result was saved."));}
    }
    private void advance(int value) {
        thresholds[band]=value;
        if(++band==thresholds.length){finishTest();return;}
        newBand();
    }
    private void finishTest() {
        end();
        int[] result=HearingFit.curve(thresholds);
        if(result==null){welcome(t("At least 4 tones need an audible response. No preset was saved. Don't raise the volume to finish."));return;}
        final String key=route.key;
        heading.setText(t("Your EQ suggestion"));
        instruction.setText(t("This curve nudges harder-to-hear test bands up and easier ones down. It describes this headphone setup, not your hearing health. Changes are limited to +6 / −3 dB; unmeasured bands are left flat."));
        feedback.setText(HearingFit.count(thresholds)+t(" of 6 pitches heard. You can save the curve without applying it."));
        heard.setVisibility(View.GONE);skip.setVisibility(View.GONE);cancel.setText(t("Back without saving"));
        primary.setText(t("Save My hearing"));primary.setEnabled(true);
        primary.setOnClickListener(SafeUi.click(v->{
            String existing=Profiles.custom(this,key).keySet().stream().filter(s->s.equalsIgnoreCase("My hearing")).findFirst().orElse(null);
            if(existing==null)save(key,"My hearing",result);
            else new AlertDialog.Builder(this).setTitle(t("Replace My hearing?")).setMessage(t("This replaces the saved suggestion for the tested output. It does not change the current EQ."))
                .setNegativeButton(t("Keep old preset"),null).setPositiveButton(t("Replace"),(d,w)->{save(key,existing,result);}).show();
        }));
    }
    private void save(String key,String name,int[] result) {
        Profiles.savePreset(this,key,name,result);
        Toast.makeText(this,t("Saved. Choose My hearing in Presets to apply it."),Toast.LENGTH_LONG).show();finish();
    }
    private void abort(String note) {end();welcome(note);}
    private void end() {
        running=false;handler.removeCallbacks(guard);handler.removeCallbacks(toneEnd);closeTrack();
        if(audio!=null&&focus!=null)try{audio.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}focus=null;
    }
    private void closeTrack() {if(track!=null){AudioTrack old=track;track=null;try{old.stop();}catch(RuntimeException ignored){}try{old.release();}catch(RuntimeException ignored){}}}
    @Override protected void onDestroy(){end();super.onDestroy();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(14);layout.addView(t,p);return t;
    }
    private Button button(String s,boolean filled) {
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(filled?MainActivity.BG:MainActivity.TEXT);
        if(filled)b.setBackgroundTintList(ColorStateList.valueOf(MainActivity.MINT));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));p.bottomMargin=dp(5);layout.addView(b,p);return b;
    }
}
