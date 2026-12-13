package eg.mawja.eq;

import java.util.Arrays;

public final class HearingFitCheck {
    private static void require(boolean pass) {if(!pass)throw new AssertionError();}
    public static void main(String[] args){
        int m=HearingFit.MISSING;
        require(HearingFit.curve(new int[]{-52,-47,-42,m,m,m})==null);
        require(Arrays.equals(new int[11],HearingFit.curve(new int[]{-47,-47,-47,-47,-47,-47})));
        int[] curve=HearingFit.curve(new int[]{-52,-52,-42,-27,m,-27});
        require(curve[3]==-3 && curve[4]==-3 && curve[5]==0 && curve[6]==6 && curve[7]==0 && curve[8]==6 && curve[10]==-6);
        for(int f:HearingFit.HZ) {
            int previous=0;
            for(int db=HearingFit.FLOOR;db<=HearingFit.CAP;db+=HearingFit.STEP){
                short[] pcm=HearingFit.pcm(f,db,48000);
                require(pcm.length==37200&&pcm[0]==0&&pcm[8400]==0&&pcm[pcm.length-1]==0);
                int peak=0;for(short sample:pcm)peak=Math.max(peak,Math.abs((int)sample));
                require(peak>previous && peak<=1465);
                if(previous>0)require((double)peak/previous>1.73 && (double)peak/previous<1.83);
                previous=peak;
            }
        }
        require(EqIntensity.scale(5,50)==2.5f);
        require(EqIntensity.scale(-3,25)==-0.75f);
        require(EqIntensity.scale(-7,100)==-7f);
        require(EqIntensity.scale(12,0)==0f);
        System.out.println("Tone and intensity checks passed");
    }
}
