package eg.mawja.eq;

import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;

final class Effect {
    private final DynamicsProcessing processor;
    Effect(int session) {
        DynamicsProcessing.Config config=new DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,2,true,Profiles.N,false,0,false,0,true)
            .setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(true,true,0,1,60,20,-1,0)).build();
        processor=new DynamicsProcessing(0,session,config);
    }
    void write(int[] values,int intensity) {
        if(!processor.hasControl()) throw new IllegalStateException("Audio effect control unavailable");
        for(int band=0;band<Profiles.N;band++)
            processor.setPreEqBandAllChannelsTo(band,new DynamicsProcessing.EqBand(true,Profiles.HZ[band],EqIntensity.scale(values[band],intensity)));
        processor.setInputGainAllChannelsTo(EqIntensity.scale(values[Profiles.PREAMP],intensity));
        if(!processor.getEnabled() && processor.setEnabled(true)!=AudioEffect.SUCCESS)
            throw new IllegalStateException("Audio effect enable rejected");
    }
    boolean active() { return processor.hasControl() && processor.getEnabled(); }
    void release() { try { if(processor.hasControl())processor.setEnabled(false); } catch(RuntimeException ignored) {} finally { processor.release(); } }
}
