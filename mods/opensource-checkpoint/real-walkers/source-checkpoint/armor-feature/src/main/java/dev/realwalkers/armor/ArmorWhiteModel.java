package dev.realwalkers.armor;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Pure Java Godone armor geometry kernel. Units are Minecraft model pixels (16 px = 1 block). */
public final class ArmorWhiteModel {
    public enum Helmet { HOOD, HELM, CREST }
    public enum Mantle { NONE, SHORT, LONG }
    public enum Weight { LIGHT, MEDIUM, HEAVY }
    public enum Shoulder { LOW, LAYERED, TOWER }
    public enum Length { SHORT, NORMAL, LONG }
    public enum Scale { SMALL, NORMAL, LARGE }
    public enum Surface { SMOOTH, FUR }
    public enum Shape { OPEN_SHELL, VOLUME, THIN_SHEET }
    public record Plan(Helmet helmet, Mantle mantle, Weight weight, Shoulder shoulder, boolean faceGuard,
                       boolean symmetric, Length length, Scale scale, Surface surface, long seed) {
        public Plan { Objects.requireNonNull(helmet); Objects.requireNonNull(mantle);
                      Objects.requireNonNull(weight); Objects.requireNonNull(shoulder);
                      Objects.requireNonNull(length); Objects.requireNonNull(scale); Objects.requireNonNull(surface); }
    }
    public record Context(String faction, String climate, String craft, int era, long worldSeed) {
        public Context {
            Objects.requireNonNull(faction); Objects.requireNonNull(climate); Objects.requireNonNull(craft);
            if (era < 0) throw new IllegalArgumentException("era must be non-negative");
        }
    }
    public record Part(String id, String slot, String purpose, Shape shape,
                       double x, double y, double z, double dx, double dy, double dz,
                       double turn, int omittedFace) {
        public Part {
            Objects.requireNonNull(shape);
            for (double d : new double[]{x,y,z,dx,dy,dz,turn}) if (!Double.isFinite(d))
                throw new IllegalArgumentException("non-finite geometry");
            if (Math.min(dx,Math.min(dy,dz))<=0 || Math.max(dx,Math.max(dy,dz))>32)
                throw new IllegalArgumentException("invalid extent");
            if (omittedFace < -1 || omittedFace > 5) throw new IllegalArgumentException("invalid face");
        }
    }
    public record Model(Plan plan, List<Part> parts, String geometryId) {
        public Model { parts=List.copyOf(parts); }
    }
    private static final String PROFILE="/data/realwalkers/armor_learning/malenia_v1.properties";
    private static final int[][] QUADS={{0,3,2,1},{4,5,6,7},{0,1,5,4},{3,7,6,2},{0,4,7,3},{1,2,6,5}};
    private static final double MIN_D=0.04;
    private ArmorWhiteModel(){}

