package com.sports.rulesv5;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
