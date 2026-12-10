package dev.realwalkers.aquaticorchestra;

/** Continuous field (not snapped MIDI lanes); geometry and scoring use the same field. */
final class ThereminField {
    static final double CENTRE_HZ=440.0, LIMIT=12.0;
    static final double[] LESSON={-3.0,0.0,2.0};
    private static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
    static double semitones(double rotation){return clamp(rotation*.85,-LIMIT,LIMIT);}
    static double ratio(double semitones){return Math.pow(2,clamp(semitones,-LIMIT,LIMIT)/12);}
    static double radius(double semitones){return .70-.48*(clamp(semitones,-LIMIT,LIMIT)+LIMIT)/(2*LIMIT);}
    static double volume(double pitchDelta){return clamp(.59-pitchDelta*.046,0,.92);}
    static final class Lesson {
        int step, held;
        boolean caught;
        void reset(){step=held=0;caught=false;}
        boolean finished(){return step>=LESSON.length;}
        boolean tick(boolean gate,double pitch){
            if(finished())return false;
            if(!gate){
                if(caught){caught=false;step++;}
                held=0;return false;
            }
            if(caught)return false;
            if(Math.abs(pitch-LESSON[step])>.40){held=0;return false;}
            if(++held>=9){caught=true;return true;}
            return false;
        }
    }
    private ThereminField(){}
}
