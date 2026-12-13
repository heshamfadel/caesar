package eg.mawja.eq;

final class LocalAudio {
    static int session;
    static String suggestedMode;
    private LocalAudio(){}
    static boolean active(){return session>0;}
    static void set(int id,String mode){
        if(session==id&&java.util.Objects.equals(mode,suggestedMode))return;
        session=id;suggestedMode=mode;
        if(EqService.live!=null)EqService.live.apply();
    }
}
