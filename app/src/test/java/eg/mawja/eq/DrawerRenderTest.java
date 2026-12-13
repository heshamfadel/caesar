package eg.mawja.eq;
import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w393dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DrawerRenderTest {
    @Test public void renderOpenAndClosed() throws Exception {
        try(org.robolectric.android.controller.ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.showTab(R.id.tab_library);shadowOf(Looper.getMainLooper()).idle();
            View view=(View)MainSmokeTest.field(a,"appFrame");
            render(view,"closed");a.showTab(R.id.tab_settings);shadowOf(Looper.getMainLooper()).idle();assertTrue(a.settingsOpen());render(view,"open");
        }
    }
    private void render(View view,String name)throws Exception{
        String outputDir=System.getProperty("caesar.renderDir");
        if(outputDir==null)return;
        java.io.File directory=new java.io.File(outputDir);
        if(!directory.isDirectory()&&!directory.mkdirs())throw new java.io.IOException("Cannot create render directory");
        view.measure(View.MeasureSpec.makeMeasureSpec(393,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(760,View.MeasureSpec.EXACTLY));view.layout(0,0,393,760);
        Bitmap image=Bitmap.createBitmap(393,760,Bitmap.Config.ARGB_8888);view.draw(new Canvas(image));
        try(java.io.FileOutputStream output=new java.io.FileOutputStream(new java.io.File(directory,"Caesar-v3.1-drawer-"+name+".png"))){assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,output));}
    }
}
