package com.sports.domain;
import org.junit.jupiter.api.Test;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sports.game.*;
import com.sports.platform.Json;
import static org.junit.jupiter.api.Assertions.*;
class ExpandedModeTest extends EngineFixture {
 @Test void allModesHaveExactlyEnoughDraftSlots(){for(int n=1;n<=10;n++){var mode=new ModePolicy(n);assertEquals(mode.roster()*n,mode.batchSize()*mode.batches());assertTrue(mode.batchSize()*mode.batches()<=36);assertEquals(n<=3?2:1,mode.entrants());}assertThrows(IllegalArgumentException.class,()->new ModePolicy(0));assertThrows(IllegalArgumentException.class,()->new ModePolicy(11));}
 @Test void eggHasIndependentDistinctChoicesWithEmptyDeck(){dice=1;add("egg",Role.EGG,0);add("other",Role.ALCHEMIST,0);s.racers.get("egg").visited.add("BLIMP");run(ability("egg","raceStart",""));assertEquals(3,s.decision.options.size());assertFalse(s.decision.options.containsKey("EGG"));assertFalse(s.decision.options.containsKey("BLIMP"));assertTrue(s.deck.isEmpty());assertTrue(s.discarded.isEmpty());var before=s.racers.get("egg");String owner=before.player,card=before.card;assertTrue(s.decision.options.containsKey("ALCHEMIST"));answer("ALCHEMIST");assertEquals("ALCHEMIST",s.racers.get("other").template);assertEquals(owner,before.player);assertEquals(card,before.card);}
 @Test void practiceAwardsOnlySurvivorImmediately(){s.players=new ArrayList<>(List.of("P1"));add("mouth",Role.MOUTH,4);add("other",Role.TWIN,6).player="P1";run(move("mouth",2,"ROLL_MAIN"));assertEquals("ELIMINATED",s.racers.get("other").status);assertEquals(6,pos("mouth"));assertEquals("RACE_RESULT",s.phase);assertEquals(1,s.awards.size());assertEquals(3,s.scores.get("P1"));}
 @Test void emptyPracticeEndsWithoutInventedAwards(){s.players=new ArrayList<>(List.of("P1"));add("mouth",Role.MOUTH,4).status="ELIMINATED";run(f("NEXT_TURN",""));assertEquals("RACE_RESULT",s.phase);assertTrue(s.awards.isEmpty());}
 @Test void largeRoomRedraftsBeforeRaceThreeAndPreservesScores(){
  s.players.clear();s.hands.clear();for(int n=0;n<10;n++){String p="p"+n;s.players.add(p);s.hands.put(p,new ArrayList<>());}s.phase="RACE_RESULT";s.race=2;s.scores.put("p0",6);s.used.add("LEGS");s.owned.put("p0",new ArrayList<>(List.of("LEGS")));s.draftOwners.put("LEGS","p0");s.history.add("LEGS");
  new GameEngine().execute(s,"p0","NEXT_RACE",Map.of(),rng);assertEquals("DRAFT",s.phase);assertEquals(3,s.race);assertEquals(20,s.display.size());assertEquals(16,s.deck.size());assertTrue(s.draftOwners.isEmpty());assertEquals(6,s.scores.get("p0"));assertEquals(List.of("LEGS"),s.history);
  while(s.phase.equals("DRAFT")){String p=s.draftOrder.get(s.draftCursor),card=s.display.getFirst();new GameEngine().execute(s,p,"PICK_DRAFT",Map.of("card",card),rng);assertEquals(p,s.draftOwners.get(card));}assertEquals("SELECT_RACERS",s.phase);s.hands.values().forEach(h->assertEquals(2,h.size()));
 }
 @Test void oldSixPlayerRulesStillDispatchAndReplay(){Json json=new Json(new ObjectMapper());var old=new SmallRoomSportsModule(json);var current=new SportsModule(json);byte[] seed=new byte[32];var players=List.of("a","b");String snapshot=old.create("small-room",players,seed);assertEquals(snapshot,current.recreate(snapshot,players,seed));var state=old.state(snapshot);var p=Map.<String,Object>of("card",state.display.getFirst());assertEquals(old.execute(snapshot,state.draftOrder.getFirst(),"PICK_DRAFT",p,seed),current.execute(snapshot,state.draftOrder.getFirst(),"PICK_DRAFT",p,seed));assertEquals("DRAFT",current.view(snapshot,"a").get("phase"));assertEquals(json.write(old.metadata(snapshot)),json.write(current.metadata(snapshot)));}
 @Test void tenRacerFinishDoesNotDependOnJsonObjectKeyOrder() throws Exception {
  for(int i=1;i<=10;i++)add("r1-"+i,Role.values()[i],i);s.racers.get("r1-1").status="FINISHED";s.racers.get("r1-1").position=30;s.awarded.add("P1");s.racers.get("r1-2").position=29;
  var mapper=new ObjectMapper();State reordered=mapper.readValue(mapper.writeValueAsString(s),State.class);reordered.racers=new TreeMap<>(reordered.racers);
  run(move("r1-2",1,"ROLL_MAIN"));reordered.frames.add(move("r1-2",1,"ROLL_MAIN"));new GameEngine().runFixture(reordered,rng);
  var json=new Json(mapper);assertEquals("RACE_RESULT",s.phase);assertEquals(json.write(s),json.write(reordered));assertEquals(s.order.stream().map(id->s.racers.get(id).card).toList(),s.used);
 }
 @Test void eggPendingChoicesSurviveRestoreWithoutRedrawing() throws Exception {
  dice=1;add("egg",Role.EGG,0);add("other",Role.ALCHEMIST,1);run(ability("egg","raceStart",""));var originalOptions=new LinkedHashMap<>(s.decision.options);long cursor=s.rngCursor;
  var mapper=new ObjectMapper();State restored=mapper.readValue(mapper.writeValueAsString(s),State.class);assertEquals(originalOptions,restored.decision.options);
  new GameEngine().execute(restored,restored.decision.player,"DECIDE",Map.of("decisionId",restored.decision.id,"option","ALCHEMIST"),(state,bound,purpose)->{throw new AssertionError("Restoring a choice must not redraw candidates");});
  assertEquals(cursor,restored.rngCursor);assertEquals("ALCHEMIST",restored.racers.get("egg").template);assertEquals("EGG",restored.racers.get("egg").card);
 }
}
