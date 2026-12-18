package dev.realwalkers;

import java.util.UUID;

final class GateSquadTicketsRecoveryCheck {
 public static void main(String[] args){
  var q=new GateSquadTickets<String>();
  var a=new UUID(0,1);var b=new UUID(0,2);var c=new UUID(0,3);var d=new UUID(0,4);
  need(q.enter("entry","",1,a,ignored->true)==null);
  var first=q.enter("entry","town/team",2,a,ignored->true);
  need(q.enter("entry","town/team",3,b,ignored->true)==first && first.order==2);
  need(q.enter("exit","town/team",4,c,ignored->true)!=first);
  need(q.enter("entry","town/team",5,c,ignored->false)!=first);
  first.sealed=true;
  need(q.enter("entry","town/team",6,d,ignored->true)!=first);
  q.leave("entry",first,a);q.leave("entry",first,b);need(first.members.isEmpty());
 }
 static void need(boolean v){if(!v)throw new AssertionError();}
}
