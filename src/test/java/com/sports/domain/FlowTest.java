package com.sports.domain;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sports.game.SportsModule;
import com.sports.platform.Json;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class FlowTest {
 @ParameterizedTest @ValueSource(ints={1,2,3,4,5,6,7,8,9,10}) void fullGamesRestoreEveryCommand(int count)throws Exception{
  ObjectMapper mapper=new ObjectMapper();RandomSource rng=(s,b,p)->{long x=(s.rngCursor+++17)*0x9E3779B97F4A7C15L; x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;x=(x^(x>>>27))*0x94d049bb133111ebL;return (int)Long.remainderUnsigned(x^(x>>>31),b);};
  List<String> members=new ArrayList<>();for(int i=0;i<count;i++)members.add("P"+i);State state=new GameEngine().create("flow-"+count,members,rng);
  int steps=0;Set<String> committedCards=new HashSet<>();
  while(!Set.of("MATCH_RESULT","ENGINE_PAUSED").contains(state.phase)&&steps++<2500){
   String player,command;Map<String,Object> params;
   switch(state.phase){
    case "DRAFT"->{player=state.draftOrder.get(state.draftCursor);command="PICK_DRAFT";params=Map.of("card",state.display.getFirst());}
    case "SELECT_RACERS"->{player="";for(String p:members)if(!state.selections.containsKey(p)){player=p;break;}command="SELECT_RACERS";List<String> selection=new ArrayList<>(state.hands.get(player).subList(0,new ModePolicy(count).entrants()));for(String card:selection)assertTrue(committedCards.add((count==10?(state.race-1)/2:0)+":"+card),"Cards cannot race twice");params=Map.of("cards",selection);}
    case "RACE_RESULT"->{player=members.getFirst();command="NEXT_RACE";params=Map.of();}
    default->{if(state.yielded){player="SYSTEM";command="CONTINUE";params=Map.of();}else{assertNotNull(state.decision,"No silent stall at "+state.phase);player=state.decision.player;command="DECIDE";String choice=state.decision.options.containsKey("LEGS")?"LEGS":state.decision.options.containsKey("ROLL")?"ROLL":state.decision.options.containsKey("KEEP")?"KEEP":state.decision.options.containsKey("NO")?"NO":state.decision.options.keySet().iterator().next();params=Map.of("decisionId",state.decision.id,"option",choice);}}
   }
   State resumed=mapper.readValue(mapper.writeValueAsString(state),State.class);
   new GameEngine().execute(state,player,command,params,rng);new GameEngine().execute(resumed,player,command,params,rng);
   assertEquals(mapper.writeValueAsString(state),mapper.writeValueAsString(resumed),"Continuation differs after deserialize");
   for(State.Racer r:state.racers.values())assertTrue(r.position>=0&&r.position<=state.finish);
   assertEquals(state.awards.size(),state.awards.stream().map(a->a.race+":"+a.racer).distinct().count());
  }
  assertTrue(steps<2500,"Unbounded game");if(state.phase.equals("ENGINE_PAUSED"))assertTrue(state.pauseReason.startsWith("RULE_GAP"));else assertEquals(4,state.race);
 }
 @Test void draftExactSnake(){assertEquals(List.of("A","B","B","A","A","B","B","A"),new ModePolicy(2).draftOrder(List.of("A","B"),0));assertEquals(List.of("B","A","A","B","B","A","A","B"),new ModePolicy(2).draftOrder(List.of("A","B"),1));assertEquals(List.of("D","C","B","A","A","B","C","D"),new ModePolicy(4).draftOrder(List.of("A","B","C","D"),1));}
 @Test void rngRepeatAndDomainIsolation(){byte[] seed=new byte[32];Arrays.fill(seed,(byte)7);State a=new State();a.id="vector";State b=new State();b.id="vector";var random=SportsModule.source(seed);List<Integer> out=new ArrayList<>();for(int i=0;i<100;i++){int n=random.next(a,6,"test");assertEquals(n,random.next(b,6,"test"));assertTrue(n>=0&&n<6);out.add(n);}assertEquals(100,a.draws.size());assertEquals(a.rngCursor,b.rngCursor);assertTrue(new HashSet<>(out).size()>4);}
 @Test void frozenRulesRejectTamper(){SportsModule module=new SportsModule(new Json(new ObjectMapper()));String snapshot=module.create("test",List.of("a","b"),new byte[32]);assertThrows(RuleException.class,()->module.state(snapshot.replace("IMAGE_RULES_V1","OTHER" ).replace(module.rulesHash,"tampered")));}
 @Test void manifestValidation(){assertEquals(31,TrackManifest.test(false).logicalSpaces().size());assertEquals("TEST_ONLY",TrackManifest.test(true).contentStatus());assertThrows(RuleException.class,()->new TrackManifest("bad",1,30,"OFFICIAL","",List.of()));assertEquals(36,AbilityRegistry.specs().size());}
 @Test void variedOptionalChoicesNeverLoseContinuation(){
  for(int seed=1;seed<=25;seed++){
   int players=2+seed%5;List<String> ids=new ArrayList<>();for(int i=0;i<players;i++)ids.add("P"+i);
   final int seedValue=seed;RandomSource dice=(state,bound,purpose)->{long x=++state.rngCursor*6364136223846793005L+seedValue*1442695040888963407L;return (int)Long.remainderUnsigned(x^(x>>>23),bound);};
   Random choices=new Random(seed);State state=new GameEngine().create("random-"+seed,ids,dice);int steps=0;
   while(!Set.of("MATCH_RESULT","ENGINE_PAUSED").contains(state.phase)&&steps++<3000){
    String actor,command;Map<String,Object> params;
    if(state.phase.equals("DRAFT")){actor=state.draftOrder.get(state.draftCursor);command="PICK_DRAFT";params=Map.of("card",state.display.get(choices.nextInt(state.display.size())));}
    else if(state.phase.equals("SELECT_RACERS")){actor="";for(String p:ids)if(!state.selections.containsKey(p)){actor=p;break;}List<String> hand=new ArrayList<>(state.hands.get(actor));Collections.shuffle(hand,choices);command="SELECT_RACERS";params=Map.of("cards",hand.subList(0,new ModePolicy(players).entrants()));}
    else if(state.phase.equals("RACE_RESULT")){actor=ids.getFirst();command="NEXT_RACE";params=Map.of();}
    else if(state.yielded){actor="SYSTEM";command="CONTINUE";params=Map.of();}
    else{assertNotNull(state.decision,"Seed "+seed+" silent stall");actor=state.decision.player;command="DECIDE";List<String> options=new ArrayList<>(state.decision.options.keySet());params=Map.of("decisionId",state.decision.id,"option",options.get(choices.nextInt(options.size())));}
    try{new GameEngine().execute(state,actor,command,params,dice);}catch(Exception e){throw new AssertionError("Seed "+seed+" command "+command+" at step "+steps,e);}
   }
   assertTrue(steps<3000,"Seed "+seed+" did not terminate");
   if(state.phase.equals("ENGINE_PAUSED"))assertTrue(state.pauseReason.startsWith("RULE_GAP"),"Unexpected pause "+state.pauseReason);
  }
 }
 @Test void publicRostersRetainDraftCardsButDoNotRevealUnconfirmedSelection(){
  Json json=new Json(new ObjectMapper());SportsModule module=new SportsModule(json);byte[] seed=new byte[32];String snapshot=module.create("roster",List.of("a","b"),seed);
  State state=module.state(snapshot);List<String> batch=new ArrayList<>(state.draftDisplay);String card=state.display.getFirst();
  snapshot=module.execute(snapshot,state.draftOrder.getFirst(),"PICK_DRAFT",Map.of("card",card),seed);
  Map<String,Object> view=module.view(snapshot,"b");assertEquals(batch,view.get("draftDisplay"));assertFalse(((List<?>)view.get("display")).contains(card));
  while(module.state(snapshot).phase.equals("DRAFT")){state=module.state(snapshot);snapshot=module.execute(snapshot,state.draftOrder.get(state.draftCursor),"PICK_DRAFT",Map.of("card",state.display.getFirst()),seed);}
  state=module.state(snapshot);List<String> aHand=new ArrayList<>(state.hands.get("a"));
  snapshot=module.execute(snapshot,"a","SELECT_RACERS",Map.of("cards",aHand.subList(0,2)),seed);
  view=module.view(snapshot,"b");Map<String,Object> roster=((List<Map<String,Object>>)view.get("rosters")).getFirst();assertEquals(aHand,roster.get("remaining"));assertEquals(List.of(),roster.get("active"));assertEquals(List.of(),view.get("mySelection"));
  state=module.state(snapshot);snapshot=module.execute(snapshot,"b","SELECT_RACERS",Map.of("cards",state.hands.get("b").subList(0,2)),seed);
  state=module.state(snapshot);state.phase="RACE_RESULT";view=module.view(json.write(state),"a");roster=((List<Map<String,Object>>)view.get("rosters")).getFirst();assertEquals(List.of(),roster.get("active"));assertEquals(aHand.subList(0,2),roster.get("used"));
 }
 @Test void previousRulesRemainExecutableAndReplayIdentical(){
  Json json=new Json(new ObjectMapper());var previous=new com.sports.game.PreviousSportsModule(json);SportsModule module=new SportsModule(json);byte[] seed=new byte[32];String old=previous.create("archive-v2",List.of("a","b"),seed);
  assertEquals(old,module.recreate(old,List.of("a","b"),seed));var state=previous.state(old);var params=Map.<String,Object>of("card",state.display.getFirst());
  assertEquals(previous.execute(old,"a","PICK_DRAFT",params,seed),module.execute(old,"a","PICK_DRAFT",params,seed));assertEquals("LEGACY_ONCE",module.view(old,"a").get("cyclePolicy"));
  assertThrows(RuleException.class,()->module.execute(old,"b","PICK_DRAFT",params,seed));
 }

}
