package com.sports.domain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sports.platform.Json;
import com.sports.game.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class SurvivorAndCycleTest extends EngineFixture {
 private void players(int count){s.players.clear();s.scores.clear();s.hands.clear();for(int i=1;i<=count;i++){String p="P"+i;s.players.add(p);s.scores.put(p,0);s.hands.put(p,new ArrayList<>());}}
 @ParameterizedTest @ValueSource(ints={1,2,3,4,5,6,7,8,9,10}) void twoSurvivorsAwardRunnerUpWithoutMovingIt(int count){
  players(count);add("first",Role.TWIN,29);add("second",Role.ALCHEMIST,7).player=count==1?"P1":"P2";
  run(move("first",1,"ROLL_MAIN"));assertEquals("RACE_RESULT",s.phase);assertEquals(2,s.awards.size());assertEquals("first",s.awards.get(0).racer);assertEquals("second",s.awards.get(1).racer);assertEquals(7,pos("second"));assertEquals("LAST_REMAINING",s.awards.get(1).reason);assertEquals(0,events("Finished","second"));assertEquals(0,events("MoveCommitted","second"));assertEquals(count==1?4:3,s.scores.get("P1"));if(count>1)assertEquals(1,s.scores.get("P2"));
 }
 @ParameterizedTest @ValueSource(ints={1,2,3,4,9,10}) void soleSurvivorGetsChampionImmediately(int count){
  players(count);add("mouth",Role.MOUTH,4);add("victim",Role.TWIN,6).player=count==1?"P1":"P2";run(move("mouth",2,"ROLL_MAIN"));assertEquals("RACE_RESULT",s.phase);assertEquals(1,s.awards.size());assertEquals(1,s.awards.getFirst().rank);assertEquals(6,pos("mouth"));assertEquals(3,s.scores.get("P1"));assertEquals(0,events("Finished","mouth"));
 }
 @Test void threeRemainingStillRaceForSecond(){add("first",Role.TWIN,29);add("second",Role.ALCHEMIST,7);add("third",Role.LEGS,8);run(move("first",1,"ROLL_MAIN"));assertEquals("RACING",s.phase);assertEquals(1,s.awards.size());}
 @Test void bothFinishSameBatchKeepArrivalOrder(){add("first",Role.TWIN,29);add("second",Role.ALCHEMIST,28);var m=move("first",1,"ROLL_MAIN");m.targets.add("second");m.amounts.add(2);run(m);assertEquals(List.of("first","second"),s.awards.stream().map(x->x.racer).toList());assertEquals(2,events("Finished",null));}
 @Test void allEliminatedEndWithoutInventingAwards(){add("a",Role.TWIN,4).status="ELIMINATED";add("b",Role.ALCHEMIST,5).status="ELIMINATED";run(f("NEXT_TURN",""));assertEquals("RACE_RESULT",s.phase);assertTrue(s.awards.isEmpty());}
 @Test void babyDogCycleStopsBeforeThirdRepulsion(){add("dog",Role.SCOOCHER,4);add("baby",Role.HUGE_BABY,0);add("other",Role.TWIN,20);run(move("baby",4,"ROLL_MAIN"));assertEquals("RACING",s.phase);assertEquals(3,pos("dog"));assertEquals(4,pos("baby"));assertEquals(2,events("RoleTriggered","baby"));assertEquals(1,events("AbilityUseAccepted","dog"));assertTrue(events("TriggerSkippedByCycleRule","dog")>0);assertEquals(0,events("EnginePaused",null));assertTrue(s.frames.isEmpty());run(f("ROOT",""),move("baby",1,"ROLL_MAIN"));assertEquals(5,pos("baby"));}
 @Test void arbitraryMoveIntoExhaustedRepulsionKeepsLastPosition(){add("other",Role.TWIN,3);add("baby",Role.HUGE_BABY,4);s.effectCounts.put(CycleGuard.effect("PASSIVE:baby:HUGE_BABY","repel",List.of("other")),2);run(move("other",1,"EFFECT_MOVE"));assertEquals(3,pos("other"));assertEquals("RACING",s.phase);assertEquals(0,events("RoleTriggered","baby"));assertEquals(0,events("MoveCommitted",null));assertEquals(0,events("AbilityUseCompleted",null));}
 @Test void cancelledBatchDoesNotLeakEarlierRepulsionEventsOrCounts(){add("other",Role.TWIN,4);add("baby1",Role.HUGE_BABY,6);add("baby2",Role.HUGE_BABY,5);String first=CycleGuard.effect("PASSIVE:baby1:HUGE_BABY","repel",List.of("other")),second=CycleGuard.effect("PASSIVE:baby2:HUGE_BABY","repel",List.of("other"));s.effectCounts.put(second,2);run(move("other",2,"EFFECT_MOVE"));assertEquals(4,pos("other"));assertEquals(0,s.effectCounts.getOrDefault(first,0));assertEquals(2,s.effectCounts.get(second));assertEquals(0,events("RoleTriggered",null));assertEquals(0,events("AbilityUseCompleted",null));assertEquals("RACING",s.phase);}
 @Test void preSurvivorRulesStillDispatchForHistory(){var json=new Json(new ObjectMapper());var old=new PreSurvivorSportsModule(json);var current=new SportsModule(json);byte[] seed=new byte[32];var players=List.of("a");String initial=old.create("old-survivor",players,seed);assertEquals(initial,current.recreate(initial,players,seed));var args=Map.<String,Object>of("card",old.state(initial).display.getFirst());assertEquals(old.execute(initial,"a","PICK_DRAFT",args,seed),current.execute(initial,"a","PICK_DRAFT",args,seed));assertEquals(json.write(old.metadata(initial)),json.write(current.metadata(initial)));assertEquals("DRAFT",current.view(initial,"a").get("phase"));}
}
