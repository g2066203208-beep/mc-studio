package dev.realwalkers;

import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.util.List;
import net.minecraft.nbt.CompoundTag;

public final class GodoneOriginTest {
    static void check(boolean b,String what){if(!b)throw new AssertionError(what);}
    public static void main(String[] args)throws Exception{
        var types=GodoneOrigin.catalogue();
        check(types.stream().map(GodoneOrigin.Deity::id).toList().equals(List.of("villager","mechanical","arcane","undead","illager","angel")),"exact fixed six");
        check(types.stream().filter(x->!x.id().equals("mechanical")).allMatch(x->x.icon().startsWith("minecraft:")),"other native item icons");
        check(GodoneOrigin.existing("mechanical").orElseThrow().icon().equals("create:cogwheel"),"native Create gear");
        var no=GodoneOrigin.choose(GodoneOrigin.Kind.GODLESS,"");
        check(no.hardcore()&&no.faithId().isEmpty(),"godless permanent-death flag");
        for(var c:types)check(!GodoneOrigin.choose(GodoneOrigin.Kind.EXISTING,c.id()).hardcore(),"only godless forces hardcore");
        var rising=GodoneOrigin.choose(GodoneOrigin.Kind.RISING,"");
        try{GodoneOrigin.choose(GodoneOrigin.Kind.WILD,"");throw new AssertionError("new Wild accepted");}
        catch(IllegalArgumentException expected){}
        var wild=new GodoneOrigin.Choice(GodoneOrigin.Kind.WILD,"wild_123456789abc","godone:wild_123456789abc","wild_123456789abc");
        check(GodoneOrigin.decode(wild.tag()).orElseThrow().equals(wild),"legacy Wild is readable");
        check(!rising.equals(wild)&&!rising.hardcore()&&!wild.hardcore(),"distinct wild and newborn routes");
        check(GodoneOrigin.decode(new CompoundTag()).isEmpty(),"legacy blank not migrated");
        var temp=Files.createTempDirectory("godone-origin-test");
        try{
            check(GodoneOrigin.read(temp).isEmpty(),"legacy path untouched");
            GodoneOrigin.writeNew(temp,no);
            check(GodoneOrigin.read(temp).orElseThrow().equals(no),"read back native marker");
            GodoneOrigin.writeNew(temp,no);
            try{GodoneOrigin.writeNew(temp,wild);throw new AssertionError("overwrote original origin");}
            catch(FileAlreadyExistsException good){}
            check(GodoneOrigin.read(temp).orElseThrow().equals(no),"original marker unchanged");
        }finally{Files.deleteIfExists(temp.resolve("godone-origin.dat"));Files.deleteIfExists(temp);}
        System.out.println("GODONE_ORIGIN_POLICY_PASS fixed catalog, new-world round trip, hardcore split, legacy protection");
    }
}
