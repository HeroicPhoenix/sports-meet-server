package com.sports.domain;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static com.sports.domain.State.*;
import static org.junit.jupiter.api.Assertions.*;

class EngineTest extends EngineFixture {
    @Test void t009Alchemist(){add("a",Role.ALCHEMIST,5);neutral();s.rawDie=2;run(ability("a","main","YES"));assertEquals(9,pos("a"));assertEquals(1,events("AbilityUseCompleted","a"));assertEquals(2,s.rawDie);}
    @Test void t010BlimpThreshold(){add("a",Role.BLIMP,14);neutral();s.rawDie=2;run(f("PLAN","a"));assertEquals(19,pos("a"));s.racers.get("a").position=15;run(f("PLAN","a"));assertEquals(16,pos("a"));}
    @Test void t011CoachPassive(){add("a",Role.TWIN,5);add("b",Role.COACH,5);add("dog",Role.SCOOCHER,1);s.rawDie=2;run(f("PLAN","a"));assertEquals(8,pos("a"));assertEquals(2,pos("dog"));}
    @Test void t012BabaWarp(){add("a",Role.TWIN,4);add("b",Role.BABA_YAGA,6);run(move("a",6,"WARP"));assertTrue(s.racers.get("a").trip);assertFalse(s.racers.get("b").trip);}
    @Test void t013Centaur(){add("a",Role.CENTAUR,4);add("b",Role.TWIN,6);run(move("a",4,"EFFECT_MOVE"));assertEquals(8,pos("a"));assertEquals(4,pos("b"));}
    @Test void t014Copycat(){add("a",Role.COPYCAT,5);add("b",Role.LEGS,9);run(f("SYNC",""));assertEquals("LEGS",s.racers.get("a").ability);assertEquals(0,events("AbilityUseCompleted",null));}
    @Test void t015Banana(){add("a",Role.TWIN,3);add("b",Role.BANANA,5);run(move("a",4,"EFFECT_MOVE"));assertEquals(7,pos("a"));assertTrue(s.racers.get("a").trip);}
    @Test void t016CheerleaderTwoSteps(){add("a",Role.CHEERLEADER,2);add("b",Role.TWIN,2);add("c",Role.TWIN,5);run(ability("a","turnStart","YES"));assertEquals(5,pos("a"));assertEquals(4,pos("b"));assertEquals(1,events("AbilityUseCompleted","a"));}
    @Test void t017Merchant(){add("a",Role.TWIN,10);add("b",Role.DICEMONGER,5);s.rerolls.put("b:DICEMONGER",1);s.rawDie=2;dice=4;Frame f=ability("b","reroll","b:DICEMONGER");f.text="a";run(f);assertEquals(4,s.rawDie);assertEquals(6,pos("b"));assertEquals(0,s.rerolls.get("b:DICEMONGER"));}
    @Test void t018DuelTie(){add("a",Role.DUELIST,6);add("b",Role.TWIN,6);dice=3;run(ability("a","arrival","b","b"));assertEquals(8,pos("a"));assertEquals(6,pos("b"));}
    @Test void t019GeniusTicket(){add("a",Role.GENIUS,3);neutral();run(ability("a","finalRoll",""));assertEquals(List.of("a"),s.extras);assertEquals(1,events("AbilityUseCompleted","a"));}
    @Test void t020Heckler(){add("a",Role.TWIN,11);add("b",Role.HECKLER,5);s.turnStart=10;run(f("END_TURN",""));assertEquals(7,pos("b"));}
    @Test void t021EggIdentityAndStartAbility(){Racer egg=add("a",Role.EGG,0);neutral();dice=java.util.Arrays.stream(Role.values()).filter(r->r!=Role.EGG).toList().indexOf(Role.SISYPHUS)+1;run(f("START_ABILITY","a"));assertEquals(3,s.decision.options.size());answer("SISYPHUS");assertEquals("a",egg.id);assertEquals("P1",egg.player);assertEquals("EGG",egg.card);assertEquals("SISYPHUS",egg.template);assertEquals(4,s.scores.get("P1"));}
    @Test void t022GunkZero(){add("a",Role.TWIN,10);add("b",Role.GUNK,5);s.rawDie=1;run(f("PLAN","a"));assertEquals(10,pos("a"));assertEquals(0,events("MoveCommitted",null));}
    @Test void t023HugeBaby(){add("a",Role.TWIN,4);add("b",Role.HUGE_BABY,5);add("dog",Role.SCOOCHER,0);run(move("a",1,"EFFECT_MOVE"));assertEquals(4,pos("a"));assertEquals(1,pos("dog"));assertEquals(1,events("MoveCommitted","a"));}
    @Test void t024Swap(){add("a",Role.FLIP_FLOP,2);add("b",Role.TWIN,9);run(ability("a","main","b"));assertEquals(9,pos("a"));assertEquals(2,pos("b"));assertEquals(0,events("MoveCommitted",null));}
    @Test void t025HareKeepsTrip(){Racer a=add("a",Role.HARE,10);a.trip=true;add("b",Role.TWIN,2);run(f("TURN_START",""));assertTrue(s.wholeSkip);assertTrue(a.trip);}
    @Test void t026Hypnotist(){add("a",Role.HYPNOTIST,7);add("b",Role.TWIN,3);run(ability("a","turnStart","b"));assertEquals(7,pos("b"));assertEquals(0,events("MoveCommitted",null));assertEquals(1,events("WarpCommitted","b"));}
    @Test void t027Inchworm(){add("a",Role.TWIN,10);add("b",Role.INCHWORM,3);run(ability("b","finalRoll",""));assertEquals(4,pos("b"));assertTrue(s.cancelled);assertEquals(10,pos("a"));}
    @Test void t028LegsIgnoresGunk(){add("a",Role.LEGS,10);add("b",Role.GUNK,5);run(ability("a","main","LEGS"));assertEquals(15,pos("a"));assertEquals(0,s.rngCursor);}
    @Test void t029Mastermind(){add("a",Role.TWIN,29);Racer m=add("b",Role.MASTERMIND,2);m.forecast="a";add("c",Role.TWIN,6);run(move("a",1,"ROLL_MAIN"));assertEquals("RACE_RESULT",s.phase);assertEquals(List.of("P1","P2"),s.awarded);assertEquals(3,s.scores.get("P1"));assertEquals(1,s.scores.get("P2"));}
    @Test void t030LackeyPreMove(){add("a",Role.TWIN,10);add("b",Role.LACKEY,2);s.rawDie=6;run(f("FINAL",""));assertEquals(16,pos("a"));assertEquals(4,pos("b"));var moves=s.events.stream().filter(e->e.type.equals("MoveCommitted")).toList();assertEquals("b",moves.getFirst().actor);}
    @Test void t031LoserTrip(){Racer a=add("a",Role.LOVEABLE_LOSER,2);a.trip=true;neutral();run(f("TURN_START",""));assertEquals(1,s.scores.get("P1"));assertTrue(a.trip);}
    @Test void t032Mouth(){add("a",Role.MOUTH,4);add("b",Role.TWIN,6);add("c",Role.TWIN,9);run(move("a",2,"EFFECT_MOVE"));assertEquals("ELIMINATED",s.racers.get("b").status);assertEquals("ACTIVE",s.racers.get("c").status);}
    @Test void t033Frog(){add("a",Role.LEAPTOAD,2);add("b",Role.TWIN,3);add("c",Role.TWIN,4);run(move("a",2,"ROLL_MAIN"));assertEquals(6,pos("a"));}
    @Test void t034MagicianTwice(){add("a",Role.MAGICIAN,0);neutral();s.rawDie=1;s.rerolls.put("a:MAGICIAN",2);run(f("REROLL","a"));dice=4;answer("a:MAGICIAN");assertEquals(4,s.rawDie);dice=5;answer("a:MAGICIAN");assertEquals(5,s.rawDie);assertEquals(0,s.rerolls.get("a:MAGICIAN"));}
    @Test void t035Party(){add("a",Role.PARTY_ANIMAL,5);add("b",Role.TWIN,4);add("c",Role.TWIN,7);s.rawDie=2;run(ability("a","turnStart",""),f("PLAN","a"));assertEquals(5,pos("b"));assertEquals(6,pos("c"));assertEquals(8,pos("a"));}
    @Test void t036Rocket(){add("a",Role.ROCKET_SCIENTIST,5);add("b",Role.COACH,5);s.rawDie=3;run(ability("a","main","YES"));assertEquals(12,pos("a"));assertTrue(s.racers.get("a").trip);assertEquals(1,events("AbilityUseCompleted","a"));}
    @Test void t037Sisyphus(){add("a",Role.SISYPHUS,8);neutral();run(ability("a","finalRoll",""));assertEquals(-1,s.scores.get("P1"));assertEquals(0,pos("a"));assertTrue(s.cancelled);}
    @Test void t038Fish(){add("a",Role.TWIN,5);add("b",Role.SUCKERFISH,5);run(move("a",3,"ROLL_MAIN"));assertEquals("P2",s.decision.player);answer("YES");assertEquals(8,pos("a"));assertEquals(8,pos("b"));assertEquals(1,events("AbilityUseCompleted","b"));}
    @Test void t039Romantic(){add("a",Role.TWIN,4);add("b",Role.TWIN,5);add("c",Role.ROMANTIC,1);run(move("a",1,"EFFECT_MOVE"));assertEquals(2,pos("c"));}
    @Test void t040Skipper(){add("a",Role.SKIPPER,2);neutral();run(ability("a","finalRoll",""));assertEquals("a",s.nextOverride);}
    @Test void t041ThirdWheel(){add("a",Role.THIRD_WHEEL,1);add("b",Role.TWIN,6);add("c",Role.TWIN,6);add("d",Role.ROMANTIC,2);run(ability("a","turnStart","6"));assertEquals(6,pos("a"));assertEquals(2,pos("d"));}
    @Test void t042Scoocher(){add("a",Role.LEGS,10);add("b",Role.SCOOCHER,3);run(ability("a","main","LEGS"));assertEquals(15,pos("a"));assertEquals(4,pos("b"));}
    @Test void t043Stickler(){add("a",Role.TWIN,28);add("b",Role.STICKLER,1);run(move("a",3,"ROLL_MAIN"));assertEquals(28,pos("a"));s.racers.get("a").position=27;run(move("a",2,"ROLL_MAIN"));assertEquals(29,pos("a"));}
    @Test void t044Twin(){add("a",Role.TWIN,0);neutral();s.history.add("COACH");run(f("START_ABILITY","a"));answer("COACH");assertEquals("COACH",s.racers.get("a").template);assertEquals("TWIN",s.racers.get("a").card);}
    @Test void t047NegativeMove(){add("a",Role.BLIMP,15);add("b",Role.GUNK,2);s.rawDie=1;run(f("PLAN","a"));assertEquals(14,pos("a"));}
    @Test void t048ZeroNoFish(){add("a",Role.TWIN,0);add("b",Role.SUCKERFISH,0);run(move("a",-2,"EFFECT_MOVE"));assertNull(s.decision);assertEquals(0,events("MoveCommitted",null));}
    @Test void t049WarpNoPass(){add("a",Role.TWIN,2);add("b",Role.BANANA,5);add("c",Role.SUCKERFISH,2);run(move("a",8,"WARP"));assertEquals(8,pos("a"));assertFalse(s.racers.get("a").trip);assertNull(s.decision);}
    @Test void t050EqualEndpointNoPass(){add("a",Role.TWIN,3);add("b",Role.BANANA,5);run(move("a",2,"ROLL_MAIN"));assertFalse(s.racers.get("a").trip);run(move("a",2,"ROLL_MAIN"));assertFalse(s.racers.get("a").trip);}
    @Test void t051ReversePass(){add("a",Role.TWIN,8);add("b",Role.BANANA,6);run(move("a",-4,"EFFECT_MOVE"));assertTrue(s.racers.get("a").trip);assertEquals(4,pos("a"));}
    @Test void t052SimultaneousBaba(){add("a",Role.BABA_YAGA,5);add("b",Role.TWIN,5);add("c",Role.TWIN,6);Frame m=move("a",1,"EFFECT_MOVE");m.targets.add("b");m.amounts.add(1);run(m);assertFalse(s.racers.get("b").trip);assertTrue(s.racers.get("c").trip);}
    @Test void t053SimultaneousNoRomance(){add("a",Role.TWIN,4);add("b",Role.TWIN,3);add("c",Role.ROMANTIC,1);Frame m=move("a",1,"EFFECT_MOVE");m.targets.add("b");m.amounts.add(2);run(m);assertEquals(1,pos("c"));}
    @Test void t054TrackOnlyArrival(){add("a",Role.TWIN,4);neutral();s.track.put(6,"SCORE:1");run(move("a",3,"EFFECT_MOVE"));assertEquals(0,s.scores.get("P1"));run(move("a",-1,"EFFECT_MOVE"));assertEquals(1,s.scores.get("P1"));}
    @Test void t060RocketTrackBeforeCompletion(){add("a",Role.ROCKET_SCIENTIST,5);add("b",Role.SCOOCHER,1);s.rawDie=2;s.track.put(9,"TRIP:1");run(ability("a","main","YES"));var types=s.events.stream().map(e->e.type+":"+e.actor).toList();assertTrue(types.indexOf("Tripped:a")<types.indexOf("AbilityUseCompleted:a"));assertEquals(2,pos("b"));}
    @Test void t062RefusalNoDog(){add("a",Role.ROCKET_SCIENTIST,5);add("b",Role.SCOOCHER,1);s.rawDie=2;run(ability("a","main","NO"));assertEquals(1,pos("b"));assertEquals(0,events("AbilityUseCompleted",null));}
    @Test void t063to070CycleGuard(){
        add("a",Role.TWIN,3);add("b",Role.TWIN,4);String key=CycleGuard.effect("S","X",List.of("b","a"));
        assertEquals("",CycleGuard.admit(s,key,null,null));s.scores.put("P1",5);s.racers.get("a").trip=true;s.rawDie=6;
        assertEquals("",CycleGuard.admit(s,CycleGuard.effect("S","X",List.of("a","b")),null,null));
        s.racers.get("a").position=4;assertEquals("TWO_ROUNDS_EFFECT",CycleGuard.admit(s,key,null,null));
        assertEquals("",CycleGuard.admit(s,CycleGuard.effect("S","X",List.of("b")),null,null));
    }
    @Test void t073to082ProtectedReceipts(){
        add("a",Role.SCOOCHER,3);neutral();String receipt=CycleGuard.receipt("source","a","SCOOCHER");
        assertEquals("",CycleGuard.admit(s,"effect",receipt,null));s.racers.get("a").position=4;
        assertEquals("",CycleGuard.admit(s,"effect",receipt,null));String old=s.lastDistribution.get("effect");
        assertEquals("TWO_ROUNDS_SOURCE",CycleGuard.admit(s,"effect",receipt,null));assertEquals(old,s.lastDistribution.get("effect"));
        assertEquals("",CycleGuard.admit(s,"newEffect",CycleGuard.receipt("source2","a","SCOOCHER"),null));
    }
    @Test void t077DogFishContinuation() throws Exception {
        add("dog",Role.SCOOCHER,5);add("fish",Role.SUCKERFISH,5);add("source",Role.LEGS,1);
        Frame completed=new Frame("COMPLETE");completed.completions.add(new Completion("source","LEGS","main","U1"));run(completed);
        assertNotNull(s.decision);assertEquals(5,pos("dog"));String series=s.series;
        ObjectMapper mapper=new ObjectMapper();s=mapper.readValue(mapper.writeValueAsString(s),State.class);answer("YES");
        assertEquals(6,pos("dog"));assertEquals(6,pos("fish"));assertNotNull(s.decision);
        s=mapper.readValue(mapper.writeValueAsString(s),State.class);answer("YES");
        assertEquals(7,pos("dog"));assertEquals(7,pos("fish"));assertEquals(series,s.series);assertNull(s.decision);
        assertTrue(s.events.stream().anyMatch(e->e.type.equals("TriggerSkippedByCycleRule")&&e.data.get("rule").equals("TWO_ROUNDS_EFFECT")));
    }
    @Test void t087SameControllerFinish(){Racer a=add("a",Role.TWIN,29),a2=add("a2",Role.TWIN,29);a2.player=a.player;add("b",Role.TWIN,25);run(move("a",1,"ROLL_MAIN"));assertEquals(1,s.awarded.size());run(move("a2",1,"ROLL_MAIN"));assertEquals("RACE_RESULT",s.phase);assertEquals(List.of("P1","P1"),s.awarded);assertEquals(4,s.scores.get("P1"));assertEquals(25,pos("b"));}

