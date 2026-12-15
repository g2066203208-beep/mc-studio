package dev.realwalkers.wagon;

/** Torque-only low-speed bench drive. All inputs come from the native solver. */
final class WagonRollController {
    static final double TARGET_MPS=.78;
    static final double MAX_WHEEL_RADS=TARGET_MPS/WagonWheelTreadLayout.RADIUS;
    private WagonRollController(){}
    /** +X axle on a cart moving towards local -Z requires a negative wheel angular velocity. */
    static double relativeImpulsePerMass(double signedAngularSpeed,double forwardSpeed,double sidewaysSpeed,double upDot){
        if(!Double.isFinite(signedAngularSpeed)||!Double.isFinite(forwardSpeed)||!Double.isFinite(sidewaysSpeed)
            || !Double.isFinite(upDot)||upDot<.965||forwardSpeed>1.15||Math.abs(sidewaysSpeed)>.30)return 0;
        double error=-MAX_WHEEL_RADS-signedAngularSpeed;
        return Math.max(-.25,Math.min(.10,error*.30));
    }
    static boolean accepted(int nativeWheelConstraints,int actualGroundContacts,double leastRollingAngle,double forwardDistance,
                             double maximumSideShift,double maximumSlip,double minimumBodyUp,double maximumJointError) {
        return nativeWheelConstraints==4&&actualGroundContacts==4&&leastRollingAngle>.20&&forwardDistance>.28&&maximumSideShift<.25
         &&maximumSlip<.75&&minimumBodyUp>.95&&maximumJointError<.025;
    }
}
