package com.sports.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sports.game.SportsModule;
import com.sports.platform.Json;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Repeatable random campaigns; compares continuous execution with MySQL-like JSON restoration. */
class ModeSimulationTest {
 private final ObjectMapper mapper=new ObjectMapper();
 private final Json json=new Json(mapper);
 private Object mysqlOrder(Object value){
  if(value instanceof Map<?,?> map){var sorted=new TreeMap<String,Object>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));map.forEach((k,v)->sorted.put(k.toString(),mysqlOrder(v)));return sorted;}
  if(value instanceof List<?> list)return list.stream().map(this::mysqlOrder).toList();return value;
 }
 @Test void randomizedCampaignsAcrossEverySupportedCount() throws Exception {
  int seeds=Integer.getInteger("simulation.seeds",30);var report=new ArrayList<Map<String,Object>>();var allRoles=new TreeSet<String>();var abilities=new TreeSet<String>();var gapCases=new ArrayList<Map<String,Object>>();long totalCommands=0;
  for(int count=1;count<=10;count++){
   int completed=0;var pauses=new TreeMap<String,Integer>();var roles=new TreeSet<String>();var eventTypes=new TreeSet<String>();long commands=0;
   for(int seed=0;seed<seeds;seed++){
    String id="simulation-"+count+"-"+seed;byte[] key=java.security.MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));var rng=SportsModule.source(key);var choices=new Random(seed*7919L+count);
    var players=new ArrayList<String>();for(int i=0;i<count;i++)players.add("P"+(i+1));State s=new GameEngine().create(id,players,rng);int steps=0;
    try{
     while(!Set.of("MATCH_RESULT","ENGINE_PAUSED").contains(s.phase)&&steps++<4000){
      String actor,command;Map<String,Object> args;
      switch(s.phase){
       case "DRAFT" -> {actor=s.draftOrder.get(s.draftCursor);command="PICK_DRAFT";args=Map.of("card",s.display.get(choices.nextInt(s.display.size())));}
       case "SELECT_RACERS" -> {actor=s.players.stream().filter(p->!s.selections.containsKey(p)).findFirst().orElseThrow();command="SELECT_RACERS";var hand=new ArrayList<>(s.hands.get(actor));Collections.shuffle(hand,choices);args=Map.of("cards",new ArrayList<>(hand.subList(0,new ModePolicy(count).entrants())));}
       case "RACE_RESULT" -> {actor=players.getFirst();command="NEXT_RACE";args=Map.of();}
       default -> {if(s.yielded){actor="SYSTEM";command="CONTINUE";args=Map.of();}else{assertNotNull(s.decision,id+" silent stall");actor=s.decision.player;command="DECIDE";var options=new ArrayList<>(s.decision.options.keySet());Collections.sort(options);String option=steps%4==0?s.decision.defaultOption:options.get(choices.nextInt(options.size()));args=Map.of("decisionId",s.decision.id,"option",option);}}
      }
      State restored=mapper.readValue(mapper.writeValueAsString(mysqlOrder(mapper.convertValue(s,Map.class))),State.class);
      var priorScores=new LinkedHashMap<>(s.scores);new GameEngine().execute(s,actor,command,args,rng);new GameEngine().execute(restored,actor,command,args,rng);
      assertEquals(json.write(s),json.write(restored),id+" step "+steps+" restoration mismatch");
      for(var e:s.events){eventTypes.add(e.type);if(e.data.containsKey("ability"))abilities.add(e.data.get("ability").toString());if(e.type.equals("ScoreChanged"))priorScores.merge(e.data.get("player").toString(),((Number)e.data.get("delta")).intValue(),Integer::sum);}
      assertEquals(priorScores,s.scores,id+" score ledger");
      for(var r:s.racers.values()){roles.add(r.template);assertTrue(r.position>=0&&r.position<=s.finish,id+" invalid position");assertTrue(s.players.contains(r.player));}
      var awardKeys=new HashSet<String>();var ranks=new HashSet<String>();for(var a:s.awards){assertTrue(awardKeys.add(a.race+":"+a.racer),id+" duplicate racer award");assertTrue(ranks.add(a.race+":"+a.rank),id+" duplicate rank");assertTrue(a.rank==1||a.rank==2);}
      if(s.decision!=null){assertTrue(s.players.contains(s.decision.player));assertFalse(s.decision.options.isEmpty());assertTrue(s.decision.options.containsKey(s.decision.defaultOption));}
      commands++;
     }
     assertTrue(steps<4000,id+" did not reach a boundary");
     if(s.phase.equals("MATCH_RESULT")){completed++;assertEquals(4,s.race);assertTrue(s.awards.size()<=8);}
     else {fail(id+" unexpected pause "+s.pauseReason);pauses.merge(s.pauseReason,1,Integer::sum);gapCases.add(Map.of("id",id,"step",steps,"race",s.race,"reason",s.pauseReason));Files.writeString(Path.of("target/simulation-gap-"+id+".json"),json.write(s));}
    }catch(Throwable failure){Files.writeString(Path.of("target/simulation-failure.json"),json.write(Map.of("id",id,"step",steps,"state",s)));throw new AssertionError(id+" step "+steps+" phase "+s.phase,failure);}
   }
   totalCommands+=commands;allRoles.addAll(roles);report.add(Map.of("players",count,"seeds",seeds,"completed",completed,"ruleGaps",pauses,"commands",commands,"roles",roles,"eventTypes",eventTypes));
   Files.writeString(Path.of("target/mode-simulation-report.json"),json.write(Map.of("scenarios",report,"commands",totalCommands,"roles",allRoles,"abilities",abilities,"ruleGapCases",gapCases)));System.out.println("SIMULATION players="+count+" completed="+completed+" gaps="+pauses+" commands="+commands);
  }
  assertEquals(36,allRoles.size(),"Campaign must exercise all character templates");
 }
}
