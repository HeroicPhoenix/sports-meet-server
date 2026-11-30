package com.sports.rulesv4;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
