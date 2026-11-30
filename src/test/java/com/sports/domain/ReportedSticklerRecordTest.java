package com.sports.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Anonymized checkpoint 130 from the reported match; replay its recorded five. */
class ReportedSticklerRecordTest {
    private State beforeFinish() throws Exception {
        try(var in=getClass().getResourceAsStream("/regressions/stickler-before-second-finish.json")) {
            return new ObjectMapper().readValue(in,State.class);
        }
    }
    private void rollRecordedFive(State s) {
        new GameEngine().execute(s,s.decision.player,"DECIDE",
            Map.of("decisionId",s.decision.id,"option","ROLL"),(state,bound,purpose)->{
                assertEquals(86,state.rngCursor);assertEquals(6,bound);assertEquals("MAIN",purpose);
                state.rngCursor=87;return 4;
            });
    }
    @Test void reportedSameOwnerSecondFinishClaimsRunnerUp() throws Exception {
        State s=beforeFinish();
        assertEquals(s.racers.get("r2-1").player,s.racers.get("r2-2").player);
        var scores=Map.copyOf(s.scores);int awards=s.awards.size();
        rollRecordedFive(s);
        assertEquals(30,s.racers.get("r2-2").position);
        assertEquals("FINISHED",s.racers.get("r2-2").status);
        assertEquals("RACE_RESULT",s.phase);assertEquals(scores.get(s.racers.get("r2-2").player)+2,s.scores.get(s.racers.get("r2-2").player));assertEquals(awards+1,s.awards.size());
        assertEquals("r2-2",s.awards.getLast().racer);assertEquals(2,s.awards.getLast().rank);
        assertFalse(s.events.stream().anyMatch(e->e.type.equals("FinishNotAwarded")));
    }
    @Test void sameRecordedFinishAwardsRunnerUpWhenControllerDiffers() throws Exception {
        State s=beforeFinish();String other=s.racers.get("r2-3").player;
        s.racers.get("r2-2").player=other;s.decision.player=other;
        int points=s.scores.get(other);rollRecordedFive(s);
        assertEquals("RACE_RESULT",s.phase);assertEquals(points+2,s.scores.get(other));
        var award=s.awards.getLast();assertEquals("r2-2",award.racer);assertEquals(2,award.rank);
    }
}
