package com.sports.rulesv3;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
