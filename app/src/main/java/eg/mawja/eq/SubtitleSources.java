package eg.mawja.eq;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

final class SubtitleSources {
    private SubtitleSources(){}
    static String name(Context c,Uri uri){try(Cursor cursor=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
        if(cursor!=null&&cursor.moveToFirst())return cursor.getString(0);
    }catch(RuntimeException ignored){}return null;}
    static boolean subtitle(String name){if(name==null)return false;String n=name.toLowerCase(Locale.ROOT);return n.endsWith(".srt")||n.endsWith(".vtt")||n.endsWith(".ass");}
    static String stem(String name){if(name==null)return "";int dot=name.lastIndexOf('.');return (dot>0?name.substring(0,dot):name).toLowerCase(Locale.ROOT);}
    static List<SubtitleText.Caption> read(Context c,Uri uri)throws IOException {
        try(InputStream stream=c.getContentResolver().openInputStream(uri)){
            if(stream==null)throw new IOException();ByteArrayOutputStream result=new ByteArrayOutputStream();byte[] data=new byte[8192];int n;
            while((n=stream.read(data))!=-1){if(result.size()+n>2_000_000)throw new IOException();result.write(data,0,n);}
            List<SubtitleText.Caption> out=SubtitleText.parse(SubtitleText.decode(result.toByteArray()));if(out.isEmpty())throw new IOException();return out;
        }
    }
    static Uri sameFolder(Context c,Uri file,String name){
        // SAF single-file grants do not grant listing siblings. Only use folders the user has authorized.
        try{
            if(!DocumentsContract.isDocumentUri(c,file))return null;String id=DocumentsContract.getDocumentId(file);
            for(UriPermission grant:c.getContentResolver().getPersistedUriPermissions()){
                Uri tree=grant.getUri();if(!grant.isReadPermission()||!DocumentsContract.isTreeUri(tree)||!file.getAuthority().equals(tree.getAuthority()))continue;
                String parent=DocumentsContract.getTreeDocumentId(tree);
                Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
                boolean contains=false;Uri match=null;
                try(Cursor cur=c.getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
                    if(cur==null)continue;int n=0;while(cur.moveToNext()&&n++<5000){String child=cur.getString(0), filename=cur.getString(1);
                        if(id.equals(child))contains=true;
                        else if(match==null&&subtitle(filename)&&stem(name).equals(stem(filename)))match=DocumentsContract.buildDocumentUriUsingTree(tree,child);
                    }
                }
                if(contains&&match!=null)return match;
            }
        }catch(RuntimeException ignored){}return null;
    }
}
