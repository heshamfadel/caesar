package eg.mawja.eq;

final class EqIntensity {
    private EqIntensity() {}
    static float scale(int gainDb,int percent) {return gainDb*Math.max(0,Math.min(100,percent))/100f;}
}
