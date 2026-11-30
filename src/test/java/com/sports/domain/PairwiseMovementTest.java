package com.sports.domain;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
/** Every ordered role pair, six dice, both tracks, co-location and adjacent placement. */
class PairwiseMovementTest {
 @Test void allRolePairsKeepMovementAndDecisionsValid() throws Exception {
  int cases=0,gaps=0;var positions=new int[]{0,4,8,12,17,28};
  for(Role first:Role.values())for(Role second:Role.values())for(int die=1;die<=6;die++)for(boolean wild:List.of(false,true))for(int layout=0;layout<2;layout++){
   State s=new State();s.id="pair-"+first+"-"+second+"-"+die+"-"+wild+"-"+layout;s.phase="RACING";boolean same=(first.ordinal()+second.ordinal())%2==0;s.players.add("P1");if(!same)s.players.add("P2");s.players.forEach(p->{s.scores.put(p,0);s.hands.put(p,new ArrayList<>());});
   var a=new State.Racer("a","P1",first.name());var b=new State.Racer("b",same?"P1":"P2",second.name());a.position=positions[die-1];b.position=a.position+layout;s.racers.put("a",a);s.racers.put("b",b);s.order.addAll(List.of("a","b"));s.active="a";s.rawDie=die;s.track=TrackManifest.test(wild).effects();s.trackId=TrackManifest.test(wild).id();s.series="pair-series";
   var frame=new State.Frame("PLAN");frame.actor="a";s.frames.add(frame);RandomSource rng=(state,bound,purpose)->{state.rngCursor++;return 0;};
   try{
    new GameEngine().runFixture(s,rng);int choices=0;
    while(s.decision!=null&&choices++<100){var d=s.decision;String option=d.options.containsKey("YES")?"YES":d.defaultOption;new GameEngine().execute(s,d.player,"DECIDE",Map.of("decisionId",d.id,"option",option),rng);}
    assertTrue(choices<100,s.id+" decision loop");assertFalse(s.yielded,s.id+" movement exceeded budget");
    if(s.phase.equals("ENGINE_PAUSED")){fail(s.id+" unexpected pause "+s.pauseReason);}
    assertTrue(a.position>=0&&a.position<=30,s.id);assertTrue(b.position>=0&&b.position<=30,s.id);assertEquals("P1",a.player);assertEquals(same?"P1":"P2",b.player);
    assertEquals(s.awards.size(),s.awards.stream().map(x->x.race+":"+x.racer).distinct().count());cases++;
   }catch(Throwable failure){throw new AssertionError(s.id,failure);}
  }
  Files.writeString(Path.of("target/pairwise-movement-report.json"),"{\"cases\":"+cases+",\"ruleGapBoundaries\":"+gaps+"}");System.out.println("PAIRWISE cases="+cases+" ruleGaps="+gaps);
 }
}
