package dev.realwalkers;

/** A renderer-local overlay on the authored wing rig; no packets, AI ticks, or extra render pass. */
final class WingMotion {
    float stride, crouch, strike, airborne, turn;
    private float last=Float.NaN, previousYaw=Float.NaN;
    void update(float age,float amount,boolean sneak,float attacking,boolean jumping,float bodyYaw) {
        float dt=Float.isNaN(last)?1:Math.clamp(age-last,0,2);
        if(dt<=0)return;
        last=age;
        float yawDelta=Float.isNaN(previousYaw)?0:wrap(bodyYaw-previousYaw)/dt;
        previousYaw=bodyYaw;
        stride=approach(stride,Math.clamp(amount*2.4f,0,1),dt*.24f);
        crouch=approach(crouch,sneak?1:0,dt*.20f);
        strike=approach(strike,attacking,dt*(attacking>strike?.46f:.17f));
        airborne=approach(airborne,jumping?1:0,dt*(jumping?.43f:.25f));
        turn=approach(turn,Math.clamp(yawDelta/18f,-1,1),dt*.31f);
    }
    private static float approach(float from,float value,float step) {return from+Math.clamp(value-from,-step,step);}
    private static float wrap(float v){return (v+180)%360<0?(v+180)%360+180:(v+180)%360-180;}
    static float side(int wing){return wing==0||wing==3||wing==4?-1:1;}
    private float still(float flight){return (1-flight)*(1-stride)*(1-crouch)*(1-strike)*(1-airborne);}
    float sweep(float time,float gait,float flight,int wing,boolean root) {
        float s=side(wing), lag=root?0:.60f, phase=time-(wing/2)*.34f-lag;
        float beat=(float)Math.sin(gait*1.18f-lag+(s<0?0:Math.PI));
        float ground=1-flight;
        return s*(.112f*still(flight)*(float)Math.sin(phase)
                + ground*(stride*(root?.175f:.102f)*beat
                + crouch*(root?.100f:.065f)*(float)Math.sin(phase*.74f)
                + airborne*(root?.22f:.15f) - strike*(root?.18f:.1f)))
                + turn*(root?.105f:.146f)*(1-.5f*flight);
    }
    float lift(float time,float gait,float flight,int wing,boolean root) {
        float s=side(wing), lag=root?0:.63f, phase=time-(wing/2)*.34f-lag;
        float beat=(float)Math.cos(gait*1.18f-lag+(s<0?0:Math.PI));
        return s*(.064f*still(flight)*(float)Math.cos(phase-.31f)
                +(1-flight)*(stride*(root?.125f:.085f)*beat
                - crouch*(root?.127f:.074f)
                + airborne*(root?.156f:.132f)
                + strike*(root?.112f:.048f)))
                - turn*(root?.064f:.087f);
    }
    /** Positive model-space Z is behind the vanilla torso. Keep shoulders away from arm arcs. */
    float backClearance(float flight) {return .09f+.06f*stride+.07f*crouch+.16f*strike+.055f*airborne+.06f*flight;}
    float outwardClearance() {return .040f+.044f*strike+.024f*crouch;}
}
