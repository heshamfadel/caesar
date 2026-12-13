package eg.mawja.eq;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

final class LibraryPane {
    static final int ADD=73;
    private final MainActivity host;
    private final ExecutorService scanner=Executors.newSingleThreadExecutor();
    private final ExecutorService thumbs=Executors.newFixedThreadPool(2);
    private final android.util.LruCache<Uri,Bitmap> thumbCache=new android.util.LruCache<>(32);
    private LinearLayout body;
    private FrameLayout frame;
    private Uri rootFolder;
    private final Deque<String> path=new ArrayDeque<>();
    private int render;
    private int sort;
    LibraryPane(MainActivity host){this.host=host;sort=Profiles.prefs(host).getInt("library_sort",0);}
    View create(){
        frame=new FrameLayout(host);frame.setBackgroundColor(MainActivity.BG);
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);frame.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        body=column();body.setPadding(dp(16),dp(16),dp(16),dp(96));scroll.addView(body);
        com.google.android.material.floatingactionbutton.FloatingActionButton play=new com.google.android.material.floatingactionbutton.FloatingActionButton(host);
        play.setImageResource(R.drawable.ic_play);play.setColorFilter(MainActivity.BG);play.setBackgroundTintList(android.content.res.ColorStateList.valueOf(MainActivity.MINT));
        play.setContentDescription(l("Play recent file or open a file","شغّل آخر ملف أو افتح ملف"));
        FrameLayout.LayoutParams f=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.BOTTOM|Gravity.RIGHT);f.setMargins(dp(16),dp(12),dp(18),dp(16));frame.addView(play,f);
        play.setOnClickListener(SafeUi.click(v->{List<LocalLibrary.Recent> list=LocalLibrary.recents(host);if(list.isEmpty())host.openLibraryPicker();else open(list.get(0),true);}));
        return frame;
    }
    void destroy(){scanner.shutdownNow();thumbs.shutdownNow();}
    void show(){if(body!=null)draw();}
    boolean up(){if(path.isEmpty())return false;path.pop();if(path.isEmpty())rootFolder=null;draw();return true;}
    private void draw(){
        int epoch=++render;body.removeAllViews();
        LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);body.addView(header);
        if(!path.isEmpty())icon(header,R.drawable.ic_prev,l("Back to folders","رجوع للمجلدات"),v->up());
        TextView title=text(path.isEmpty()?l("Videos","الفيديوهات"):l("Folder","المجلد"),30,MainActivity.TEXT,true);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        if(!path.isEmpty())icon(header,R.drawable.ic_more,l("Sort files","ترتيب الملفات"),v->sortMenu());
        else icon(header,R.drawable.ic_folder_add,l("Add folder","أضف مجلد"),v->add());icon(header,R.drawable.ic_search,l("Search local media","ابحث في الملفات"),v->search());
        gap(8);
        if(!path.isEmpty()){
            Uri folder=rootFolder;String id=path.peek();LinearLayout rows=column();body.addView(rows);
            scanner.execute(()->{try{String name=LocalLibrary.folderName(host,folder,id);List<LocalLibrary.Entry> files=LocalLibrary.scan(host,folder,id);
                deliver(epoch,()->{title.setText(name);fileRows(rows,folder,files);});
            }catch(RuntimeException e){deliver(epoch,()->{rows.addView(text(l("Folder unavailable. Re-add it or remove it.","المجلد مش متاح. أضفه من جديد أو احذفه."),14,MainActivity.SUB,false));iconButton(rows,l("Remove folder","احذف المجلد"),()->remove(folder));});}});
            return;
        }
        List<LocalLibrary.Recent> recent=LocalLibrary.recents(host);
        TextView history=text(l("Local History  ›","سجل التشغيل  ‹"),19,MainActivity.TEXT,true);body.addView(history);history.setOnClickListener(SafeUi.click(v->historyDialog(recent)));
        if(recent.isEmpty())body.addView(text(l("Recently played files will appear here.","الملفات اللي شغلتها هتظهر هنا."),13,MainActivity.SUB,false));else recentRow(recent);
        gap(19);body.addView(text(l("Folders","المجلدات"),19,MainActivity.TEXT,true));gap(6);
        Set<String> roots=LocalLibrary.folders(host);if(roots.isEmpty())body.addView(text(l("Add a folder to browse its audio and video files.","أضف مجلد عشان تتصفح ملفات الصوت والفيديو."),14,MainActivity.SUB,false));
        for(String encoded:roots){Uri uri=Uri.parse(encoded);LinearLayout place=column();body.addView(place);
            scanner.execute(()->{
                String id=null;String name=uri.getLastPathSegment();List<LocalLibrary.Entry> files=null;
                try{id=DocumentsContract.getTreeDocumentId(uri);name=LocalLibrary.folderName(host,uri,id);files=LocalLibrary.scan(host,uri,id);}catch(RuntimeException ignored){}
                String label=name==null?l("Folder","مجلد"):name;String doc=id;List<LocalLibrary.Entry> found=files;
                deliver(epoch,()->rootRow(place,uri,doc,label,found));
            });
        }
    }
    private void rootRow(LinearLayout list,Uri uri,String id,String name,List<LocalLibrary.Entry> items){
        LinearLayout row=row(list);ImageView image=image(R.drawable.ic_folder,42);row.addView(image,box(52,52));
        LinearLayout labels=column(); row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));labels.addView(text(name,16,MainActivity.TEXT,true));
        if(items==null){labels.addView(text(l("Access lost · remove or re-add","الصلاحية اتلغت · احذف المجلد أو أضفه تاني"),12,MainActivity.AMBER,false));}
        else {
            labels.addView(text(counts(items),12,MainActivity.SUB,false));
            long opened=Profiles.prefs(host).getLong("folder_seen:"+uri,0),added=Profiles.prefs(host).getLong("folder_added:"+uri,0);
            long baseline=Math.max(added,opened);int fresh=0;for(LocalLibrary.Entry item:items)if(!item.folder()&&item.modified>baseline)fresh++;
            if(fresh>0){TextView badge=text(Integer.toString(fresh),12,MainActivity.BG,true);badge.setBackground(round(MainActivity.MINT));badge.setPadding(dp(8),dp(3),dp(8),dp(3));row.addView(badge);}
            labels.setOnClickListener(SafeUi.click(v->{Profiles.prefs(host).edit().putLong("folder_seen:"+uri,System.currentTimeMillis()).apply();rootFolder=uri;path.push(id);draw();}));
            image.setOnClickListener(SafeUi.click(v->labels.performClick()));
        }
        icon(row,R.drawable.ic_more,l("Folder options","اختيارات المجلد"),v->new AlertDialog.Builder(host).setTitle(name).setItems(new String[]{l("Remove folder","احذف المجلد")},(d,n)->remove(uri)).setNegativeButton(l("Cancel","إلغاء"),null).show());
    }
    private String counts(List<LocalLibrary.Entry> items){int video=0,audio=0,dirs=0;for(LocalLibrary.Entry e:items){if(e.folder())dirs++;else if(e.video())video++;else if(e.audio())audio++;}
        return Language.english(host)?String.format(Locale.ROOT,"%d videos · %d audio · %d folders",video,audio,dirs):String.format(Locale.ROOT,"%d فيديو · %d صوت · %d مجلد",video,audio,dirs);}
    private void sortMenu(){
        new AlertDialog.Builder(host).setTitle(l("Sort files","ترتيب الملفات")).setSingleChoiceItems(new String[]{l("Name","الاسم"),l("Newest first","الأحدث"),l("Largest first","الأكبر")},sort,(d,i)->{sort=i;Profiles.prefs(host).edit().putInt("library_sort",i).apply();d.dismiss();draw();}).setNegativeButton(l("Cancel","إلغاء"),null).show();
    }
    static void sortFiles(List<LocalLibrary.Entry> files,int by){
        Comparator<LocalLibrary.Entry> name=Comparator.comparing(e->e.name,String.CASE_INSENSITIVE_ORDER);
        Comparator<LocalLibrary.Entry> value=by==1?Comparator.comparingLong((LocalLibrary.Entry e)->e.modified).reversed().thenComparing(name):by==2?Comparator.comparingLong((LocalLibrary.Entry e)->e.size).reversed().thenComparing(name):name;
        files.sort(Comparator.comparing((LocalLibrary.Entry e)->!e.folder()).thenComparing(value));
    }
    private void fileRows(LinearLayout target,Uri tree,List<LocalLibrary.Entry> files){
        sortFiles(files,sort);
        if(files.isEmpty()){target.addView(text(l("No audio or video here.","مفيش صوت أو فيديو هنا."),14,MainActivity.SUB,false));return;}
        for(LocalLibrary.Entry e:files){LinearLayout row=row(target);ImageView image=image(e.folder()?R.drawable.ic_folder:e.video()?R.drawable.ic_play:R.drawable.ic_music,32);
            row.addView(image,box(64,48));
            LinearLayout fileInfo=column();fileInfo.setPadding(dp(8),0,0,0);row.addView(fileInfo,new LinearLayout.LayoutParams(0,-2,1));
            TextView name=text(e.name,15,MainActivity.TEXT,true);name.setMaxLines(2);fileInfo.addView(name);
            if(!e.folder()){
                String size=e.size<0?l("Unknown size","حجم غير معروف"):android.text.format.Formatter.formatShortFileSize(host,e.size);
                TextView meta=text(size,12,MainActivity.SUB,false);fileInfo.addView(meta);loadThumb(image,e.uri,e.video(),meta,size);
            }
            row.setOnClickListener(SafeUi.click(v->{if(e.folder()){rootFolder=tree;path.push(e.id);draw();}else host.launchLibraryFile(e.uri,e.name,0);}));
        }
    }
    private void recentRow(List<LocalLibrary.Recent> list){
        HorizontalScrollView scroller=new HorizontalScrollView(host);scroller.setHorizontalScrollBarEnabled(false);body.addView(scroller);
        LinearLayout cards=new LinearLayout(host);scroller.addView(cards);
        for(LocalLibrary.Recent recent:list){
            LinearLayout card=column();card.setBackground(round(MainActivity.SURFACE));LinearLayout.LayoutParams cp=box(160,152);cp.setMarginEnd(dp(8));cards.addView(card,cp);
            FrameLayout art=new FrameLayout(host);card.addView(art,new LinearLayout.LayoutParams(-1,dp(96)));
            ImageView pic=image(recent.video?R.drawable.ic_play:R.drawable.ic_music,38);pic.setScaleType(ImageView.ScaleType.CENTER_INSIDE);art.addView(pic,new FrameLayout.LayoutParams(-1,-1));loadThumb(pic,recent.uri,recent.video,null,"");
            TextView duration=text(time(recent.duration),11,Color.WHITE,true);duration.setBackground(round(0xcf101318));duration.setPadding(dp(5),dp(2),dp(5),dp(2));
            FrameLayout.LayoutParams dp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);dp.setMargins(0,0,6,6);art.addView(duration,dp);
            LinearLayout title=new LinearLayout(host);title.setGravity(Gravity.CENTER_VERTICAL);card.addView(title);
            TextView name=text(recent.name,12,MainActivity.TEXT,true);name.setSingleLine();name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setPadding(5,0,0,0);title.addView(name,new LinearLayout.LayoutParams(0,dp(32),1));
            icon(title,R.drawable.ic_more,l("Recent file options","اختيارات الملف"),v->recentOptions(recent));
            ProgressBar bar=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress((int)(recent.duration>0?Math.min(100,recent.position*100.0/recent.duration):0));
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(MainActivity.MINT));card.addView(bar,new LinearLayout.LayoutParams(-1,dp(4)));
            art.setOnClickListener(SafeUi.click(v->open(recent,true)));name.setOnClickListener(SafeUi.click(v->open(recent,true)));
        }
    }
    private void recentOptions(LocalLibrary.Recent item){new AlertDialog.Builder(host).setTitle(item.name).setItems(new String[]{l("Resume","كمّل"),l("Play from start","شغّل من الأول"),l("Remove from history","احذف من السجل")},(d,i)->{if(i==2){LocalLibrary.recent(host,item,true);draw();}else open(item,i==0);}).setNegativeButton(l("Cancel","إلغاء"),null).show();}
    private void historyDialog(List<LocalLibrary.Recent> list){if(list.isEmpty())return;String[] names=list.stream().map(x->x.name).toArray(String[]::new);
        new AlertDialog.Builder(host).setTitle(l("Local History","سجل التشغيل")).setItems(names,(d,i)->recentOptions(list.get(i))).setNegativeButton(l("Cancel","إلغاء"),null).show();}
    private void open(LocalLibrary.Recent file,boolean resume){
        scanner.execute(()->{boolean allowed;try(android.content.res.AssetFileDescriptor fd=host.getContentResolver().openAssetFileDescriptor(file.uri,"r")){allowed=fd!=null;}catch(Exception e){allowed=false;}
            boolean ok=allowed;host.runOnUiThread(()->{if(host.isDestroyed())return;if(ok)host.launchLibraryFile(file.uri,file.name,resume&&(file.duration<=0||file.position<file.duration-2000)?file.position:0);
            else new AlertDialog.Builder(host).setMessage(l("File is missing or no longer accessible.","الملف اتحذف أو إذن فتحه اتلغى.")).setPositiveButton(l("Remove from history","احذف من السجل"),(d,i)->{LocalLibrary.recent(host,file,true);draw();}).setNegativeButton(l("Cancel","إلغاء"),null).show();});
        });
    }
    private void search(){EditText filter=new EditText(host);filter.setSingleLine();filter.setHint(l("File name","اسم الملف"));
        new AlertDialog.Builder(host).setTitle(l("Search local media","ابحث في الملفات")).setView(filter)
            .setPositiveButton(l("Search","بحث"),(d,i)->find(filter.getText().toString().trim())).setNegativeButton(l("Cancel","إلغاء"),null).show();}
    private void find(String word){if(word.isEmpty())return;String query=word.toLowerCase(Locale.ROOT);
        scanner.execute(()->{List<LocalLibrary.Entry> matches=new ArrayList<>();for(String raw:LocalLibrary.folders(host))try{
            Uri tree=Uri.parse(raw);Deque<String> ids=new ArrayDeque<>();Set<String> seen=new HashSet<>();ids.add(DocumentsContract.getTreeDocumentId(tree));
            while(!ids.isEmpty()&&seen.size()<150&&matches.size()<100){String id=ids.remove();if(!seen.add(id))continue;
                for(LocalLibrary.Entry e:LocalLibrary.scan(host,tree,id)){if(e.folder())ids.add(e.id);else if(e.name.toLowerCase(Locale.ROOT).contains(query)&&matches.size()<100)matches.add(e);}}
        }catch(RuntimeException ignored){}
        host.runOnUiThread(()->{if(host.isDestroyed())return;AlertDialog.Builder d=new AlertDialog.Builder(host).setTitle(l("Search results","نتايج البحث"));
            if(matches.isEmpty())d.setMessage(l("No matching files in added folders.","مفيش ملفات مطابقة في المجلدات المضافة."));
            else d.setItems(matches.stream().map(e->e.name).toArray(String[]::new),(dialog,i)->{LocalLibrary.Entry e=matches.get(i);host.launchLibraryFile(e.uri,e.name,0);});d.setNegativeButton(l("Close","إغلاق"),null).show();});});
    }
    private void add(){host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),ADD);}
    void addFolder(Intent data){if(data==null||data.getData()==null)return;Uri uri=data.getData();try{host.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);LocalLibrary.folder(host,uri,true);Profiles.prefs(host).edit().putLong("folder_added:"+uri,System.currentTimeMillis()).apply();draw();}
        catch(RuntimeException denied){Toast.makeText(host,l("Android did not grant this folder. Pick another folder.","أندرويد ما سمحش بالمجلد ده. اختار مجلد تاني."),Toast.LENGTH_LONG).show();}}
    private void remove(Uri uri){LocalLibrary.folder(host,uri,false);if(uri.equals(rootFolder)){path.clear();rootFolder=null;}draw();}
    private void loadThumb(ImageView view,Uri uri,boolean video,TextView meta,String size){
        Bitmap cached=thumbCache.get(uri);view.setTag(uri);if(cached!=null)applyThumb(view,cached);
        if(cached!=null&&meta==null)return;
        thumbs.execute(()->{
            Bitmap bitmap=cached;long duration=-1;
            try{if(bitmap==null&&video&&android.os.Build.VERSION.SDK_INT>=29)bitmap=host.getContentResolver().loadThumbnail(uri,new Size(320,180),null);}catch(Exception ignored){}
            android.media.MediaMetadataRetriever mm=new android.media.MediaMetadataRetriever();try{
                mm.setDataSource(host,uri);String d=mm.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);if(d!=null)duration=Long.parseLong(d);
                if(bitmap==null){if(video)bitmap=mm.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,320,180);
                    else {byte[] art=mm.getEmbeddedPicture();if(art!=null&&art.length<8_000_000)bitmap=decodeArtwork(art);}}
            }catch(Exception ignored){}finally{try{mm.release();}catch(Exception ignored){}}
            if(bitmap!=null)thumbCache.put(uri,bitmap);Bitmap done=bitmap;long length=duration;
            host.runOnUiThread(()->{if(!host.isDestroyed()&&uri.equals(view.getTag())){if(done!=null)applyThumb(view,done);if(meta!=null)meta.setText(size+" · "+(length>=0?time(length):l("Unknown duration","مدة غير معروفة")));}});
        });
    }
    static Bitmap decodeArtwork(byte[] bytes){
        android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();opts.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>640)opts.inSampleSize*=2;opts.inJustDecodeBounds=false;
        return android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
    }
    private void applyThumb(ImageView view,Bitmap bitmap){view.clearColorFilter();view.setPadding(0,0,0,0);view.setScaleType(ImageView.ScaleType.CENTER_CROP);view.setImageBitmap(bitmap);}
    private void deliver(int epoch,Runnable action){host.runOnUiThread(()->{if(!host.isDestroyed()&&epoch==render)action.run();});}
    private LinearLayout row(LinearLayout hostView){LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(64));row.setPadding(dp(6),0,dp(6),0);hostView.addView(row);return row;}
    private void iconButton(LinearLayout target,String title,Runnable run){Button b=new Button(host);b.setText(title);target.addView(b);b.setOnClickListener(SafeUi.click(v->run.run()));}
    private void icon(LinearLayout row,int res,String name,View.OnClickListener callback){ImageButton b=IconButtons.add(host,row,res,name);b.setOnClickListener(SafeUi.click(callback));}
    private ImageView image(int id,int sz){ImageView i=new ImageView(host);i.setImageResource(id);i.setColorFilter(MainActivity.MINT);i.setScaleType(ImageView.ScaleType.FIT_CENTER);i.setPadding(dp(5),dp(5),dp(5),dp(5));return i;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private GradientDrawable round(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));return d;}
    private TextView text(String value,int size,int color,boolean bold){TextView t=new TextView(host);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);return t;}
    private LinearLayout.LayoutParams box(int w,int h){return new LinearLayout.LayoutParams(dp(w),dp(h));}
    private void gap(int size){body.addView(new Space(host),new LinearLayout.LayoutParams(1,dp(size)));}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private String l(String en,String ar){return Language.english(host)?en:ar;}
    private String time(long ms){if(ms<0)return "–:––";return String.format(Locale.ROOT,"%d:%02d",ms/60000,(ms/1000)%60);}
}
