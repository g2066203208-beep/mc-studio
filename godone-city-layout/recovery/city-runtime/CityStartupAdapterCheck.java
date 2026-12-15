package dev.realwalkers.city;
import java.util.List;
import java.nio.file.Files;
public final class CityStartupAdapterCheck {
    public static void main(String[] args) throws Exception{
        var r=CityStartupAdapter.parse(List.of("# chunk x z count radius","qicheng -9 10 12 2","rockforge 17 -8 25 2"));
        if(r.size()!=2||r.getFirst().x()!=-9||r.getLast().radius()!=2)throw new AssertionError(r);
        for(var input:List.of(List.of("q 0 0 10 1"),List.of("q 0 0 1 21"),
                List.of("q 0 0 1 1","q 2 1 2 1"),List.of("q 1874901 0 1 1"))){
            try{CityStartupAdapter.parse(input);throw new AssertionError(input);}
            catch(IllegalArgumentException expected){}
        }
        var auto=CityStartupAdapter.parse(List.of("auto qicheng -9 10 12 2 8","auto rockforge 17 -8 25 2 9"));
        if(auto.getFirst().minimumSpacing()!=8 || auto.getLast().x()!=17)throw new AssertionError(auto);
        try { CityStartupAdapter.parse(List.of("auto qicheng -9 10 12 2 8","rockforge 17 -8 25 2"));throw new AssertionError("accepted mixed"); }
        catch(IllegalArgumentException expected){}
        var dir=Files.createTempDirectory("godone-city-check-");
        var output=dir.resolve("checkpoint.json");
        try{
            if(!CityStartupAdapter.publish(output,"original")
               || CityStartupAdapter.publish(output,"replacement")
               || !Files.readString(output).equals("original")
               || !CityStartupAdapter.parse(List.of("# empty manifest")).isEmpty())
                throw new AssertionError("publish not one-shot");
        } finally {Files.deleteIfExists(output);Files.deleteIfExists(dir);}
        System.out.println("City startup manifest bounds, duplicates and chunk coordinates and no-overwrite publication passed");
    }
}