    @Test void t089LeaderBeforeFollower(){add("fish",Role.SUCKERFISH,29);add("leader",Role.TWIN,29);run(move("leader",1,"ROLL_MAIN"));answer("YES");assertEquals(List.of("P2","P1"),s.awarded);assertEquals("RACE_RESULT",s.phase);}
    @Test void t094SoleSurvivorWinsImmediately(){add("a",Role.MOUTH,4);add("b",Role.TWIN,6);run(move("a",2,"ROLL_MAIN"));assertEquals("RACE_RESULT",s.phase);assertEquals(1,s.awards.size());assertEquals("a",s.awards.getFirst().racer);assertEquals(6,pos("a"));}
    @Test void t102BudgetYieldsWithoutLosingFrames(){add("a",Role.TWIN,0);neutral();s.frames.add(move("a",2,"ROLL_MAIN"));s.frames.add(move("a",2,"ROLL_MAIN"));new GameEngine(1).runFixture(s,rng);assertTrue(s.yielded);assertFalse(s.frames.isEmpty());assertEquals(2,pos("a"));assertTrue(s.awards.isEmpty());}
    @ParameterizedTest @ValueSource(ints={2,3,4,5,6}) void draftAndSecretSelection(int players){
        List<String> members=new ArrayList<>();for(int i=0;i<players;i++)members.add("P"+i);
        GameEngine engine=new GameEngine();State state=engine.create("draft",members,rng);int count=0;
        while(state.phase.equals("DRAFT")){String actor=state.draftOrder.get(state.draftCursor);engine.execute(state,actor,"PICK_DRAFT",Map.of("card",state.display.getFirst()),rng);assertTrue(++count<=32);}
        assertEquals(players*(players<=3?8:4),count);assertEquals(count,state.hands.values().stream().flatMap(List::stream).distinct().count());
        String player=members.getFirst();engine.execute(state,player,"SELECT_RACERS",Map.of("cards",state.hands.get(player).subList(0,new ModePolicy(players).entrants())),rng);
        var otherView=GameView.project(state,members.get(1));assertEquals(List.of(),otherView.get("mySelection"));assertEquals(List.of(),otherView.get("racers"));assertFalse(otherView.containsKey("deck"));assertFalse(otherView.containsKey("frames"));
    }
}
