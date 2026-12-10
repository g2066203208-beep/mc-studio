package dev.realwalkers;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

/** Six independent familiar body fragments retaining ordinary look, held-item and gait poses. */
final class FragmentGhostModel extends PlayerModel<Walker> {
    private final ModelPart[] posed;
    FragmentGhostModel(ModelPart root,boolean slim) {
        super(root,slim);
        posed=new ModelPart[]{head,hat,body,jacket,leftArm,leftSleeve,rightArm,rightSleeve,leftLeg,leftPants,rightLeg,rightPants};
    }
    @Override public void setupAnim(Walker actor,float phase,float amount,float age,float yaw,float pitch) {
        // Renderer model is shared across this rank's NPCs: reset before adding any offsets.
        for (var part:posed) part.resetPose();
        super.setupAnim(actor,phase,amount,age,yaw,pitch);
        float t=age*.105f+((actor.getUUID().hashCode()&255)/255f)*6.283f;
        float carry=(float)Math.sin(t+.4f), shift=(float)Math.cos(t*.8f);
        float stride=Math.min(1f,Math.abs(amount));
        // Head rises, torso stays central, shoulders part sideways, hips part vertically.
        offset(head,hat,.18f*shift,-2.85f+.30f*carry,.24f*shift);
        offset(body,jacket,0,-.48f+.16f*carry,0);
        offset(rightArm,rightSleeve,-2.30f-.29f*carry,.38f+osc(t,1.1f)*.44f,.20f+.33f*shift);
        offset(leftArm,leftSleeve,2.25f+.23f*carry,.48f+osc(t,2.4f)*.51f,.08f-.30f*shift);
        offset(rightLeg,rightPants,-.62f-.13f*shift,2.55f+osc(t,1.3f)*.32f,-.18f+.22f*stride);
        offset(leftLeg,leftPants,.60f+.14f*shift,2.72f+osc(t,2.1f)*.37f,.15f-.18f*stride);
        // Small angular drift along the same bounded phase; not loose debris or a frozen mannequin.
        rightArm.zRot-=.067f+.028f*osc(t,1f);leftArm.zRot+=.061f+.029f*osc(t,2.3f);
        leftLeg.zRot+=.045f+.017f*osc(t,3.3f);rightLeg.zRot-=.044f+.016f*osc(t,4.4f);
        rightSleeve.copyFrom(rightArm);leftSleeve.copyFrom(leftArm);
        rightPants.copyFrom(rightLeg);leftPants.copyFrom(leftLeg);
    }
    private static float osc(float t,float phase){return (float)Math.sin(t+phase);}
    private static void offset(ModelPart main,ModelPart second,float x,float y,float z){
        main.x+=x;main.y+=y;main.z+=z;second.copyFrom(main);
    }
}
