package eg.mawja.eq;

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.SeekBar;
import android.widget.Toast;

final class SafeUi {
    static final String TAG="CaesarUi";
    private SafeUi(){}
    static void report(Context c,RuntimeException e){
        Log.e(TAG,"Control failed",e);
        Toast.makeText(c,Language.english(c)?"That control did not respond. Try again.":"الأمر ما اشتغلش. جرّب تاني.",Toast.LENGTH_SHORT).show();
    }
    static void run(Context c,Runnable task){try{task.run();}catch(RuntimeException e){report(c,e);}}
    static View.OnClickListener click(View.OnClickListener listener){return v->run(v.getContext(),()->listener.onClick(v));}
    static View.OnTouchListener touch(View.OnTouchListener listener){return (v,e)->{
        try{return listener.onTouch(v,e);}catch(RuntimeException failure){report(v.getContext(),failure);return true;}
    };}
    static SeekBar.OnSeekBarChangeListener seek(SeekBar.OnSeekBarChangeListener listener){return new SeekBar.OnSeekBarChangeListener(){
        @Override public void onProgressChanged(SeekBar b,int p,boolean u){run(b.getContext(),()->listener.onProgressChanged(b,p,u));}
        @Override public void onStartTrackingTouch(SeekBar b){run(b.getContext(),()->listener.onStartTrackingTouch(b));}
        @Override public void onStopTrackingTouch(SeekBar b){run(b.getContext(),()->listener.onStopTrackingTouch(b));}
    };}
}
