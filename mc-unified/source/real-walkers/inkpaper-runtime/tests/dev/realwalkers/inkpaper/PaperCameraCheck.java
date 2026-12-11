package dev.realwalkers.inkpaper;

public final class PaperCameraCheck {
    enum View { FIRST, BACK, FRONT }
    private static void require(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var camera=new PaperCamera<>(View.BACK);
        require(camera.leave()==null);
        for(var v:View.values()){
            require(camera.enter(v)==View.BACK);
            require(camera.enter(View.FRONT)==null);
            require(camera.leave()==v);
            require(camera.leave()==null);
        }
        System.out.println("PaperCameraCheck: each of three entry modes selects back third person and restores original on detach");
    }
}
