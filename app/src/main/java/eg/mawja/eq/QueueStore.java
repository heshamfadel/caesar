package eg.mawja.eq;
import android.content.Context;
import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import java.util.ArrayList;
import java.util.List;
import org.json.*;

@UnstableApi
final class QueueStore {
    static final int LIMIT=100;
    static final class Saved {final List<MediaItem> items=new ArrayList<>();int index;long time;}
    static void save(Context c,Player p){
        JSONArray list=new JSONArray();for(int i=0;i<Math.min(LIMIT,p.getMediaItemCount());i++){
            MediaItem item=p.getMediaItemAt(i);if(item.localConfiguration==null)continue;
            Uri uri=item.localConfiguration.uri;if(!"content".equals(uri.getScheme()))continue;
            try{list.put(new JSONObject().put("uri",uri.toString()).put("title",item.mediaMetadata.title));}catch(JSONException ignored){}
        }
        Profiles.prefs(c).edit().putString("persist_queue",list.toString()).putInt("persist_queue_index",p.getCurrentMediaItemIndex()).putLong("persist_queue_position",Math.max(0,p.getCurrentPosition())).apply();
    }
    static Saved load(Context c){Saved out=new Saved();try{
        JSONArray a=new JSONArray(Profiles.prefs(c).getString("persist_queue","[]"));for(int i=0;i<Math.min(LIMIT,a.length());i++){
            JSONObject v=a.getJSONObject(i);Uri uri=Uri.parse(v.getString("uri"));if(!"content".equals(uri.getScheme()))continue;
            out.items.add(new MediaItem.Builder().setUri(uri).setMediaMetadata(new MediaMetadata.Builder().setTitle(v.optString("title","Selected file")).build()).build());}
        }catch(JSONException ignored){}
        out.index=Math.max(0,Math.min(out.items.size()-1,Profiles.prefs(c).getInt("persist_queue_index",0)));out.time=Math.max(0,Profiles.prefs(c).getLong("persist_queue_position",0));return out;
    }
}
