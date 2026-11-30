package com.sports.domain;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ReportedRulesTest extends EngineFixture {
 @Test void frogJumpNotifiesDogOncePerMove(){add("frog",Role.LEAPTOAD,2);add("block",Role.TWIN,3);add("dog",Role.SCOOCHER,0);run(move("frog",2,"ROLL_MAIN"));assertEquals(5,pos("frog"));assertEquals(1,pos("dog"));}
 @Test void ordinaryFrogMoveDoesNotInventAbilityUse(){add("frog",Role.LEAPTOAD,2);add("dog",Role.SCOOCHER,0);neutral();run(move("frog",2,"ROLL_MAIN"));assertEquals(4,pos("frog"));assertEquals(0,pos("dog"));}
 @Test void sticklerArrivesSecondAfterAnotherPlayerAndClaimsRunnerUp(){
  s.race=2;add("first",Role.TWIN,29);add("stickler",Role.STICKLER,28);add("third",Role.TWIN,26);
  run(move("first",1,"ROLL_MAIN"));assertEquals(1,s.awards.size());assertEquals("RACING",s.phase);
  run(move("stickler",3,"ROLL_MAIN"));assertEquals(30,pos("stickler"));assertEquals("FINISHED",s.racers.get("stickler").status);assertEquals("RACE_RESULT",s.phase);
  assertEquals("stickler",s.awards.get(1).racer);assertEquals(2,s.scores.get("P2"));assertEquals(0,s.scores.get("P3"));
 }
 @Test void sticklerExactFinishAndFollowingFinishAreAwarded(){s.race=3;add("first",Role.TWIN,30).status="FINISHED";s.awarded.add("P1");add("stickler",Role.STICKLER,29);add("third",Role.TWIN,28);run(move("stickler",1,"ROLL_MAIN"));assertEquals("RACE_RESULT",s.phase);assertEquals(2,s.scores.get("P2"));}
 @Test void sameControllerCanClaimBothPodiumPlaces(){add("first",Role.TWIN,29);add("stickler",Role.STICKLER,29).player="P1";add("third",Role.TWIN,27);run(move("first",1,"ROLL_MAIN"));run(move("stickler",1,"ROLL_MAIN"));assertEquals(0,events("FinishNotAwarded","stickler"));assertEquals("RACE_RESULT",s.phase);assertEquals(2,s.awards.size());assertEquals(4,s.scores.get("P1"));}

 @Test void mixedPartyMovementBonusAlsoNotifiesDog(){add("party",Role.PARTY_ANIMAL,5);add("other",Role.TWIN,5);add("dog",Role.SCOOCHER,0);s.rawDie=1;run(f("PLAN","party"));assertEquals(7,pos("party"));assertEquals(1,pos("dog"));}
 @Test void copyBindingNotifiesDogAndUnchangedBindingDoesNotRepeat(){add("cat",Role.COPYCAT,2);add("leader",Role.LEGS,12);add("dog",Role.SCOOCHER,0);run(f("SYNC",""));assertEquals(1,pos("dog"));run(f("SYNC",""));assertEquals(1,pos("dog"));}
 @Test void sameControllerMastermindCanClaimRunnerUp(){add("first",Role.LEGS,29);var m=add("mastermind",Role.MASTERMIND,3);m.player="P1";m.forecast="first";add("third",Role.TWIN,10);run(move("first",1,"ROLL_MAIN"));assertEquals("RACE_RESULT",s.phase);assertEquals(4,s.scores.get("P1"));assertEquals("mastermind",s.awards.getLast().racer);}
 @Test void twoRemainingRacersOfSameControllerCanCompleteRace(){add("first",Role.LEGS,28);add("second",Role.TWIN,27).player="P1";run(move("first",1,"ROLL_MAIN"));assertEquals("RACING",s.phase);run(move("first",1,"ROLL_MAIN"));assertEquals(27,pos("second"));assertEquals("RACE_RESULT",s.phase);assertEquals(4,s.scores.get("P1"));}
 @Test void sameOwnerFollowerCanTakeSecondPlace(){add("leader",Role.LEGS,29);add("fish",Role.SUCKERFISH,29).player="P1";run(move("leader",1,"ROLL_MAIN"));answer("YES");assertEquals("RACE_RESULT",s.phase);assertEquals("leader",s.awards.getFirst().racer);assertEquals("fish",s.awards.getLast().racer);assertEquals(4,s.scores.get("P1"));}
}
