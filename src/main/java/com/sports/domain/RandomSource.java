package com.sports.domain;
@FunctionalInterface
public interface RandomSource { int next(State state,int bound,String purpose); }
