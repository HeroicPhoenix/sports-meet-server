package com.sports.domain;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sports.platform.Json;
import com.sports.game.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ControllerRankCompatibilityTest {
 @Test void existingControllerRankGamesKeepTheirEngineForReplay(){
  Json json=new Json(new ObjectMapper());var old=new ControllerRankSportsModule(json);var current=new SportsModule(json);byte[] seed=new byte[32];
  String initial=old.create("compat",List.of("a","b"),seed);assertNotEquals(old.rulesHash,current.rulesHash);
  assertEquals(initial,current.recreate(initial,List.of("a","b"),seed));
  var state=old.state(initial);var params=Map.<String,Object>of("card",state.display.getFirst());String player=state.draftOrder.getFirst();
  assertEquals(old.execute(initial,player,"PICK_DRAFT",params,seed),current.execute(initial,player,"PICK_DRAFT",params,seed));
  assertEquals(json.write(old.metadata(initial)),json.write(current.metadata(initial)));assertEquals("DRAFT",current.view(initial,"a").get("phase"));
 }
}
