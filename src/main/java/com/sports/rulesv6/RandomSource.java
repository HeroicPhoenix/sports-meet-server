package com.sports.rulesv6;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