    public static Properties learningProfile() {
        try (InputStream in=ArmorWhiteModel.class.getResourceAsStream(PROFILE)) {
            if(in==null) throw new IllegalStateException("Missing armor learning profile");
            var p=new Properties();p.load(in);return p;
        } catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static <E extends Enum<E>> E parse(Class<E> type,String val) {
        try {return Enum.valueOf(type,val);} catch(Exception e) {throw new IllegalArgumentException("Bad "+type.getSimpleName()+": "+val);}
    }
    /**
     * Safe interface for an LLM: accept only nine approved fields and enum tokens.
     * Caller owns language interpretation; never execute generated commands, scripts or mesh data.
     */
    public static Plan fromPlannerOutput(String text,long seed) {
        if(text==null || text.length()>512) throw new IllegalArgumentException("Plan too long");
        var fields=new HashMap<String,String>();
        Set<String> keys=Set.of("helmet","mantle","weight","shoulder","faceGuard","symmetric","length","scale","surface");
        for(String line:text.strip().split("\\R")){
            String[] p=line.strip().split("=", -1);
            if(p.length!=2 || !keys.contains(p[0]) || fields.putIfAbsent(p[0],p[1])!=null)
                throw new IllegalArgumentException("Unknown or duplicate plan field");
        }
        if(!fields.keySet().equals(keys)) throw new IllegalArgumentException("Plan incomplete");
        return new Plan(parse(Helmet.class,fields.get("helmet")),parse(Mantle.class,fields.get("mantle")),
            parse(Weight.class,fields.get("weight")),parse(Shoulder.class,fields.get("shoulder")),
            bool(fields.get("faceGuard")),bool(fields.get("symmetric")),parse(Length.class,fields.get("length")),
            parse(Scale.class,fields.get("scale")),parse(Surface.class,fields.get("surface")),seed);
    }
    private static boolean bool(String val) {
        if(!val.equals("true")&&!val.equals("false")) throw new IllegalArgumentException("bad boolean");
        return "true".equals(val);
    }
    public static Plan fromWorld(Context c) {
        long seed=c.worldSeed() ^ uchash(c.faction()) ^ Long.rotateLeft(uchash(c.craft()),21)
            ^ Long.rotateLeft(uchash(c.climate()),40) ^ (0x9E3779B97F4A7C15L*c.era());
        var r=new SplittableRandom(seed);
        boolean cold=Set.of("cold","alpine","雨雪","高山").contains(c.climate());
        boolean durable=Set.of("forge","iron","钢铁","锻造").contains(c.craft());
        return new Plan(r.nextInt(4)==0?Helmet.CREST:(durable?Helmet.HELM:Helmet.HOOD),
            cold?Mantle.LONG:(r.nextBoolean()?Mantle.SHORT:Mantle.NONE),
            durable?Weight.HEAVY:(cold?Weight.MEDIUM:Weight.LIGHT),
            durable?Shoulder.LAYERED:Shoulder.LOW,durable,true,cold?Length.LONG:Length.NORMAL,
            durable?Scale.LARGE:Scale.NORMAL,cold?Surface.FUR:Surface.SMOOTH,seed);
    }
    public static Model unique(Plan p,Set<String> existingGeometry) {
        Objects.requireNonNull(existingGeometry);
        for(int i=0;i<64;i++){
            Plan q=new Plan(p.helmet(),p.mantle(),p.weight(),p.shoulder(),p.faceGuard(),p.symmetric(),p.length(),p.scale(),p.surface(),
                p.seed()+i*0x9E3779B97F4A7C15L);
            Model m=create(q);
            if(existingGeometry.add(m.geometryId()))return m;
        }
        throw new IllegalStateException("No fresh geometry after 64 bounded attempts");
    }

    private static long uchash(String text){ long h=0xcbf29ce484222325L;for(int c:text.codePoints().toArray()) h=(h^c)*0x100000001b3L;return h; }
    private static void add(List<Part> a,String id,String slot,String purpose,Shape shape,
                            double x,double y,double z,double dx,double dy,double dz,double angle,int open){
        a.add(new Part(id,slot,purpose,shape,x,y,z,dx,dy,dz,angle,open));
    }
    public enum HangingOrnament { NONE, PENDANT }
    public static Model create(Plan p) { return create(p,HangingOrnament.NONE); }
    public static Model create(Plan p,HangingOrnament ornament) {
        Objects.requireNonNull(ornament);
        var profile=learningProfile();
        var r=new SplittableRandom(p.seed());
        double fit=0.04+r.nextDouble()*.25, d=0.15+p.weight().ordinal()*.24;
        double outerScale=switch(p.scale()){case SMALL->.85;case NORMAL->1;case LARGE->1.23;};
        double trim=switch(p.length()){case SHORT->.68;case NORMAL->1;case LONG->1.34;};
        double head=8*Double.parseDouble(profile.getProperty("helmetCoreWidthRatio"));
        double torso=8*Double.parseDouble(profile.getProperty("torsoCoreWidthRatio"));
        var a=new ArrayList<Part>();
        var exterior=new ArrayList<Part>();
        var hanging=new ArrayList<Part>();
        add(a,"head.shell","head","Outer skull silhouette; open at underside",Shape.OPEN_SHELL,0,28.40,0,head+fit,8.60,8.75+fit,0,2);
        add(exterior,"head.brow","head","Frames the upper edge of the eye opening",Shape.VOLUME,0,31.69,-4.29,7.90,.85,.70,0,-1);
        if(p.helmet()==Helmet.CREST)
            add(exterior,"head.ridge","head","Raised central crown silhouette",Shape.VOLUME,0,33.3+fit,0,(1.25+fit)*outerScale,(1.4+fit)*trim,6.65*outerScale,8+23*fit,-1);
        if(p.helmet()==Helmet.HOOD)
            add(hanging,"head.hood_tail","head","Rear drape; face opening remains clear",Shape.THIN_SHEET,0,25.6,4.6,8.25*outerScale,6.2*trim,MIN_D,0,-1);
        if(p.faceGuard())
            add(exterior,"head.guard","head","Narrow center nose guard; eyes remain clear laterally",Shape.VOLUME,0,27.65,-4.8,1.1+fit,4.25,.60,0,-1);
        add(a,"torso.shell","torso","Core torso coverage",Shape.OPEN_SHELL,0,18,0,torso+fit,12,4.8+d,0,2);
        add(exterior,"torso.plate","torso","Forward outer plate; independent of shoulder motion",Shape.OPEN_SHELL,0,20.55,-2.45,7.65,5.35,d*.24+.16,0,3);
        for(int side:new int[]{-1,1}){
            String s=side<0?"left":"right"; double x=side*(5.9+fit);
            double offset=p.symmetric()?fit:r.nextDouble(.05,.4);
            add(a,s+".arm","arm_"+s,"Arm-following sleeve shell",Shape.OPEN_SHELL,x,18.6,0,4.25+d,9.55,4.25+d,0,2);
            int plates=1+p.shoulder().ordinal();
            for(int i=0;i<plates;i++)
                add(exterior,s+".plate"+i,"arm_"+s,"Overlapping shoulder silhouette",Shape.OPEN_SHELL,x+side*(i*.29+offset),23.35-i*.93,-2.40,(4.60+d+i*.17)*outerScale,1.65+i*.18,(.40+d*.40)*outerScale,side*(8+i*8+offset*13),2);
            add(a,s+".leg","leg_"+s,"Leg-following greave with knee clearance",Shape.OPEN_SHELL,side*2.1,7.05,0,Math.min(4.08,4.05+d),8.7,4.35+d,0,3);
            add(a,s+".boot","leg_"+s,"Closed toe volume",Shape.VOLUME,side*2.1,1.29,-.48,Math.min(4.08,4.21+d),2.63,5.48+d,0,-1);
            if(p.weight()!=Weight.LIGHT)
                add(hanging,s+".skirt","leg_"+s,"Offset skirt plate, separate from greave",Shape.OPEN_SHELL,side*(4.3+offset),14.05-2.4*trim,0,(1.2+d)*outerScale,4.8*trim,(.48+d*.45)*outerScale,side*(8+fit*21),2);
        }

        if(p.mantle()!=Mantle.NONE){
            double len=Math.min(21.5,(p.mantle()==Mantle.LONG?16.8:8.5)*trim);
            add(hanging,"torso.mantle","torso","Thin rear fabric; stays attached at upper back",Shape.THIN_SHEET,0,23.5-len/2,3.10,
                (10.75+fit)*outerScale,len,MIN_D,0,-1);
        } else if(p.length()!=Length.NORMAL) {
            double len=4.2*trim;
            add(hanging,"torso.apron","torso","Length variation without adding a forbidden cape",Shape.THIN_SHEET,0,12.5-len/2,-3.10,4.8*outerScale,len,MIN_D,0,-1);
        }
        if(p.surface()==Surface.FUR){
            int tufts=5+p.scale().ordinal()*2;
            for(int i=0;i<tufts;i++){
                double u=(i-(tufts-1)/2.0), t=p.symmetric()?Math.abs(u):u;
                double n=(Math.sin((t+fit)*2.41)+1)*.5;
                add(hanging,"torso.pile"+i,"torso","Irregular overlapping collar tuft, actual white-mesh geometry",
                    Shape.VOLUME,u*1.18,23.15-.21*n,2.7,1.55*outerScale,(.85+.70*n)*trim,1.30+.28*n,u*9,-1);
            }
        }
        if(ornament==HangingOrnament.PENDANT)
            add(hanging,"torso.pendant","torso","Flat front hanging pendant; independent of mantle",Shape.THIN_SHEET,
                0,16.2,-3.36,1.00*outerScale,1.85*trim,.12,0,-1);
        return assembled(p,ArmorLayerAssembly.build(a,exterior,hanging).parts());
    }
    static Model assembled(Plan unchanged,List<Part> parts){
        if(parts.size()>Integer.parseInt(learningProfile().getProperty("productionMaxPieces"))
           || parts.stream().map(Part::id).distinct().count()!=parts.size())
            throw new IllegalArgumentException("Invalid assembled model parts");
        return new Model(unchanged,parts,hex(objText(parts)));
    }
    private static String hex(String mesh){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mesh.getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    public static String toObj(Model m){return "# Godone generated white model "+m.geometryId()+"\n"+objText(m.parts());}
    private static String objText(List<Part> parts){
        StringBuilder b=new StringBuilder();int idx=1;
        for(Part p:parts){
            b.append("o ").append(p.id()).append("\n");
            double y=p.dy()/2,x=p.dx()/2,z=p.dz()/2,a=Math.toRadians(p.turn()),co=Math.cos(a),si=Math.sin(a);
            double[][] local={{-x,-y,-z},{x,-y,-z},{x,y,-z},{-x,y,-z},{-x,-y,z},{x,-y,z},{x,y,z},{-x,y,z}};
            for(double[] v:local)
                b.append(String.format(Locale.ROOT,"v %.8f %.8f %.8f%n",(p.x()+v[0]*co-v[1]*si)/16,(p.z()+v[2])/16,(p.y()+v[0]*si+v[1]*co)/16));
            for(int f=0;f<QUADS.length;f++){
                if((p.shape()==Shape.THIN_SHEET && f>1) || f==p.omittedFace() || (f==0 && p.id().equals("head.shell"))) continue;
                b.append("f"); for(int j=3;j>=0;j--) b.append(' ').append(idx+QUADS[f][j]); b.append('\n');
            }
            idx+=8;
        }
        return b.toString();
    }
}
