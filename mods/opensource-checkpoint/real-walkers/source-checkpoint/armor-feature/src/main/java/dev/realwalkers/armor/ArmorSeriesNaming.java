package dev.realwalkers.armor;

import java.util.Objects;
import java.util.Optional;

/** Names original series from explicit story facts; palette changes never imply a new identity. */
public final class ArmorSeriesNaming {
    public enum Character { DILIGENT, COOPERATIVE, RESILIENT, UNKNOWN }
    public enum Profession { GUARD, FERRY_CREW, RESCUE_CREW, TRAIL_BUILDER, UNKNOWN }
    public enum Duty { SUSTAINED_WATCH, COLLABORATIVE_PROTECTION, FRONTIER_WORK, UNKNOWN }
    public enum Scene { GATE_NIGHT_WATCH, FERRY_STORM, WATER_RESCUE, DAWN_SETTLEMENT_TRAIL, UNKNOWN }
    public enum Origin { ORIGINAL_SERIES, EXISTING_VARIANT, ACQUIRED }
    public record Context(Character character,Profession profession,Duty duty,Scene scene) {
        public Context { Objects.requireNonNull(character);Objects.requireNonNull(profession);
            Objects.requireNonNull(duty);Objects.requireNonNull(scene); }
    }
    public record Series(String idiom,String classicalSource,String citation,String designCue,String story) {}
    private ArmorSeriesNaming() {}

    public static Optional<Series> name(Origin origin, Context c, Optional<Series> established) {
        Objects.requireNonNull(origin);Objects.requireNonNull(c);Objects.requireNonNull(established);
        if(established.isPresent() || origin!=Origin.ORIGINAL_SERIES) return established;
        if(c.character()==Character.DILIGENT && c.profession()==Profession.GUARD
            && c.duty()==Duty.SUSTAINED_WATCH && c.scene()==Scene.GATE_NIGHT_WATCH)
            return series("有备无患","《左传·襄公十一年》",5294,"窄横视缝配低反光护面","值夜前先查灯笼、绳索和门闩，免得到出事才发现不齐。");
        if(c.character()==Character.COOPERATIVE && c.duty()==Duty.COLLABORATIVE_PROTECTION
            && ((c.profession()==Profession.FERRY_CREW && c.scene()==Scene.FERRY_STORM)
                || (c.profession()==Profession.RESCUE_CREW && c.scene()==Scene.WATER_RESCUE)))
            return series("风雨同舟","语本《孙子·九地》",7272,"留出协作时的动作余量，使用快拆扣和避水外层","暴雨里一人稳船、一人接住落水者，两人配合才能把人带回岸上。");
        if(c.character()==Character.RESILIENT && c.profession()==Profession.TRAIL_BUILDER
            && c.duty()==Duty.FRONTIER_WORK && c.scene()==Scene.DAWN_SETTLEMENT_TRAIL)
            return series("披荆斩棘","《后汉书·冯异传》",947,"耐磨便修补的护膝和贴身工具袋","开路队砍开荆棘、清掉绊脚碎石，给聚落开出第一条能运货的路。");
        return Optional.empty();
    }
    private static Optional<Series> series(String idiom,String source,int id,String cue,String story) {
        return Optional.of(new Series(idiom,source,"https://dict.idioms.moe.edu.tw/idiomView.jsp?ID="+id,cue,story));
    }
}
