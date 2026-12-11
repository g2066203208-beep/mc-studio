package dev.realwalkers.aquaticorchestra;

/** Keep the three-dimensional score in front as the player turns, without snapping through the wrap seam. */
final class HornEchoHeading {
    private static final float MAX_DEGREES_PER_TICK=24f;
    private float previous, current;

    void reset(float yaw) {
        previous=current=Float.isFinite(yaw)?wrap(yaw):0f;
    }
    void track(float yaw) {
        previous=current;
        if(!Float.isFinite(yaw))return;
        float delta=wrap(wrap(yaw)-current);
        current=wrap(current+Math.clamp(delta,-MAX_DEGREES_PER_TICK,MAX_DEGREES_PER_TICK));
    }
    float render(float partial) {
        float elapsed=Float.isFinite(partial)?Math.clamp(partial,0f,1f):0f;
        return wrap(previous+wrap(current-previous)*elapsed);
    }
    private static float wrap(float yaw) {
        float r=yaw%360f;
        if(r>=180f)r-=360f;
        if(r< -180f)r+=360f;
        return r;
    }
}
