package com.sports.rulesv7;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
