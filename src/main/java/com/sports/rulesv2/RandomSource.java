package com.sports.rulesv2;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
