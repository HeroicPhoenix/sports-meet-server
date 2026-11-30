package com.sports.rulesv2;
import java.util.*;
public final class AbilityRegistry {
    public record Spec(String canonicalAbilityId,String nature,String timing,String conditionTime,String completionAnchor,boolean scoocherEligible,String quotaScope,String sourceRef,String rulingRef,String sourceKey,String effectKey){}
    public static List<Spec> specs(){
        List<Spec> specs=new ArrayList<>();for(Role r:Role.values()){
            String timing=switch(r){
                case BLIMP,COACH,GUNK,LEAPTOAD,STICKLER -> "MAIN_PLAN";
                case COPYCAT -> "BINDING_SYNC";
                case HUGE_BABY -> "SPATIAL_NORMALIZATION";
                case BABA_YAGA,DUELIST,MOUTH,ROMANTIC -> "ARRIVAL";
                case CENTAUR,BANANA -> "PASSED";
                case CHEERLEADER,GENIUS,HARE,HYPNOTIST,MASTERMIND,LOVEABLE_LOSER,PARTY_ANIMAL,THIRD_WHEEL -> "TURN_START";
                case DICEMONGER,MAGICIAN -> "REROLL";
                case HECKLER -> "TURN_END";
                case EGG,TWIN -> "RACE_START";
                case INCHWORM,LACKEY,SKIPPER -> "ROLL_FINAL";
                case FLIP_FLOP,LEGS -> "MAIN_CHOICE";
                case ALCHEMIST,ROCKET_SCIENTIST -> "MAIN_PLAN_CHOICE";
                case SISYPHUS -> "RACE_START|ROLL_FINAL";
                case SUCKERFISH -> "BEFORE_MOVE";
                case SCOOCHER -> "ACTIVE_USE_COMPLETED";
            };
            String anchor=switch(r){case ROCKET_SCIENTIST->"AFTER_SELF_TRIP";case CHEERLEADER->"AFTER_SECOND_MOVE";case DICEMONGER->"AFTER_NEW_DIE_AND_SERVICE_MOVE";case MAGICIAN->"AFTER_NEW_DIE";case SKIPPER,GENIUS->"AFTER_TICKET";default->Role.PASSIVE.contains(r)?"NONE":"DIRECT_PRIMITIVE_COMMIT";};
            specs.add(new Spec(r.name(),r.nature(),timing,Set.of(Role.DUELIST,Role.HYPNOTIST,Role.THIRD_WHEEL).contains(r)?"LIVE_AT_RESOLUTION":timing.equals("PASSED")?"EVENT_SNAPSHOT":timing.equals("MAIN_PLAN")?"PLAN_SNAPSHOT":"PHASE_OR_EVENT_SNAPSHOT",anchor,!Role.PASSIVE.contains(r),Set.of(Role.DICEMONGER,Role.MAGICIAN).contains(r)?"MAIN_ROLL_SESSION":Set.of(Role.EGG,Role.TWIN).contains(r)?"RACE_START_COMPONENT":"TRIGGER_INSTANCE",r.sourceRef,"D01-D17","CHARACTER:owner:canonicalAbility:component","source:component:sortedTargets"));
        }return specs;
    }
    public static void validate(){if(specs().size()!=36||specs().stream().map(Spec::canonicalAbilityId).distinct().count()!=36)throw new IllegalStateException("Incomplete ability registry");}
}
