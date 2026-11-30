package com.sports.platform;
import com.sports.game.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class StandingsTest {
 @Test void ranksByPointsThenPodiumsThenGoldAndKeepsTrueTies(){
  var awards=List.of(Map.of("player","b","rank",2),Map.of("player","b","rank",2),Map.of("player","c","rank",1),Map.of("player","c","rank",2),Map.of("player","d","rank",1),Map.of("player","d","rank",2));
  var rows=Standings.rank(Map.of("players",List.of("a","b","c","d","e"),"scores",Map.of("a",8,"b",8,"c",8,"d",8,"e",9),"awards",awards));
  assertEquals(List.of("e","c","d","b","a"),rows.stream().map(r->r.get("player")).toList());assertEquals(List.of(1,2,2,4,5),rows.stream().map(r->r.get("rank")).toList());assertEquals(2L,rows.get(1).get("podiums"));
 }
 @Test void archivedPreFixGameRemainsPlayableAndRecreatesExactly(){
  var json=new Json(new ObjectMapper());var old=new ArchivedSportsModule(json);var current=new SportsModule(json);byte[] seed=new byte[32];var players=List.of("a","b","c","d");String initial=old.create("archive-test",players,seed);
  assertEquals(initial,current.recreate(initial,players,seed));assertNotEquals(old.rulesHash,current.rulesHash);assertEquals("DRAFT",current.view(initial,"a").get("phase"));
  var view=current.view(initial,"a");String controller=(String)view.get("draftPlayer"),card=(String)((List<?>)view.get("display")).getFirst();
  String next=current.execute(initial,controller,"PICK_DRAFT",Map.of("card",card),seed);assertEquals(old.execute(initial,controller,"PICK_DRAFT",Map.of("card",card),seed),next);
 }
 @Test void samePlayerBothAwardsCountSeparately(){var rows=Standings.rank(Map.of("players",List.of("a","b"),"scores",Map.of("a",6,"b",0),"awards",List.of(Map.of("player","a","rank",1),Map.of("player","a","rank",2))));assertEquals(1L,rows.getFirst().get("champions"));assertEquals(1L,rows.getFirst().get("runnersUp"));assertEquals(2L,rows.getFirst().get("podiums"));}
}
