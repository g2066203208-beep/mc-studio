package dev.cloudwindow;

import java.util.concurrent.atomic.AtomicInteger;

public final class SableAttachmentGuardTest {
    public static final class Mock {
        public Object getContaining(String entity){
            if(entity.equals("plot"))return this;
            if(entity.equals("fault"))throw new IllegalStateException("diagnostic");
            return null;
        }
        public Object getTrackingOrVehicleSubLevel(String entity){
            return entity.equals("deck")?this:null;
        }
    }
    static void check(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        var h=SableAttachmentGuard.Hooks.resolve(new Mock(),String.class);
        var failures=new AtomicInteger();
        java.util.function.Consumer<Throwable> log=e->failures.incrementAndGet();
        check(SableAttachmentGuard.test(false,null,"plain",log));
        check(!SableAttachmentGuard.test(true,null,"unknown",log));
        check(SableAttachmentGuard.test(true,h,"plain",log));
        check(!SableAttachmentGuard.test(true,h,"plot",log));
        check(!SableAttachmentGuard.test(true,h,"deck",log));
        check(!SableAttachmentGuard.test(true,h,"fault",log));
        check(failures.get()==1);
        System.out.println("SableAttachmentGuardTest: optional absent, plain, plot, tracked deck, unavailable, exception all OK");
    }
}
