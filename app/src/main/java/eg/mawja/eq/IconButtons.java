package eg.mawja.eq;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.ImageButton;
import android.widget.LinearLayout;

final class IconButtons {
    private IconButtons(){}
    static ImageButton add(Context c,LinearLayout row,int icon,String desc){
        ImageButton b=make(c,icon,desc);int d=px(c,48);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(d,d);p.setMarginStart(px(c,4));p.setMarginEnd(px(c,4));row.addView(b,p);return b;
    }
    static ImageButton make(Context c,int icon,String desc){
        ImageButton b=new ImageButton(c);update(b,icon,desc);
        b.setMinimumWidth(px(c,48));b.setMinimumHeight(px(c,48));b.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);b.setPadding(px(c,10),px(c,10),px(c,10),px(c,10));
        b.setImageTintList(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},new int[]{MainActivity.SUB,MainActivity.MINT}));
        GradientDrawable disk=new GradientDrawable();disk.setShape(GradientDrawable.OVAL);disk.setColor(MainActivity.SURFACE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3378e4bf),disk,null));return b;
    }
    private static int px(Context c,int dp){return Math.round(c.getResources().getDisplayMetrics().density*dp);}
    static void update(ImageButton b,int icon,String desc){b.setImageResource(icon);b.setContentDescription(desc);b.setTooltipText(desc);}
}
