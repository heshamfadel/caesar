package eg.mawja.eq;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.util.*;
import org.json.*;

final class LocalLibrary {
    static final class Entry {
        final Uri uri; final String name,mime,id;final long modified,size;
        Entry(Uri uri,String name,String mime,String id,long modified,long size){this.uri=uri;this.name=name;this.mime=mime;this.id=id;this.modified=modified;this.size=size;}
        boolean folder(){return Document.MIME_TYPE_DIR.equals(mime);}
        boolean video(){return mime.startsWith("video/")||name.matches("(?i).+\\.(mp4|mkv|webm|avi|mov|3gp|mpeg|m4v|ts)");}
        boolean audio(){return mime.startsWith("audio/")||name.matches("(?i).+\\.(mp3|m4a|aac|ogg|opus|flac|wav|aiff|wma)");}
    }
    static final class Recent {
        final Uri uri; final String name; final boolean video;final long position,duration;
        Recent(Uri u,String n,boolean v,long p,long d){uri=u;name=n;video=v;position=p;duration=d;}
    }
    private LocalLibrary(){}
    static Set<String> folders(Context c){return new LinkedHashSet<>(Profiles.prefs(c).getStringSet("library_folders",Collections.emptySet()));}
    static void folder(Context c,Uri uri,boolean add){Set<String> set=folders(c);if(add)set.add(uri.toString());else set.remove(uri.toString());Profiles.prefs(c).edit().putStringSet("library_folders",set).apply();}
    static String folderName(Context c,Uri tree,String id){
        try{String label=SubtitleSources.name(c,DocumentsContract.buildDocumentUriUsingTree(tree,id));if(label!=null&&!label.isEmpty())return label;}catch(RuntimeException ignored){}
        return id.substring(Math.max(id.lastIndexOf(':'),id.lastIndexOf('/'))+1);
    }
    static List<Entry> scan(Context c,Uri tree,String id){
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);ArrayList<Entry> items=new ArrayList<>();
        String[] cols={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_LAST_MODIFIED,Document.COLUMN_SIZE};
        try(Cursor cur=c.getContentResolver().query(children,cols,null,null,null)){
            if(cur==null)throw new IllegalStateException("Folder cannot be read");
            while(cur.moveToNext()){
                String child=cur.getString(0),name=cur.getString(1),mime=cur.getString(2);if(child==null||name==null)continue;
                Entry e=new Entry(DocumentsContract.buildDocumentUriUsingTree(tree,child),name,mime==null?"":mime,child,cur.isNull(3)?0:cur.getLong(3),cur.isNull(4)?-1:cur.getLong(4));
                if(e.folder()||e.audio()||e.video())items.add(e);
            }
        }
        items.sort(Comparator.comparing((Entry e)->!e.folder()).thenComparing(e->e.name,String.CASE_INSENSITIVE_ORDER));return items;
    }
    static synchronized List<Recent> recents(Context c){
        List<Recent> list=new ArrayList<>();try {
            JSONArray a=new JSONArray(Profiles.prefs(c).getString("library_history","[]"));
            for(int i=0;i<a.length();i++){JSONObject row=a.getJSONObject(i);list.add(new Recent(Uri.parse(row.getString("uri")),row.getString("name"),row.optBoolean("video"),row.optLong("position"),row.optLong("duration")));}
        }catch(JSONException ignored){}return list;
    }
    static synchronized void recent(Context c,Recent item,boolean remove){
        List<Recent> rows=recents(c);rows.removeIf(r->r.uri.equals(item.uri));if(!remove)rows.add(0,item);JSONArray out=new JSONArray();
        for(int n=0;n<Math.min(24,rows.size());n++){Recent r=rows.get(n);try{out.put(new JSONObject().put("uri",r.uri.toString()).put("name",r.name).put("video",r.video).put("position",r.position).put("duration",r.duration));}catch(JSONException ignored){}}
        Profiles.prefs(c).edit().putString("library_history",out.toString()).apply();
    }
}
