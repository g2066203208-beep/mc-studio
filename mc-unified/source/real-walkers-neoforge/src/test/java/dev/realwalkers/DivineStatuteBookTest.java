package dev.realwalkers;

import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public final class DivineStatuteBookTest {
    public static void main(String[] args){
        var hall=new BlockPos(400,90,800);
        var book=DivineStatuteBook.anchor(hall);
        var center=DivineGallery.tableCenter(hall);
        check(book.equals(center.above())&&!book.equals(center.above(3)),"book distinct from caption");
        check(DivineGallery.build(hall).contains(book.below())&&!DivineGallery.build(hall).contains(book),"real tabletop supports book");
        for(int i=0;i<DivineGallery.SPEAKER_RANKS;i++){
            check(!book.equals(DivineGallery.mainSeat(hall,i))&&!book.equals(DivineGallery.mainIcon(hall,i)),
                "book does not overlap main seat or plinth");
        }

        var empty=DivineStatuteBook.pages(List.of());
        check(empty.size()==4&&empty.getLast().contains("没有已通过"),"no fabricated default statute");
        check(empty.getFirst().contains("天使神")&&empty.get(1).contains("严格过半"),"documented rules");
        var typed=new DivineWorldRules.PopulationRule(ResourceLocation.parse("minecraft:pig"),
            DivineWorldRules.ALL,DivineWorldRules.PopulationMode.PREVENT);
        var rows=new ArrayList<DivineLawCouncil.Law>();
        rows.add(new DivineLawCouncil.Law(UUID.randomUUID(),"城镇议事纪要","angel",3,0,1,4,80,null));
        rows.add(new DivineLawCouncil.Law(UUID.randomUUID(),typed.preview(),"angel",4,1,0,5,81,typed));
        rows.add(new DivineLawCouncil.Law(UUID.randomUUID(),"法".repeat(96),"angel",4,0,0,4,82,null));
        var page=DivineStatuteBook.pages(rows);
        check(page.size()==7&&page.get(3).contains("仅记录")&&!page.get(3).contains("种群"),"plain and typed law distinctions");
        check(page.get(4).contains("种群规则 · 已通过")&&page.get(4).contains("minecraft:pig")&&page.get(4).contains("4 / 5"),
            "actual adopted typed fields");
        check(page.get(6).contains("第 3 条（续）")&&page.get(6).contains("法".repeat(31)),"long text paginates without truncation");
        check(DivineStatuteBook.pages(Collections.nCopies(DivineLawCouncil.MAX_LAWS,rows.getLast())).size()==2*DivineLawCouncil.MAX_LAWS+3,
            "complete ledger supports full capacity");
        var bytes=Unpooled.buffer();
        try{
            DivineStatuteBookPacket.CODEC.encode(bytes,new DivineStatuteBookPacket(page));
            check(DivineStatuteBookPacket.CODEC.decode(bytes).pages().equals(page)&&!bytes.isReadable(),"reader wire round trip");
        }finally{bytes.release();}
        System.out.println("DivineStatuteBookTest PASS");
    }
    private static void check(boolean okay,String label){if(!okay)throw new AssertionError(label);}
}
