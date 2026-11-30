package com.sports.legacy;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
