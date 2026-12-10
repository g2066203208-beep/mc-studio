package dev.realwalkers.aquaticorchestra;
public final class ViolinBoardCheck {
    static void need(boolean b){if(!b)throw new AssertionError("violin contact");}
    public static void main(String[] args){
        for(int s=0;s<4;s++){need(ViolinBoard.mask(ViolinBoard.x(s))==1<<s);need(ViolinBoard.has(s,0,true));need(ViolinBoard.has(s,0,false));}
        for(int s=0;s<3;s++)need(ViolinBoard.mask((ViolinBoard.x(s)+ViolinBoard.x(s+1))/2)==3<<s);
        for(int f=0;f<8;f++)need(ViolinBoard.finger(ViolinBoard.y(f))==f);
        need(!ViolinBoard.has(1,4,false)&&!ViolinBoard.has(3,4,true));
        var bow=new ViolinBoard();
        need(!bow.stroke(true,1,1.3,1.3));
        need(bow.stroke(true,1,1.3,1.4)&&bow.stroke(true,1,1.4,1.3));
        need(!bow.stroke(false,1,1.3,1.45));
        need(!bow.stroke(true,0,1.3,1.45));
        System.out.println("Violin: four single/double string positions, nonlinear fingerboard, motion/release gates.");
    }
}
