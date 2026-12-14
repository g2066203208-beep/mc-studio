package dev.realwalkers.currency;

/** Unit accounting, independent from character rank and from resource prices. */
public final class AngelCoinValue {
    public static final int TIERS=6;
    public static final int EXCHANGE_RATE=100;
    private AngelCoinValue() {}
    public static long deposit(long balance,int tier,int count) {
        if(balance<0||count<1)throw new IllegalArgumentException("Invalid wallet deposit");
        return Math.addExact(balance,Math.multiplyExact(units(tier),count));
    }
    public static long count(long balance,int tier) {
        if(balance<0)throw new IllegalArgumentException("Invalid wallet value");
        long digit=balance/units(tier);
        return tier==TIERS?digit:digit%EXCHANGE_RATE;
    }
    public static long units(int tier) {
        if(tier<1||tier>TIERS)throw new IllegalArgumentException("Unknown Angel Coin tier");
        long value=1L;
        for(int i=1;i<tier;i++)value=Math.multiplyExact(value,EXCHANGE_RATE);
        return value;
    }
}
