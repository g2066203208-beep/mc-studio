package dev.realwalkers.city;
public class FlatHorseLaneCheck{
    public static void main(String...args){
        for(int z=-1975;z<=1975;z++){
            int left=FlatHorseLane.x(z,-1),right=FlatHorseLane.x(z,1);
            if(right-left!=2||Math.abs(FlatHorseLane.parkingX(z,1)-right)!=3||
                Math.abs(FlatHorseLane.parkingX(z,-1)-left)!=3)throw new AssertionError("bad lane at "+z);
            if(z>-1975&&Math.abs(left-FlatHorseLane.x(z-1,-1))>1)throw new AssertionError("lane seam");
        }
        try{FlatHorseLane.x(0,0);throw new AssertionError("ambiguous heading accepted");}catch(IllegalArgumentException expected){}
        System.out.println("PASS two opposing native horse lanes and separate shoulder targets, including both real alignment seams");
    }
}
