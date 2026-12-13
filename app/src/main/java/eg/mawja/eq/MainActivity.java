package eg.mawja.eq;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@androidx.media3.common.util.UnstableApi
public final class MainActivity extends LocalizedActivity {
    static int BG=Color.rgb(16,19,24), SURFACE=Color.rgb(26,32,40), TEXT=Color.rgb(242,247,247),
        SUB=Color.rgb(179,195,204), MINT=Color.rgb(120,228,191), AMBER=Color.rgb(255,205,127);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private Route route;
    private int[] values=new int[Profiles.N+1];
    private final SeekBar[] sliders=new SeekBar[Profiles.N+1];
    private final TextView[] numbers=new TextView[Profiles.N+1];
    private TextView routeName,status,volumeLevel,intensityLabel;
    private Button backToAuto;
    private TextView modeStatus;
    private Switch autoSwitch;
    private Button minus,plus;
    private SeekBar intensitySlider;
    private String selected="manual";
    private LinearLayout ancCard;
    private Switch master;
    private Button choose,save;
    private ImageButton reset;
    private PlayerPane playerPane;
    private LibraryPane libraryPane;
    private View libraryTab;
    private androidx.drawerlayout.widget.DrawerLayout drawer;
    private ImageButton settingsArrow;
    private boolean settingsShown;
    private View playerTab,eqTab,settingsTab;
    private com.google.android.material.bottomnavigation.BottomNavigationView nav;
    private com.google.android.material.chip.ChipGroup genres;
    private boolean drawing,starting;
    private boolean restoringTab;
    private FrameLayout appFrame,fullFrame;
    private LinearLayout mainColumn;
    private int activeTab=0,previousOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private final Runnable callback=this::refresh;
    private final Runnable push=()->{ if(EqService.live!=null)EqService.live.apply(); };
    private final Runnable refreshTick=new Runnable(){@Override public void run(){refresh();handler.postDelayed(this,1500);}};
    private final AudioDeviceCallback devices=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] list){refresh();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] list){refresh();}
    };
    @Override public void onCreate(Bundle state){
        Appearance.apply(this);
        super.onCreate(state);
        previousOrientation=state==null?getRequestedOrientation():state.getInt("previous_orientation",android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio=getSystemService(AudioManager.class);
        build();restoringTab=state!=null;showTab(state==null?R.id.tab_player:state.getInt("tab",R.id.tab_player));restoringTab=false;if(state!=null&&state.getBoolean("drawer_open"))openSettings(false);refresh();
    }
    @Override protected void onStart(){super.onStart(); EqService.refreshUi=callback;
        if(audio!=null)try{audio.registerAudioDeviceCallback(devices,handler);}catch(RuntimeException ignored){}
        handler.post(refreshTick);playerPane.start();
    }
    @Override protected void onStop(){
        if(EqService.refreshUi==callback)EqService.refreshUi=null;
        if(audio!=null)try{audio.unregisterAudioDeviceCallback(devices);}catch(RuntimeException ignored){}
        handler.removeCallbacks(refreshTick);playerPane.stop();super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putInt("tab",activeTab);b.putBoolean("drawer_open",settingsShown);b.putInt("previous_orientation",previousOrientation);super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){if(playerPane!=null)playerPane.destroy();if(libraryPane!=null)libraryPane.destroy();handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override protected void onActivityResult(int rq,int rc,Intent data){super.onActivityResult(rq,rc,data);if(rq==LibraryPane.ADD){if(rc==RESULT_OK)libraryPane.addFolder(data);return;}playerPane.onActivityResult(rq,rc,data);}
    void showTab(int id){if(id==R.id.tab_settings){openSettings(false);return;}if(settingsShown)closeSettings(false);if(nav.getSelectedItemId()!=id)nav.setSelectedItemId(id);switchTab(id);}
    boolean settingsOpen(){return settingsShown;}
    private void closeSettings(boolean animate){if(drawer!=null){drawer.closeDrawer(settingsTab,animate);setSettingsShown(false);}}
    private void openSettings(boolean animate){if(drawer!=null){drawer.openDrawer(settingsTab,animate);setSettingsShown(true);}}
    private void setSettingsShown(boolean open){
        settingsShown=open;restoreBrightness();applyPlayerOrientation();
        if(settingsArrow!=null)IconButtons.update(settingsArrow,open?R.drawable.ic_drawer_close:R.drawable.ic_drawer_open,open?(Language.english(this)?"Close settings":"اقفل الإعدادات"):(Language.english(this)?"Open settings":"افتح الإعدادات"));
    }
    private void switchTab(int id){
        if(!restoringTab&&id==R.id.tab_player&&activeTab!=R.id.tab_player){previousOrientation=getRequestedOrientation();}
        if(id!=R.id.tab_player&&playerPane!=null)playerPane.exitFullscreen();
        activeTab=id;
        restoreBrightness();
        libraryTab.setVisibility(id==R.id.tab_library?View.VISIBLE:View.GONE);if(id==R.id.tab_library)libraryPane.show();
        playerTab.setVisibility(id==R.id.tab_player?View.VISIBLE:View.GONE);eqTab.setVisibility(id==R.id.tab_eq?View.VISIBLE:View.GONE);
        applyPlayerOrientation();
    }
    int playerOrientation(){return Math.max(0,Math.min(2,Profiles.prefs(this).getInt("video_rotation",0)));}
    void applyPlayerOrientation(){
        int mode=activeTab==R.id.tab_player&&!settingsShown?playerOrientation():0;
        int requested=mode==1?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT:mode==2?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:previousOrientation;
        if(getRequestedOrientation()!=requested)setRequestedOrientation(requested);
    }
    private void languageDialog(){
        new AlertDialog.Builder(this).setTitle(t("Language")).setSingleChoiceItems(new String[]{"العربية","English"},Language.english(this)?1:0,(d,i)->{
            d.dismiss();
            if(Language.english(this)==(i==1))return;
            Profiles.prefs(this).edit().putBoolean("ui_english",i==1).apply();
            recreate();
        }).setNegativeButton(t("Cancel"),null).show();
    }
    void launchLibraryFile(android.net.Uri uri,String title,long position){showTab(R.id.tab_player);playerPane.openFromLibrary(uri,title,position);}
    void openLibraryPicker(){showTab(R.id.tab_player);playerPane.openFilePicker();}
    FrameLayout fullscreenHost(){return fullFrame;}
    void immersive(boolean on){
        drawer.setVisibility(on?View.INVISIBLE:View.VISIBLE);fullFrame.setVisibility(on?View.VISIBLE:View.GONE);
        androidx.core.view.WindowInsetsControllerCompat bars=androidx.core.view.WindowCompat.getInsetsController(getWindow(),appFrame);
        if(on){bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());}
        else bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars());
    }
    @Override public void onBackPressed(){if(playerPane!=null&&playerPane.exitFullscreen())return;if(settingsShown){closeSettings(false);return;}if(activeTab==R.id.tab_library&&libraryPane.up())return;super.onBackPressed();}
    private LinearLayout area(ScrollView scroll){
        scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout base=column();base.setPadding(dp(18),dp(16),dp(18),dp(24));scroll.addView(base);return base;
    }
    private void build(){
        LinearLayout root=column();root.setLayoutDirection(Language.english(this)?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL);root.setBackgroundColor(BG);mainColumn=root;
        appFrame=new FrameLayout(this);
        drawer=new androidx.drawerlayout.widget.DrawerLayout(this);drawer.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        drawer.setScrimColor(0x99101318);drawer.addView(root,new androidx.drawerlayout.widget.DrawerLayout.LayoutParams(-1,-1));
        appFrame.addView(drawer,new FrameLayout.LayoutParams(-1,-1));
        fullFrame=new FrameLayout(this);fullFrame.setBackgroundColor(0xff000000);fullFrame.setVisibility(View.GONE);appFrame.addView(fullFrame,new FrameLayout.LayoutParams(-1,-1));setContentView(appFrame);
        LinearLayout topBar=new LinearLayout(this);topBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);topBar.setGravity(Gravity.CENTER_VERTICAL);topBar.setPadding(dp(12),dp(8),dp(16),dp(8));root.addView(topBar);
        settingsArrow=IconButtons.add(this,topBar,R.drawable.ic_drawer_open,Language.english(this)?"Open settings":"افتح الإعدادات");
        settingsArrow.setOnClickListener(SafeUi.click(v->{if(settingsShown)closeSettings(true);else openSettings(true);}));
        TextView title=label(getString(R.string.app_name),25,TEXT,true);title.setPadding(dp(8),0,0,0);topBar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout stack=new FrameLayout(this);root.addView(stack,new LinearLayout.LayoutParams(-1,0,1));
        if(libraryPane==null)libraryPane=new LibraryPane(this);libraryTab=libraryPane.create();stack.addView(libraryTab,new FrameLayout.LayoutParams(-1,-1));
        if(playerPane==null)playerPane=new PlayerPane(this);playerTab=playerPane.create();stack.addView(playerTab,new FrameLayout.LayoutParams(-1,-1));
        ScrollView scroll=new ScrollView(this);eqTab=scroll;stack.addView(eqTab,new FrameLayout.LayoutParams(-1,-1));
        ScrollView settings=new ScrollView(this);settingsTab=settings;settings.setLayoutDirection(Language.english(this)?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL);
        int width=Math.min(dp(304),Math.max(dp(200),getResources().getDisplayMetrics().widthPixels-dp(48)));
        drawer.addView(settings,new androidx.drawerlayout.widget.DrawerLayout.LayoutParams(width,-1,Gravity.LEFT));
        drawer.setDrawerTitle(Gravity.LEFT,t("الإعدادات"));
        drawer.addDrawerListener(new androidx.drawerlayout.widget.DrawerLayout.SimpleDrawerListener(){
            @Override public void onDrawerOpened(View v){setSettingsShown(true);}
            @Override public void onDrawerClosed(View v){setSettingsShown(false);}
        });
        LinearLayout base=area(scroll),settingsBase=area(settings);
        base.addView(label(t("معادل الصوت"),22,TEXT,true));space(base,8);
        settings.setBackgroundColor(BG);
        LinearLayout heading=new LinearLayout(this);heading.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);heading.setGravity(Gravity.CENTER_VERTICAL);settingsBase.addView(heading);
        ImageButton close=IconButtons.add(this,heading,R.drawable.ic_drawer_close,Language.english(this)?"Close settings":"اقفل الإعدادات");
        close.setOnClickListener(SafeUi.click(v->closeSettings(false)));
        TextView headingText=label(t("الإعدادات"),22,TEXT,true);headingText.setGravity(Language.english(this)?Gravity.LEFT:Gravity.RIGHT);heading.addView(headingText,new LinearLayout.LayoutParams(0,-2,1));space(settingsBase,16);
        settingsBase.addView(label(t("سطوع الشاشة بيتغير في تبويب المشغّل بس، من غير تغيير إعدادات الموبايل."),13,SUB,false));space(settingsBase,10);
        LinearLayout lightRow=new LinearLayout(this);settingsBase.addView(lightRow);
        Button sysLight=button(t("استخدم سطوع الموبايل"),false);addButton(lightRow,sysLight,1,0);
        sysLight.setOnClickListener(SafeUi.click(v->{Profiles.prefs(this).edit().remove("player_brightness").apply();restoreBrightness();}));
        nav=new com.google.android.material.bottomnavigation.BottomNavigationView(this);
        nav.setBackgroundColor(SURFACE);nav.setLabelVisibilityMode(com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED);
        ColorStateList states=new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{MINT,SUB});
        nav.setItemIconTintList(states);nav.setItemTextColor(states);
        nav.getMenu().add(0,R.id.tab_library,0,Language.english(this)?"Library":"المكتبة").setIcon(R.drawable.ic_folder);
        nav.getMenu().add(0,R.id.tab_player,1,t("المشغّل")).setIcon(R.drawable.ic_play);
        nav.getMenu().add(0,R.id.tab_eq,2,t("المعادل")).setIcon(R.drawable.ic_wave);
        nav.setOnItemSelectedListener(item->{SafeUi.run(this,()->switchTab(item.getItemId()));return true;});root.addView(nav,new LinearLayout.LayoutParams(-1,dp(64)));
        LinearLayout controls=card(); base.addView(controls);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);controls.addView(top);
        routeName=label(t("Media output"),15,TEXT,true);top.addView(routeName,new LinearLayout.LayoutParams(0,-2,1));
        master=new Switch(this);master.setContentDescription(t("Enable equalizer"));
        Appearance.tint(master,this);master.setText(t("تشغيل"));master.setTextColor(TEXT);master.setSwitchPadding(dp(8));master.setMinHeight(dp(48));top.addView(master);
        status=label(t("EQ off"),12,SUB,false);controls.addView(status);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        master.setOnCheckedChangeListener((button,on)->{
            if(drawing)return;
            Intent service=new Intent(this,EqService.class);
            EqService.startError=null;
            if(on){
                if(starting||EqService.live!=null)return;
                starting=true;
                try {startForegroundService(service);}
                catch (RuntimeException e){starting=false;EqService.startError=t("Android could not start the background effect.");}
                refresh();handler.postDelayed(()->{starting=false;refresh();},2200);
            } else {starting=false; stopService(service);}
        });
        space(base,10);
        LinearLayout levels=card();base.addView(levels);
        LinearLayout blend=new LinearLayout(this);blend.setGravity(Gravity.CENTER_VERTICAL);levels.addView(blend);
        blend.addView(label(t("قوة التأثير"),14,TEXT,true));
        intensitySlider=new SeekBar(this);intensitySlider.setMax(100);intensitySlider.setContentDescription(t("Effect intensity percent"));
        intensitySlider.setProgressTintList(ColorStateList.valueOf(MINT));intensitySlider.setThumbTintList(ColorStateList.valueOf(MINT));
        blend.addView(intensitySlider,new LinearLayout.LayoutParams(0,dp(48),1));
        intensityLabel=label("100%",13,MINT,true);blend.addView(intensityLabel,new LinearLayout.LayoutParams(dp(45),-2));
        intensitySlider.setOnSeekBarChangeListener(SafeUi.seek(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean fromUser){
                if(!fromUser||drawing||!editable())return;
                Profiles.intensity(MainActivity.this,route.key,selected,value);
                showIntensity();handler.removeCallbacks(push);
                if(value==0)push.run();else handler.postDelayed(push,60);
            }
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
        }));
        space(base,10);
        LinearLayout autoCard=card();settingsBase.addView(autoCard);
        LinearLayout autoTop=new LinearLayout(this);autoTop.setGravity(Gravity.CENTER_VERTICAL);autoCard.addView(autoTop);
        TextView localAutoLabel=label(t("تلقائي للملفات داخل المشغّل"),13,TEXT,true);autoTop.addView(localAutoLabel,new LinearLayout.LayoutParams(0,-2,1));
        autoSwitch=new Switch(this);autoSwitch.setText(t("تلقائي"));autoSwitch.setTextColor(TEXT);autoSwitch.setSwitchPadding(dp(8));Appearance.tint(autoSwitch,this);autoSwitch.setMinHeight(dp(48));autoTop.addView(autoSwitch);
        autoSwitch.setOnCheckedChangeListener((button,on)->{if(!drawing){Profiles.auto(this,on);refresh();push.run();}});
        autoCard.addView(label(t("يختار وضع فيديو للملف اللي فيه فيديو، وأغنية لملف الصوت. مش بيتابع التطبيقات التانية."),13,SUB,false));
        LinearLayout autoButtons=new LinearLayout(this);settingsBase.addView(autoButtons);
        Button theme=button(t("الألوان والمظهر"),false);
        ((com.google.android.material.button.MaterialButton)theme).setIconResource(R.drawable.ic_theme);
        addButton(autoButtons,theme,1,0);
        theme.setOnClickListener(SafeUi.click(v->appearanceDialog()));
        modeStatus=label("",12,SUB,false);base.addView(modeStatus);
        LinearLayout modeButtons=new LinearLayout(this);base.addView(modeButtons);
        for(String mode:ContentModes.NAMES){
            Button b=button(modeAr(mode),false);addButton(modeButtons,b,1,4);
            b.setOnClickListener(SafeUi.click(v->{refresh();ContentModes.override(mode);refresh();push.run();}));
        }
        LinearLayout modeSetup=new LinearLayout(this);base.addView(modeSetup);
        backToAuto=button(t("إلغاء اختيار الوضع"),false);Button editModes=button(t("تعديل الأوضاع"),false);
        addButton(modeSetup,backToAuto,1,6);addButton(modeSetup,editModes,1,0);
        backToAuto.setOnClickListener(SafeUi.click(v->{ContentModes.override(null);refresh();push.run();}));
        editModes.setOnClickListener(SafeUi.click(v->new AlertDialog.Builder(this).setTitle(t("Edit content mode")).setItems(new String[]{t("Video"),t("Podcast"),t("Song")},(d,i)->editMode(ContentModes.NAMES[i])).setNegativeButton(t("Cancel"),null).show()));
        space(base,10);
        LinearLayout buttons=new LinearLayout(this); base.addView(buttons);
        choose=button(t("إعداداتي"),true);save=button(t("حفظ إعداد"),false);
        addButton(buttons,choose,1,6);addButton(buttons,save,1,6);
        reset=IconButtons.add(this,buttons,R.drawable.ic_flat,t("إعادة ضبط الترددات"));
        choose.setOnClickListener(SafeUi.click(v->picker()));save.setOnClickListener(SafeUi.click(v->saveDialog()));
        reset.setOnClickListener(SafeUi.click(v->{if(!editable())return;ContentModes.override(null);setBuiltin("Flat");Profiles.intensity(this,route.key,selected,100);showIntensity();push.run();}));
        genres=new com.google.android.material.chip.ChipGroup(this);genres.setChipSpacing(dp(5));base.addView(genres);
        int[] icons={R.drawable.ic_flat,R.drawable.ic_rock,R.drawable.ic_pop,R.drawable.ic_jazz,R.drawable.ic_classical,R.drawable.ic_mic,R.drawable.ic_electronic,R.drawable.ic_mic,R.drawable.ic_bass,R.drawable.ic_treble,R.drawable.ic_headset,R.drawable.ic_headset};
        String[] titles={t("مسطح"),t("روك"),t("بوب"),t("جاز"),t("كلاسيك"),t("هيب هوب"),t("إلكتروني"),t("صوت غنائي"),t("جهير"),t("حدة"),"Liberty ANC On","Liberty ANC Off"};
        int presetIndex=0;
        for(String name:Profiles.BUILT_IN.keySet()){
            com.google.android.material.chip.Chip chip=new com.google.android.material.chip.Chip(this);
            chip.setText(t(titles[presetIndex]));chip.setChipIcon(getDrawable(icons[presetIndex++]));
            chip.setChipIconTint(ColorStateList.valueOf(MINT));chip.setTextColor(TEXT);chip.setChipBackgroundColor(ColorStateList.valueOf(SURFACE));
            chip.setEnsureMinTouchTargetSize(true);chip.ensureAccessibleTouchTarget(dp(48));chip.setOnClickListener(SafeUi.click(v->setBuiltin(name)));genres.addView(chip);
        }
        LinearLayout languageRow=new LinearLayout(this);settingsBase.addView(languageRow);Button language=button(t("Language")+" · "+(Language.english(this)?"English":"العربية"),false);addButton(languageRow,language,1,0);language.setOnClickListener(SafeUi.click(v->languageDialog()));
        LinearLayout hearRow=new LinearLayout(this);settingsBase.addView(hearRow);
        Button hearing=button(t("اختبار السمع"),false);((com.google.android.material.button.MaterialButton)hearing).setIconResource(R.drawable.ic_headset);
        addButton(hearRow,hearing,1,0);hearing.setOnClickListener(SafeUi.click(v->startActivity(new Intent(this,HearingActivity.class))));
        LinearLayout aboutRow=new LinearLayout(this);settingsBase.addView(aboutRow);
        Button about=button(t("عن التطبيق"),false);((com.google.android.material.button.MaterialButton)about).setIconResource(R.drawable.ic_info);
        addButton(aboutRow,about,1,0);about.setOnClickListener(SafeUi.click(v->new AlertDialog.Builder(this).setTitle(getString(R.string.app_name)).setMessage(t("الإصدار 3.1 · مشغّل ومعادل صوت\nبدون إعلانات أو حساب أو اتصال بالإنترنت. تأثير الصوت خارج المشغّل يعتمد على الموبايل والتطبيق.")).setPositiveButton(t("تم"),null).show()));
        ancCard=card(); LinearLayout.LayoutParams ancLayout=new LinearLayout.LayoutParams(-1,-2);ancLayout.topMargin=dp(10);base.addView(ancCard,ancLayout);
        ancCard.addView(label("LIBERTY 4 NC",11,MINT,true));
        LinearLayout ancButtons=new LinearLayout(this); ancCard.addView(ancButtons);
        Button ancOn=button(t("ANC on curve"),true), ancOff=button(t("ANC off curve"),false);
        addButton(ancButtons,ancOn,1,6);addButton(ancButtons,ancOff,1,0);
        ancOn.setOnClickListener(SafeUi.click(v->setBuiltin(Profiles.ANC_ON)));
        ancOff.setOnClickListener(SafeUi.click(v->setBuiltin(Profiles.ANC_OFF)));
        ancCard.addView(label(t("Change ANC on the earbuds first, then tap the matching EQ curve."),12,SUB,false));
        LinearLayout slidersCard=card(); LinearLayout.LayoutParams sliderLayout=new LinearLayout.LayoutParams(-1,-2);sliderLayout.topMargin=dp(10);base.addView(slidersCard,sliderLayout);
        addSlider(slidersCard,Profiles.PREAMP,"Preamp");
        TextView gain=label(t("Use negative preamp when boosting bands to leave headroom."),12,SUB,false);
        gain.setPadding(0,0,0,dp(7));slidersCard.addView(gain);
        divider(slidersCard);
        for(int i=0;i<Profiles.N;i++)addSlider(slidersCard,i,Profiles.LABEL[i]);
        space(base,12);
        base.addView(label(t("The sliders edit the output profile. A content mode can override it. On older Android versions, the output is inferred from connected devices. Analog headphones share one profile. ANC presets change the EQ curve only."),12,SUB,false));
    }
    private void addSlider(LinearLayout box,int index,String title){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(48));box.addView(row);
        TextView left=label(t(title),13,TEXT,index==Profiles.PREAMP);row.addView(left,new LinearLayout.LayoutParams(dp(59),-2));
        SeekBar s=new SeekBar(this);sliders[index]=s;
        s.setMax(index==Profiles.PREAMP?18:24);s.setContentDescription(t(title)+" · "+t("Gain in decibels"));
        s.setProgressTintList(ColorStateList.valueOf(MINT));s.setThumbTintList(ColorStateList.valueOf(MINT));
        row.addView(s,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView num=label("0 dB",12,MINT,true);numbers[index]=num;num.setGravity(Gravity.END);
        row.addView(num,new LinearLayout.LayoutParams(dp(53),-2));
        s.setOnSeekBarChangeListener(SafeUi.seek(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int p,boolean fromUser){
                if(!fromUser||drawing||!editable())return;
                values[index]=p-12; num.setText(db(values[index]));
                Profiles.save(MainActivity.this,route.key,values);
                handler.removeCallbacks(push);handler.postDelayed(push,80);
            }
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){}
        }));
    }
    private void refresh(){if(status==null||genres==null)return;SafeUi.run(this,this::draw);}
    private void draw(){
        Route now=Route.current(audio);
        boolean changed=route==null||!now.key.equals(route.key);
        route=now;
        if(changed){values=Profiles.load(this,route.key);showValues();}
        selected=Profiles.selected(this,route.key);showIntensity();if(volumeLevel!=null)updateVolume();
        ancCard.setVisibility(route.liberty?View.VISIBLE:View.GONE);
        routeName.setText((route.inferred?t("Likely output: "):"")+Language.route(this,route.label));
        boolean auto=Profiles.auto(this);
        String mode=ContentModes.active(this);
        String source=ContentModes.manual()!=null?t("اختيار يدوي"):t("حسب نوع الملف");
        String why=mode==null?t("الوضع الحالي: إعداد مخرج الصوت"):t("الوضع الحالي: ")+modeAr(mode)+" · "+source;
        if(!why.contentEquals(modeStatus.getText()))modeStatus.setText(why);
        backToAuto.setEnabled(ContentModes.manual()!=null);
        final boolean on=EqService.live!=null;
        if(on)starting=false;
        String message=on?t(EqService.live.status()):EqService.startError!=null?t(EqService.startError):starting?t("Starting audio effect…"):t("EQ off · Turn on to apply your settings.");
        status.setText(message);
        status.setTextColor(message.startsWith(t("Effect attached"))?MINT:message.contains("not applied")||message.contains("paused")||EqService.startError!=null?AMBER:SUB);
        drawing=true; master.setChecked(on||starting);autoSwitch.setChecked(auto);drawing=false;
        choose.setEnabled(editable());save.setEnabled(editable());reset.setEnabled(editable());
        for(int i=0;i<genres.getChildCount();i++)genres.getChildAt(i).setEnabled(editable());
        intensitySlider.setEnabled(editable());
        for(SeekBar s:sliders)s.setEnabled(editable());
    }
    private void addModeCurves(String key,List<String> names,List<int[]> curves,List<Integer> amounts){
        for(Map.Entry<String,int[]> e:Profiles.BUILT_IN.entrySet()){
            names.add(t(e.getKey()));curves.add(e.getValue());amounts.add(Profiles.intensity(this,key,Profiles.builtin(e.getKey())));
        }
        for(Map.Entry<String,int[]> e:Profiles.custom(this,key).entrySet()){
            names.add(e.getKey());curves.add(e.getValue());amounts.add(Profiles.intensity(this,key,Profiles.personal(e.getKey())));
        }
    }
    private void editMode(String mode){
        String key=route.key;List<String> names=new ArrayList<>();List<int[]> curves=new ArrayList<>();List<Integer> amounts=new ArrayList<>();
        names.add(t("Keep current mode curve"));curves.add(ContentModes.curve(this,mode));amounts.add(ContentModes.intensity(this,mode));
        if(editable()){names.add(t("Copy current output settings"));curves.add(values.clone());amounts.add(Profiles.intensity(this,key,selected));}
        addModeCurves(key,names,curves,amounts);
        new AlertDialog.Builder(this).setTitle(mode+t(" curve")).setItems(names.toArray(new String[0]),(d,i)->{
            LinearLayout wrap=column();wrap.setPadding(dp(22),dp(10),dp(22),0);
            TextView level=label(String.format(Locale.ROOT,t("Intensity: %d%%"),amounts.get(i)),15,TEXT,true);wrap.addView(level);
            SeekBar bar=new SeekBar(this);bar.setMax(100);bar.setProgress(amounts.get(i));bar.setContentDescription(t("Mode intensity"));wrap.addView(bar);
            bar.setOnSeekBarChangeListener(SafeUi.seek(new SeekBar.OnSeekBarChangeListener(){
                @Override public void onProgressChanged(SeekBar b,int p,boolean user){level.setText(String.format(Locale.ROOT,t("Intensity: %d%%"),p));}
                @Override public void onStartTrackingTouch(SeekBar b){}
                @Override public void onStopTrackingTouch(SeekBar b){}
            }));
            new AlertDialog.Builder(this).setTitle(t(mode)).setView(wrap).setPositiveButton(t("Save"),(dd,w)->{
                ContentModes.save(this,mode,curves.get(i),bar.getProgress());refresh();push.run();
            }).setNegativeButton(t("Cancel"),null).show();
        }).setNeutralButton(t("Reset mode"),(d,w)->{ContentModes.reset(this,mode);refresh();push.run();}).setNegativeButton(t("Cancel"),null).show();
    }
    private void appearanceDialog(){
        String[] choices=new String[8];
        for(int i=0;i<choices.length;i++)choices[i]=(i<4?t("Dark · "):t("Light · "))+t(Appearance.NAMES[i%4]);
        new AlertDialog.Builder(this).setTitle(t("Theme and colors"))
            .setSingleChoiceItems(choices,(Appearance.light(this)?4:0)+Appearance.accent(this),(d,i)->{
                Profiles.prefs(this).edit().putBoolean("light",i>=4).putInt("accent",i%4).apply();d.dismiss();recreate();
            }).setNegativeButton(t("Cancel"),null).show();
    }
    private boolean editable(){return route!=null&&!"unknown".equals(route.key)&&!"multi".equals(route.key);}
    private void setBuiltin(String name){setValues(Profiles.builtin(name),Profiles.BUILT_IN.get(name),null);}
    private void setValues(String id,int[] incoming,String expectedRoute){
        refresh(); if(!editable()||(expectedRoute!=null&&!expectedRoute.equals(route.key)))return;
        selected=id; values=incoming.clone(); Profiles.select(this,route.key,id,values);showValues();showIntensity();push.run();
    }
    private void showIntensity(){
        int percent=route!=null&&editable()?Profiles.intensity(this,route.key,selected):100;
        if(intensitySlider.getProgress()!=percent)intensitySlider.setProgress(percent);
        intensityLabel.setText(String.format(Locale.ROOT,"%d%%",percent));
    }
    int brightness(){return Profiles.prefs(this).getInt("player_brightness",-1);}
    void restoreBrightness(){
        android.view.WindowManager.LayoutParams attrs=getWindow().getAttributes();int value=activeTab==R.id.tab_player&&!settingsShown?brightness():-1;
        attrs.screenBrightness=value<0?android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE:Math.max(.04f,value/100f);
        getWindow().setAttributes(attrs);
    }
    void setBrightness(int percent){Profiles.prefs(this).edit().putInt("player_brightness",percent).apply();restoreBrightness();}
    String modeAr(String mode){return t(mode); }
    void showVolume(){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(16),0,dp(16),0);
        volumeLevel=label("",15,TEXT,true);row.addView(volumeLevel,new LinearLayout.LayoutParams(0,-2,1));
        minus=button("−",false);plus=button("+",false);row.addView(minus,new LinearLayout.LayoutParams(dp(54),dp(52)));row.addView(plus,new LinearLayout.LayoutParams(dp(54),dp(52)));
        minus.setContentDescription(t("خفض الصوت درجة"));plus.setContentDescription(t("رفع الصوت درجة"));
        minus.setOnClickListener(SafeUi.click(v->adjustVolume(AudioManager.ADJUST_LOWER)));plus.setOnClickListener(SafeUi.click(v->adjustVolume(AudioManager.ADJUST_RAISE)));
        updateVolume();AlertDialog dialog=new AlertDialog.Builder(this).setTitle(t("مستوى الصوت")).setView(row).setPositiveButton(t("تم"),null).create();
        dialog.setOnDismissListener(d->{volumeLevel=null;minus=null;plus=null;});dialog.show();
    }
    private void adjustVolume(int direction){
        if(playerPane==null)return;
        playerPane.setPlaybackVolume(playerPane.playbackVolume()+(direction==AudioManager.ADJUST_LOWER?-1:1));updateVolume();
    }
    private void updateVolume(){
        if(volumeLevel==null||playerPane==null)return;
        int current=playerPane.playbackVolume(),max=playerPane.playbackVolumeMax();
        volumeLevel.setText(String.format(Locale.ROOT,"%d / %d",current,max));
        minus.setEnabled(current>0);plus.setEnabled(current<max);
    }
    private void showValues(){
        drawing=true;for(int i=0;i<values.length;i++){sliders[i].setProgress(values[i]+12);numbers[i].setText(db(values[i]));}drawing=false;
    }
    private void picker(){
        List<String> labels=new ArrayList<>();List<int[]> curves=new ArrayList<>();List<String> ids=new ArrayList<>();
        for(Map.Entry<String,int[]> e:Profiles.BUILT_IN.entrySet()){labels.add(t(e.getKey()));curves.add(e.getValue());ids.add(Profiles.builtin(e.getKey()));}
        String key=route.key;
        Map<String,int[]> custom=Profiles.custom(this,key);
        for(Map.Entry<String,int[]> e:custom.entrySet()){labels.add(e.getKey().equals("My hearing")?t("My hearing"):t("My preset · ")+e.getKey());curves.add(e.getValue());ids.add(Profiles.personal(e.getKey()));}
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(t("Choose a preset"))
            .setItems(labels.toArray(new String[0]),(d,i)->setValues(ids.get(i),curves.get(i),i<Profiles.BUILT_IN.size()?null:key)).setNegativeButton(t("Cancel"),null);
        if(!custom.isEmpty())dialog.setNeutralButton(t("Delete saved"),(d,w)->deleteDialog(key,custom));
        dialog.show();
    }
    private void deleteDialog(String key,Map<String,int[]> custom){
        String[] names=custom.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(t("Delete a saved preset")).setItems(names,(d,i)->
            new AlertDialog.Builder(this).setMessage(String.format(t("Delete %s?"),names[i])).setNegativeButton(t("Cancel"),null)
                .setPositiveButton(t("Delete"),(dd,w)->Profiles.deletePreset(this,key,names[i])).show()).setNegativeButton(t("Cancel"),null).show();
    }
    private void saveDialog(){
        String key=route.key;
        int[] snapshot=values.clone();
        int percent=Profiles.intensity(this,key,selected);
        EditText entry=new EditText(this); entry.setSingleLine(true); entry.setHint(t("Preset name"));
        entry.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        LinearLayout wrap=column();wrap.setPadding(dp(20),0,dp(20),0);wrap.addView(entry);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(t("Save current settings")).setView(wrap)
            .setNegativeButton(t("Cancel"),null).setPositiveButton(t("Save"),null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(SafeUi.click(v->{
            String name=entry.getText().toString().trim();
            if(name.isEmpty()){entry.setError(t("Enter a name"));return;}
            for(String old:Profiles.custom(this,key).keySet())if(old.equalsIgnoreCase(name)){
                new AlertDialog.Builder(this).setMessage(String.format(t("Replace %s?"),old)).setNegativeButton(t("Cancel"),null)
                    .setPositiveButton(t("Replace"),(dd,w)->{finishSave(key,old,snapshot,percent);dialog.dismiss();}).show();return;
            }
            finishSave(key,name,snapshot,percent);dialog.dismiss();
        }))); dialog.show();
    }
    private void finishSave(String key,String name,int[] snapshot,int percent){Profiles.savePreset(this,key,name,snapshot);Profiles.intensity(this,key,Profiles.personal(name),percent);if(route!=null&&route.key.equals(key)&&selected.equals(Profiles.personal(name))){showIntensity();push.run();}Toast.makeText(this,t("Preset saved"),Toast.LENGTH_SHORT).show();}
    private static String db(int i){return String.format(Locale.ROOT,i>0?"+%d dB":"%d dB",i);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout card(){LinearLayout v=column();v.setBackground(shape(SURFACE,15));v.setPadding(dp(12),dp(6),dp(12),dp(9));return v;}
    private TextView label(String text,int sp,int color,boolean strong){TextView t=new TextView(this);t.setText(text);t.setTextSize(sp);t.setTextColor(color);if(strong)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button button(String text,boolean primary){ com.google.android.material.button.MaterialButton b=new com.google.android.material.button.MaterialButton(this);b.setText(text);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(primary?BG:TEXT);
        b.setPadding(dp(4),0,dp(4),0);b.setBackgroundTintList(ColorStateList.valueOf(primary?MINT:SURFACE));b.setCornerRadius(dp(12));b.setIconTint(ColorStateList.valueOf(primary?BG:MINT));return b; }
    private void addButton(LinearLayout bar,Button b,float weight,int right){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),weight);p.setMarginEnd(dp(right));bar.addView(b,p);}
    private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private void divider(LinearLayout p){View v=new View(this);v.setBackgroundColor(0xff39444f);p.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private void space(LinearLayout p,int height){p.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(height)));}
}
