package dev.cloudwindow.mixin.sablehandoff;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
/** QA opt-in: request more real destination columns, not a magnified or substituted terrain image. */
@Mixin(targets="dev.cloudwindow.NativeCloud",remap=false)
abstract class WideSurveyCoverageMixin {
    @ModifyConstant(method="coverage",constant=@Constant(intValue=6),require=1)
    private static int realwalkers$surveyWidth(int normalWidth){
        return Boolean.getBoolean("nativecloud.panoramaWideSurveyQa") ? 10 : normalWidth;
    }
}
