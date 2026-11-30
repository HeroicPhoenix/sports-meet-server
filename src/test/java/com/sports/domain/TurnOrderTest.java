package com.sports.domain;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TurnOrderTest extends EngineFixture {
 void dual(){s.players=new ArrayList<>(List.of("P1","P2"));add("a",Role.TWIN,0);add("b",Role.TWIN,0).player="P1";add("c",Role.TWIN,0).player="P2";add("d",Role.TWIN,0).player="P2";}
 @Test void chooseEitherEveryPlayerSegmentWithoutChangingPriorityRing(){dual();run(f("NEXT_TURN",""));assertEquals("TURN_ORDER",s.decision.kind);assertEquals(Set.of("a","b"),s.decision.options.keySet());answer("b");assertEquals("b",s.active);answer("ROLL");assertEquals("a",s.active);answer("ROLL");assertEquals("TURN_ORDER",s.decision.kind);assertEquals("P2",s.decision.player);answer("d");answer("ROLL");assertEquals("c",s.active);answer("ROLL");assertEquals("TURN_ORDER",s.decision.kind);answer("a");assertEquals("a",s.active);assertEquals(List.of("a","b","c","d"),s.order);}
 @Test void eliminatedPartnerIsNeverOffered(){dual();s.racers.get("b").status="ELIMINATED";run(f("NEXT_TURN",""));assertEquals("a",s.active);assertEquals("MAIN_ACTION",s.decision.kind);}
 @Test void extraTurnKeepsRemainingPartner(){dual();s.pendingNormal.add("b");s.normalCursor=2;s.extras.add("a");run(f("NEXT_TURN",""));assertEquals("a",s.active);assertEquals(List.of("b"),s.pendingNormal);answer("ROLL");assertEquals("b",s.active);assertTrue(s.pendingNormal.isEmpty());}
 @Test void anotherPlayerCannotChooseTurnOrder(){dual();run(f("NEXT_TURN",""));assertThrows(RuleException.class,()->new GameEngine().execute(s,"P2","DECIDE",Map.of("decisionId",s.decision.id,"option","b"),rng));assertEquals("TURN_ORDER",s.decision.kind);}
 @Test void bubbleTriggerContextForMerchantAndScoocher(){add("a",Role.DICEMONGER,0);add("b",Role.SCOOCHER,10);s.active="b";s.rerolls.put("a:DICEMONGER",1);var use=ability("a","reroll","a:DICEMONGER");use.text="b";run(use);var merchant=s.events.stream().filter(e->e.type.equals("AbilityUseAccepted")&&e.actor.equals("a")).findFirst().orElseThrow();assertEquals("OTHER",merchant.data.get("triggerMode"));var dog=s.events.stream().filter(e->e.type.equals("AbilityUseAccepted")&&e.actor.equals("b")).findFirst().orElseThrow();assertEquals("OTHER",dog.data.get("triggerMode"));}
}
