package eg.mawja.eq;

import java.util.Arrays;

/** Relative to the median audible band. Unmeasured bands are left flat. */
final class HearingFit {
    static final int[] HZ={250,500,1000,2000,4000,8000};
    static final int FLOOR=-52, CAP=-27, STEP=5, MISSING=127;
    static int count(int[] thresholds) {int n=0;for(int t:thresholds)if(t!=MISSING)n++;return n;}
    static int[] curve(int[] thresholds) {
        if(thresholds.length!=HZ.length||count(thresholds)<4)return null;
        int[] sorted=Arrays.stream(thresholds).filter(t->t!=MISSING).sorted().toArray();
        float median=(sorted[(sorted.length-1)/2]+sorted[sorted.length/2])/2f;
        int[] values=new int[11];
        int peak=0;
        for(int i=0;i<HZ.length;i++) {
            if(thresholds[i]==MISSING)continue;
            int correction=Math.round((thresholds[i]-median)*0.5f);
            values[i+3]=Math.max(-3,Math.min(6,correction));
            peak=Math.max(peak,values[i+3]);
        }
        values[10]=-peak;
        return values;
    }
    static short[] pcm(int hz,int db,int sampleRate) {
        if(db<FLOOR||db>CAP||hz<250||hz>8000)throw new IllegalArgumentException();
        int lead=sampleRate*175/1000, tone=sampleRate*550/1000, ramp=sampleRate*30/1000;
        short[] data=new short[lead+tone+sampleRate/20];
        double scale=32767*Math.pow(10,db/20.0), phase=2*Math.PI*hz/sampleRate;
        for(int i=0;i<tone;i++) {
            double edge=Math.min(1,Math.min(i,tone-1-i)/(double)ramp);
            data[lead+i]=(short)Math.round(scale*Math.sin(phase*i)*(0.5-0.5*Math.cos(Math.PI*edge)));
        }
        return data;
    }
}
