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
        float s=side(wing), pair=wing/2, phase=time-pair*.28f;
        float step=(float)Math.sin(gait*.6662f+(s<0?0:Math.PI)-pair*.1f);
        float flap=(float)Math.sin(time*1.9f-pair*.30f);
        float ground=1-flight;
        // The entire feather surface turns from the shoulder, never feather by feather.
        return s*(ground*(.28f+.045f*pair + .055f*still(flight)*(float)Math.sin(phase)
                + .048f*stride*step + .17f*crouch + .13f*strike - .13f*airborne)
                + flight*(.035f + .24f*flap))
                + turn*.085f*(1-.45f*flight);
    }
    float lift(float time,float gait,float flight,int wing,boolean root) {
        float s=side(wing), pair=wing/2, phase=time-pair*.28f;
        float step=(float)Math.cos(gait*.6662f+(s<0?0:Math.PI)-pair*.1f);
        float flap=(float)Math.cos(time*1.9f-pair*.30f);
        return s*((1-flight)*(-.17f + .035f*still(flight)*(float)Math.cos(phase)
                + .032f*stride*step - .065f*crouch + .09f*airborne + .06f*strike)
                + flight*(.055f + .18f*flap))-turn*.045f;
    }
    /** Positive model-space Z is behind the vanilla torso. Keep shoulders away from arm arcs. */
    float backClearance(float flight) {return .09f+.06f*stride+.07f*crouch+.16f*strike+.055f*airborne+.06f*flight;}
    float outwardClearance() {return .040f+.044f*strike+.024f*crouch;}
}
