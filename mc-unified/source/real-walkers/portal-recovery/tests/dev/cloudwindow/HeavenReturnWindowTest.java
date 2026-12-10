package dev.cloudwindow;

/** Pure policy test; does not declare the render seam visually seamless. */
public final class HeavenReturnWindowTest {
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    public static void main(String[] args) {
        for(int y: new int[]{-64,126,322,1024}){
            int value=HeavenReturnWindow.anchor(y,true);
            require(HeavenReturnWindow.wideAnchor(value)&&HeavenReturnWindow.height(value,true)==y,"anchor round-trip");
            require(!HeavenReturnWindow.wideAnchor(y),"legacy y not encoded");
            for(int width:new int[]{2,4,6}){
                int encoded=HeavenReturnWindow.encodeHeight(y,width);
                require(HeavenReturnWindow.decodeWidth(encoded)==width,"wire width");
                require(HeavenReturnWindow.decodeHeight(encoded,width)==y,"wire Y");
            }
        }
        require(!HeavenReturnWindow.interior(-2,-2,4),"edge");
        require(HeavenReturnWindow.interior(-2,-1,4),"center below origin");
        require(HeavenReturnWindow.interior(-2,0,4),"center across origin");
        require(!HeavenReturnWindow.interior(-2,1,4),"other edge");
        require(!HeavenReturnWindow.replace(191,true,false,true,true,190),"retain usable overlap during falling/refresh");
        require(!HeavenReturnWindow.replace(191,true,true,true,true,190),"retain centered stage if falling");
        require(HeavenReturnWindow.replace(18,true,false,false,true,190),"recenter before falling");
        require(!HeavenReturnWindow.replace(17,true,false,false,true,190),"avoid frequent motion replacements");
        require(HeavenReturnWindow.replace(190,true,true,false,true,190),"idle refresh");
        require(HeavenReturnWindow.replace(12,false,false,true,true,190),"a missed location cannot use a stale stage");
        require(!HeavenReturnWindow.replace(11,false,false,true,true,190),"debounce position bounce");
        System.out.println("HEAVEN_RETURN_WINDOW_POLICY_OK");
    }
}
