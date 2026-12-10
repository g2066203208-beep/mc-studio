package dev.realwalkers.aquaticorchestra;
public class CelloBowCheck {
    private static void require(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] argv){
        int[] opens={36,43,50,57};int total=0;
        for(int s=0;s<4;s++){
            require(CelloBow.string(CelloBow.ANGLE[s],-1)==s);
            require(CelloBow.MIDI[s][0]==opens[s]);
            total+=CelloBow.MIDI[s].length;
            require(CelloBow.finger(s,-1)==0);
            require(CelloBow.finger(s,100)==CelloBow.MIDI[s].length-1);
        }
        require(total==35);
        require(CelloBow.string(40,-1)==-1&&CelloBow.string(-40,-1)==-1);
        require(CelloBow.string(6.4,0)==0&&CelloBow.string(6,0)==1);
        var b=new CelloBow();
        require(!b.bow(false,0,0,6));
        require(!b.bow(true,0,0,0));
        require(b.bow(true,0,0,4)&&b.pressure()>.4);
        require(b.bow(true,0,4,-1));
        require(b.bow(true,0,-1,-1)&&b.bow(true,0,-1,-1)&&!b.bow(true,0,-1,-1));
        require(!b.bow(true,0,40,60));
        require(!b.bow(true,-1,3,-2));
        require(b.bow(true,2,-2,-7)&&!b.bow(false,2,-7,-11));
        System.out.println("Cello: four strings, 35 recorded stops, hysteresis, stop/reverse/release verified.");
    }
}
