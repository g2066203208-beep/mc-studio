package dev.cloudwindow;

public final class PortalPreviewFogCheck {
    public static void main(String[] args){
        var sky=PortalPreviewFog.forTerrain(64,80,225.78,63);
        if(sky.start()<185 || sky.end()<215)throw new AssertionError(sky);
        var nearby=PortalPreviewFog.forTerrain(192,240,110,63);
        if(nearby.start()!=192||nearby.end()!=240)throw new AssertionError(nearby);
        var broken=PortalPreviewFog.forTerrain(64,80,Double.NaN,63);
        if(broken.start()!=64||broken.end()!=80)throw new AssertionError(broken);
        System.out.println("A sky-height viewport extends only its scoped fog; far-enough settings remain unchanged.");
    }
}
