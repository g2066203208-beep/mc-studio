package dev.realwalkers;

/** Independent elemental layer: sources are observed in the game world, never selected arbitrarily. */
public final class ArcaneElements{
 public enum Type{
  NEUTRAL("无相","通用星尘"),
  FIRE("焰火","舔过火光的熔源或点燃的营火"),
  WATER("潮汐","天然水源"),
  EARTH("岩脉","Y=40 以下的原生岩石"),
  WIND("风息","Y=95 以上、露天且离地的位置"),
  STORM("雷鸣","雷电落点附近"),
  GROWTH("生息","露天的花、树苗或成熟作物"),
  SHADOW("幽影","深暗之域的幽匿块，或恶魔世界的昏暗处");
  public final String label,source;
  Type(String label,String source){this.label=label;this.source=source;}
 }
 public record Signal(boolean heat,boolean water,boolean deepRock,boolean exposedAltitude,boolean freshLightning,boolean sunPlant,boolean deepShadow){}
 private ArcaneElements(){}
 public static Type choose(Signal s){
  if(s.freshLightning)return Type.STORM;
  if(s.heat)return Type.FIRE;
  if(s.water)return Type.WATER;
  if(s.sunPlant)return Type.GROWTH;
  if(s.deepShadow)return Type.SHADOW;
  if(s.deepRock)return Type.EARTH;
  if(s.exposedAltitude)return Type.WIND;
  return Type.NEUTRAL;
 }
 public static long interval(Type element){return element==Type.STORM?1800:900;}
}
