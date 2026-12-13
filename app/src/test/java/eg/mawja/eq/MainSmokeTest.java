package eg.mawja.eq;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
@UnstableApi
public class MainSmokeTest {
    static View find(View root,String text) {
        if(root instanceof TextView && ((TextView)root).getText().toString().contains(text))return root;
        if(root.getContentDescription()!=null&&root.getContentDescription().toString().contains(text))return root;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){View hit=find(group.getChildAt(i),text);if(hit!=null)return hit;}}
        return null;
    }
    static View requireView(View root,String name){View v=find(root,name);assertNotNull(name,v);return v;}
    static void click(View root,String name){assertTrue(name,requireView(root,name).performClick());idle();}
    static void idle(){shadowOf(Looper.getMainLooper()).idle();}
    static void choose(int item){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);d.getListView().performItemClick(null,item,item);idle();}
    static Object field(Object obj,String name)throws Exception {Field field=obj.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(obj);}
    static void step(SeekBar s){s.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT,new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));idle();}
    @Test public void missingBinderDoesNotCrashTabsOrControls() throws Exception {
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity=controller.get();idle();
            activity.showTab(R.id.tab_player);View root=activity.getWindow().getDecorView();
            assertNotNull(requireView(root,"Caesar"));
            assertFalse(((View)field(field(activity,"playerPane"),"play")).isEnabled());
            assertFalse(((SeekBar)field(field(activity,"playerPane"),"seek")).isEnabled());
            click(root,"سرعة التشغيل");choose(4);assertEquals(4,Profiles.prefs(activity).getInt("player_speed",-1));
            click(root,"اتجاه الفيديو");choose(1);assertEquals(1,activity.playerOrientation());
            click(root,"مستوى الصوت");assertNotNull(ShadowAlertDialog.getLatestAlertDialog());ShadowAlertDialog.getLatestAlertDialog().dismiss();
            SeekBar bright=(SeekBar)field(field(activity,"playerPane"),"brightnessSlider");step(bright);
            assertTrue(activity.brightness()>=4);
            click(root,"فتح ملفات");assertEquals(Intent.ACTION_OPEN_DOCUMENT,shadowOf(activity).getNextStartedActivityForResult().intent.getAction());
            click(root,"فتح المعادل");assertEquals(R.id.tab_eq,((com.google.android.material.bottomnavigation.BottomNavigationView)field(activity,"nav")).getSelectedItemId());
            click(root,"روك");assertEquals("builtin:Rock",Profiles.selected(activity,Route.current(activity.getSystemService(android.media.AudioManager.class)).key));
            SeekBar strength=(SeekBar)field(activity,"intensitySlider");strength.setProgress(50);step(strength);
            assertTrue(Profiles.intensity(activity,Route.current(activity.getSystemService(android.media.AudioManager.class)).key,"builtin:Rock")<100);
            controller.pause().stop().restart().start().resume();idle();
            activity.showTab(R.id.tab_player);assertNotNull(find(activity.getWindow().getDecorView(),"فتح ملفات"));
        }
    }
    @org.robolectric.annotation.Implements(android.net.wifi.WifiManager.class)
    public static class PowerOnlyWifiShadow {
        @org.robolectric.annotation.Implementation
        protected static void __staticInitializer__(){}
    }
    @Test @Config(sdk=32, shadows={MainSmokeTest.PowerOnlyWifiShadow.class}) public void realLocalServiceBinderAndPlaybackNavigation() throws Exception {
        ServiceController<PlaybackService> service=Robolectric.buildService(PlaybackService.class).create();
        Intent local=new Intent(RuntimeEnvironment.getApplication(),PlaybackService.class).setAction(PlaybackService.BIND);
        PlaybackService.LocalBinder binder=(PlaybackService.LocalBinder)service.get().onBind(local);
        assertNotNull(binder.player());
        shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(new ComponentName(RuntimeEnvironment.getApplication(),PlaybackService.class),binder);
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=controller.get();idle();Object pane=field(a,"playerPane");assertSame(binder.player(),field(pane,"player"));
            android.media.AudioManager am=a.getSystemService(android.media.AudioManager.class);int phone=am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
            a.showVolume();press(dialog(),AlertDialog.BUTTON_POSITIVE);
            ((PlayerPane)pane).setPlaybackVolume(6);assertEquals(.4f,binder.player().getVolume(),.001f);assertEquals(phone,am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));
            binder.player().setMediaItem(MediaItem.fromUri(Uri.parse("content://test/clip.mp3")));idle();
            View play=(View)field(pane,"play");assertTrue(play.isEnabled());play.performClick();idle();
            assertTrue(binder.player().getPlayWhenReady());
            play.performClick();idle();assertFalse(binder.player().getPlayWhenReady());
            a.showTab(R.id.tab_eq);a.showTab(R.id.tab_player);assertSame(binder.player(),field(pane,"player"));
            controller.pause().stop();assertNull(field(pane,"player"));
            assertNotNull(binder.player());
        } finally {service.destroy();}
    }
    private void assertLanguage(MainActivity a,boolean english)throws Exception {
        com.google.android.material.bottomnavigation.BottomNavigationView bar=(com.google.android.material.bottomnavigation.BottomNavigationView)field(a,"nav");
        assertEquals(english?"Player":"المشغّل",bar.getMenu().findItem(R.id.tab_player).getTitle().toString());
        assertEquals(english?"EQ":"المعادل",bar.getMenu().findItem(R.id.tab_eq).getTitle().toString());
        assertEquals(english?"en":"ar",a.getResources().getConfiguration().getLocales().get(0).getLanguage());
        a.showTab(R.id.tab_player);assertNotNull(find(a.getWindow().getDecorView(),english?"Open files":"فتح ملفات"));
        a.showTab(R.id.tab_eq);Object chips=field(a,"genres");
        assertEquals(english?"Rock":"روك",((TextView)((ViewGroup)chips).getChildAt(1)).getText().toString());
        assertNotNull(find(a.getWindow().getDecorView(),english?"Effect intensity":"قوة التأثير"));
        a.showTab(R.id.tab_settings);assertNotNull(find(a.getWindow().getDecorView(),english?"Theme and colors":"الألوان والمظهر"));
    }
    @Test public void settingsLanguageChangesEntireUiAndSurvivesRecreate()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=c.get();assertLanguage(a,false);
            click(a.getWindow().getDecorView(),"اللغة");choose(1);
            c.recreate();idle();assertLanguage(c.get(),true);
            c.recreate();idle();assertLanguage(c.get(),true);
            click(c.get().getWindow().getDecorView(),"Language");choose(0);
            c.recreate();idle();assertLanguage(c.get(),false);
            c.recreate();idle();assertLanguage(c.get(),false);
        }
    }
    @Test public void playerOrientationOptionsApplyPersistAndRestorePreviousPolicy()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=c.get();View root=a.getWindow().getDecorView();
            int unspecified=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
            assertEquals(unspecified,a.getRequestedOrientation());
            click(root,"اتجاه الفيديو");choose(1);assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,a.getRequestedOrientation());
            click(root,"اتجاه الفيديو");choose(2);assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
            a.showTab(R.id.tab_settings);assertEquals(unspecified,a.getRequestedOrientation());
            c.recreate();idle();a=c.get();assertEquals(2,a.playerOrientation());assertEquals(unspecified,a.getRequestedOrientation());
            a.showTab(R.id.tab_player);assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
            root=a.getWindow().getDecorView();click(root,"اتجاه الفيديو");choose(0);assertEquals(unspecified,a.getRequestedOrientation());
            a.showTab(R.id.tab_eq);assertEquals(unspecified,a.getRequestedOrientation());
        }
    }
    static void touch(View v,int code,float x,float y,long down,long when){
        android.view.MotionEvent e=android.view.MotionEvent.obtain(down,when,code,x,y,0);v.dispatchTouchEvent(e);e.recycle();
    }
    static void press(AlertDialog d,int which){assertTrue(d.getButton(which).performClick());idle();}
    static AlertDialog dialog(){return ShadowAlertDialog.getLatestAlertDialog();}
    static View visible(View root,String text){
        if(root.getVisibility()!=View.VISIBLE)return null;
        if(root instanceof TextView&&((TextView)root).getText().toString().equals(text))return root;
        if(root.getContentDescription()!=null&&root.getContentDescription().toString().equals(text))return root;
        if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=visible(g.getChildAt(i),text);if(v!=null)return v;}}
        return null;
    }
    static void tap(View root,String label){View v=visible(root,label);assertNotNull(label,v);assertTrue(label,v.performClick());idle();}
    @Test public void eqPresetsAllBandsCustomAndModeDialogs()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();ContentModes.override(null);a.showTab(R.id.tab_eq);View root=a.getWindow().getDecorView();
            String key=Route.current(a.getSystemService(android.media.AudioManager.class)).key;
            ViewGroup chips=(ViewGroup)field(a,"genres");int i=0;
            for(java.util.Map.Entry<String,int[]> e:Profiles.BUILT_IN.entrySet()){
                assertTrue(chips.getChildAt(i++).performClick());assertEquals(Profiles.builtin(e.getKey()),Profiles.selected(a,key));assertArrayEquals(e.getValue(),Profiles.load(a,key));
            }
            tap(root,"إعادة ضبط الترددات");assertArrayEquals(new int[11],Profiles.load(a,key));
            SeekBar[] bands=(SeekBar[])field(a,"sliders");for(i=0;i<bands.length;i++){step(bands[i]);assertNotEquals(0,Profiles.load(a,key)[i]);}
            tap(root,"حفظ إعداد");AlertDialog save=dialog();press(save,AlertDialog.BUTTON_POSITIVE);assertTrue(save.isShowing());
            android.widget.EditText name=findType(save.getWindow().getDecorView(),android.widget.EditText.class);assertNotNull(name);name.setText("Test curve");
            press(save,AlertDialog.BUTTON_POSITIVE);assertNotNull(Profiles.custom(a,key).get("Test curve"));
            tap(root,"إعداداتي");choose(Profiles.BUILT_IN.size());assertEquals(Profiles.personal("Test curve"),Profiles.selected(a,key));
            tap(root,"حفظ إعداد");save=dialog();findType(save.getWindow().getDecorView(),android.widget.EditText.class).setText("Test curve");press(save,AlertDialog.BUTTON_POSITIVE);
            press(dialog(),AlertDialog.BUTTON_POSITIVE);assertNotNull(Profiles.custom(a,key).get("Test curve"));
            tap(root,"إعداداتي");press(dialog(),AlertDialog.BUTTON_NEUTRAL);choose(0);press(dialog(),AlertDialog.BUTTON_POSITIVE);assertFalse(Profiles.custom(a,key).containsKey("Test curve"));
            for(String mode:ContentModes.NAMES){tap(root,a.modeAr(mode));assertEquals(mode,ContentModes.manual());}
            tap(root,"إلغاء اختيار الوضع");assertNull(ContentModes.manual());
            int[] defaultCurve=ContentModes.curve(a,"Video");tap(root,"تعديل الأوضاع");choose(0);choose(1);
            SeekBar amount=findType(dialog().getWindow().getDecorView(),SeekBar.class);amount.setProgress(37);press(dialog(),AlertDialog.BUTTON_POSITIVE);assertEquals(37,ContentModes.intensity(a,"Video"));
            tap(root,"تعديل الأوضاع");choose(0);press(dialog(),AlertDialog.BUTTON_NEUTRAL);assertArrayEquals(defaultCurve,ContentModes.curve(a,"Video"));
            ((View)field(a,"master")).performClick();idle();assertNotNull(shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService());
        }finally{ContentModes.override(null);}
    }
    static <T> T findType(View root,Class<T> type){if(type.isInstance(root))return type.cast(root);if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){T v=findType(g.getChildAt(i),type);if(v!=null)return v;}}return null;}
    @Test public void settingsRowsAndHearingIntro()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.showTab(R.id.tab_settings);View root=a.getWindow().getDecorView();
            boolean old=Profiles.auto(a);((View)field(a,"autoSwitch")).performClick();assertEquals(!old,Profiles.auto(a));
            a.setBrightness(42);tap(root,"استخدم سطوع الموبايل");assertEquals(-1,a.brightness());
            tap(root,"عن التطبيق");assertTrue(dialog().isShowing());assertNotNull(find(dialog().getWindow().getDecorView(),"3.1"));press(dialog(),AlertDialog.BUTTON_POSITIVE);
            tap(root,"اختبار السمع");assertEquals(HearingActivity.class.getName(),shadowOf(a).getNextStartedActivity().getComponent().getClassName());
            tap(root,"الألوان والمظهر");choose(6);assertTrue(Appearance.light(a));assertEquals(2,Appearance.accent(a));
        }
        try(ActivityController<HearingActivity> c=Robolectric.buildActivity(HearingActivity.class).setup()){
            HearingActivity a=c.get();View root=a.getWindow().getDecorView();
            tap(root,"ابدأ الاختبار");assertNotNull(find(root,"وصل سماعة واحدة"));tap(root,"ارجع للمعادل");assertTrue(a.isFinishing());
        }
    }
    @Test public void playerSeekButtonsGesturesVolumeAndModeWithControlledTimeline()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();ContentModes.override(null);Object pane=field(a,"playerPane");View root=a.getWindow().getDecorView();
            java.util.concurrent.atomic.AtomicLong position=new java.util.concurrent.atomic.AtomicLong(60000);java.util.concurrent.atomic.AtomicInteger queue=new java.util.concurrent.atomic.AtomicInteger(1);
            java.util.concurrent.atomic.AtomicBoolean play=new java.util.concurrent.atomic.AtomicBoolean();
            MediaItem item=MediaItem.fromUri(Uri.parse("content://test/simulated.mp4"));
            androidx.media3.exoplayer.ExoPlayer fake=(androidx.media3.exoplayer.ExoPlayer)java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{androidx.media3.exoplayer.ExoPlayer.class},(p,m,args)->{
                switch(m.getName()){
                    case "getCurrentMediaItem":return queue.get()<0?null:item;
                    case "getCurrentPosition":return position.get();case "getDuration":return 180000L;
                    case "getCurrentMediaItemIndex":return queue.get();case "getMediaItemCount":return 3;
                    case "getCurrentTracks":return androidx.media3.common.Tracks.EMPTY;
                    case "getVideoSize":return androidx.media3.common.VideoSize.UNKNOWN;
                    case "hasPreviousMediaItem":return queue.get()>0;case "hasNextMediaItem":return queue.get()<2;
                    case "isCurrentMediaItemSeekable":return true;
                    case "getPlaybackState":return androidx.media3.common.Player.STATE_READY;
                    case "getPlayWhenReady":return play.get();case "play":play.set(true);return null;case "pause":case "stop":play.set(false);return null;
                    case "clearMediaItems":queue.set(-1);return null;
                    case "seekToPreviousMediaItem":queue.decrementAndGet();return null;case "seekToNextMediaItem":queue.incrementAndGet();return null;
                    case "seekTo":position.set((Long)args[args.length-1]);return null;
                    default:return null;
                }
            });
            Field f=pane.getClass().getDeclaredField("player");f.setAccessible(true);f.set(pane,fake);a.showTab(R.id.tab_player);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(450));
            ((View)field(pane,"forward")).performClick();assertEquals(70000,position.get());((View)field(pane,"back")).performClick();assertEquals(60000,position.get());
            ((View)field(pane,"forward30")).performClick();assertEquals(90000,position.get());((View)field(pane,"back30")).performClick();assertEquals(60000,position.get());
            ((View)field(pane,"next")).performClick();assertEquals(2,queue.get());((View)field(pane,"previous")).performClick();assertEquals(1,queue.get());
            SeekBar seek=(SeekBar)field(pane,"seek");long before=position.get();step(seek);assertNotEquals(before,position.get());
            View jump=(View)field(pane,"forward");jump.layout(0,0,75,65);long now=android.os.SystemClock.uptimeMillis();before=position.get();
            touch(jump,0,20,20,now,now);shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(820));touch(jump,1,20,20,now,now+820);assertTrue(position.get()>=before+20000);
            ViewGroup box=(ViewGroup)field(pane,"videoBox");View area=box.getChildAt(box.getChildCount()-1);area.layout(0,0,300,180);
            now=android.os.SystemClock.uptimeMillis();before=position.get();touch(area,0,275,80,now,now);touch(area,1,275,80,now,now+25);touch(area,0,275,80,now+130,now+130);touch(area,1,275,80,now+130,now+155);assertEquals(before+10000,position.get());
            now+=500;touch(area,0,20,80,now,now);touch(area,1,20,80,now,now+25);touch(area,0,20,80,now+130,now+130);touch(area,1,20,80,now+130,now+155);assertEquals(before,position.get());
            now+=500;touch(area,0,20,120,now,now);touch(area,2,20,70,now,now+30);touch(area,1,20,70,now,now+50);assertTrue(a.brightness()>50);
            android.media.AudioManager audio=a.getSystemService(android.media.AudioManager.class);audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,4,0);
            PlaybackVolume.set(a,5);
            now+=500;touch(area,0,275,120,now,now);touch(area,2,275,75,now,now+30);touch(area,1,275,75,now,now+50);assertTrue(PlaybackVolume.get(a)>5);
            SeekBar volume=(SeekBar)field(pane,"volumeSlider");PlaybackVolume.set(a,5);shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(450));step(volume);assertNotEquals(5,PlaybackVolume.get(a));
            a.showVolume();int level=PlaybackVolume.get(a);assertTrue(((View)field(a,"minus")).performClick());assertEquals(level-1,PlaybackVolume.get(a));assertTrue(((View)field(a,"plus")).performClick());assertEquals(level,PlaybackVolume.get(a));press(dialog(),AlertDialog.BUTTON_POSITIVE);
            assertEquals(4,audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));
            for(String mode:ContentModes.NAMES){tap(root,a.modeAr(mode));assertEquals(mode,ContentModes.manual());}tap(root,"إلغاء اختيار الوضع");assertNull(ContentModes.manual());
            ((View)field(pane,"stopPlayback")).performClick();assertEquals(-1,queue.get());
        }finally{ContentModes.override(null);}
    }
    @Test public void hearingControlsRecordSkipAndSaveWithSimulatedResponses()throws Exception {
        try(ActivityController<HearingActivity> c=Robolectric.buildActivity(HearingActivity.class).setup()){
            HearingActivity a=c.get();View root=a.getWindow().getDecorView();
            android.media.AudioManager audio=a.getSystemService(android.media.AudioManager.class);
            audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,3,0);
            set(a,"route",Route.current(audio));set(a,"fixedVolume",3);set(a,"running",true);set(a,"band",0);
            java.util.Arrays.fill((int[])field(a,"thresholds"),HearingFit.MISSING);
            java.lang.reflect.Method newBand=HearingActivity.class.getDeclaredMethod("newBand");newBand.setAccessible(true);newBand.invoke(a);
            View primary=(View)field(a,"primary"), heard=(View)field(a,"heard"), skip=(View)field(a,"skip");
            assertTrue(primary.isEnabled());assertFalse(heard.isEnabled());skip.performClick();assertEquals(1,field(a,"band"));
            int[] responses={-52,-47,-42,-32};
            for(int level:responses){set(a,"db",level);set(a,"answered",true);heard.performClick();}
            assertEquals(5,field(a,"band"));skip.performClick();
            assertNotNull(find(root,"إعداد المعادل المقترح"));primary.performClick();
            assertNotNull(Profiles.custom(a,Route.current(audio).key).get("My hearing"));assertTrue(a.isFinishing());
        }
    }
    static void set(Object obj,String name,Object value)throws Exception {Field f=obj.getClass().getDeclaredField(name);f.setAccessible(true);f.set(obj,value);}
    @Test public void fullscreenAndSubtitleSettingsWork()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.showTab(R.id.tab_player);Object pane=field(a,"playerPane");View root=a.getWindow().getDecorView();
            tap(root,"الترجمة");choose(2);choose(2);assertEquals(2,Profiles.prefs(a).getInt("caption_size",-1));
            tap(root,"الترجمة");choose(3);choose(1);assertTrue(Profiles.prefs(a).getBoolean("caption_top",false));
            tap(root,"الترجمة");choose(1);assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,shadowOf(a).getNextStartedActivityForResult().intent.getAction());
            tap(root,"ملء الشاشة");assertEquals(View.VISIBLE,a.fullscreenHost().getVisibility());
            a.onBackPressed();assertEquals(View.GONE,a.fullscreenHost().getVisibility());
            ViewGroup video=(ViewGroup)field(pane,"videoBox");View target=video.getChildAt(video.getChildCount()-1);target.layout(0,0,300,180);
            long n=android.os.SystemClock.uptimeMillis();touch(target,0,150,80,n,n);touch(target,1,150,80,n,n+20);touch(target,0,150,80,n+120,n+120);touch(target,1,150,80,n+120,n+150);
            assertEquals(View.VISIBLE,a.fullscreenHost().getVisibility());
            a.showTab(R.id.tab_settings);assertEquals(View.GONE,a.fullscreenHost().getVisibility());
        }
    }
    @Test public void mediaLibraryLaunchesSafAndDisplaysLocalProgress()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();Uri uri=Uri.parse("content://example/video.mp4");
            LocalLibrary.recent(a,new LocalLibrary.Recent(uri,"My video",false,15000,50000),false);
            a.showTab(R.id.tab_library);View root=a.getWindow().getDecorView();assertNotNull(find(root,"الفيديوهات"));assertNotNull(find(root,"My video"));
            tap(root,"أضف مجلد");assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,shadowOf(a).getNextStartedActivityForResult().intent.getAction());
            LocalLibrary.Recent r=LocalLibrary.recents(a).get(0);assertEquals(15000,r.position);assertEquals(50000,r.duration);
            tap(root,"اختيارات الملف");choose(2);assertTrue(LocalLibrary.recents(a).isEmpty());
        }
    }
    @Test @Config(sdk=32, shadows={MainSmokeTest.PowerOnlyWifiShadow.class}) public void queueEditsAndRestartAndFullscreenSeek()throws Exception {
        ServiceController<PlaybackService> service=Robolectric.buildService(PlaybackService.class).create();
        Intent intent=new Intent(RuntimeEnvironment.getApplication(),PlaybackService.class).setAction(PlaybackService.BIND);
        PlaybackService.LocalBinder binder=(PlaybackService.LocalBinder)service.get().onBind(intent);
        shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(new ComponentName(RuntimeEnvironment.getApplication(),PlaybackService.class),binder);
        MediaItem first=MediaItem.fromUri(Uri.parse("content://fake/a.mp3"));
        MediaItem second=MediaItem.fromUri(Uri.parse("content://fake/b.mp3"));
        binder.player().setMediaItems(java.util.Arrays.asList(first,second));idle();
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.showTab(R.id.tab_player);idle();Object pane=field(a,"playerPane");View root=a.getWindow().getDecorView();
            tap(root,"أضف ملفات");assertEquals(Intent.ACTION_OPEN_DOCUMENT,shadowOf(a).getNextStartedActivityForResult().intent.getAction());
            tap(root,"أضف مجلد");assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,shadowOf(a).getNextStartedActivityForResult().intent.getAction());
            ViewGroup queue=(ViewGroup)field(pane,"queueRows");assertEquals(2,queue.getChildCount());
            tap(queue.getChildAt(1),"اختيارات عنصر القائمة");choose(0);assertEquals(second,binder.player().getMediaItemAt(0));
            tap(queue.getChildAt(1),"اختيارات عنصر القائمة");choose(1);assertEquals(1,binder.player().getMediaItemCount());
            tap(root,"ملء الشاشة");assertNotNull(field(pane,"fullSeek"));a.onBackPressed();assertNull(field(pane,"fullSeek"));
            assertEquals(second.localConfiguration.uri,QueueStore.load(a).items.get(0).localConfiguration.uri);
        }finally{service.destroy();}
        ServiceController<PlaybackService> restored=Robolectric.buildService(PlaybackService.class).create();
        try{PlaybackService.LocalBinder again=(PlaybackService.LocalBinder)restored.get().onBind(intent);assertEquals(1,again.player().getMediaItemCount());assertFalse(again.player().getPlayWhenReady());}finally{restored.destroy();}
    }
    @Test public void folderSortKeepsDirectoriesFirst(){
        java.util.List<LocalLibrary.Entry> files=new java.util.ArrayList<>();Uri uri=Uri.parse("content://fake");
        files.add(new LocalLibrary.Entry(uri,"Z.wav","audio/wav","Z",5,3));files.add(new LocalLibrary.Entry(uri,"B.mp4","video/mp4","B",1,200));
        files.add(new LocalLibrary.Entry(uri,"A.mp3","audio/mpeg","A",20,50));files.add(new LocalLibrary.Entry(uri,"F","vnd.android.document/directory","F",1,0));
        LibraryPane.sortFiles(files,0);assertEquals("A",files.get(1).id);
        LibraryPane.sortFiles(files,1);assertEquals("A",files.get(1).id);
        LibraryPane.sortFiles(files,2);assertEquals("B",files.get(1).id);assertTrue(files.get(0).folder());
    }
    @Test public void brightnessOnlyOverridesPlayerWindowAndComesBack()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.showTab(R.id.tab_player);a.setBrightness(22);assertEquals(.22f,a.getWindow().getAttributes().screenBrightness,.001f);
            tap(a.getWindow().getDecorView(),"ملء الشاشة");assertEquals(.22f,a.getWindow().getAttributes().screenBrightness,.001f);a.onBackPressed();
            for(int tab:new int[]{R.id.tab_library,R.id.tab_eq,R.id.tab_settings}){a.showTab(tab);assertEquals(-1f,a.getWindow().getAttributes().screenBrightness,.001f);}
            c.recreate();idle();a=c.get();assertEquals(-1f,a.getWindow().getAttributes().screenBrightness,.001f);
            a.showTab(R.id.tab_player);assertEquals(.22f,a.getWindow().getAttributes().screenBrightness,.001f);
        }
    }
    @Test public void settingsDrawerArrowsAndBack()throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.setBrightness(22);View root=a.getWindow().getDecorView();
            tap(root,"افتح الإعدادات");assertTrue(a.settingsOpen());
            androidx.drawerlayout.widget.DrawerLayout d=(androidx.drawerlayout.widget.DrawerLayout)field(a,"drawer");
            View panel=(View)field(a,"settingsTab");
            assertEquals(android.view.Gravity.LEFT,((androidx.drawerlayout.widget.DrawerLayout.LayoutParams)panel.getLayoutParams()).gravity);
            assertEquals(-1f,a.getWindow().getAttributes().screenBrightness,.001f);
            a.onBackPressed();assertFalse(a.settingsOpen());assertEquals(.22f,a.getWindow().getAttributes().screenBrightness,.001f);
            a.showTab(R.id.tab_settings);assertTrue(a.settingsOpen());
            tap(panel,"اقفل الإعدادات");assertFalse(a.settingsOpen());assertNotNull(d);
        }
    }
    @Test public void throwingControlShowsToast() {
        View v=new View(RuntimeEnvironment.getApplication());v.setOnClickListener(SafeUi.click(view->{throw new IllegalStateException("test failure");}));
        assertTrue(v.performClick());assertNotNull(ShadowToast.getTextOfLatestToast());
    }
}
