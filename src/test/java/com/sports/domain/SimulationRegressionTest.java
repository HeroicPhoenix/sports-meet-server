package com.sports.domain;
import org.junit.jupiter.api.Test;
import java.util.*;
import com.sports.platform.Json;
import com.sports.platform.GameModule;
import com.sports.game.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
class SimulationRegressionTest extends EngineFixture {
 @Test void soleActiveHareAfterChampionCanStillRoll(){s.players=new ArrayList<>(List.of("P1"));add("first",Role.PARTY_ANIMAL,30).status="FINISHED";add("hare",Role.HARE,27).player="P1";s.active="hare";s.awarded.add("P1");run(f("TURN_START",""),f("GATE",""));assertFalse(s.wholeSkip);assertNotNull(s.decision);assertEquals("MAIN_ACTION",s.decision.kind);assertTrue(s.decision.options.containsKey("ROLL"));}
 @Test void hareAloneAfterEliminationCanStillRoll(){s.players=new ArrayList<>(List.of("P1"));add("hare",Role.HARE,4);add("other",Role.TWIN,1).status="ELIMINATED";run(f("TURN_START",""),f("GATE",""));assertFalse(s.wholeSkip);assertNotNull(s.decision);}
 @Test void hareLeadingAnotherActiveRacerStillSkips(){add("hare",Role.HARE,5);add("other",Role.TWIN,4);run(f("TURN_START",""));assertTrue(s.wholeSkip);assertEquals(1,events("TurnSkipped","hare"));}
 @Test void frozenExpandedRulesReturnDomainValidationErrors(){var json=new Json(new ObjectMapper());var old=new InitialExpandedSportsModule(json);var current=new SportsModule(json);byte[] seed=new byte[32];String initial=old.create("archive-invalid",List.of("a"),seed);var args=Map.<String,Object>of("card",old.state(initial).display.getFirst());var error=assertThrows(RuleException.class,()->current.execute(initial,"intruder","PICK_DRAFT",args,seed));assertNotNull(error.code);assertNotEquals("TEMPORARILY_UNAVAILABLE",error.code);}
 @Test void olderFrozenRulesReturnDomainValidationErrors(){var json=new Json(new ObjectMapper());var current=new SportsModule(json);byte[] seed=new byte[32];for(GameModule old:List.of(new SmallRoomSportsModule(json),new ControllerRankSportsModule(json))){String initial=old.create("archive-invalid",List.of("a","b"),seed);assertThrows(RuleException.class,()->current.execute(initial,"intruder","PICK_DRAFT",Map.of("card","invalid"),seed));}}
 @Test void frozenExpandedRulesRemainReplayable(){var json=new Json(new ObjectMapper());var old=new InitialExpandedSportsModule(json);var current=new SportsModule(json);byte[] seed=new byte[32];var players=List.of("a");String initial=old.create("archive-expanded",players,seed);assertEquals(initial,current.recreate(initial,players,seed));assertEquals("DRAFT",current.view(initial,"a").get("phase"));var state=old.state(initial);var args=Map.<String,Object>of("card",state.display.getFirst());assertEquals(old.execute(initial,"a","PICK_DRAFT",args,seed),current.execute(initial,"a","PICK_DRAFT",args,seed));assertEquals(json.write(old.metadata(initial)),json.write(current.metadata(initial)));}
}
